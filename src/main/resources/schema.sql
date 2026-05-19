-- =============================================================================
-- schema.sql  —  Inventory Management API  —  SQL Server DDL Reference
-- =============================================================================
-- This is the STANDALONE DBA reference script.
-- For application deployments, use Flyway migrations under db/migration/.
--
-- Supports: SQL Server 2016+, Azure SQL Database
--
-- ER Diagram (text):
--
--   users ──< user_roles
--
--   products ──< sales
--   products ──< predictions  (nullable FK; history kept on discontinue)
--
-- Table overview:
--   users          — API login accounts
--   user_roles     — roles per user (ROLE_ADMIN, ROLE_MANAGER, ROLE_WAREHOUSE, ROLE_USER)
--   products       — inventory items
--   sales          — individual sale transactions
--   predictions    — Claude AI sales & revenue forecasts
-- =============================================================================

USE [InventoryDB];    -- change to your target database
GO

-- ─── Drop order respects FK dependencies ──────────────────────────────────────
IF OBJECT_ID('predictions', 'U')  IS NOT NULL DROP TABLE predictions;
IF OBJECT_ID('sales',       'U')  IS NOT NULL DROP TABLE sales;
IF OBJECT_ID('user_roles',  'U')  IS NOT NULL DROP TABLE user_roles;
IF OBJECT_ID('users',       'U')  IS NOT NULL DROP TABLE users;
IF OBJECT_ID('products',    'U')  IS NOT NULL DROP TABLE products;
GO

-- =============================================================================
-- TABLE: users
-- =============================================================================
CREATE TABLE users (
    id          BIGINT          IDENTITY(1,1)           NOT NULL,
    username    NVARCHAR(50)                            NOT NULL,
    email       NVARCHAR(255)                           NOT NULL,
    -- BCrypt encoded; never store plain text
    password    NVARCHAR(255)                           NOT NULL,
    enabled     BIT             DEFAULT 1               NOT NULL,
    created_at  DATETIME2(6)    DEFAULT GETUTCDATE()    NOT NULL,

    CONSTRAINT pk_users             PRIMARY KEY CLUSTERED (id),
    CONSTRAINT uq_users_username    UNIQUE (username),
    CONSTRAINT uq_users_email       UNIQUE (email)
);
GO

-- =============================================================================
-- TABLE: user_roles
-- One row per role per user. Hibernate @ElementCollection maps to this.
-- =============================================================================
CREATE TABLE user_roles (
    user_id     BIGINT          NOT NULL,
    role        NVARCHAR(50)    NOT NULL,

    CONSTRAINT pk_user_roles        PRIMARY KEY (user_id, role),
    CONSTRAINT fk_user_roles_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE CASCADE
        ON UPDATE NO ACTION
);
GO

-- =============================================================================
-- TABLE: products
-- =============================================================================
CREATE TABLE products (
    id                  BIGINT          IDENTITY(1,1)           NOT NULL,
    -- Core identity
    name                NVARCHAR(200)                           NOT NULL,
    sku                 NVARCHAR(20)                            NOT NULL,
    description         NVARCHAR(1000)                          NULL,
    category            NVARCHAR(100)                           NOT NULL,
    -- Pricing
    price               DECIMAL(12, 2)                          NOT NULL,
    cost_price          DECIMAL(12, 2)                          NOT NULL,
    -- Stock
    quantity            INT             DEFAULT 0               NOT NULL,
    reorder_level       INT             DEFAULT 0               NOT NULL,
    reorder_quantity    INT                                     NULL,
    -- Supplier
    supplier_name       NVARCHAR(255)                           NULL,
    supplier_email      NVARCHAR(255)                           NULL,
    -- Metadata
    image_url           NVARCHAR(500)                           NULL,
    status              NVARCHAR(20)    DEFAULT 'ACTIVE'        NOT NULL,
    barcode             NVARCHAR(100)                           NULL,
    weight_kg           FLOAT                                   NULL,
    location            NVARCHAR(255)                           NULL,
    created_at          DATETIME2(6)    DEFAULT GETUTCDATE()    NOT NULL,
    updated_at          DATETIME2(6)    DEFAULT GETUTCDATE()    NOT NULL,

    CONSTRAINT pk_products              PRIMARY KEY CLUSTERED (id),
    CONSTRAINT uq_products_sku          UNIQUE (sku),
    CONSTRAINT chk_products_price       CHECK (price > 0),
    CONSTRAINT chk_products_cost        CHECK (cost_price >= 0),
    CONSTRAINT chk_products_quantity    CHECK (quantity >= 0),
    CONSTRAINT chk_products_reorder     CHECK (reorder_level >= 0),
    CONSTRAINT chk_products_status      CHECK (status IN (
        'ACTIVE', 'INACTIVE', 'DISCONTINUED', 'OUT_OF_STOCK'
    ))
);
GO

CREATE NONCLUSTERED INDEX idx_product_category
    ON products (category)
    INCLUDE (name, sku, price, quantity, status);
