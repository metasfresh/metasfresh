-- Source DDL: backend/de.metas.edi/src/main/sql/postgresql/ddl/views/edi_invoic_json_line_v.sql,
--             backend/de.metas.edi/src/main/sql/postgresql/ddl/views/edi_invoic_json_allowancecharge_v.sql,
--             backend/de.metas.edi/src/main/sql/postgresql/ddl/views/C_Invoice_Export_EDI_INVOIC_JSON_V.sql
--
-- INVOIC JSON: bonus and surcharge lines move from 'Lines' to the header list 'AllowancesAndCharges';
-- new header total 'Invoice_TotalAllowancesCharges', per-tax-rate totals in 'Sums', new line keys
-- 'PricePerUnit_BeforeDiscount' and 'Discount_Percent' (replaces 'Discount_Amt').

DROP VIEW IF EXISTS edi_invoic_json_line_v$new
;

CREATE OR REPLACE VIEW edi_invoic_json_line_v$new AS
SELECT il.ispackagingmaterial                                                  AS IsPackagingMaterial,
       SUM(a.qtyEntered)                                                         AS QtyInvoiced,
       CASE
           WHEN u.x12de355 = 'TU' THEN 'PCE'
                                  ELSE u.x12de355
       END                                                                       AS eancom_uom, /* C_InvoiceLine's UOM */
       SUM(CASE
               WHEN u_ordered.x12de355 IN ('TU', 'COLI') THEN CEIL(a.QtyInvoiced / GREATEST(ol.QtyItemCapacity, 1))
                                                         ELSE uomconvert(il.M_Product_ID, p.C_UOM_ID, u_ordered.C_UOM_ID, a.QtyInvoiced)
           END)                                                                  AS QtyInvoicedInOrderedUOM,
       u_ordered.x12de355                                                        AS eancom_ordered_uom, /* leaving out that CASE-mumbo-jumbo from the other uoms; IDK if it's needed (anymore) */
       MIN(il.c_invoiceline_id)                                                  AS edi_cctop_invoic_500_v_id,
       SUM(a.linenetamt)                                                         AS linenetamt,
       MIN(il.line)                                                              AS line,
       il.c_invoice_id,
       il.c_invoice_id                                                           AS edi_cctop_invoic_v_id,
       il.priceactual,
       il.pricelist,
       il.discount,
       ol.invoicableqtybasedon,
       REGEXP_REPLACE(asi_data.UPC, '\s+$', '')                                  AS UPC_CU,
       REGEXP_REPLACE(asi_data.EAN_CU, '\s+$', '')                               AS EAN_CU, -- Deprecated: superseded by buyer_ean_cu
       REGEXP_REPLACE(p.value, '\s+$', '')                                       AS Value,
       p.DepositType                                                             AS Product_DepositType,
       REGEXP_REPLACE(asi_data.productno, '\s+$', '')                            AS CustomerProductNo,
       SUBSTR(p.name, 1, 35)                                                     AS name,
       SUBSTR(p.name, 36, 70)                                                    AS name2,
       t.rate,
       CASE /* be lenient if il.price_uom_id is not set; see https://github.com/metasfresh/metasfresh/issues/6458 */
           WHEN COALESCE(u_price.x12de355, u.x12de355) = 'TU' THEN 'PCE'
                                                              ELSE COALESCE(u_price.x12de355, u.x12de355)
       END                                                                       AS eancom_price_uom /* C_InvoiceLine's Price-UOM */,
       CASE
           WHEN t.rate = 0 THEN 'Y'
                           ELSE ''
       END                                                                       AS taxfree,
       t.IsTaxExempt,
       c.iso_code,
       il.ad_client_id,
       il.ad_org_id,
       MIN(il.created)                                                           AS created,
       MIN(il.createdby)::numeric(10, 0)                                         AS createdby,
       MAX(il.updated)                                                           AS updated,
       MAX(il.updatedby)::numeric(10, 0)                                         AS updatedby,
       il.isactive,
       CASE pc.value
           WHEN 'Leergut' THEN 'P'
                          ELSE ''
       END                                                                       AS leergut,
       COALESCE(
               CASE WHEN asi_data.productdescription LIKE '[Migrated from C_BPartner_Product %]' THEN NULL ELSE NULLIF(asi_data.productdescription, '') END,
               NULLIF(asi_data.productname, ''),
               NULLIF(p.description, ''),
               p.name)::character varying                                        AS productdescription,
       COALESCE(ol.line, il.line)                                                AS orderline,
       COALESCE(NULLIF(o.poreference, ''), i.poreference)::character varying(40) AS orderporeference,
       il.c_orderline_id,
       SUM(a.taxamtinfo)                                                         AS taxamtinfo,
       COALESCE(NULLIF(REGEXP_REPLACE(pip.GTIN, '\s+$', ''), ''),
                REGEXP_REPLACE(pip.EAN_TU, '\s+$', '')
       )                                                                         AS GTIN,   -- Deprecated: superseded by buyer_gtin_tu
       REGEXP_REPLACE(pip.EAN_TU, '\s+$', '')                                    AS EAN_TU,
       REGEXP_REPLACE(pip.UPC, '\s+$', '')                                       AS UPC_TU,
       COALESCE(NULLIF(REGEXP_REPLACE(pip.GTIN, '\s+$', ''), ''),
                REGEXP_REPLACE(pip.EAN_TU, '\s+$', '')
       )                                                                         AS Buyer_GTIN_TU,
       COALESCE(NULLIF(REGEXP_REPLACE(asi_data.gtin, '\s+$', ''), ''),
                NULLIF(CASE
                           WHEN LEFT(BTRIM(asi_data.ean_cu), 2) IN ('02', '20', '21', '22', '23', '24', '25', '26', '27', '28', '29') THEN NULL /* GS1 restricted circulation / variable-measure prefix: not a GTIN */
                           ELSE REGEXP_REPLACE(asi_data.ean_cu, '\s+$', '')
                       END, ''),
                NULLIF(REGEXP_REPLACE(asi_data.ean13_productcode, '\s+$', ''), ''),
                REGEXP_REPLACE(p.gtin, '\s+$', ''))                              AS Buyer_GTIN_CU,
       REGEXP_REPLACE(asi_data.EAN_CU, '\s+$', '')                               AS Buyer_EAN_CU,
       REGEXP_REPLACE(p.GTIN, '\s+$', '')                                        AS Supplier_GTIN_CU, /* the SUPPLIER's own GTIN — deliberately NOT the buyer-scoped asi_data */
       SUM(a.QtyEnteredInBPartnerUOM)                                            AS qtyEnteredInBPartnerUOM,
       il.C_UOM_BPartner_ID                                                      AS C_UOM_BPartner_ID,
       il.externalids                                                            AS ExternalId,
       ol.externalseqno                                                          AS externalSeqNo,
       a.m_inout_id,
       a.shipment_documentno                                                     AS Shipment_DocumentNo,
       CASE
           WHEN il.IsPackagingMaterial = 'Y' THEN 1
           WHEN ol.BPartner_QtyItemCapacity > 0 THEN ol.BPartner_QtyItemCapacity
           WHEN pip.IsInfiniteCapacity = 'N' AND pip.Qty > 0 THEN pip.Qty
       END                                                                       AS QtyCUsPerTU,
       CASE
           WHEN il.IsPackagingMaterial = 'Y' THEN (CASE
                                                       WHEN u.x12de355 = 'TU' THEN 'PCE'
                                                                              ELSE u.x12de355
                                                   END)
           WHEN ol.BPartner_QtyItemCapacity > 0 THEN u_product.x12de355
           WHEN pip.IsInfiniteCapacity = 'N' AND pip.Qty > 0 THEN COALESCE(u_pip.x12de355, u_product.x12de355)
       END                                                                       AS QtyCUsPerTU_UOM,
       il.priceentered,
       il.groupcompensationpercentage,
       il.groupcompensationbaseamt,
       il.m_product_id
