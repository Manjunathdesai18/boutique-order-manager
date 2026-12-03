-- Performance indexes for the tables introduced in V1.
-- Flyway guarantees this script runs exactly once per database, so plain
-- CREATE INDEX statements are valid on both H2 and MySQL 8.

CREATE INDEX idx_orders_delivery_date ON tailoring_orders (delivery_date);
CREATE INDEX idx_orders_status ON tailoring_orders (status);
CREATE INDEX idx_orders_trial_date ON tailoring_orders (trial_date);
CREATE INDEX idx_orders_customer ON tailoring_orders (customer_id);

CREATE INDEX idx_order_items_order ON order_items (order_id);
CREATE INDEX idx_order_items_tailor ON order_items (tailor_id);
CREATE INDEX idx_order_items_status ON order_items (status);

CREATE INDEX idx_payments_order ON payment_transactions (order_id);
CREATE INDEX idx_payments_paid_at ON payment_transactions (paid_at);

CREATE INDEX idx_photos_order ON order_photos (order_id);
CREATE INDEX idx_mhistory_customer ON measurement_history (customer_id);
CREATE INDEX idx_movements_item ON stock_movements (inventory_item_id);
