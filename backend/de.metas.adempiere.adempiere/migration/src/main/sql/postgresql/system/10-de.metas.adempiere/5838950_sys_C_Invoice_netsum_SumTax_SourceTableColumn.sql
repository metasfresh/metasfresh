-- 2026-12-07T13:29:52.000Z
-- IDs from idserver.metas.de (2026-12-07):
--   AD_SQLColumn_SourceTableColumn 540257 (C_Invoice.netsum  <- source C_InvoiceTax)
--   AD_SQLColumn_SourceTableColumn 540258 (C_Invoice.Sum_Tax <- source C_InvoiceTax)
--   migration-script prefix 5838950
--
-- Give the C_Invoice virtual total columns netsum (= SUM(C_InvoiceTax.taxbaseamt)) and
-- Sum_Tax (= SUM(C_InvoiceTax.taxamt)) an AD_SQLColumn_SourceTableColumn descriptor linking them
-- to their source table C_InvoiceTax via C_InvoiceTax.C_Invoice_ID. A model change to C_InvoiceTax
-- (which happens on every invoice-line save/delete, MInvoiceLine.updateInvoiceTax) then invalidates
-- the C_Invoice header in the WebUI document cache, so the header totals (Netto/Steuer, and the
-- stored Gesamt that is re-read with the header) refresh live during line entry instead of only at
-- completion. Mirrors the existing C_Order.netsum descriptor (AD_SQLColumn_SourceTableColumn_ID
-- 540151 -> C_OrderTax via C_OrderTax.C_Order_ID), which already gives orders live header totals.

INSERT INTO AD_SQLColumn_SourceTableColumn (AD_Client_ID,AD_Column_ID,AD_Org_ID,AD_SQLColumn_SourceTableColumn_ID,AD_Table_ID,Created,CreatedBy,FetchTargetRecordsMethod,IsActive,Link_Column_ID,Source_Table_ID,Updated,UpdatedBy) VALUES (0,544451,0,540257 /*From ID Server*/,318,TO_TIMESTAMP('2026-12-07 13:29:52','YYYY-MM-DD HH24:MI:SS'),100,'L','Y',3851,334,TO_TIMESTAMP('2026-12-07 13:29:52','YYYY-MM-DD HH24:MI:SS'),100)
;

INSERT INTO AD_SQLColumn_SourceTableColumn (AD_Client_ID,AD_Column_ID,AD_Org_ID,AD_SQLColumn_SourceTableColumn_ID,AD_Table_ID,Created,CreatedBy,FetchTargetRecordsMethod,IsActive,Link_Column_ID,Source_Table_ID,Updated,UpdatedBy) VALUES (0,544252,0,540258 /*From ID Server*/,318,TO_TIMESTAMP('2026-12-07 13:29:52','YYYY-MM-DD HH24:MI:SS'),100,'L','Y',3851,334,TO_TIMESTAMP('2026-12-07 13:29:52','YYYY-MM-DD HH24:MI:SS'),100)
;
