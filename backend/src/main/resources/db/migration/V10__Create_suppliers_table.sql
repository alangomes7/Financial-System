CREATE TABLE suppliers (
    id UUID PRIMARY KEY,
    legal_name VARCHAR(255) NOT NULL,
    trade_name VARCHAR(255),
    tax_document VARCHAR(14) UNIQUE,
    contact_name VARCHAR(150),
    email VARCHAR(255),
    phone VARCHAR(50),
    cep VARCHAR(9),
    street VARCHAR(255),
    address_number VARCHAR(30),
    complement VARCHAR(255),
    neighborhood VARCHAR(120),
    city VARCHAR(120),
    state_code VARCHAR(2),
    notes VARCHAR(1000),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP
);

CREATE INDEX idx_suppliers_legal_name ON suppliers(legal_name);
CREATE INDEX idx_suppliers_trade_name ON suppliers(trade_name);
CREATE INDEX idx_suppliers_is_active ON suppliers(is_active);
