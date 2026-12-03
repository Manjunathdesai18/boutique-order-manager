-- ---------------------------------------------------------------------
-- Customer OTP verification and automated email notifications.
-- Portable across H2 and MySQL 8.
-- ---------------------------------------------------------------------

-- One-time codes for customer registration and password reset.
CREATE TABLE otp_challenges (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    phone VARCHAR(15) NOT NULL,
    purpose VARCHAR(30) NOT NULL,
    code_hash VARCHAR(100) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    consumed BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL,
    last_sent_at TIMESTAMP NOT NULL
);

CREATE INDEX idx_otp_lookup ON otp_challenges(phone, purpose, consumed);
CREATE INDEX idx_otp_created ON otp_challenges(created_at);

-- OTP + SMS gateway configuration on the singleton settings row.
ALTER TABLE boutique_settings ADD COLUMN otp_enabled BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE boutique_settings ADD COLUMN sms_provider VARCHAR(30) NOT NULL DEFAULT 'NONE';
ALTER TABLE boutique_settings ADD COLUMN sms_api_key VARCHAR(255);
ALTER TABLE boutique_settings ADD COLUMN sms_api_secret VARCHAR(255);
ALTER TABLE boutique_settings ADD COLUMN sms_sender_id VARCHAR(30);
ALTER TABLE boutique_settings ADD COLUMN sms_template_id VARCHAR(60);

-- SMTP configuration for order notifications.
ALTER TABLE boutique_settings ADD COLUMN email_notifications_enabled BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE boutique_settings ADD COLUMN smtp_host VARCHAR(150);
ALTER TABLE boutique_settings ADD COLUMN smtp_port INT NOT NULL DEFAULT 587;
ALTER TABLE boutique_settings ADD COLUMN smtp_username VARCHAR(150);
ALTER TABLE boutique_settings ADD COLUMN smtp_password VARCHAR(255);
ALTER TABLE boutique_settings ADD COLUMN smtp_security VARCHAR(20) NOT NULL DEFAULT 'STARTTLS';
ALTER TABLE boutique_settings ADD COLUMN email_from_address VARCHAR(150);
ALTER TABLE boutique_settings ADD COLUMN email_from_name VARCHAR(150);
ALTER TABLE boutique_settings ADD COLUMN owner_email VARCHAR(150);

-- Customer email captured at storefront checkout.
ALTER TABLE shop_orders ADD COLUMN customer_email VARCHAR(150);
CREATE INDEX idx_shop_order_customer_email ON shop_orders(customer_email);

-- Durable email queue. Messages are written inside the order transaction
-- and delivered by a scheduled worker so checkout never blocks on SMTP.
CREATE TABLE notification_outbox (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    channel VARCHAR(20) NOT NULL,
    recipient VARCHAR(255) NOT NULL,
    subject VARCHAR(255),
    body VARCHAR(4000) NOT NULL,
    status VARCHAR(20) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    last_error VARCHAR(500),
    related_order VARCHAR(50),
    created_at TIMESTAMP NOT NULL,
    sent_at TIMESTAMP
);

CREATE INDEX idx_notification_status ON notification_outbox(status, created_at);
CREATE INDEX idx_notification_order ON notification_outbox(related_order);
