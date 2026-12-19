-- A deleted sale is kept (with its invoice number) so it can be restored.
ALTER TABLE sale ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP WITH TIME ZONE;
CREATE INDEX IF NOT EXISTS idx_sale_deleted_at ON sale (deleted_at) WHERE deleted_at IS NOT NULL;
