-- one sale per client request: a retried POST returns the sale it already made
ALTER TABLE sale ADD COLUMN IF NOT EXISTS request_id VARCHAR(64);
CREATE UNIQUE INDEX IF NOT EXISTS uq_sale_request_id ON sale (request_id) WHERE request_id IS NOT NULL;

-- per-litre prices can carry fractions of a cent so a haggled pack price stays exact
ALTER TABLE item ALTER COLUMN price TYPE NUMERIC(14, 4);
ALTER TABLE item ALTER COLUMN discount TYPE NUMERIC(14, 4);
