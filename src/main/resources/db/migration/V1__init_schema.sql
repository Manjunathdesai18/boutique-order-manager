CREATE TABLE app_users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    role VARCHAR(30) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL
);

CREATE TABLE boutique_settings (
    id BIGINT PRIMARY KEY,
    shop_name VARCHAR(200) NOT NULL,
    shop_tagline VARCHAR(255),
    shop_phone VARCHAR(30),
    shop_address VARCHAR(300),
    whatsapp_country_code VARCHAR(10) NOT NULL,
    gst_percent DOUBLE PRECISION NOT NULL DEFAULT 0,
    gstin VARCHAR(30),
    upi_id VARCHAR(120),
    upi_payee_name VARCHAR(150),
    updated_at TIMESTAMP
);

CREATE TABLE order_sequences (
    seq_year INT PRIMARY KEY,
    next_val BIGINT NOT NULL
);

CREATE TABLE measurements (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    bust DOUBLE PRECISION,
    waist DOUBLE PRECISION,
    hip DOUBLE PRECISION,
    shoulder DOUBLE PRECISION,
    sleeve_length DOUBLE PRECISION,
    armhole DOUBLE PRECISION,
    blouse_length DOUBLE PRECISION,
    kurti_length DOUBLE PRECISION,
    front_neck_depth DOUBLE PRECISION,
    back_neck_depth DOUBLE PRECISION,
    apex_point DOUBLE PRECISION,
    blouse_waist DOUBLE PRECISION,
    waist_to_knee DOUBLE PRECISION,
    salwar_length DOUBLE PRECISION,
    palazzo_length DOUBLE PRECISION,
    bottom_round DOUBLE PRECISION,
    lehenga_length DOUBLE PRECISION,
    notes VARCHAR(500),
    updated_at TIMESTAMP
);

CREATE TABLE customers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    phone VARCHAR(10) NOT NULL UNIQUE,
    address VARCHAR(300),
    created_at TIMESTAMP NOT NULL,
    measurement_id BIGINT UNIQUE,
    CONSTRAINT fk_customer_measurement FOREIGN KEY (measurement_id) REFERENCES measurements(id)
);

CREATE TABLE measurement_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    bust DOUBLE PRECISION,
    waist DOUBLE PRECISION,
    hip DOUBLE PRECISION,
    shoulder DOUBLE PRECISION,
    sleeve_length DOUBLE PRECISION,
    armhole DOUBLE PRECISION,
    blouse_length DOUBLE PRECISION,
    kurti_length DOUBLE PRECISION,
    front_neck_depth DOUBLE PRECISION,
    back_neck_depth DOUBLE PRECISION,
    apex_point DOUBLE PRECISION,
    blouse_waist DOUBLE PRECISION,
    waist_to_knee DOUBLE PRECISION,
    salwar_length DOUBLE PRECISION,
    palazzo_length DOUBLE PRECISION,
    bottom_round DOUBLE PRECISION,
    lehenga_length DOUBLE PRECISION,
    notes VARCHAR(500),
    recorded_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_mhist_customer FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE CASCADE
);

CREATE TABLE tailors (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    phone VARCHAR(20),
    specialty VARCHAR(150),
    daily_capacity INT NOT NULL DEFAULT 3,
    default_piece_rate DOUBLE PRECISION NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL
);

CREATE TABLE tailoring_orders (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_number VARCHAR(50) NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL,
    garment_type VARCHAR(255) NOT NULL,
    fabric_details VARCHAR(300),
    design_notes VARCHAR(500),
    subtotal_amount DOUBLE PRECISION NOT NULL,
    gst_percent DOUBLE PRECISION NOT NULL DEFAULT 0,
    gst_amount DOUBLE PRECISION NOT NULL DEFAULT 0,
    total_price DOUBLE PRECISION NOT NULL,
    advance_paid DOUBLE PRECISION NOT NULL DEFAULT 0,
    balance_amount DOUBLE PRECISION NOT NULL DEFAULT 0,
    order_date DATE NOT NULL,
    trial_date DATE,
    delivery_date DATE NOT NULL,
    status VARCHAR(30) NOT NULL,
    CONSTRAINT fk_order_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
);

CREATE TABLE order_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    garment_type VARCHAR(255) NOT NULL,
    quantity INT NOT NULL DEFAULT 1,
    unit_price DOUBLE PRECISION NOT NULL,
    line_total DOUBLE PRECISION NOT NULL,
    fabric_details VARCHAR(300),
    design_notes VARCHAR(500),
    status VARCHAR(30) NOT NULL,
    tailor_id BIGINT,
    tailor_wage DOUBLE PRECISION NOT NULL DEFAULT 0,
    CONSTRAINT fk_item_order FOREIGN KEY (order_id) REFERENCES tailoring_orders(id) ON DELETE CASCADE,
    CONSTRAINT fk_item_tailor FOREIGN KEY (tailor_id) REFERENCES tailors(id)
);

CREATE TABLE order_measurement_snapshots (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL UNIQUE,
    bust DOUBLE PRECISION,
    waist DOUBLE PRECISION,
    hip DOUBLE PRECISION,
    shoulder DOUBLE PRECISION,
    sleeve_length DOUBLE PRECISION,
    armhole DOUBLE PRECISION,
    blouse_length DOUBLE PRECISION,
    kurti_length DOUBLE PRECISION,
    front_neck_depth DOUBLE PRECISION,
    back_neck_depth DOUBLE PRECISION,
    apex_point DOUBLE PRECISION,
    blouse_waist DOUBLE PRECISION,
    waist_to_knee DOUBLE PRECISION,
    salwar_length DOUBLE PRECISION,
    palazzo_length DOUBLE PRECISION,
    bottom_round DOUBLE PRECISION,
    lehenga_length DOUBLE PRECISION,
    notes VARCHAR(500),
    captured_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_snapshot_order FOREIGN KEY (order_id) REFERENCES tailoring_orders(id) ON DELETE CASCADE
);

CREATE TABLE payment_transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    amount DOUBLE PRECISION NOT NULL,
    payment_mode VARCHAR(30) NOT NULL,
    reference_number VARCHAR(100),
    note VARCHAR(255),
    paid_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_payment_order FOREIGN KEY (order_id) REFERENCES tailoring_orders(id) ON DELETE CASCADE
);

CREATE TABLE order_photos (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_path VARCHAR(500) NOT NULL,
    caption VARCHAR(255),
    uploaded_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_photo_order FOREIGN KEY (order_id) REFERENCES tailoring_orders(id) ON DELETE CASCADE
);

CREATE TABLE inventory_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    sku VARCHAR(60) NOT NULL UNIQUE,
    name VARCHAR(200) NOT NULL,
    category VARCHAR(40) NOT NULL,
    unit VARCHAR(30) NOT NULL,
    quantity_in_stock DOUBLE PRECISION NOT NULL DEFAULT 0,
    reorder_level DOUBLE PRECISION NOT NULL DEFAULT 5,
    unit_cost DOUBLE PRECISION NOT NULL DEFAULT 0,
    selling_price DOUBLE PRECISION NOT NULL DEFAULT 0,
    supplier_name VARCHAR(150),
    updated_at TIMESTAMP
);

CREATE TABLE stock_movements (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    inventory_item_id BIGINT NOT NULL,
    change_quantity DOUBLE PRECISION NOT NULL,
    movement_type VARCHAR(30) NOT NULL,
    reason VARCHAR(255),
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_movement_item FOREIGN KEY (inventory_item_id) REFERENCES inventory_items(id) ON DELETE CASCADE
);
