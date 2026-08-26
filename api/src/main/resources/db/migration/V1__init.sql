-- Facturo — schéma initial.
--
-- Money is stored in cents as BIGINT, never as a floating point type: 0.1 + 0.2
-- is not 0.3 in binary floating point, and an invoice that fails to reconcile by
-- one cent is a real defect.
--
-- VAT rates are stored in basis points (2000 = 20.00 %), which represents the
-- French 5.5 % rate exactly where a percentage as an integer could not.

CREATE TABLE app_user (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name     VARCHAR(120) NOT NULL,
    role          VARCHAR(20)  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT app_user_role_valid CHECK (role IN ('ADMIN', 'USER'))
);

CREATE TABLE client (
    id           BIGSERIAL PRIMARY KEY,
    name         VARCHAR(160) NOT NULL,
    email        VARCHAR(255),
    siret        VARCHAR(14),
    address_line VARCHAR(255),
    postal_code  VARCHAR(10),
    city         VARCHAR(120),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT client_siret_format CHECK (siret IS NULL OR siret ~ '^[0-9]{14}$')
);

CREATE INDEX client_name_idx ON client (lower(name));

CREATE TABLE invoice (
    id                   BIGSERIAL PRIMARY KEY,
    number               VARCHAR(20) NOT NULL UNIQUE,
    client_id            BIGINT      NOT NULL REFERENCES client (id),
    status               VARCHAR(20) NOT NULL,
    issue_date           DATE        NOT NULL,
    due_date             DATE        NOT NULL,
    -- Totals are frozen on the invoice rather than recomputed on read: an
    -- invoice is a legal document, and a later change to a VAT rate or a price
    -- must not retroactively alter a document already sent to a customer.
    total_excl_vat_cents BIGINT      NOT NULL DEFAULT 0,
    total_vat_cents      BIGINT      NOT NULL DEFAULT 0,
    total_incl_vat_cents BIGINT      NOT NULL DEFAULT 0,
    paid_at              TIMESTAMPTZ,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT invoice_status_valid CHECK (status IN ('DRAFT', 'SENT', 'PAID', 'CANCELLED')),
    CONSTRAINT invoice_due_after_issue CHECK (due_date >= issue_date),
    CONSTRAINT invoice_totals_non_negative CHECK (
        total_excl_vat_cents >= 0 AND total_vat_cents >= 0 AND total_incl_vat_cents >= 0
    ),
    -- The three totals must always agree with each other.
    CONSTRAINT invoice_totals_consistent CHECK (
        total_incl_vat_cents = total_excl_vat_cents + total_vat_cents
    )
);

CREATE INDEX invoice_client_idx ON invoice (client_id);
CREATE INDEX invoice_status_idx ON invoice (status);
CREATE INDEX invoice_due_date_idx ON invoice (due_date);

CREATE TABLE invoice_line (
    id               BIGSERIAL PRIMARY KEY,
    invoice_id       BIGINT        NOT NULL REFERENCES invoice (id) ON DELETE CASCADE,
    -- "position" is a reserved word in SQL; naming it plainly avoids quoting.
    line_order       INT           NOT NULL,
    description      VARCHAR(255)  NOT NULL,
    quantity         NUMERIC(12,3) NOT NULL,
    unit_price_cents BIGINT        NOT NULL,
    vat_rate_bp      INT           NOT NULL,
    CONSTRAINT invoice_line_quantity_positive CHECK (quantity > 0),
    CONSTRAINT invoice_line_price_non_negative CHECK (unit_price_cents >= 0),
    CONSTRAINT invoice_line_vat_valid CHECK (vat_rate_bp BETWEEN 0 AND 10000),
    CONSTRAINT invoice_line_order_unique UNIQUE (invoice_id, line_order)
);

CREATE INDEX invoice_line_invoice_idx ON invoice_line (invoice_id);

-- Invoice numbers must be gapless and sequential per year (a French accounting
-- requirement). A counter row locked with SELECT ... FOR UPDATE serialises
-- concurrent issuance; MAX(number) + 1 would hand the same number to two
-- requests running at the same time.
CREATE TABLE invoice_sequence (
    year       INT PRIMARY KEY,
    last_value INT NOT NULL DEFAULT 0,
    CONSTRAINT invoice_sequence_positive CHECK (last_value >= 0)
);
