use anchor_lang::prelude::*;
use anchor_lang::solana_program::hash::hashv;

declare_id!("11111111111111111111111111111111");

#[program]
pub mod sol_pay_escrow {
    use super::*;

    /// Creates an escrow payment account funded by the sender, locked with a hashed 5-digit code.
    /// The code is a second factor; only the stored recipient can claim it, and status prevents reuse.
    pub fn create_payment(
        ctx: Context<CreatePayment>,
        payment_id: [u8; 16],
        code_hash: [u8; 32],
        amount: u64,
        expires_at: i64,
    ) -> Result<()> {
        require!(amount > 0, SolPayError::InvalidAmount);
        
        let clock = Clock::get()?;
        require!(expires_at > clock.unix_timestamp, SolPayError::InvalidExpiry);

        let payment = &mut ctx.accounts.payment;
        payment.sender = ctx.accounts.sender.key();
        payment.recipient = ctx.accounts.recipient.key();
        payment.payment_id = payment_id;
        payment.code_hash = code_hash;
        payment.amount = amount;
        payment.expires_at = expires_at;
        payment.status = PaymentStatus::Pending;
        payment.bump = ctx.bumps.payment;

        // Transfer SOL from sender to the program-owned Payment account
        anchor_lang::system_program::transfer(
            CpiContext::new(
                ctx.accounts.system_program.to_account_info(),
                anchor_lang::system_program::Transfer {
                    from: ctx.accounts.sender.to_account_info(),
                    to: payment.to_account_info(),
                },
            ),
            amount,
        )?;

        Ok(())
    }

    /// Claims the escrow payment.
    /// The 5-digit code acts as a second factor. Only the designated recipient can claim,
    /// and the payment status ensures each payment can be claimed only once.
    pub fn claim_payment(ctx: Context<ClaimPayment>, code: String) -> Result<()> {
        let payment = &mut ctx.accounts.payment;

        // Ensure payment is still pending
        match payment.status {
            PaymentStatus::Pending => {}
            PaymentStatus::Claimed => return Err(SolPayError::AlreadyClaimed.into()),
            PaymentStatus::Cancelled => return Err(SolPayError::AlreadyCancelled.into()),
        }

        // Validate expiry
        let clock = Clock::get()?;
        require!(clock.unix_timestamp <= payment.expires_at, SolPayError::Expired);

        // Validate code format: exactly 5 ASCII digits
        require!(code.len() == 5, SolPayError::InvalidCodeFormat);
        require!(
            code.bytes().all(|b| b.is_ascii_digit()),
            SolPayError::InvalidCodeFormat
        );

        // Compute sha256(payment_id || code bytes) and compare with code_hash
        let computed_hash = hashv(&[&payment.payment_id[..], code.as_bytes()]);
        require!(
            computed_hash.to_bytes() == payment.code_hash,
            SolPayError::InvalidCode
        );

        // Transfer funds from Payment account to recipient
        let rent_exempt_minimum = Rent::get()?.minimum_balance(payment.to_account_info().data_len());
        let total_lamports = payment.to_account_info().lamports();
        let claimable_amount = total_lamports
            .checked_sub(rent_exempt_minimum)
            .ok_or(SolPayError::Overflow)?;

        require!(claimable_amount >= payment.amount, SolPayError::InvalidAmount);

        // Directly adjust lamports (program owns the payment account PDA)
        **payment.to_account_info().try_borrow_mut_lamports()? = rent_exempt_minimum;
        **ctx.accounts.recipient.to_account_info().try_borrow_mut_lamports()? = ctx
            .accounts
            .recipient
            .to_account_info()
            .lamports()
            .checked_add(claimable_amount)
            .ok_or(SolPayError::Overflow)?;

        payment.status = PaymentStatus::Claimed;

        Ok(())
    }

