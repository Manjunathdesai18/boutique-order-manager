-- ---------------------------------------------------------------------
-- Online payment tracking for storefront orders (MySQL 8).
-- UPI is verified by the owner against the customer-supplied UTR/reference.
-- Card payments use Razorpay when the owner saves gateway keys.
-- ---------------------------------------------------------------------

ALTER TABLE shop_orders ADD COLUMN payment_reference VARCHAR(120);
ALTER TABLE shop_orders ADD COLUMN payment_gateway VARCHAR(40);
ALTER TABLE shop_orders ADD COLUMN gateway_order_id VARCHAR(100);
ALTER TABLE shop_orders ADD COLUMN gateway_payment_id VARCHAR(100);
ALTER TABLE shop_orders ADD COLUMN payment_submitted_at TIMESTAMP;
ALTER TABLE shop_orders ADD COLUMN paid_at TIMESTAMP;
ALTER TABLE shop_orders MODIFY COLUMN payment_status VARCHAR(30) NOT NULL DEFAULT 'PENDING';

ALTER TABLE boutique_settings ADD COLUMN razorpay_key_id VARCHAR(100);
ALTER TABLE boutique_settings ADD COLUMN razorpay_key_secret VARCHAR(255);

CREATE INDEX idx_shop_order_payment_status ON shop_orders(payment_status);
