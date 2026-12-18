-- AD_Org_ID leads on purpose: the product batch walk keys on (AD_Org_ID, COALESCE(Value,''), I_Product_ID).
CREATE INDEX IF NOT EXISTS i_product_import_batch_key ON I_Product (AD_Org_ID, COALESCE(Value, ''), I_Product_ID);
