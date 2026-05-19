-- =============================================================================
-- V1__initial_schema.sql
-- Inventory Management API — SQL Server Schema
-- =============================================================================

-- ── USERS ─────────────────────────────────────────────────────────────────────
CREATE TABLE users (
    id         BIGINT        IDENTITY(1,1)        NOT NULL,
    username   NVARCHAR(50)                        NOT NULL,
    email      NVARCHAR(255)                       NOT NULL,
    password   NVARCHAR(255)                       NOT NULL,
    enabled    BIT           DEFAULT 1             NOT NULL,
    created_at DATETIME2(6)  DEFAULT GETUTCDATE()  NOT NULL,

    CONSTRAINT pk_users          PRIMARY KEY (id),
    CONSTRAINT uq_users_username UNIQUE (username),
    CONSTRAINT uq_users_email    UNIQUE (email)
);

-- ── USER_ROLES ────────────────────────────────────────────────────────────────
CREATE TABLE user_roles (
    user_id BIGINT       NOT NULL,
    role    NVARCHAR(50) NOT NULL,

    CONSTRAINT pk_user_roles  PRIMARY KEY (user_id, role),
    CONSTRAINT fk_user_roles_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE CASCADE ON UPDATE NO ACTION
);

-- ── PRODUCTS ──────────────────────────────────────────────────────────────────
CREATE TABLE products (
    id               BIGINT         IDENTITY(1,1)         NOT NULL,
    name             NVARCHAR(200)                         NOT NULL,
    sku              NVARCHAR(20)                          NOT NULL,
    description      NVARCHAR(1000)                        NULL,
    category         NVARCHAR(100)                         NOT NULL,
    price            DECIMAL(12,2)                         NOT NULL,
    cost_price       DECIMAL(12,2)                         NOT NULL,
    quantity         INT            DEFAULT 0              NOT NULL,
    reorder_level    INT            DEFAULT 0              NOT NULL,
    reorder_quantity INT                                   NULL,
    supplier_name    NVARCHAR(255)                         NULL,
    supplier_email   NVARCHAR(255)                         NULL,
    image_url        NVARCHAR(500)                         NULL,
    status           NVARCHAR(20)   DEFAULT 'ACTIVE'       NOT NULL,
    barcode          NVARCHAR(100)                         NULL,
    weight_kg        FLOAT                                 NULL,
    location         NVARCHAR(255)                         NULL,
    created_at       DATETIME2(6)   DEFAULT GETUTCDATE()   NOT NULL,
    -- updated_at is managed by Hibernate @UpdateTimestamp — no trigger needed
    updated_at       DATETIME2(6)   DEFAULT GETUTCDATE()   NOT NULL,

    CONSTRAINT pk_products         PRIMARY KEY (id),
    CONSTRAINT uq_products_sku     UNIQUE (sku),
    CONSTRAINT chk_products_price  CHECK (price > 0),
    CONSTRAINT chk_products_cost   CHECK (cost_price >= 0),
    CONSTRAINT chk_products_qty    CHECK (quantity >= 0),
    CONSTRAINT chk_products_reorder CHECK (reorder_level >= 0),
    CONSTRAINT chk_products_status CHECK (status IN (
        'ACTIVE','INACTIVE','DISCONTINUED','OUT_OF_STOCK'
    ))
);

CREATE INDEX idx_product_category   ON products (category);
CREATE INDEX idx_product_status     ON products (status);
CREATE INDEX idx_product_qty_reorder ON products (quantity, reorder_level);