FROM c_invoiceline il
         JOIN edi_invoic_json_line_shipment_v a ON a.c_invoiceline_id = il.c_invoiceline_id AND a.c_invoice_id = il.c_invoice_id /* lets a c_invoice_id filter reach the allocation view */
         LEFT JOIN c_orderline ol ON ol.c_orderline_id = il.c_orderline_id AND ol.isactive = 'Y'
         LEFT JOIN m_hu_pi_item_product pip ON COALESCE(ol.m_hu_pi_item_product_id, il.m_hu_pi_item_product_id) = pip.m_hu_pi_item_product_id
         LEFT JOIN c_order o ON o.c_order_id = ol.c_order_id
         LEFT JOIN c_uom u_ordered ON u_ordered.c_uom_id = COALESCE(ol.c_uom_id, il.c_uom_id)
         LEFT JOIN m_product p ON p.m_product_id = il.m_product_id
         LEFT JOIN m_product_category pc ON pc.m_product_category_id = p.m_product_category_id
         LEFT JOIN c_invoice i ON i.c_invoice_id = il.c_invoice_id
         LEFT JOIN c_currency c ON c.c_currency_id = i.c_currency_id
         -- ASI-aware product data lookup (M_Product_ASI_Data with content-based ASI subset matching)
         LEFT JOIN LATERAL (
             SELECT gtin, ean_cu, ean13_productcode, upc, productno, productdescription, productname
             FROM m_product_asi_data
             WHERE isactive = 'Y'
               AND m_product_id = il.m_product_id
               AND (c_bpartner_id IS NULL OR c_bpartner_id = i.c_bpartner_id)
               AND IsASIAttributesKeySubset(m_attributesetinstance_id, il.m_attributesetinstance_id)
             ORDER BY seqno
             LIMIT 1
         ) asi_data ON TRUE
         LEFT JOIN c_tax t ON t.c_tax_id = il.c_tax_id
         LEFT JOIN c_uom u ON u.c_uom_id = il.c_uom_id
         LEFT JOIN c_uom u_price ON u_price.c_uom_id = il.price_uom_id
         LEFT JOIN c_uom u_product ON u_product.c_uom_id = p.c_uom_id
         LEFT JOIN c_uom u_pip ON u_pip.c_uom_id = pip.c_uom_id
