-- V153: Add Performance Indexes for Product Detail Views, Circular Checks, and Related Tabs
CREATE INDEX IF NOT EXISTS idx_products_parent_item_code ON products (parent_item_code);
CREATE INDEX IF NOT EXISTS idx_products_brand_id ON products (brand_id);
CREATE INDEX IF NOT EXISTS idx_products_is_deleted_active ON products (is_deleted, active);
CREATE INDEX IF NOT EXISTS idx_product_ingredients_product_id ON product_ingredients (product_id);
CREATE INDEX IF NOT EXISTS idx_product_test_reports_product_id ON product_test_reports (product_id);
CREATE INDEX IF NOT EXISTS idx_product_history_product_modified ON product_history (product_id, modified_at DESC);
CREATE INDEX IF NOT EXISTS idx_packaging_spec_product_id ON packaging_specifications (product_id);
CREATE INDEX IF NOT EXISTS idx_prod_sales_channels_channel_id ON product_sales_channels (channel_id);
