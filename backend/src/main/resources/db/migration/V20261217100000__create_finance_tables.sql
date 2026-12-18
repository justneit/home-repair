-- Financial system: policies, worker wallets, immutable double-entry ledger, invoices and
-- customer payments (VNPay Sandbox and cash), commission reservations and debts, deposits,
-- settlement, withdrawals (simulated payouts), refunds, payment disputes and the admin audit log.
--
-- All amounts are integer VND (BIGINT). Nothing here is ever updated in place by an admin:
-- corrections are new ledger transactions with a reason and an audit record.
--
-- finance_policies          versioned policy rows; the newest row is current. Bookings keep the
--                           policy (and commission rate) in force when they were confirmed.
-- worker_wallets            one per approved worker. Cached balances of the ledger accounts; the
--                           ledger (ledger_postings) is authoritative and both are written in the
--                           same transaction. Reservations are not ledger money.
-- ledger_transactions       one journal entry per financial movement; idempotency_key is unique so
--                           a movement can never be applied twice.
-- ledger_postings           debit/credit lines of a journal entry; debits equal credits.
-- commission_reservations   estimated commission of active bookings (capacity planning only).
-- worker_debts              commission (and refund shortfall) owed by workers, repaid oldest first.
-- booking_invoices          the final approved invoice of a booking (one per booking).
-- payment_transactions      VNPay attempts for invoices and wallet deposits.
-- payment_provider_events   every IPN/return/query/refund exchange with the provider (evidence).
-- cash_payments             cash payment confirmations by both parties.
-- worker_earnings           online earnings waiting for settlement.
-- wallet_deposits           worker deposits (prepaid platform fees).
-- deposit_refunds           admin-controlled refunds of unused deposits (simulated payout).
-- worker_bank_accounts      payout bank accounts; admin verification required.
-- withdrawal_requests       withdrawals with locked funds and a bank account snapshot.
-- refunds                   customer refunds and excess/duplicate payment refunds.
-- payment_disputes          payment refusals and post-payment disputes; hold affected funds only.
-- finance_audit_logs        every admin financial action with its mandatory reason.

ALTER TABLE bookings
    DROP CHECK ck_bookings_closed_by_role;

ALTER TABLE bookings
    ADD CONSTRAINT ck_bookings_closed_by_role
        CHECK (closed_by_role IS NULL OR closed_by_role IN ('CUSTOMER', 'WORKER', 'SYSTEM', 'ADMIN'));

ALTER TABLE booking_events
    DROP CHECK ck_booking_events_actor_role;

ALTER TABLE booking_events
    ADD CONSTRAINT ck_booking_events_actor_role
        CHECK (actor_role IN ('CUSTOMER', 'WORKER', 'SYSTEM', 'ADMIN'));

