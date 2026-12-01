-- New, EMPTY cloud database only. Derived from entity/repository code, not a local dump.
-- Deliberately no DROP, TRUNCATE, USE, CREATE DATABASE, or existing user records.
-- Plain CREATE TABLE fails rather than silently accepting an incompatible existing table.

CREATE TABLE users (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(20) NOT NULL,
  email VARCHAR(254) NOT NULL,
  password VARCHAR(255) NOT NULL,
  phone VARCHAR(32),
  avatar MEDIUMTEXT,
  status INT NOT NULL DEFAULT 1,
  role INT NOT NULL DEFAULT 0,
  created_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  deleted INT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_users_username (username),
  UNIQUE KEY uk_users_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE products (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  title VARCHAR(255) NOT NULL,
  description TEXT,
  price DECIMAL(12,2) NOT NULL,
  original_price DECIMAL(12,2),
  category VARCHAR(64) NOT NULL DEFAULT 'other',
  `condition` VARCHAR(32),
  images MEDIUMTEXT,
  view_count INT NOT NULL DEFAULT 0,
  status INT NOT NULL DEFAULT 0,
  created_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  sold_time DATETIME(6),
  KEY idx_products_status_time (status, created_time),
  KEY idx_products_user (user_id),
  KEY idx_products_category (category, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE categories (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(64) NOT NULL,
  description VARCHAR(255),
  parent_id BIGINT,
  icon VARCHAR(255),
  sort_order INT NOT NULL DEFAULT 0,
  status INT NOT NULL DEFAULT 1,
  created_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE orders (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  order_no VARCHAR(64) NOT NULL,
  buyer_id BIGINT NOT NULL,
  seller_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  price DECIMAL(12,2) NOT NULL,
  status INT NOT NULL DEFAULT 0,
  payment_method VARCHAR(64),
  transaction_id VARCHAR(128),
  created_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  paid_time DATETIME(6),
  completed_time DATETIME(6),
  UNIQUE KEY uk_orders_number (order_no),
  KEY idx_orders_product_status (product_id, status),
  KEY idx_orders_buyer (buyer_id),
  KEY idx_orders_seller (seller_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE favorites (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  created_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_favorites_user_product (user_id, product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE messages (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  sender_id BIGINT NOT NULL,
  receiver_id BIGINT NOT NULL,
  product_id BIGINT,
  content TEXT NOT NULL,
  is_read INT NOT NULL DEFAULT 0,
  created_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  KEY idx_messages_receiver (receiver_id, is_read),
  KEY idx_messages_sender (sender_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Additive migration: create only the report table, never change existing tables or rows.
CREATE TABLE product_reports (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  product_id BIGINT NOT NULL,
  reporter_id BIGINT NOT NULL,
  product_title VARCHAR(255),
  product_description TEXT,
  reason VARCHAR(32) NOT NULL,
  details VARCHAR(500) NOT NULL,
  status INT NOT NULL DEFAULT 0,
  reviewer_id BIGINT,
  review_note VARCHAR(500),
  created_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  reviewed_time DATETIME(6),
  UNIQUE KEY uk_reports_reporter_product (reporter_id, product_id),
  KEY idx_reports_status_id (status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
