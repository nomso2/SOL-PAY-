import * as anchor from "@coral-xyz/anchor";
import { Program } from "@coral-xyz/anchor";
import { SolPayEscrow } from "../target/types/sol_pay_escrow";
import { Keypair, PublicKey, SystemProgram } from "@solana/web3.js";
import { assert } from "chai";
import * as crypto from "crypto";
import { sha256 } from "@noble/hashes/sha256";
import { bytesToHex } from "@noble/hashes/utils";

describe("sol_pay_escrow", () => {
  const provider = anchor.AnchorProvider.env();
  anchor.setProvider(provider);

  const program = anchor.workspace.SolPayEscrow as Program<SolPayEscrow>;

  const sender = provider.wallet;
  const recipient = Keypair.generate();
  const outsider = Keypair.generate();

  const paymentId = crypto.getRandomValues(new Uint8Array(16));
  const code = "12345";

  // Compute code_hash = sha256(payment_id || code_bytes)
  const codeBytes = new TextEncoder().encode(code);
  const combined = new Uint8Array(paymentId.length + codeBytes.length);
  combined.set(paymentId);
  combined.set(codeBytes, paymentId.length);
  const codeHash = sha256(combined);

  const amount = new anchor.BN(100_000_000); // 0.1 SOL

  let paymentPda: PublicKey;
  let paymentBump: number;

  before(async () => {
    // Airdrop SOL to recipient and outsider for fees/testing
    const sig1 = await provider.connection.requestAirdrop(recipient.publicKey, 100_000_0000);
    await provider.connection.confirmTransaction(sig1);

    const sig2 = await provider.connection.requestAirdrop(outsider.publicKey, 100_000_0000);
    await provider.connection.confirmTransaction(sig2);

    [paymentPda, paymentBump] = PublicKey.findProgramAddressSync(
      [Buffer.from("payment"), sender.publicKey.toBuffer(), Buffer.from(paymentId)],
      program.programId
    );
  });

  it("Creates a payment successfully", async () => {
    const now = Math.floor(Date.now() / 1000);
    const expiresAt = new anchor.BN(now + 60); // 60 seconds from now

    await program.methods
      .createPayment(
        Array.from(paymentId),
        Array.from(codeHash),
        amount,
        expiresAt
      )
      .accounts({
        sender: sender.publicKey,
        recipient: recipient.publicKey,
        payment: paymentPda,
        systemProgram: SystemProgram.programId,
      })
      .rpc();

    const account = await program.account.payment.fetch(paymentPda);
    assert.equal(account.sender.toBase58(), sender.publicKey.toBase58());
    assert.equal(account.recipient.toBase58(), recipient.publicKey.toBase58());
    assert.equal(account.amount.toNumber(), amount.toNumber());
    assert.deepEqual(account.status, { pending: {} });
  });

  it("Fails to claim with a wrong code", async () => {
    try {
      await program.methods
        .claimPayment("99999")
        .accounts({
          recipient: recipient.publicKey,
          payment: paymentPda,
        })
        .rpc();
      assert.fail("Should have failed with invalid code");
    } catch (err: any) {
      assert.include(err.toString(), "InvalidCode");
    }
  });

  it("Fails to claim as someone other than the recipient", async () => {
    try {
      await program.methods
        .claimPayment(code)
        .accounts({
          recipient: outsider.publicKey,
          payment: paymentPda,
        })
        .signers([outsider])
        .rpc();
      assert.fail("Should have failed as outsider");
    } catch (err: any) {
      // Anchor seeds constraint or has_one check will fail
      assert.ok(err);
    }
  });

  it("Claims payment successfully with correct code as recipient", async () => {
    const recipientBalanceBefore = await provider.connection.getBalance(recipient.publicKey);

    await program.methods
      .claimPayment(code)
      .accounts({
        recipient: recipient.publicKey,
        payment: paymentPda,
      })
      .signers([recipient])
      .rpc();

    const account = await program.account.payment.fetch(paymentPda);
    assert.deepEqual(account.status, { claimed: {} });

    const recipientBalanceAfter = await provider.connection.getBalance(recipient.publicKey);
    assert.isTrue(recipientBalanceAfter > recipientBalanceBefore);
  });

  it("Fails to claim the same payment a second time", async () => {
    try {
      await program.methods
        .claimPayment(code)
        .accounts({
          recipient: recipient.publicKey,
          payment: paymentPda,
        })
        .signers([recipient])
        .rpc();
      assert.fail("Should have failed because already claimed");
    } catch (err: any) {
      assert.include(err.toString(), "AlreadyClaimed");
    }
  });

  it("Fails to cancel before expiry", async () => {
    // Create a new payment with long expiry
    const newPaymentId = crypto.getRandomValues(new Uint8Array(16));
    const [newPda] = PublicKey.findProgramAddressSync(
      [Buffer.from("payment"), sender.publicKey.toBuffer(), Buffer.from(newPaymentId)],
      program.programId
    );
    const now = Math.floor(Date.now() / 1000);
    const expiresAt = new anchor.BN(now + 300);

    await program.methods
      .createPayment(
        Array.from(newPaymentId),
        Array.from(codeHash),
        amount,
        expiresAt
      )
      .accounts({
        sender: sender.publicKey,
        recipient: recipient.publicKey,
        payment: newPda,
        systemProgram: SystemProgram.programId,
      })
      .rpc();

    try {
      await program.methods
        .cancelPayment()
        .accounts({
          sender: sender.publicKey,
          payment: newPda,
        })
        .rpc();
      assert.fail("Should have failed with NotExpired");
    } catch (err: any) {
      assert.include(err.toString(), "NotExpired");
    }
  });

  it("Cancels payment after expiry successfully", async () => {
    const expiredPaymentId = crypto.getRandomValues(new Uint8Array(16));
    const [expiredPda] = PublicKey.findProgramAddressSync(
      [Buffer.from("payment"), sender.publicKey.toBuffer(), Buffer.from(expiredPaymentId)],
      program.programId
    );
    const now = Math.floor(Date.now() / 1000);
    const expiresAt = new anchor.BN(now - 1); // Already expired

    await program.methods
      .createPayment(
        Array.from(expiredPaymentId),
        Array.from(codeHash),
        amount,
        expiresAt
      )
      .accounts({
        sender: sender.publicKey,
        recipient: recipient.publicKey,
        payment: expiredPda,
        systemProgram: SystemProgram.programId,
      })
      .rpc();

    const senderBalanceBefore = await provider.connection.getBalance(sender.publicKey);

    await program.methods
      .cancelPayment()
      .accounts({
        sender: sender.publicKey,
        payment: expiredPda,
      })
      .rpc();

    const account = await program.account.payment.fetch(expiredPda);
    assert.deepEqual(account.status, { cancelled: {} });

    const senderBalanceAfter = await provider.connection.getBalance(sender.publicKey);
    assert.isTrue(senderBalanceAfter > senderBalanceBefore);
  });
});
