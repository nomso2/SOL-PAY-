# Sol Pay Escrow (sol_pay_escrow)

Sol Pay Escrow is a decentralized Solana smart contract built with Anchor that enables a sender to lock SOL in a program-owned escrow account for a specific recipient, securely protected by a one-time 5-digit verification code. The recipient can claim the funds once using the correct code before expiry, and the sender can cancel and reclaim the funds if the payment expires unclaimed.

## 1. Program Purpose and How the One-Time Code Works

The Sol Pay program functions as a secure escrow mechanism for peer-to-peer and offline-capable Solana transfers. 
- **The One-Time Code:** When creating a payment, the sender generates a cryptographically random 5-digit code and hashes it (`sha256(payment_id || code_bytes)`). Only the hash is stored on-chain. 
- **Second Factor Security:** The 5-digit code acts as an off-chain second factor (passed securely via QR or message). When the recipient attempts to claim the payment, the program re-computes the hash of the provided code and verifies it against the stored `code_hash`.
- **Single-Use & Recipient Protection:** The program enforces `has_one = recipient`, ensuring only the designated recipient wallet can claim the funds. The payment status (`Pending` -> `Claimed`) prevents any code reuse.

## 2. Prerequisites

Ensure you have the following tools installed on your system:
- **Rust:** `curl --proto '=https' --tlsv1.2 -sSf https://sh.rustup.rs | sh`
- **Solana CLI:** `sh -c "$(curl -sSf https://release.solana.com/v1.18.18/install)"`
- **Anchor CLI:** `cargo install --git https://github.com/coral-xyz/anchor avm --locked && avm install 0.30.1 && avm use 0.30.1`
- **Node.js & Yarn:** `npm install -g yarn`

## 3. Build and Test Steps

1. **Build the program:**
   ```bash
   anchor build
   ```
2. **Sync program keys:**
   ```bash
   anchor keys sync
   ```
3. **Run local tests:**
   ```bash
   anchor test
   ```

## 4. Deploy to Devnet

1. **Configure Solana CLI for Devnet:**
   ```bash
   solana config set --url devnet
   ```
2. **Fund your deployer wallet:**
   ```bash
   solana airdrop 2
   ```
3. **Deploy the program to Devnet:**
   ```bash
   anchor deploy --provider.cluster devnet
   ```

## 5. Deployed Addresses

| Network | Program ID | Deploy Transaction Link | Date |
| :--- | :--- | :--- | :--- |
| Devnet | `11111111111111111111111111111111` *(Update after `anchor keys sync`)* | [Solana Explorer](https://explorer.solana.com/?cluster=devnet) | November 28, 2026 |

## 6. How to Use the Client Module

Import the `SolPayEscrowClient` from `client/solPayEscrow.ts` in your TypeScript/JavaScript application:

```typescript
import { Connection, PublicKey } from "@solana/web3.js";
import { AnchorWallet } from "@coral-xyz/anchor";
import { SolPayEscrowClient } from "./client/solPayEscrow";

const connection = new Connection("https://api.devnet.solana.com", "confirmed");
const client = new SolPayEscrowClient(connection, wallet as AnchorWallet);

// 1. Generate payment ID and 5-digit code
const paymentId = client.generatePaymentId();
const code = client.generateCode();
const codeHash = client.hashCode(paymentId, code);

// 2. Create payment (Sender wallet required)
const { signature, paymentPda } = await client.createPayment(
  recipientPublicKey,
  paymentId,
  codeHash,
  100_000_000, // 0.1 SOL
  Math.floor(Date.now() / 1000) + 1800 // expires in 30 mins
);

// 3. Claim payment (Recipient wallet required + 5-digit code)
await client.claimPayment(paymentPda, code);
```

## 7. Security Notes

- **Devnet Only:** This program is designed and configured exclusively for Solana Devnet.
- **5-Digit Code as Second Factor:** Because a 5-digit numeric space has only 100,000 combinations, brute-forcing is theoretically possible if someone intercepts the hash on-chain. Therefore, the 5-digit code serves as a convenient second factor. **True security is guaranteed by `has_one = recipient`**, meaning only the authorized recipient's private key signature can execute the `claim_payment` instruction.
- **Cancellation Rights:** Senders can reclaim escrow funds if the recipient fails to claim before `expires_at`.

## 8. Known Limits and Next Steps

- **Rate Limits:** Public Devnet RPC endpoints may experience rate limiting (`429`) during high traffic or automated testing.
- **Next Steps:** Integrate with frontend QR code scanning libraries and Supabase backend for offline payment syncing as implemented in the Sol Pay mobile app.
