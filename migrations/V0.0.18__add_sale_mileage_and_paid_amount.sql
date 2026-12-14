-- Odometer reading taken at the counter for this sale (null = not recorded).
-- Amount already paid (cents) on a HOLD sale; owed = total - paid_amount.
ALTER TABLE sale
    ADD COLUMN mileage INTEGER,
    ADD COLUMN paid_amount INTEGER NOT NULL DEFAULT 0;
