-- Source DDL: backend/de.metas.fresh/de.metas.fresh.base/src/main/sql/postgresql/ddl/functions/Docs_Sales_Invoice_Destination.sql

DROP FUNCTION IF EXISTS de_metas_endcustomer_fresh_reports.docs_sales_invoice_destination(IN p_record_id numeric,
                                                                                          IN p_language  character varying)
;

-- Final-destination section of the printed sales invoice.
-- Reads ONLY the snapshot columns filled at invoice completion (C_Invoice.BuyerVATaxID / DeliverToName / DeliverToAddress).
-- Returns NO row when the invoice has no snapshot buyer VAT ID (domestic invoice or no destination), so the report prints nothing.
CREATE OR REPLACE FUNCTION de_metas_endcustomer_fresh_reports.docs_sales_invoice_destination(p_record_id numeric,
                                                                                             p_language  character varying)
    RETURNS TABLE
            (
                destination_name    character varying,
                destination_address character varying,
                destination_vataxid character varying
            )
AS
$$
SELECT i.delivertoname    AS destination_name,
       i.delivertoaddress AS destination_address,
       i.buyervataxid     AS destination_vataxid
FROM c_invoice i
WHERE i.c_invoice_id = p_record_id
  AND NULLIF(TRIM(i.buyervataxid), '') IS NOT NULL
$$
    LANGUAGE sql
    STABLE
;
