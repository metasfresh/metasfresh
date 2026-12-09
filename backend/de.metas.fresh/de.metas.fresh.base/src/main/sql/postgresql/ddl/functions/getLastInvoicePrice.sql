DROP FUNCTION IF EXISTS getLastInvoicePrice(numeric)
;

/*
 * Function: getLastInvoicePrice
 * Purpose : "Letzter EK" of the MHD Liste report (me03#33893): the purchase price of the most recent
 *           completed/closed vendor invoice line (DocBaseType API) of a product, converted into the
 *           currency of the primary (client-level) accounting schema at the invoice date.
 *           Same logic as the product window field "Letzter EK" (tf201 getLastInvoicePrice_ByProduct),
 *           so report and product master show the same value.
 * Notes   : - driven by the invoice line: invoices without a linked receipt count as well;
 *           - vendor credit memos (APC) are ignored;
 *           - no org filter: the last vendor invoice of the client wins;
 *           - no fallback: NULL when the product has no vendor invoice (unlike getLastCostPrice,
 *             which reads purchase orders and falls back to M_Product.SeedCost).
 */
CREATE OR REPLACE FUNCTION getLastInvoicePrice(IN p_M_Product_ID numeric)
    RETURNS numeric
    LANGUAGE sql
    STABLE
AS
$$
WITH acct_currency AS (SELECT acs.C_Currency_ID, acs.AD_Client_ID, acs.AD_Org_ID
                       FROM C_AcctSchema acs
                       WHERE acs.IsActive = 'Y'
                       ORDER BY acs.AD_Org_ID
                       LIMIT 1)
SELECT currencyConvert(il.PriceActual,
                       inv.C_Currency_ID,
                       ac.C_Currency_ID,
                       inv.DateInvoiced,
                       NULL,
                       ac.AD_Client_ID,
                       ac.AD_Org_ID)
FROM C_InvoiceLine il
         INNER JOIN C_Invoice inv ON inv.C_Invoice_ID = il.C_Invoice_ID
    AND inv.IsSOTrx = 'N'
    AND inv.DocStatus IN ('CO', 'CL')
    AND inv.IsActive = 'Y'
         INNER JOIN C_DocType dt ON dt.C_DocType_ID = inv.C_DocTypeTarget_ID
    AND dt.DocBaseType = 'API'
         CROSS JOIN acct_currency ac
WHERE il.M_Product_ID = p_M_Product_ID
  AND il.IsActive = 'Y'
ORDER BY inv.DateInvoiced DESC, il.C_InvoiceLine_ID DESC
LIMIT 1
$$
;
