import * as anchor from "@coral-xyz/anchor";
import { Program, Idl } from "@coral-xyz/anchor";
import { Connection, PublicKey, SystemProgram, TransactionSignature } from "@solana/web3.js";
import { sha256 } from "@noble/hashes/sha256";
import IDL from "../target/idl/sol_pay_escrow.json";

/**
 * Sol Pay Escrow TypeScript Client Module.
 * Imports IDL from target/idl/sol_pay_escrow.json and interfaces with the deployed program.
 */
export class SolPayEscrowClient {
  public programId: PublicKey;

  constructor(
    public connection: Connection,
    public wallet: anchor.Wallet,
    programId?: string | PublicKey
  ) {
    const envProgramId = process.env.VITE_SOL_PAY_PROGRAM_ID;
    const rawId = programId || envProgramId || "11111111111111111111111111111111";
    this.programId = typeof rawId === "string" ? new PublicKey(rawId) : rawId;
  }

  private getProgram(): Program {
    const provider = new anchor.AnchorProvider(this.connection, this.wallet, {
      commitment: "confirmed",
    });
    return new Program(IDL as Idl, this.programId, provider);
  }

  /**
   * Generates a random 5-digit zero-padded verification code using crypto.getRandomValues.
   */
  public generateCode(): string {
    const array = new Uint32Array(1);
    crypto.getRandomValues(array);
    const num = (array[0] % 90000) + 10000; // ensures 5 digits between 10000 and 99999
    return num.toString();
  }

  /**
   * Generates 16 random bytes for a unique payment ID.
   */
  public generatePaymentId(): Uint8Array {
    return crypto.getRandomValues(new Uint8Array(16));
  }

  /**
   * Computes sha256(payment_id || code_bytes) using @noble/hashes.
   */
  public hashCode(paymentId: Uint8Array, code: string): Uint8Array {
    const codeBytes = new TextEncoder().encode(code);
    const combined = new Uint8Array(paymentId.length + codeBytes.length);
    combined.set(paymentId);
    combined.set(codeBytes, paymentId.length);
    return sha256(combined);
  }

  /**
   * Derives the Payment PDA from seeds [b"payment", sender.key(), payment_id].
   */
  public deriveSolPayPda(sender: PublicKey, paymentId: Uint8Array): [PublicKey, number] {
    return PublicKey.findProgramAddressSync(
      [Buffer.from("payment"), sender.toBuffer(), Buffer.from(paymentId)],
      this.programId
    );
  }

  /**
   * [REQUIRES SIGNED WALLET & NETWORK]
   * Creates and funds an escrow payment account.
   */
  public async createPayment(
    recipient: PublicKey,
    paymentId: Uint8Array,
    codeHash: Uint8Array,
    amountLamports: number,
    expiresAtUnix: number
  ): Promise<{ signature: TransactionSignature; paymentPda: PublicKey }> {
    const program = this.getProgram();
    const sender = this.wallet.publicKey;
    const [paymentPda] = this.deriveSolPayPda(sender, paymentId);

    const signature = await program.methods
      .createPayment(
        Array.from(paymentId),
        Array.from(codeHash),
        new anchor.BN(amountLamports),
        new anchor.BN(expiresAtUnix)
      )
      .accounts({
        sender,
        recipient,
        payment: paymentPda,
        systemProgram: SystemProgram.programId,
      })
      .rpc();

    return { signature, paymentPda };
  }

  /**
   * [REQUIRES SIGNED WALLET & NETWORK]
   * Claims an escrow payment using the 5-digit verification code.
   */
  public async claimPayment(
    paymentPda: PublicKey,
    code: string
  ): Promise<TransactionSignature> {
    const program = this.getProgram();
    const recipient = this.wallet.publicKey;

    return await program.methods
      .claimPayment(code)
      .accounts({
        recipient,
        payment: paymentPda,
      })
      .rpc();
  }

  /**
   * [REQUIRES SIGNED WALLET & NETWORK]
   * Cancels an expired unclaimed payment and refunds the sender.
   */
  public async cancelPayment(
    paymentPda: PublicKey
  ): Promise<TransactionSignature> {
    const program = this.getProgram();
    const sender = this.wallet.publicKey;

    return await program.methods
      .cancelPayment()
      .accounts({
        sender,
        payment: paymentPda,
      })
      .rpc();
  }

  /**
   * [REQUIRES NETWORK]
   * Fetches and decodes the Payment account data from the blockchain.
   */
  public async fetchPayment(paymentPda: PublicKey): Promise<any> {
    const program = this.getProgram();
    return await program.account.payment.fetch(paymentPda);
  }
}