WHERE il.m_product_id IS NOT NULL
  AND il.isactive = 'Y'
  AND il.qtyentered <> 0
GROUP BY il.c_invoice_id,
         il.ispackagingmaterial,
         il.priceactual,
         il.pricelist,
         il.discount,
         ol.InvoicableQtyBasedOn,
         asi_data.UPC,
         asi_data.EAN_CU,
         asi_data.ean13_productcode,
         p.value,
         p.DepositType,
         asi_data.productno,
         (SUBSTR(p.name, 1, 35)),
         (SUBSTR(p.name, 36, 70)),
         t.rate,
         t.IsTaxExempt,
         (CASE
              WHEN u.x12de355 = 'TU' THEN 'PCE'
                                     ELSE u.x12de355
          END),
         (CASE /* be lenient if il.price_uom_id is not set; see https://github.com/metasfresh/metasfresh/issues/6458 */
              WHEN COALESCE(u_price.x12de355, u.x12de355) = 'TU' THEN 'PCE'
                                                                 ELSE COALESCE(u_price.x12de355, u.x12de355)
          END),
         u_ordered.x12de355,
         (CASE
              WHEN t.rate = 0 THEN 'Y'
                              ELSE ''
          END),
         c.iso_code,
         il.ad_client_id,
         il.ad_org_id,
         il.isactive,
         (CASE pc.value
              WHEN 'Leergut' THEN 'P'
                             ELSE ''
          END),
         (COALESCE(CASE WHEN asi_data.productdescription LIKE '[Migrated from C_BPartner_Product %]' THEN NULL ELSE NULLIF(asi_data.productdescription, '') END, NULLIF(asi_data.productname, ''), NULLIF(p.description, ''), p.name)),
         (COALESCE(NULLIF(o.poreference, ''), i.poreference)),
         (COALESCE(ol.line, il.line)),
         il.c_orderline_id,
         pip.UPC, pip.GTIN, pip.EAN_TU, asi_data.GTIN, asi_data.EAN_CU, p.GTIN,
         il.C_UOM_BPartner_ID, il.externalids, ol.externalseqno,
         a.m_inout_id,
         a.shipment_documentno,
         (CASE
              WHEN il.IsPackagingMaterial = 'Y' THEN 1
              WHEN ol.BPartner_QtyItemCapacity > 0 THEN ol.BPartner_QtyItemCapacity
              WHEN pip.IsInfiniteCapacity = 'N' AND pip.Qty > 0 THEN pip.Qty
          END),
         (CASE
              WHEN il.IsPackagingMaterial = 'Y' THEN (CASE
                                                          WHEN u.x12de355 = 'TU' THEN 'PCE'
                                                                                 ELSE u.x12de355
                                                      END)
              WHEN ol.BPartner_QtyItemCapacity > 0 THEN u_product.x12de355
              WHEN pip.IsInfiniteCapacity = 'N' AND pip.Qty > 0 THEN COALESCE(u_pip.x12de355, u_product.x12de355)
          END),
         il.priceentered,
         il.groupcompensationpercentage,
         il.groupcompensationbaseamt,
         il.m_product_id