GO

CREATE NONCLUSTERED INDEX idx_product_status
    ON products (status)
    INCLUDE (name, sku, category, quantity, reorder_level);
GO

-- Supports the low-stock query: WHERE quantity <= reorder_level AND status = 'ACTIVE'
CREATE NONCLUSTERED INDEX idx_product_low_stock
    ON products (status, quantity, reorder_level)
    WHERE status = 'ACTIVE';
GO

-- Auto-update updated_at on every row change
CREATE OR ALTER TRIGGER trg_products_updated_at
ON products
AFTER UPDATE
AS
BEGIN
    SET NOCOUNT ON;
    UPDATE products
       SET updated_at = GETUTCDATE()
      FROM products p
      JOIN inserted i ON p.id = i.id;
END;
GO

-- =============================================================================
-- TABLE: sales
-- =============================================================================
CREATE TABLE sales (
    id                  BIGINT          IDENTITY(1,1)           NOT NULL,
    product_id          BIGINT                                  NOT NULL,
    -- Transaction amounts
    quantity_sold       INT                                     NOT NULL,
    unit_price          DECIMAL(12, 2)                          NOT NULL,
    total_amount        DECIMAL(12, 2)                          NOT NULL,  -- computed by @PrePersist
    discount_percent    DECIMAL(5, 2)   DEFAULT 0.00            NOT NULL,
    cost_price          DECIMAL(12, 2)                          NULL,      -- snapshot of product cost at time of sale
    profit              DECIMAL(12, 2)                          NULL,      -- computed by @PrePersist
    -- Classification
    channel             NVARCHAR(20)    DEFAULT 'IN_STORE'      NOT NULL,
    -- Customer (optional)
    customer_name       NVARCHAR(255)                           NULL,
    customer_email      NVARCHAR(255)                           NULL,
    -- Reference
    invoice_number      NVARCHAR(60)                            NULL,
    notes               NVARCHAR(MAX)                           NULL,
    -- Timestamps
    sale_date           DATETIME2(6)                            NOT NULL,
    created_at          DATETIME2(6)    DEFAULT GETUTCDATE()    NOT NULL,

    CONSTRAINT pk_sales                 PRIMARY KEY CLUSTERED (id),
    CONSTRAINT uq_sales_invoice         UNIQUE (invoice_number),
    CONSTRAINT fk_sales_product
        FOREIGN KEY (product_id) REFERENCES products(id)
        ON DELETE NO ACTION   -- never cascade-delete historical sales
        ON UPDATE NO ACTION,
    CONSTRAINT chk_sales_quantity       CHECK (quantity_sold >= 1),
    CONSTRAINT chk_sales_unit_price     CHECK (unit_price > 0),
    CONSTRAINT chk_sales_total          CHECK (total_amount >= 0),
    CONSTRAINT chk_sales_discount       CHECK (discount_percent BETWEEN 0 AND 100),
    CONSTRAINT chk_sales_channel        CHECK (channel IN (
        'IN_STORE', 'ONLINE', 'WHOLESALE', 'MOBILE_APP', 'THIRD_PARTY'
    ))
);
GO

-- Supports: getSalesByProduct(), getMonthlySalesHistory()
CREATE NONCLUSTERED INDEX idx_sale_product
    ON sales (product_id, sale_date DESC)
    INCLUDE (quantity_sold, total_amount, profit, cost_price, channel);
GO

-- Supports: date-range revenue KPI queries (revenueToday, revenueThisMonth, etc.)
CREATE NONCLUSTERED INDEX idx_sale_date
    ON sales (sale_date DESC)
    INCLUDE (total_amount, profit, quantity_sold, product_id, channel);
GO

-- Supports: getRevenueByChannel()
CREATE NONCLUSTERED INDEX idx_sale_channel
    ON sales (channel, sale_date DESC)
    INCLUDE (total_amount, quantity_sold);
GO

