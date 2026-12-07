-- SAP GL Journal lines created before SAP_GLJournalLine.TaxSOPOType existed: set the VAT direction to Purchase ('P'),
-- which reproduces the VAT code these lines got until now (the VAT code was always the purchase code, Doc.isSOTrx() = N).
-- The accounts are stored on the lines and do not change.
-- Not touched: lines without a tax, and old "calculate tax" lines (SAP_CalculateTax=Y, SAP_DetermineTaxBase=N, no Parent_ID);
-- those keep posting as before and stay empty.
SELECT backup_table('SAP_GLJournalLine');

UPDATE SAP_GLJournalLine
SET TaxSOPOType = 'P', Updated = TO_TIMESTAMP('2026-12-07 22:05:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 99
WHERE C_Tax_ID IS NOT NULL
  AND TaxSOPOType IS NULL
  AND NOT (SAP_CalculateTax = 'Y' AND SAP_DetermineTaxBase = 'N' AND Parent_ID IS NULL);
