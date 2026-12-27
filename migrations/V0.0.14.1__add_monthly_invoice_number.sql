-- Number printed on the invoice. It restarts every month; sale.id never changes.
-- NULL = sale made before the monthly numbering started: its invoice keeps showing the sale id.
ALTER TABLE sale ADD COLUMN invoice_number BIGINT;

-- One row, locked while a sale is created, so two sales can never get the same number.
CREATE TABLE invoice_counter (
    id INTEGER PRIMARY KEY,
    period VARCHAR(7) NOT NULL,
    last_number BIGINT NOT NULL
);
INSERT INTO invoice_counter (id, period, last_number) VALUES (1, '', 0);
