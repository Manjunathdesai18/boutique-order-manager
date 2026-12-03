-- =====================================================================
-- V3: "Airaa" e-commerce storefront + multi-role portals
--   store_categories / products / product_images / hero_banners
--   shop_orders / shop_order_items / wishlist_items / shop_order_sequences
--   app_users: CUSTOMER role + customer/tailor links
--   order_items.completed_at for piece-rate wage periods
--   store_settings handled via existing boutique_settings
--
-- Written portably (H2 + MySQL): VARCHAR ids are avoided, BIGINT identity.
-- =====================================================================

CREATE TABLE store_categories (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    slug VARCHAR(120) NOT NULL UNIQUE,
    image_url VARCHAR(500),
    display_order INT NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE products (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    sku VARCHAR(60) NOT NULL UNIQUE,
    name VARCHAR(200) NOT NULL,
    slug VARCHAR(220) NOT NULL UNIQUE,
    category_id BIGINT,
    description VARCHAR(2000),
    fabric_details VARCHAR(500),
    tags VARCHAR(300),
    mrp DOUBLE PRECISION NOT NULL DEFAULT 0,
    selling_price DOUBLE PRECISION NOT NULL DEFAULT 0,
    stock_quantity INT NOT NULL DEFAULT 0,
    available_sizes VARCHAR(300),
    featured BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP,
    CONSTRAINT fk_product_category FOREIGN KEY (category_id) REFERENCES store_categories(id)
);

CREATE TABLE product_images (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_id BIGINT NOT NULL,
    image_url VARCHAR(500) NOT NULL,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INT NOT NULL DEFAULT 0,
    CONSTRAINT fk_product_image FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE
);

CREATE TABLE hero_banners (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    title_caption VARCHAR(300),
    media_type VARCHAR(20) NOT NULL DEFAULT 'IMAGE',
    media_url VARCHAR(500) NOT NULL,
    link_category_slug VARCHAR(120),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    display_order INT NOT NULL DEFAULT 0
);

CREATE TABLE shop_orders (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_number VARCHAR(50) NOT NULL UNIQUE,
    customer_id BIGINT,
    customer_name VARCHAR(150) NOT NULL,
    customer_phone VARCHAR(30) NOT NULL,
    shipping_address VARCHAR(400),
    delivery_type VARCHAR(20) NOT NULL DEFAULT 'PICKUP',
    payment_mode VARCHAR(20) NOT NULL DEFAULT 'COD',
    payment_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    order_status VARCHAR(20) NOT NULL DEFAULT 'PLACED',
    subtotal_amount DOUBLE PRECISION NOT NULL DEFAULT 0,
    gst_percent DOUBLE PRECISION NOT NULL DEFAULT 0,
    gst_amount DOUBLE PRECISION NOT NULL DEFAULT 0,
    total_amount DOUBLE PRECISION NOT NULL DEFAULT 0,
    notes VARCHAR(500),
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_shop_order_customer FOREIGN KEY (customer_id) REFERENCES customers(id)
);

CREATE TABLE shop_order_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    shop_order_id BIGINT NOT NULL,
    product_id BIGINT,
    product_name VARCHAR(200) NOT NULL,
    selected_size VARCHAR(60),
    unit_price DOUBLE PRECISION NOT NULL DEFAULT 0,
    quantity INT NOT NULL DEFAULT 1,
    line_total DOUBLE PRECISION NOT NULL DEFAULT 0,
    CONSTRAINT fk_shop_order_item FOREIGN KEY (shop_order_id) REFERENCES shop_orders(id) ON DELETE CASCADE,
    CONSTRAINT fk_shop_order_item_product FOREIGN KEY (product_id) REFERENCES products(id)
);

CREATE TABLE wishlist_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT uq_wishlist_user_product UNIQUE (user_id, product_id),
    CONSTRAINT fk_wishlist_user FOREIGN KEY (user_id) REFERENCES app_users(id) ON DELETE CASCADE,
    CONSTRAINT fk_wishlist_product FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE
);

-- Collision-free e-commerce order numbers: SHOP-<year>-NNNN
CREATE TABLE shop_order_sequences (
    seq_year INT PRIMARY KEY,
    next_val BIGINT NOT NULL
);

-- Users & roles link-up. CUSTOMER + TAILOR roles are enforced in app code;
-- role column is a plain string, so no ALTER of an enum type is needed.
ALTER TABLE app_users ADD COLUMN customer_id BIGINT;
ALTER TABLE app_users ADD COLUMN tailor_id BIGINT;
ALTER TABLE app_users ADD CONSTRAINT fk_user_customer FOREIGN KEY (customer_id) REFERENCES customers(id);
ALTER TABLE app_users ADD CONSTRAINT fk_user_tailor FOREIGN KEY (tailor_id) REFERENCES tailors(id);

-- Wage period tracking (piece-rate earnings today / this week / this month)
ALTER TABLE order_items ADD COLUMN completed_at TIMESTAMP;

CREATE INDEX idx_products_category ON products(category_id);
CREATE INDEX idx_products_active ON products(active, featured);
CREATE INDEX idx_product_images_product ON product_images(product_id);
CREATE INDEX idx_shop_order_customer ON shop_orders(customer_id);
CREATE INDEX idx_shop_order_status ON shop_orders(order_status);
CREATE INDEX idx_shop_order_item_order ON shop_order_items(shop_order_id);
CREATE INDEX idx_wishlist_user ON wishlist_items(user_id);
CREATE INDEX idx_order_item_completed ON order_items(completed_at);

-- ---------------------------------------------------------------------
-- Seed data: Airaa brand + 5 default categories + 1 hero + 6 products
-- ---------------------------------------------------------------------