-- =============================================================================
-- TABLE: predictions  (AI-generated forecasts)
-- =============================================================================
CREATE TABLE predictions (
    id                      BIGINT          IDENTITY(1,1)                       NOT NULL,
    -- Scope (product-level or category-level)
    product_id              BIGINT                                              NULL,
    product_name            NVARCHAR(255)                                       NULL,
    category                NVARCHAR(100)                                       NULL,
    -- Forecast parameters
    prediction_period       NVARCHAR(20)                                        NOT NULL,
    -- Forecast outputs
    predicted_units_sold    INT                                                 NULL,
    predicted_revenue       DECIMAL(12, 2)                                      NULL,
    predicted_profit        DECIMAL(12, 2)                                      NULL,
    confidence_score        DECIMAL(5, 2)                                       NULL,   -- 0–100
    trend                   NVARCHAR(20)                                        NULL,
    growth_rate_percent     DECIMAL(6, 2)                                       NULL,   -- can be negative
    recommended_restock_qty INT                                                 NULL,
    risk_level              NVARCHAR(10)                                        NULL,
    -- AI metadata
    ai_rationale            NVARCHAR(2000)                                      NULL,
    ai_model                NVARCHAR(100)   DEFAULT 'claude-sonnet-4-20250514'  NULL,
    historical_data_points  INT                                                 NULL,
    created_at              DATETIME2(6)    DEFAULT GETUTCDATE()                NOT NULL,

    CONSTRAINT pk_predictions           PRIMARY KEY CLUSTERED (id),
    -- Soft FK: ON DELETE SET NULL keeps prediction history even if product is removed
    CONSTRAINT fk_predictions_product
        FOREIGN KEY (product_id) REFERENCES products(id)
        ON DELETE SET NULL
        ON UPDATE NO ACTION,
    CONSTRAINT chk_pred_period          CHECK (prediction_period IN (
        'NEXT_7_DAYS', 'NEXT_30_DAYS', 'NEXT_90_DAYS', 'NEXT_6_MONTHS', 'NEXT_YEAR'
    )),
    CONSTRAINT chk_pred_confidence      CHECK (confidence_score IS NULL
                                             OR confidence_score BETWEEN 0 AND 100),
    CONSTRAINT chk_pred_trend           CHECK (trend IS NULL OR trend IN (
        'STRONG_GROWTH', 'MODERATE_GROWTH', 'STABLE', 'MODERATE_DECLINE', 'STRONG_DECLINE'
    )),
    CONSTRAINT chk_pred_risk            CHECK (risk_level IS NULL OR risk_level IN (
        'LOW', 'MEDIUM', 'HIGH', 'CRITICAL'
    ))
);
GO

CREATE NONCLUSTERED INDEX idx_prediction_product
    ON predictions (product_id, created_at DESC);
GO

-- Supports: getLatestPrediction(productId, period)
CREATE NONCLUSTERED INDEX idx_prediction_product_period
    ON predictions (product_id, prediction_period, created_at DESC)
    INCLUDE (predicted_units_sold, predicted_revenue, predicted_profit,
             confidence_score, trend, risk_level);
GO

CREATE NONCLUSTERED INDEX idx_prediction_created
    ON predictions (created_at DESC);
GO

-- =============================================================================
-- VIEWS  (optional reporting helpers)
-- =============================================================================

-- Current inventory value per category
CREATE OR ALTER VIEW vw_inventory_by_category AS
SELECT
    category,
    COUNT(*)                                    AS product_count,
    SUM(quantity)                               AS total_units,
    SUM(price * quantity)                       AS inventory_value,
    SUM(cost_price * quantity)                  AS inventory_cost,
    SUM((price - cost_price) * quantity)        AS potential_profit,
    AVG(CAST(quantity AS FLOAT))                AS avg_qty_per_product,
    SUM(CASE WHEN quantity = 0 THEN 1 ELSE 0 END)           AS out_of_stock_count,
    SUM(CASE WHEN quantity <= reorder_level THEN 1 ELSE 0 END) AS low_stock_count
FROM products
WHERE status = 'ACTIVE'
GROUP BY category;
GO

-- Monthly revenue summary
CREATE OR ALTER VIEW vw_monthly_revenue AS
SELECT
    YEAR(sale_date)     AS sale_year,
    MONTH(sale_date)    AS sale_month,
    COUNT(*)            AS transaction_count,
    SUM(quantity_sold)  AS units_sold,
    SUM(total_amount)   AS revenue,
    SUM(profit)         AS profit,
    AVG(total_amount)   AS avg_order_value
FROM sales
GROUP BY YEAR(sale_date), MONTH(sale_date);
GO

-- Product performance summary (last 30 days)
CREATE OR ALTER VIEW vw_product_performance_30d AS
SELECT
    p.id, p.name, p.sku, p.category, p.price,
    p.quantity          AS stock_remaining,
    p.reorder_level,
    ISNULL(s.units_sold, 0)     AS units_sold_30d,
    ISNULL(s.revenue, 0)        AS revenue_30d,
    ISNULL(s.profit, 0)         AS profit_30d,
    ISNULL(s.orders, 0)         AS orders_30d,
    CASE WHEN p.quantity = 0 THEN 'OUT_OF_STOCK'
         WHEN p.quantity <= p.reorder_level THEN 'LOW_STOCK'
         ELSE 'OK' END          AS stock_status
FROM products p
LEFT JOIN (
    SELECT
        product_id,
        SUM(quantity_sold)  AS units_sold,
        SUM(total_amount)   AS revenue,
        SUM(profit)         AS profit,
        COUNT(*)            AS orders
    FROM sales
    WHERE sale_date >= DATEADD(DAY, -30, GETDATE())
    GROUP BY product_id
) s ON p.id = s.product_id
WHERE p.status = 'ACTIVE';
GO

-- =============================================================================
-- END OF SCHEMA
-- =============================================================================
