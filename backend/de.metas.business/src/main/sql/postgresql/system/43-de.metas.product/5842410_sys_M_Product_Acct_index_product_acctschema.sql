-- For each new product, PO.insert_Accounting checks if the product already has an M_Product_Acct record, without filtering by IsActive.
-- The existing index m_product_acct_unique_productacctschema covers only active records, so each check read the whole table.
CREATE INDEX IF NOT EXISTS m_product_acct_m_product_id_c_acctschema_id ON M_Product_Acct (M_Product_ID, C_AcctSchema_ID);