;

SELECT db_alter_view(
    'edi_invoic_json_line_v',
    (SELECT view_definition
     FROM information_schema.views
     WHERE lower(views.table_name) = lower('edi_invoic_json_line_v$new'))
);

DROP VIEW IF EXISTS edi_invoic_json_line_v$new
;

COMMENT ON VIEW edi_invoic_json_line_v IS 'INVOIC JSON line source: the lines of edi_cctop_invoic_500_incl_packaging_v, but one row per delivery note (quantities and amounts from edi_invoic_json_line_shipment_v; lines of different shipments are never grouped together).
Shipment_DocumentNo: the line''s delivery note as allocated by edi_invoic_json_line_shipment_v, NULL if not unambiguous (never the invoice header''s).
QtyCUsPerTU / QtyCUsPerTU_UOM: 1 in the line''s unit on a packaging-material line; else the ordered CUs per TU (C_OrderLine.BPartner_QtyItemCapacity) in the product''s unit; else a finite packing instruction''s quantity in its unit (fallback: the product''s unit); else NULL.
Notes (inherited):
we output the Qty in the customer''s UOM (i.e. QtyEntered), but we call it QtyInvoiced for historical reasons.
task 08878: Note: we try to aggregate ils which have the same order line. Grouping by C_OrderLine_ID to make sure that we don''t aggregate too much;
task 09182: in OrderPOReference and OrderLine we show reference and line for the original order, but fall back to the invoice''s own reference and line if there is no order(line).
'
;

CREATE OR REPLACE VIEW edi_invoic_json_allowancecharge_v AS
SELECT v.c_invoice_id,
       v.line,
       v.m_inout_id,
       CASE WHEN ol.groupcompensationtype = 'S' THEN 'Charge' ELSE 'Allowance' END AS allowancecharge_type,
       p.AllowanceChargeServiceCode                                                AS servicecode,
       v.groupcompensationpercentage                                               AS percentage,
       v.groupcompensationbaseamt                                                  AS baseamt,
       v.value,
       v.name || v.name2                                                           AS product_name,
       v.rate,
       v.istaxexempt,
       v.taxamtinfo,
       v.linenetamt
FROM edi_invoic_json_line_v v
         JOIN c_orderline ol ON ol.c_orderline_id = v.c_orderline_id AND ol.isactive = 'Y' AND ol.isgroupcompensationline = 'Y'
         LEFT JOIN m_product p ON p.m_product_id = v.m_product_id
;