INSERT INTO store_categories (name, slug, image_url, display_order, active) VALUES
    ('Sarees',   'sarees',   '/assets/cat-sarees.svg',   1, TRUE),
    ('Lehengas', 'lehengas', '/assets/cat-lehengas.svg', 2, TRUE),
    ('Blouses',  'blouses',  '/assets/cat-blouses.svg',  3, TRUE),
    ('Bangles',  'bangles',  '/assets/cat-bangles.svg',  4, TRUE),
    ('Kids Wear','kids-wear','/assets/cat-kids-wear.svg',5, TRUE);

INSERT INTO hero_banners (title_caption, media_type, media_url, link_category_slug, active, display_order) VALUES
    ('Festive Silk Sarees', 'IMAGE', '/assets/hero-airaa.svg', 'sarees', TRUE, 1);

-- Sample ready-made products (SKU, name, slug, category slug, mrp, price, stock, sizes, featured, active)
INSERT INTO products (sku, name, slug, category_id, description, fabric_details, tags, mrp, selling_price, stock_quantity, available_sizes, featured, active, created_at, updated_at)
SELECT 'AIR-SAR-001', 'Kanjivaram Pure Silk Saree', 'kanjivaram-pure-silk-saree',
       (SELECT id FROM store_categories WHERE slug = 'sarees'),
       'Handwoven Kanjivaram silk saree with rich temple border and pallu zari work. Perfect for weddings and festivals.',
       'Pure Mulberry Silk, Zari', 'saree,silk,wedding,festive,kanjivaram',
       24999.00, 17999.00, 4, 'Free Size', TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP;

INSERT INTO products (sku, name, slug, category_id, description, fabric_details, tags, mrp, selling_price, stock_quantity, available_sizes, featured, active, created_at, updated_at)
SELECT 'AIR-SAR-002', 'Chanderi Cotton Printed Saree', 'chanderi-cotton-printed-saree',
       (SELECT id FROM store_categories WHERE slug = 'sarees'),
       'Lightweight Chanderi cotton saree with delicate traditional prints and soft blouse piece.',
       'Chanderi Cotton', 'saree,cotton,printed,daily-wear',
       4999.00, 3499.00, 12, 'Free Size', TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP;

INSERT INTO products (sku, name, slug, category_id, description, fabric_details, tags, mrp, selling_price, stock_quantity, available_sizes, featured, active, created_at, updated_at)
SELECT 'AIR-LEH-001', 'Bridal Net Lehenga Choli Set', 'bridal-net-lehenga-choli-set',
       (SELECT id FROM store_categories WHERE slug = 'lehengas'),
       'Heavy bridal net lehenga with sequin and zardosi work, velvet choli and dupatta.',
       'Net, Silk Lining, Zardosi', 'lehenga,bridal,wedding,party-wear',
       45999.00, 32999.00, 2, 'S,M,L,XL', TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP;

INSERT INTO products (sku, name, slug, category_id, description, fabric_details, tags, mrp, selling_price, stock_quantity, available_sizes, featured, active, created_at, updated_at)
SELECT 'AIR-BLO-001', 'Kalidar Embroidered Blouse', 'kalidar-embroidered-blouse',
       (SELECT id FROM store_categories WHERE slug = 'blouses'),
       'Designer Kalidar blouse piece with mirror work, ready for custom stitching.',
       'Silk', 'blouse,embroidery,kalidar,custom-stitching',
       2499.00, 1499.00, 8, 'S,M,L,XL,XXL', FALSE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP;

INSERT INTO products (sku, name, slug, category_id, description, fabric_details, tags, mrp, selling_price, stock_quantity, available_sizes, featured, active, created_at, updated_at)
SELECT 'AIR-BAN-001', 'Kundan Glass Bangle Set', 'kundan-glass-bangle-set',
       (SELECT id FROM store_categories WHERE slug = 'bangles'),
       'Set of 4 Kundan-finished glass bangles in gold and maroon for festive wear.',
       'Glass, Kundan', 'bangles,jewellery,festive,kundan',
       1299.00, 799.00, 20, '2.4,2.6,2.8,3.0', TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP;

INSERT INTO products (sku, name, slug, category_id, description, fabric_details, tags, mrp, selling_price, stock_quantity, available_sizes, featured, active, created_at, updated_at)
SELECT 'AIR-KID-001', 'Kids Festive Kurta Pajama Set', 'kids-festive-kurta-pajama-set',
       (SELECT id FROM store_categories WHERE slug = 'kids-wear'),
       'Adorable embroidered kurta pajama set for kids, soft cotton, festive prints.',
       'Cotton', 'kids,kurta,pajama,festive,kids-wear',
       1999.00, 1199.00, 15, '2-3Y,4-5Y,6-7Y,8-9Y,10-11Y', FALSE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP;

-- Primary images: graceful placeholder SVGs shipped as static assets.
INSERT INTO product_images (product_id, image_url, is_primary, sort_order)
SELECT p.id,
       CASE p.slug
           WHEN 'kanjivaram-pure-silk-saree'    THEN '/assets/prod-saree-kanjivaram.svg'
           WHEN 'chanderi-cotton-printed-saree' THEN '/assets/prod-chanderi-saree.svg'
           WHEN 'bridal-net-lehenga-choli-set'  THEN '/assets/prod-bridal-lehenga.svg'
           WHEN 'kalidar-embroidered-blouse'    THEN '/assets/prod-embroidered-blouse.svg'
           WHEN 'kundan-glass-bangle-set'       THEN '/assets/prod-kundan-bangles.svg'
           WHEN 'kids-festive-kurta-pajama-set' THEN '/assets/prod-kids-kurta.svg'
       END,
       TRUE, 1
FROM products p;
