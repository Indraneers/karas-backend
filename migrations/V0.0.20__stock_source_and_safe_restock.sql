-- Loose litres can be poured from a pail or drum: stock leaves stock_unit_id
-- when set, else the size that was sold.
ALTER TABLE item ADD COLUMN IF NOT EXISTS stock_unit_id VARCHAR(255) REFERENCES unit (id);
CREATE INDEX IF NOT EXISTS idx_item_stock_unit_id ON item (stock_unit_id) WHERE stock_unit_id IS NOT NULL;

-- one restock per client request: a retried POST returns the restock it already made
ALTER TABLE restock ADD COLUMN IF NOT EXISTS request_id VARCHAR(64);
CREATE UNIQUE INDEX IF NOT EXISTS uq_restock_request_id ON restock (request_id) WHERE request_id IS NOT NULL;

-- stock right before this line was applied; null on rows saved before this column
ALTER TABLE restock_item ADD COLUMN IF NOT EXISTS stock_before BIGINT;