    /// Cancels the escrow payment if it has expired and was never claimed.
    /// Returns all lamports above the rent-exempt minimum to the sender.
    pub fn cancel_payment(ctx: Context<CancelPayment>) -> Result<()> {
        let payment = &mut ctx.accounts.payment;

        match payment.status {
            PaymentStatus::Pending => {}
            PaymentStatus::Claimed => return Err(SolPayError::AlreadyClaimed.into()),
            PaymentStatus::Cancelled => return Err(SolPayError::AlreadyCancelled.into()),
        }

        let clock = Clock::get()?;
        require!(clock.unix_timestamp > payment.expires_at, SolPayError::NotExpired);

        let rent_exempt_minimum = Rent::get()?.minimum_balance(payment.to_account_info().data_len());
        let total_lamports = payment.to_account_info().lamports();
        let refund_amount = total_lamports
            .checked_sub(rent_exempt_minimum)
            .ok_or(SolPayError::Overflow)?;

        **payment.to_account_info().try_borrow_mut_lamports()? = rent_exempt_minimum;
        **ctx.accounts.sender.to_account_info().try_borrow_mut_lamports()? = ctx
            .accounts
            .sender
            .to_account_info()
            .lamports()
            .checked_add(refund_amount)
            .ok_or(SolPayError::Overflow)?;

        payment.status = PaymentStatus::Cancelled;

        Ok(())
    }
}

#[derive(Accounts)]
#[instruction(payment_id: [u8; 16])]
pub struct CreatePayment<'info> {
    #[account(mut)]
    pub sender: Signer<'info>,
    /// CHECK: Recipient pubkey stored in the payment account
    pub recipient: UncheckedAccount<'info>,
    #[account(
        init,
        payer = sender,
        space = 8 + Payment::INIT_SPACE,
        seeds = [b"payment", sender.key().as_ref(), payment_id.as_ref()],
        bump
    )]
    pub payment: Account<'info, Payment>,
    pub system_program: Program<'info, System>,
}

#[derive(Accounts)]
pub struct ClaimPayment<'info> {
    #[account(mut)]
    pub recipient: Signer<'info>,
    #[account(
        mut,
        has_one = recipient,
        seeds = [b"payment", payment.sender.as_ref(), payment.payment_id.as_ref()],
        bump = payment.bump
    )]
    pub payment: Account<'info, Payment>,
}

#[derive(Accounts)]
pub struct CancelPayment<'info> {
    #[account(mut)]
    pub sender: Signer<'info>,
    #[account(
        mut,
        has_one = sender,
        seeds = [b"payment", sender.key().as_ref(), payment.payment_id.as_ref()],
        bump = payment.bump
    )]
    pub payment: Account<'info, Payment>,
}

#[derive(AnchorSerialize, AnchorDeserialize, Clone, Copy, PartialEq, Eq, InitSpace)]
pub enum PaymentStatus {
    Pending,
    Claimed,
    Cancelled,
}

#[account]
#[derive(InitSpace)]
pub struct Payment {
    pub sender: Pubkey,
    pub recipient: Pubkey,
    pub payment_id: [u8; 16],
    pub code_hash: [u8; 32],
    pub amount: u64,
    pub expires_at: i64,
    pub status: PaymentStatus,
    pub bump: u8,
}

#[error_code]
pub enum SolPayError {
    #[msg("The payment has already been claimed.")]
    AlreadyClaimed,
    #[msg("The payment has already been cancelled.")]
    AlreadyCancelled,
    #[msg("The payment has expired.")]
    Expired,
    #[msg("The payment has not expired yet.")]
    NotExpired,
    #[msg("The provided 5-digit code is invalid.")]
    InvalidCode,
    #[msg("The provided code must be exactly 5 ASCII digits.")]
    InvalidCodeFormat,
    #[msg("The payment amount must be greater than zero.")]
    InvalidAmount,
    #[msg("The expiry timestamp must be in the future.")]
    InvalidExpiry,
    #[msg("A numerical overflow occurred.")]
    Overflow,
}