COMMENT ON VIEW edi_invoic_json_allowancecharge_v IS 'INVOIC JSON allowances and charges: one row per row of edi_invoic_json_line_v whose active order line is a compensation line (IsGroupCompensationLine=Y).
linenetamt is signed as on the invoice (allowance negative, charge positive).'
;

DROP VIEW IF EXISTS C_Invoice_Export_EDI_INVOIC_JSON_V$new
;

CREATE OR REPLACE VIEW C_Invoice_Export_EDI_INVOIC_JSON_V$new AS
SELECT invoic_v.c_invoice_id,
       JSON_BUILD_OBJECT(
               'metasfresh_INVOIC', JSON_AGG(
               JSON_BUILD_OBJECT(
                       'Invoice_ID', invoic_v.c_invoice_id,
                       'Invoice_Receiver_Tec_GLN', invoic_v.ReceiverGLN,
                       'Invoice_Sender_Tec_GLN', invoic_v.SenderGLN,
                       'Invoice_Sender_CountryCode', invoic_v.CountryCode,
                       'Invoice_Sender_VATaxId', invoic_v.VATaxId,
                       'Invoice_DocumentNo', invoic_v.Invoice_DocumentNo,
                       'Invoice_Date', invoic_v.DateInvoiced,
                       'Invoice_Acct_Date', invoic_v.DateAcct,
                   -- doctype-related
                       'DocType_Base', invoic_v.docbasetype,
                       'DocType_Sub', invoic_v.docsubtype,
                       'CreditMemo_Reason', invoic_v.CreditMemoReason,
                       'CreditMemo_ReasonText', invoic_v.CreditMemoReasonText,
                   -- order
                       'Order_POReference', invoic_v.POReference,
                   -- true iff the header reference is not empty, at least one line with an order carries it (as the line emits it: the order's reference, or the invoice's as fallback)
                   -- and every such line has its order flagged; lines without an order (packaging, charges) do not count
                       'Order_IsPOReferenceBuyerOrderNo', COALESCE((SELECT BOOL_AND(COALESCE(o_hdr.IsPOReferenceBuyerOrderNo = 'Y' AND NULLIF(o_hdr.poreference, '') IS NOT NULL, FALSE))
                                                                    FROM edi_cctop_invoic_500_v v_hdr
                                                                             JOIN c_orderline ol_hdr ON ol_hdr.c_orderline_id = v_hdr.c_orderline_id AND ol_hdr.isactive = 'Y'
                                                                             JOIN c_order o_hdr ON o_hdr.c_order_id = ol_hdr.c_order_id
                                                                    WHERE v_hdr.c_invoice_id = invoic_v.c_invoice_id
                                                                      AND NULLIF(TRIM(invoic_v.POReference), '') IS NOT NULL
                                                                      AND TRIM(v_hdr.orderporeference) = TRIM(invoic_v.POReference)), FALSE),
                       'Invoice_PaymentReference', (SELECT rn.referenceno
                                                    FROM c_referenceno_doc rnd
                                                             JOIN c_referenceno rn ON rn.c_referenceno_id = rnd.c_referenceno_id AND rn.isactive = 'Y'
                                                    WHERE rnd.ad_table_id = (SELECT ad_table_id FROM ad_table WHERE tablename = 'C_Invoice')
                                                      AND rnd.record_id = invoic_v.c_invoice_id
                                                      AND rnd.isactive = 'Y'
                                                      AND rn.c_referenceno_type_id IN (SELECT c_referenceno_type_id FROM c_referenceno_type WHERE name = 'InvoiceReference' AND isactive = 'Y')
                                                    ORDER BY rnd.created DESC, rnd.c_referenceno_doc_id DESC
                                                    LIMIT 1),
                       'Order_Date', invoic_v.DateOrdered,
                   -- shipment
                       'Shipment_Date', invoic_v.MovementDate,
                       'Shipment_DocumentNo', invoic_v.Shipment_DocumentNo,
                       'DESADV_DocumentNo', invoic_v.EDIDesadvDocumentNo,
                   -- money
                       'Invoice_Currency_Code', invoic_v.ISO_Code,
                       'Invoice_GrandTotal', invoic_v.GrandTotal,
                       'Invoice_TotalLines', invoic_v.TotalLines - edi_ac_v.linenetamt,
                       'Invoice_TotalAllowancesCharges', edi_ac_v.linenetamt,
                   -- tax
                       'Invoice_TotalVAT', invoic_v.TotalVAT,
                       'Invoice_TotalVATBaseAmt', invoic_v.TotalTaxBaseAmt,
                   -- surcharge
                       'Invoice_SurchargeAmt', invoic_v.SurchargeAmt,
                       'Invoice_TotalLinesWithSurchargeAmt', invoic_v.TotalLinesWithSurchargeAmt - edi_ac_v.linenetamt,
                       'Invoice_TotalVATWithSurchargeAmt', invoic_v.TotalVatWithSurchargeAmt,
                       'Invoice_GrandTotalWithSurchargeAmt', invoic_v.GrandTotalWithSurchargeAmt,
                       'Partners', edi_119_v.json_data,
                       'PaymentTerms', edi_120_v.json_data,
                       'PaymentDiscounts', edi_140_v.json_data,
                       'AllowancesAndCharges', edi_ac_v.json_data,
                       'Lines', edi_500_v.json_data,
                       'Sums', edi_ac_v.sums_json_data,
                       'Version', '0.3'
                   )
           )
           ) AS embedded_json
