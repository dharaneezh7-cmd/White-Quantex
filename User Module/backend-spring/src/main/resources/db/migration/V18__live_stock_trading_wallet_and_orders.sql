CREATE TABLE IF NOT EXISTS live_trading_wallets (
    id BIGSERIAL PRIMARY KEY,
    user_id VARCHAR(128) NOT NULL UNIQUE,
    initial_grant NUMERIC(15, 2) NOT NULL DEFAULT 100000.00,
    cash_balance NUMERIC(15, 2) NOT NULL DEFAULT 100000.00,
    locked BOOLEAN NOT NULL DEFAULT TRUE,
    currency VARCHAR(16) NOT NULL DEFAULT 'INR',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS live_stock_holdings (
    id BIGSERIAL PRIMARY KEY,
    user_id VARCHAR(128) NOT NULL,
    symbol VARCHAR(32) NOT NULL,
    buy_price NUMERIC(15, 2) NOT NULL,
    quantity INTEGER NOT NULL,
    notes VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_live_stock_holdings_user_symbol UNIQUE (user_id, symbol)
);

CREATE INDEX IF NOT EXISTS idx_live_stock_holdings_user ON live_stock_holdings(user_id);

CREATE TABLE IF NOT EXISTS live_trade_orders (
    id BIGSERIAL PRIMARY KEY,
    user_id VARCHAR(128) NOT NULL,
    order_number VARCHAR(64) NOT NULL UNIQUE,
    symbol VARCHAR(32) NOT NULL,
    name VARCHAR(255),
    exchange VARCHAR(32) NOT NULL DEFAULT 'NSE',
    side VARCHAR(16) NOT NULL,
    quantity INTEGER NOT NULL,
    price NUMERIC(15, 2) NOT NULL,
    total_amount NUMERIC(15, 2) NOT NULL,
    realized_pnl NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    status VARCHAR(32) NOT NULL DEFAULT 'FILLED',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_live_trade_orders_user_created ON live_trade_orders(user_id, created_at DESC);