-- ── SALES ─────────────────────────────────────────────────────────────────────
CREATE TABLE sales (
    id               BIGINT        IDENTITY(1,1)          NOT NULL,
    product_id       BIGINT                                NOT NULL,
    quantity_sold    INT                                   NOT NULL,
    unit_price       DECIMAL(12,2)                         NOT NULL,
    total_amount     DECIMAL(12,2)                         NOT NULL,
    discount_percent DECIMAL(5,2)  DEFAULT 0.00            NOT NULL,
    cost_price       DECIMAL(12,2)                         NULL,
    profit           DECIMAL(12,2)                         NULL,
    channel          NVARCHAR(20)  DEFAULT 'IN_STORE'      NOT NULL,
    customer_name    NVARCHAR(255)                         NULL,
    customer_email   NVARCHAR(255)                         NULL,
    invoice_number   NVARCHAR(60)                          NULL,
    notes            NVARCHAR(MAX)                         NULL,
    sale_date        DATETIME2(6)                          NOT NULL,
    created_at       DATETIME2(6)  DEFAULT GETUTCDATE()    NOT NULL,

    CONSTRAINT pk_sales             PRIMARY KEY (id),
    CONSTRAINT uq_sales_invoice     UNIQUE (invoice_number),
    CONSTRAINT fk_sales_product
        FOREIGN KEY (product_id) REFERENCES products(id)
        ON DELETE NO ACTION ON UPDATE NO ACTION,
    CONSTRAINT chk_sales_qty        CHECK (quantity_sold >= 1),
    CONSTRAINT chk_sales_price      CHECK (unit_price > 0),
    CONSTRAINT chk_sales_total      CHECK (total_amount >= 0),
    CONSTRAINT chk_sales_discount   CHECK (discount_percent BETWEEN 0 AND 100),
    CONSTRAINT chk_sales_channel    CHECK (channel IN (
        'IN_STORE','ONLINE','WHOLESALE','MOBILE_APP','THIRD_PARTY'
    ))
);

CREATE INDEX idx_sale_product ON sales (product_id, sale_date DESC)
    INCLUDE (quantity_sold, total_amount, profit, cost_price, channel);

CREATE INDEX idx_sale_date ON sales (sale_date DESC)
    INCLUDE (total_amount, profit, quantity_sold, product_id, channel);

CREATE INDEX idx_sale_channel ON sales (channel, sale_date DESC)
    INCLUDE (total_amount, quantity_sold);

-- ── PREDICTIONS ───────────────────────────────────────────────────────────────
CREATE TABLE predictions (
    id                      BIGINT        IDENTITY(1,1)                        NOT NULL,
    product_id              BIGINT                                              NULL,
    product_name            NVARCHAR(255)                                       NULL,
    category                NVARCHAR(100)                                       NULL,
    prediction_period       NVARCHAR(20)                                        NOT NULL,
    predicted_units_sold    INT                                                 NULL,
    predicted_revenue       DECIMAL(12,2)                                       NULL,
    predicted_profit        DECIMAL(12,2)                                       NULL,
    confidence_score        DECIMAL(5,2)                                        NULL,
    trend                   NVARCHAR(20)                                        NULL,
    growth_rate_percent     DECIMAL(6,2)                                        NULL,
    recommended_restock_qty INT                                                 NULL,
    risk_level              NVARCHAR(10)                                        NULL,
    ai_rationale            NVARCHAR(2000)                                      NULL,
    ai_model                NVARCHAR(100) DEFAULT 'claude-sonnet-4-20250514'    NULL,
    historical_data_points  INT                                                 NULL,
    created_at              DATETIME2(6)  DEFAULT GETUTCDATE()                  NOT NULL,

    CONSTRAINT pk_predictions PRIMARY KEY (id),
    CONSTRAINT fk_predictions_product
        FOREIGN KEY (product_id) REFERENCES products(id)
        ON DELETE SET NULL ON UPDATE NO ACTION,
    CONSTRAINT chk_pred_period CHECK (prediction_period IN (
        'NEXT_7_DAYS','NEXT_30_DAYS','NEXT_90_DAYS','NEXT_6_MONTHS','NEXT_YEAR'
    )),
    CONSTRAINT chk_pred_confidence CHECK (
        confidence_score IS NULL OR confidence_score BETWEEN 0 AND 100
    ),
    CONSTRAINT chk_pred_trend CHECK (trend IS NULL OR trend IN (
        'STRONG_GROWTH','MODERATE_GROWTH','STABLE','MODERATE_DECLINE','STRONG_DECLINE'
    )),
    CONSTRAINT chk_pred_risk CHECK (risk_level IS NULL OR risk_level IN (
        'LOW','MEDIUM','HIGH','CRITICAL'
    ))
);

CREATE INDEX idx_prediction_product ON predictions (product_id, created_at DESC);
CREATE INDEX idx_prediction_period  ON predictions (product_id, prediction_period, created_at DESC)
    INCLUDE (predicted_units_sold, predicted_revenue, predicted_profit, confidence_score, trend, risk_level);
