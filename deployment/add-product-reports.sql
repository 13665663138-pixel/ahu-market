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