CREATE TABLE finance_policies
(
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    commission_rate_bps INT          NOT NULL,
    debt_limit          BIGINT       NOT NULL,
    debt_repayment_days INT          NOT NULL,
    min_deposit         BIGINT       NOT NULL,
    min_withdrawal      BIGINT       NOT NULL,
    settlement_hours    INT          NOT NULL,
    withdrawal_fee      BIGINT       NOT NULL,
    cancellation_fee    BIGINT       NOT NULL,
    reason              VARCHAR(500) NOT NULL,
    created_by_id       BIGINT       NULL,
    created_at          DATETIME(6)  NOT NULL,
    CONSTRAINT pk_finance_policies PRIMARY KEY (id),
    CONSTRAINT fk_finance_policies_created_by FOREIGN KEY (created_by_id) REFERENCES users (id),
    CONSTRAINT ck_finance_policies_values CHECK (
        commission_rate_bps BETWEEN 0 AND 5000 AND debt_limit >= 0
            AND debt_repayment_days BETWEEN 1 AND 90 AND min_deposit >= 10000
            AND min_withdrawal >= 10000 AND settlement_hours BETWEEN 0 AND 720
            AND withdrawal_fee >= 0 AND withdrawal_fee < min_withdrawal AND cancellation_fee >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

INSERT INTO finance_policies
    (commission_rate_bps, debt_limit, debt_repayment_days, min_deposit, min_withdrawal,
     settlement_hours, withdrawal_fee, cancellation_fee, reason, created_by_id, created_at)
VALUES (1000, 200000, 7, 50000, 50000, 24, 0, 0, 'Chính sách mặc định', NULL, UTC_TIMESTAMP(6));

CREATE TABLE worker_wallets
(
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    worker_profile_id   BIGINT       NOT NULL,
    available_balance   BIGINT       NOT NULL DEFAULT 0,
    pending_balance     BIGINT       NOT NULL DEFAULT 0,
    deposit_balance     BIGINT       NOT NULL DEFAULT 0,
    locked_balance      BIGINT       NOT NULL DEFAULT 0,
    debt_balance        BIGINT       NOT NULL DEFAULT 0,
    reserved_commission BIGINT       NOT NULL DEFAULT 0,
    status              VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    status_reason       VARCHAR(500) NULL,
    created_at          DATETIME(6)  NOT NULL,
    updated_at          DATETIME(6)  NOT NULL,
    CONSTRAINT pk_worker_wallets PRIMARY KEY (id),
    CONSTRAINT uk_worker_wallets_profile UNIQUE (worker_profile_id),
    CONSTRAINT fk_worker_wallets_profile FOREIGN KEY (worker_profile_id) REFERENCES worker_profiles (id),
    CONSTRAINT ck_worker_wallets_balances CHECK (
        available_balance >= 0 AND pending_balance >= 0 AND deposit_balance >= 0
            AND locked_balance >= 0 AND debt_balance >= 0 AND reserved_commission >= 0),
    CONSTRAINT ck_worker_wallets_status CHECK (status IN ('ACTIVE', 'FROZEN'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE booking_invoices
(
    id                       BIGINT      NOT NULL AUTO_INCREMENT,
    booking_id               BIGINT      NOT NULL,
    customer_id              BIGINT      NOT NULL,
    wallet_id                BIGINT      NOT NULL,
    policy_id                BIGINT      NOT NULL,
    labor_amount             BIGINT      NOT NULL,
    material_amount          BIGINT      NOT NULL,
    inspection_fee_amount    BIGINT      NOT NULL,
    discount_amount          BIGINT      NOT NULL,
    commissionable_amount    BIGINT      NOT NULL,
    commission_rate_bps      INT         NOT NULL,
    commission_amount        BIGINT      NOT NULL,
    total_amount             BIGINT      NOT NULL,
    status                   VARCHAR(30) NOT NULL,
    payment_method           VARCHAR(10) NULL,
    paid_amount              BIGINT      NOT NULL DEFAULT 0,
    refunded_amount          BIGINT      NOT NULL DEFAULT 0,
    refunded_commissionable  BIGINT      NOT NULL DEFAULT 0,
    commission_reversed      BIGINT      NOT NULL DEFAULT 0,
    receipt_number           VARCHAR(30) NULL,
    issued_at                DATETIME(6) NOT NULL,
    paid_at                  DATETIME(6) NULL,
    updated_at               DATETIME(6) NOT NULL,
    CONSTRAINT pk_booking_invoices PRIMARY KEY (id),
    CONSTRAINT uk_booking_invoices_booking UNIQUE (booking_id),
    CONSTRAINT uk_booking_invoices_receipt UNIQUE (receipt_number),
    CONSTRAINT fk_booking_invoices_booking FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT fk_booking_invoices_customer FOREIGN KEY (customer_id) REFERENCES users (id),
    CONSTRAINT fk_booking_invoices_wallet FOREIGN KEY (wallet_id) REFERENCES worker_wallets (id),
    CONSTRAINT fk_booking_invoices_policy FOREIGN KEY (policy_id) REFERENCES finance_policies (id),
    CONSTRAINT ck_booking_invoices_status CHECK (status IN
        ('UNPAID', 'PENDING_ONLINE', 'PENDING_CASH', 'PAID', 'DISPUTED', 'WAIVED')),
    CONSTRAINT ck_booking_invoices_method CHECK (payment_method IS NULL OR payment_method IN ('VNPAY', 'CASH')),
    CONSTRAINT ck_booking_invoices_amounts CHECK (
        labor_amount >= 0 AND material_amount >= 0 AND inspection_fee_amount >= 0
            AND discount_amount >= 0 AND discount_amount <= labor_amount + inspection_fee_amount
            AND commissionable_amount = labor_amount + inspection_fee_amount - discount_amount
            AND total_amount = commissionable_amount + material_amount
            AND commission_amount >= 0 AND commission_amount <= commissionable_amount
            AND paid_amount >= 0 AND refunded_amount >= 0 AND refunded_amount <= paid_amount
            AND refunded_commissionable >= 0 AND refunded_commissionable <= commissionable_amount
            AND commission_reversed >= 0 AND commission_reversed <= commission_amount),
    INDEX idx_booking_invoices_status (status, issued_at),
    INDEX idx_booking_invoices_customer (customer_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE ledger_transactions
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    type            VARCHAR(40)  NOT NULL,
    idempotency_key VARCHAR(120) NOT NULL,
    wallet_id       BIGINT       NULL,
    booking_id      BIGINT       NULL,
    invoice_id      BIGINT       NULL,
    reference_type  VARCHAR(30)  NULL,
    reference_id    BIGINT       NULL,
    description     VARCHAR(255) NOT NULL,
    reason          VARCHAR(500) NULL,
    actor_id        BIGINT       NULL,
    actor_role      VARCHAR(20)  NOT NULL,
    created_at      DATETIME(6)  NOT NULL,
    CONSTRAINT pk_ledger_transactions PRIMARY KEY (id),
    CONSTRAINT uk_ledger_transactions_key UNIQUE (idempotency_key),
    CONSTRAINT fk_ledger_transactions_wallet FOREIGN KEY (wallet_id) REFERENCES worker_wallets (id),
    CONSTRAINT fk_ledger_transactions_booking FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT fk_ledger_transactions_invoice FOREIGN KEY (invoice_id) REFERENCES booking_invoices (id),
    CONSTRAINT fk_ledger_transactions_actor FOREIGN KEY (actor_id) REFERENCES users (id),
    CONSTRAINT ck_ledger_transactions_role CHECK (actor_role IN ('CUSTOMER', 'WORKER', 'ADMIN', 'SYSTEM')),
    INDEX idx_ledger_transactions_wallet (wallet_id, id),
    INDEX idx_ledger_transactions_type (type, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE ledger_postings
(
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    transaction_id BIGINT      NOT NULL,
    account        VARCHAR(40) NOT NULL,
    wallet_id      BIGINT      NULL,
    debit          BIGINT      NOT NULL,
    credit         BIGINT      NOT NULL,
    CONSTRAINT pk_ledger_postings PRIMARY KEY (id),
    CONSTRAINT fk_ledger_postings_transaction FOREIGN KEY (transaction_id) REFERENCES ledger_transactions (id),
    CONSTRAINT fk_ledger_postings_wallet FOREIGN KEY (wallet_id) REFERENCES worker_wallets (id),
    CONSTRAINT ck_ledger_postings_side CHECK (debit >= 0 AND credit >= 0 AND (debit = 0) <> (credit = 0)),
    INDEX idx_ledger_postings_account (account, wallet_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE commission_reservations
(
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    booking_id BIGINT      NOT NULL,
    wallet_id  BIGINT      NOT NULL,
    policy_id  BIGINT      NOT NULL,
    amount     BIGINT      NOT NULL,
    status     VARCHAR(20) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT pk_commission_reservations PRIMARY KEY (id),
    CONSTRAINT uk_commission_reservations_booking UNIQUE (booking_id),
    CONSTRAINT fk_commission_reservations_booking FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT fk_commission_reservations_wallet FOREIGN KEY (wallet_id) REFERENCES worker_wallets (id),
    CONSTRAINT fk_commission_reservations_policy FOREIGN KEY (policy_id) REFERENCES finance_policies (id),
    CONSTRAINT ck_commission_reservations_status CHECK (status IN ('ACTIVE', 'CONSUMED', 'RELEASED')),
    CONSTRAINT ck_commission_reservations_amount CHECK (amount >= 0),
    INDEX idx_commission_reservations_wallet (wallet_id, status)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE worker_debts
(
    id                  BIGINT      NOT NULL AUTO_INCREMENT,
    wallet_id           BIGINT      NOT NULL,
    kind                VARCHAR(30) NOT NULL,
    booking_id          BIGINT      NULL,
    invoice_id          BIGINT      NULL,
    original_amount     BIGINT      NOT NULL,
    outstanding_amount  BIGINT      NOT NULL,
    status              VARCHAR(20) NOT NULL,
    due_at              DATETIME(6) NOT NULL,
    overdue_notified_at DATETIME(6) NULL,
    created_at          DATETIME(6) NOT NULL,
    settled_at          DATETIME(6) NULL,
    CONSTRAINT pk_worker_debts PRIMARY KEY (id),
    CONSTRAINT fk_worker_debts_wallet FOREIGN KEY (wallet_id) REFERENCES worker_wallets (id),
    CONSTRAINT fk_worker_debts_booking FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT fk_worker_debts_invoice FOREIGN KEY (invoice_id) REFERENCES booking_invoices (id),
    CONSTRAINT ck_worker_debts_kind CHECK (kind IN ('COMMISSION', 'REFUND_SHORTFALL', 'ADJUSTMENT')),
    CONSTRAINT ck_worker_debts_status CHECK (status IN ('OPEN', 'SETTLED')),
    CONSTRAINT ck_worker_debts_amounts CHECK (original_amount > 0 AND outstanding_amount >= 0
        AND outstanding_amount <= original_amount
        AND ((status = 'OPEN' AND outstanding_amount > 0) OR (status = 'SETTLED' AND outstanding_amount = 0))),
    INDEX idx_worker_debts_wallet (wallet_id, status, due_at),
    INDEX idx_worker_debts_due (status, due_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE wallet_deposits
(
    id                  BIGINT      NOT NULL AUTO_INCREMENT,
    wallet_id           BIGINT      NOT NULL,
    amount              BIGINT      NOT NULL,
    status              VARCHAR(20) NOT NULL,
    applied_to_debt     BIGINT      NOT NULL DEFAULT 0,
    credited_to_deposit BIGINT      NOT NULL DEFAULT 0,
    created_at          DATETIME(6) NOT NULL,
    completed_at        DATETIME(6) NULL,
    CONSTRAINT pk_wallet_deposits PRIMARY KEY (id),
    CONSTRAINT fk_wallet_deposits_wallet FOREIGN KEY (wallet_id) REFERENCES worker_wallets (id),
    CONSTRAINT ck_wallet_deposits_status CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'EXPIRED')),
    CONSTRAINT ck_wallet_deposits_amounts CHECK (amount > 0 AND applied_to_debt >= 0 AND credited_to_deposit >= 0
        AND applied_to_debt + credited_to_deposit <= amount),
    INDEX idx_wallet_deposits_wallet (wallet_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE payment_transactions
(
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    purpose            VARCHAR(20)   NOT NULL,
    invoice_id         BIGINT        NULL,
    deposit_id         BIGINT        NULL,
    payer_id           BIGINT        NOT NULL,
    provider_mode      VARCHAR(10)   NOT NULL,
    txn_ref            VARCHAR(40)   NOT NULL,
    amount             BIGINT        NOT NULL,
    status             VARCHAR(20)   NOT NULL,
    payment_url        VARCHAR(4000) NULL,
    create_date        CHAR(14)      NOT NULL,
    client_ip          VARCHAR(45)   NOT NULL,
    expires_at         DATETIME(6)   NOT NULL,
    provider_txn_no    VARCHAR(40)   NULL,
    bank_code          VARCHAR(20)   NULL,
    response_code      VARCHAR(5)    NULL,
    transaction_status VARCHAR(5)    NULL,
    pay_date           CHAR(14)      NULL,
    excess_amount      BIGINT        NOT NULL DEFAULT 0,
    result_source      VARCHAR(10)   NULL,
    failure_reason     VARCHAR(255)  NULL,
    created_at         DATETIME(6)   NOT NULL,
    processed_at       DATETIME(6)   NULL,
    last_checked_at    DATETIME(6)   NULL,
    CONSTRAINT pk_payment_transactions PRIMARY KEY (id),
    CONSTRAINT uk_payment_transactions_ref UNIQUE (txn_ref),
    CONSTRAINT fk_payment_transactions_invoice FOREIGN KEY (invoice_id) REFERENCES booking_invoices (id),
    CONSTRAINT fk_payment_transactions_deposit FOREIGN KEY (deposit_id) REFERENCES wallet_deposits (id),
    CONSTRAINT fk_payment_transactions_payer FOREIGN KEY (payer_id) REFERENCES users (id),
    CONSTRAINT ck_payment_transactions_purpose CHECK (
        (purpose = 'INVOICE' AND invoice_id IS NOT NULL AND deposit_id IS NULL)
            OR (purpose = 'DEPOSIT' AND deposit_id IS NOT NULL AND invoice_id IS NULL)),
    CONSTRAINT ck_payment_transactions_mode CHECK (provider_mode IN ('SANDBOX', 'MOCK')),
    CONSTRAINT ck_payment_transactions_status CHECK (status IN
        ('PENDING', 'SUCCEEDED', 'FAILED', 'CANCELLED', 'EXPIRED', 'MISMATCHED')),
    CONSTRAINT ck_payment_transactions_amount CHECK (amount > 0 AND excess_amount >= 0 AND excess_amount <= amount),
    INDEX idx_payment_transactions_invoice (invoice_id, status),
    INDEX idx_payment_transactions_status (status, expires_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE payment_provider_events
(
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    txn_ref         VARCHAR(100)  NULL,
    kind            VARCHAR(10)   NOT NULL,
    signature_valid BOOLEAN       NOT NULL,
    outcome         VARCHAR(60)   NOT NULL,
    payload         VARCHAR(4000) NOT NULL,
    created_at      DATETIME(6)   NOT NULL,
    CONSTRAINT pk_payment_provider_events PRIMARY KEY (id),
    CONSTRAINT ck_payment_provider_events_kind CHECK (kind IN ('IPN', 'RETURN', 'QUERY', 'REFUND')),
    INDEX idx_payment_provider_events_ref (txn_ref, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE cash_payments
(
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    invoice_id            BIGINT       NOT NULL,
    amount                BIGINT       NOT NULL,
    status                VARCHAR(20)  NOT NULL,
    customer_amount       BIGINT       NULL,
    customer_confirmed_at DATETIME(6)  NULL,
    worker_amount         BIGINT       NULL,
    worker_confirmed_at   DATETIME(6)  NULL,
    started_at            DATETIME(6)  NOT NULL,
    reminder_sent_at      DATETIME(6)  NULL,
    escalated_at          DATETIME(6)  NULL,
    resolved_by_id        BIGINT       NULL,
    resolution_note       VARCHAR(500) NULL,
    resolved_at           DATETIME(6)  NULL,
    active_invoice_id     BIGINT GENERATED ALWAYS AS
        (CASE WHEN status IN ('AWAITING', 'MISMATCH') THEN invoice_id END) STORED,
    CONSTRAINT pk_cash_payments PRIMARY KEY (id),
    CONSTRAINT uk_cash_payments_active UNIQUE (active_invoice_id),
    CONSTRAINT fk_cash_payments_invoice FOREIGN KEY (invoice_id) REFERENCES booking_invoices (id),
    CONSTRAINT fk_cash_payments_resolved_by FOREIGN KEY (resolved_by_id) REFERENCES users (id),
    CONSTRAINT ck_cash_payments_status CHECK (status IN ('AWAITING', 'MISMATCH', 'CONFIRMED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_cash_payments_amounts CHECK (amount > 0
        AND (customer_amount IS NULL OR customer_amount >= 0) AND (worker_amount IS NULL OR worker_amount >= 0)),
    INDEX idx_cash_payments_status (status, started_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE worker_earnings
(
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    invoice_id       BIGINT       NOT NULL,
    booking_id       BIGINT       NOT NULL,
    wallet_id        BIGINT       NOT NULL,
    amount           BIGINT       NOT NULL,
    remaining_amount BIGINT       NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    settle_after     DATETIME(6)  NOT NULL,
    settled_at       DATETIME(6)  NULL,
    hold_reason      VARCHAR(255) NULL,
    created_at       DATETIME(6)  NOT NULL,
    CONSTRAINT pk_worker_earnings PRIMARY KEY (id),
    CONSTRAINT uk_worker_earnings_invoice UNIQUE (invoice_id),
    CONSTRAINT fk_worker_earnings_invoice FOREIGN KEY (invoice_id) REFERENCES booking_invoices (id),
    CONSTRAINT fk_worker_earnings_booking FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT fk_worker_earnings_wallet FOREIGN KEY (wallet_id) REFERENCES worker_wallets (id),
    CONSTRAINT ck_worker_earnings_status CHECK (status IN ('PENDING', 'HELD', 'SETTLED', 'REVERSED')),
    CONSTRAINT ck_worker_earnings_amounts CHECK (amount >= 0 AND remaining_amount >= 0 AND remaining_amount <= amount),
    INDEX idx_worker_earnings_due (status, settle_after),
    INDEX idx_worker_earnings_wallet (wallet_id, status)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE deposit_refunds
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    wallet_id  BIGINT       NOT NULL,
    amount     BIGINT       NOT NULL,
    reason     VARCHAR(500) NOT NULL,
    admin_id   BIGINT       NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    CONSTRAINT pk_deposit_refunds PRIMARY KEY (id),
    CONSTRAINT fk_deposit_refunds_wallet FOREIGN KEY (wallet_id) REFERENCES worker_wallets (id),
    CONSTRAINT fk_deposit_refunds_admin FOREIGN KEY (admin_id) REFERENCES users (id),
    CONSTRAINT ck_deposit_refunds_amount CHECK (amount > 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE worker_bank_accounts
(
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    wallet_id      BIGINT       NOT NULL,
    bank_name      VARCHAR(100) NOT NULL,
    account_number VARCHAR(30)  NOT NULL,
    account_holder VARCHAR(100) NOT NULL,
    status         VARCHAR(20)  NOT NULL,
    review_note    VARCHAR(500) NULL,
    reviewed_by_id BIGINT       NULL,
    reviewed_at    DATETIME(6)  NULL,
    created_at     DATETIME(6)  NOT NULL,
    current_wallet_id BIGINT GENERATED ALWAYS AS
        (CASE WHEN status <> 'REPLACED' THEN wallet_id END) STORED,
    CONSTRAINT pk_worker_bank_accounts PRIMARY KEY (id),
    CONSTRAINT uk_worker_bank_accounts_current UNIQUE (current_wallet_id),
    CONSTRAINT fk_worker_bank_accounts_wallet FOREIGN KEY (wallet_id) REFERENCES worker_wallets (id),
    CONSTRAINT fk_worker_bank_accounts_reviewer FOREIGN KEY (reviewed_by_id) REFERENCES users (id),
    CONSTRAINT ck_worker_bank_accounts_status CHECK (status IN ('PENDING', 'VERIFIED', 'REJECTED', 'REPLACED')),
    INDEX idx_worker_bank_accounts_status (status, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE withdrawal_requests
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    wallet_id       BIGINT       NOT NULL,
    bank_account_id BIGINT       NOT NULL,
    amount          BIGINT       NOT NULL,
    fee             BIGINT       NOT NULL,
    net_amount      BIGINT       NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    idempotency_key VARCHAR(64)  NOT NULL,
    bank_name       VARCHAR(100) NOT NULL,
    account_number  VARCHAR(30)  NOT NULL,
    account_holder  VARCHAR(100) NOT NULL,
    payout_reference VARCHAR(40) NULL,
    note            VARCHAR(500) NULL,
    decided_by_id   BIGINT       NULL,
    requested_at    DATETIME(6)  NOT NULL,
    decided_at      DATETIME(6)  NULL,
    processing_at   DATETIME(6)  NULL,
    completed_at    DATETIME(6)  NULL,
    updated_at      DATETIME(6)  NOT NULL,
    CONSTRAINT pk_withdrawal_requests PRIMARY KEY (id),
    CONSTRAINT uk_withdrawal_requests_key UNIQUE (wallet_id, idempotency_key),
    CONSTRAINT fk_withdrawal_requests_wallet FOREIGN KEY (wallet_id) REFERENCES worker_wallets (id),
    CONSTRAINT fk_withdrawal_requests_bank FOREIGN KEY (bank_account_id) REFERENCES worker_bank_accounts (id),
    CONSTRAINT fk_withdrawal_requests_admin FOREIGN KEY (decided_by_id) REFERENCES users (id),
    CONSTRAINT ck_withdrawal_requests_status CHECK (status IN
        ('REQUESTED', 'APPROVED', 'PROCESSING', 'UNCERTAIN', 'PAID', 'REJECTED', 'CANCELLED', 'FAILED')),
    CONSTRAINT ck_withdrawal_requests_amounts CHECK (amount > 0 AND fee >= 0 AND net_amount = amount - fee AND net_amount > 0),
    INDEX idx_withdrawal_requests_status (status, requested_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE payment_disputes
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    invoice_id      BIGINT       NOT NULL,
    booking_id      BIGINT       NOT NULL,
    stage           VARCHAR(20)  NOT NULL,
    opened_by_id    BIGINT       NOT NULL,
    opened_by_role  VARCHAR(20)  NOT NULL,
    reason          VARCHAR(500) NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    held_amount     BIGINT       NOT NULL DEFAULT 0,
    outcome         VARCHAR(20)  NULL,
    resolution_note VARCHAR(500) NULL,
    resolved_by_id  BIGINT       NULL,
    created_at      DATETIME(6)  NOT NULL,
    resolved_at     DATETIME(6)  NULL,
    open_invoice_id BIGINT GENERATED ALWAYS AS (CASE WHEN status = 'OPEN' THEN invoice_id END) STORED,
    CONSTRAINT pk_payment_disputes PRIMARY KEY (id),
    CONSTRAINT uk_payment_disputes_open UNIQUE (open_invoice_id),
    CONSTRAINT fk_payment_disputes_invoice FOREIGN KEY (invoice_id) REFERENCES booking_invoices (id),
    CONSTRAINT fk_payment_disputes_booking FOREIGN KEY (booking_id) REFERENCES bookings (id),
    CONSTRAINT fk_payment_disputes_opened_by FOREIGN KEY (opened_by_id) REFERENCES users (id),
    CONSTRAINT fk_payment_disputes_resolved_by FOREIGN KEY (resolved_by_id) REFERENCES users (id),
    CONSTRAINT ck_payment_disputes_stage CHECK (stage IN ('BEFORE_PAYMENT', 'AFTER_PAYMENT')),
    CONSTRAINT ck_payment_disputes_role CHECK (opened_by_role IN ('CUSTOMER', 'WORKER')),
    CONSTRAINT ck_payment_disputes_status CHECK (status IN ('OPEN', 'RESOLVED')),
    CONSTRAINT ck_payment_disputes_outcome CHECK (outcome IS NULL OR outcome IN
        ('PAYABLE', 'ADJUSTED', 'WAIVED', 'RELEASED', 'REFUNDED')),
    INDEX idx_payment_disputes_status (status, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE refunds
(
    id                     BIGINT       NOT NULL AUTO_INCREMENT,
    invoice_id             BIGINT       NOT NULL,
    payment_transaction_id BIGINT       NULL,
    dispute_id             BIGINT       NULL,
    kind                   VARCHAR(20)  NOT NULL,
    method                 VARCHAR(10)  NOT NULL,
    amount                 BIGINT       NOT NULL,
    commissionable_amount  BIGINT       NOT NULL,
    material_amount        BIGINT       NOT NULL,
    commission_reversed    BIGINT       NOT NULL DEFAULT 0,
    worker_share           BIGINT       NOT NULL DEFAULT 0,
    shortfall_amount       BIGINT       NOT NULL DEFAULT 0,
    status                 VARCHAR(30)  NOT NULL,
    provider_confirmed     BOOLEAN      NOT NULL DEFAULT FALSE,
    provider_response_code VARCHAR(5)   NULL,
    provider_txn_no        VARCHAR(40)  NULL,
    reason                 VARCHAR(500) NOT NULL,
    worker_confirmed_at    DATETIME(6)  NULL,
    customer_confirmed_at  DATETIME(6)  NULL,
    created_by_id          BIGINT       NULL,
    created_at             DATETIME(6)  NOT NULL,
    completed_at           DATETIME(6)  NULL,
    updated_at             DATETIME(6)  NOT NULL,
    CONSTRAINT pk_refunds PRIMARY KEY (id),
    CONSTRAINT fk_refunds_invoice FOREIGN KEY (invoice_id) REFERENCES booking_invoices (id),
    CONSTRAINT fk_refunds_transaction FOREIGN KEY (payment_transaction_id) REFERENCES payment_transactions (id),
    CONSTRAINT fk_refunds_dispute FOREIGN KEY (dispute_id) REFERENCES payment_disputes (id),
    CONSTRAINT fk_refunds_created_by FOREIGN KEY (created_by_id) REFERENCES users (id),
    CONSTRAINT ck_refunds_kind CHECK (kind IN ('CUSTOMER_REFUND', 'EXCESS_PAYMENT')),
    CONSTRAINT ck_refunds_method CHECK (method IN ('VNPAY', 'CASH')),
    CONSTRAINT ck_refunds_status CHECK (status IN
        ('PENDING', 'PROCESSING', 'AWAITING_CONFIRMATION', 'COMPLETED', 'FAILED')),
    CONSTRAINT ck_refunds_amounts CHECK (amount > 0 AND commissionable_amount >= 0 AND material_amount >= 0
        AND (kind = 'EXCESS_PAYMENT' OR commissionable_amount + material_amount = amount)
        AND commission_reversed >= 0 AND worker_share >= 0 AND shortfall_amount >= 0),
    INDEX idx_refunds_status (status, created_at),
    INDEX idx_refunds_invoice (invoice_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE finance_audit_logs
(
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    actor_id    BIGINT        NULL,
    actor_role  VARCHAR(20)   NOT NULL,
    action      VARCHAR(40)   NOT NULL,
    target_type VARCHAR(30)   NOT NULL,
    target_id   BIGINT        NULL,
    reason      VARCHAR(500)  NULL,
    details     VARCHAR(2000) NULL,
    created_at  DATETIME(6)   NOT NULL,
    CONSTRAINT pk_finance_audit_logs PRIMARY KEY (id),
    CONSTRAINT fk_finance_audit_logs_actor FOREIGN KEY (actor_id) REFERENCES users (id),
    INDEX idx_finance_audit_logs_target (target_type, target_id),
    INDEX idx_finance_audit_logs_created (created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