FROM edi_cctop_invoic_v invoic_v
         LEFT JOIN (SELECT c_invoice_id,
                           JSON_AGG(JSON_BUILD_OBJECT(
                                   'EANCOM_LocationType', eancom_locationtype,
                                   'GLN', GLN,
                                   'Name', Name,
                                   'Name2', Name2,
                                   'PartnerNo', Value,
                                   'VATaxID', VATaxID,
                                   'ReferenceNo', ReferenceNo,
                                   'SiteName', SiteName,
                                   'Setup_Place_No', Setup_Place_No,
                                   'Address1', Address1,
                                   'Address2', Address2,
                                   'Postal', Postal,
                                   'City', City,
                                   'CountryCode', CountryCode,
                                   'Phone', Phone,
                                   'Fax', Fax,
                                   'CustomEdiAttributes', attr_v.json_data
                               )) AS json_data
                    FROM edi_cctop_119_v cctop119
                             LEFT JOIN (SELECT bpartner_value,
                                               ad_client_id,
                                               ad_org_id,
                                               JSON_AGG(JSON_BUILD_OBJECT(bpartner_attr_value.attr_value, bpartner_attr_value.valuestring
                                                   )) AS json_data
                                        FROM edi_bpartner_attribute_valuestring_v bpartner_attr_value
                                        GROUP BY bpartner_value, ad_client_id, ad_org_id) attr_v ON attr_v.bpartner_value = cctop119.value AND attr_v.ad_client_id = cctop119.ad_client_id AND (cctop119.ad_org_id = 0 OR attr_v.ad_org_id = cctop119.ad_org_id)
                    GROUP BY c_invoice_id) edi_119_v ON edi_119_v.c_invoice_id = invoic_v.c_invoice_id
         LEFT JOIN (SELECT c_invoice_id,
                           JSON_AGG(JSON_BUILD_OBJECT(
                                   'Net_Days', NetDays
                               )) AS json_data
                    FROM edi_cctop_120_v
                    GROUP BY c_invoice_id) edi_120_v ON edi_120_v.c_invoice_id = invoic_v.c_invoice_id
         LEFT JOIN (SELECT c_invoice_id,
                           JSON_AGG(JSON_BUILD_OBJECT(
                                   'Discount_Name', Name,
                                   'Tax_Percent', Rate,
                                   'Discount_Days', discountdays,
                                   'Discount_Percent', Discount,
                                   'Discount_BaseAmt', DiscountBaseAmt,
                                   'Discount_Amt', DiscountAmt
                               )) AS json_data
                    FROM edi_cctop_140_v
                    GROUP BY c_invoice_id) edi_140_v ON edi_140_v.c_invoice_id = invoic_v.c_invoice_id
         LEFT JOIN LATERAL (SELECT JSON_AGG(JSON_BUILD_OBJECT(
                                            'Invoice_Line', v.line,
                                            'Invoice_QtyInvoiced', v.QtyInvoiced,
                                            'Invoice_QtyInvoiced_UOM', v.eancom_uom,
                                            'ORDERS_Line', NULLIF(v.externalseqno, 0),
                                            'ORDERS_QtyInvoiced', v.qtyEnteredInBPartnerUOM,
                                            'ORDERS_QtyInvoiced_UOM', uom.x12de355,
                                            'Order_POReference', v.orderporeference,
                                            'Order_IsPOReferenceBuyerOrderNo', COALESCE(o.IsPOReferenceBuyerOrderNo = 'Y' AND NULLIF(o.poreference, '') IS NOT NULL, FALSE),
                                            'Order_Line', CASE WHEN v.IsPackagingMaterial = 'Y' AND v.c_orderline_id IS NULL THEN NULL ELSE v.orderline END,
                                            'Order_QtyInvoiced', v.QtyInvoicedInOrderedUOM,
                                            'Order_QtyInvoiced_UOM', v.eancom_ordered_uom,
                                            'Currency_Code', v.iso_code,
                                            'PricePerUnit', v.priceactual,
                                            'PricePerUnit_BeforeDiscount', v.priceentered,
                                            'PriceUOM', v.eancom_price_uom,
                                            'Discount_Percent', v.discount,
                                            'QtyBasedOn', v.invoicableqtybasedon,
                                            'NetAmt', v.linenetamt,
                                            'Tax_Percent', v.rate,
                                            'Tax_Amount', v.taxamtinfo,
                                        -- product
                                            'Product_Name', v.name || v.name2,
                                            'Product_Description', v.productdescription,
                                            'Product_Buyer_CU_GTIN', v.Buyer_GTIN_CU,
                                            'Product_Buyer_TU_GTIN', v.Buyer_GTIN_TU,
                                            'Product_Buyer_ProductNo', v.CustomerProductNo,
                                            'Product_Supplier_TU_GTIN', v.Supplier_GTIN_CU,
                                            'Product_Supplier_ProductNo', v.Value,
                                            'Product_DepositType', v.Product_DepositType,
                                            'Packaging', CASE WHEN v.IsPackagingMaterial = 'Y'
                                                                  THEN JSON_BUILD_OBJECT('IsPackagingMaterial', TRUE)
                                                         END,
                                            'Line_Type', CASE WHEN ol_t.isgroupcompensationline = 'Y' AND ol_t.groupcompensationtype = 'S' THEN 'Charge'
                                                              WHEN ol_t.isgroupcompensationline = 'Y' THEN 'Allowance'
                                                              ELSE 'Item'
                                                         END,
                                            'QtyCUsPerTU', v.QtyCUsPerTU,
                                            'QtyCUsPerTU_UOM', v.QtyCUsPerTU_UOM,
                                            'Shipment_DocumentNo', v.Shipment_DocumentNo
                                        ) ORDER BY v.line, v.m_inout_id NULLS LAST) AS json_data
                                   FROM edi_invoic_json_line_v v
                                            LEFT JOIN c_uom uom ON uom.c_uom_id = v.C_UOM_BPartner_ID
                                            LEFT JOIN c_orderline ol_t ON ol_t.c_orderline_id = v.c_orderline_id AND ol_t.isactive = 'Y'
                                            LEFT JOIN c_order o ON o.c_order_id = ol_t.c_order_id
                                   WHERE v.c_invoice_id = invoic_v.c_invoice_id
                                     -- bonus and surcharge lines are listed in AllowancesAndCharges
                                     AND COALESCE(ol_t.isgroupcompensationline, 'N') = 'N') edi_500_v ON TRUE
         -- the invoice's bonus and surcharge rows are read once: the list, its total and the per-tax-rate totals in Sums come from them
         LEFT JOIN LATERAL (WITH ac AS (SELECT *
                                        FROM edi_invoic_json_allowancecharge_v
                                        WHERE c_invoice_id = invoic_v.c_invoice_id)
                            SELECT (SELECT COALESCE(JSON_AGG(JSON_BUILD_OBJECT(
                                                             'AllowanceCharge_Type', ac.allowancecharge_type,
                                                             'AllowanceCharge_ServiceCode', ac.servicecode,
                                                             'AllowanceCharge_Percent', ac.percentage,
                                                             'AllowanceCharge_BaseAmt', ac.baseamt,
                                                             'Invoice_Line', ac.line,
                                                             'Product_Supplier_ProductNo', ac.value,
                                                             'Product_Name', ac.product_name,
                                                             'Tax_Percent', ac.rate,
                                                             'Tax_Amount', ac.taxamtinfo,
                                                             'AllowanceCharge_Amt', ac.linenetamt
                                                         ) ORDER BY ac.line, ac.m_inout_id NULLS LAST), '[]')
                                    FROM ac)                                        AS json_data,
                                   (SELECT COALESCE(SUM(ac.linenetamt), 0) FROM ac) AS linenetamt,
                                   (SELECT JSON_AGG(JSON_BUILD_OBJECT(
                                                            'TotalAmt', tax_v.TotalAmt,
                                                            'Tax_Amt', tax_v.TaxAmt,
                                                            'Tax_BaseAmt', tax_v.TaxBaseAmt,
                                                            'Tax_Percent', tax_v.Rate,
                                                            'Tax_Exempt', tax_v.IsTaxExempt = 'Y',
                                                            'SurchargeAmt', tax_v.SurchargeAmt,
                                                            'Tax_BaseAmtWithSurchargeAmt', tax_v.TaxBaseAmtWithSurchargeAmt,
                                                            'Tax_AmtWithSurchargeAmt', tax_v.TaxAmtWithSurchargeAmt,
                                                        -- totals of this tax rate: the lines without bonus and surcharge lines, and the bonus and surcharge lines
                                                            'TotalLinesAmt', (SELECT COALESCE(SUM(il.linenetamt), 0)
                                                                              FROM c_invoiceline il
                                                                                       JOIN c_tax t ON t.c_tax_id = il.c_tax_id
                                                                              WHERE il.c_invoice_id = tax_v.c_invoice_id
                                                                                AND il.isactive = 'Y'
                                                                                AND t.rate = tax_v.rate
                                                                                AND t.istaxexempt = tax_v.istaxexempt)
                                                                - COALESCE(ac_rate.linenetamt, 0),
                                                            'TotalAllowancesChargesAmt', COALESCE(ac_rate.linenetamt, 0)
                                                        ) ORDER BY tax_v.rate DESC)
                                    FROM edi_cctop_901_991_v tax_v
                                             LEFT JOIN (SELECT ac.rate, ac.istaxexempt, SUM(ac.linenetamt) AS linenetamt
                                                        FROM ac
                                                        GROUP BY ac.rate, ac.istaxexempt) ac_rate
                                                       ON ac_rate.rate = tax_v.rate AND ac_rate.istaxexempt = tax_v.istaxexempt
                                    WHERE tax_v.c_invoice_id = invoic_v.c_invoice_id) AS sums_json_data) edi_ac_v ON TRUE
GROUP BY invoic_v.c_invoice_id
;

SELECT db_alter_view(
    'C_Invoice_Export_EDI_INVOIC_JSON_V',
    (SELECT view_definition
     FROM information_schema.views
     WHERE lower(views.table_name) = lower('C_Invoice_Export_EDI_INVOIC_JSON_V$new'))
);

DROP VIEW IF EXISTS C_Invoice_Export_EDI_INVOIC_JSON_V$new
;
