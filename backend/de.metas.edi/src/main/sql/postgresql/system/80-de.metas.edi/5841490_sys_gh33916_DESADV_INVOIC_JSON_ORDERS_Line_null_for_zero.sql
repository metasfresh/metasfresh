-- Source DDL: backend/de.metas.edi/src/main/sql/postgresql/ddl/functions/desadv_json/get_desadv_packs_json_fn.sql,
--             backend/de.metas.edi/src/main/sql/postgresql/ddl/functions/desadv_json/get_desadv_lines_no_pack_json_fn.sql,
--             backend/de.metas.edi/src/main/sql/postgresql/ddl/views/C_Invoice_Export_EDI_INVOIC_JSON_V.sql
--
-- DESADV and INVOIC JSON: 'ORDERS_Line' is NULLIF(C_OrderLine.ExternalSeqNo, 0).
-- ExternalSeqNo 0 means the line number of the incoming ORDERS is unknown (e.g. an order created from an order candidate without a line number); it is exported as null, not as 0.

-- Function for desadv packs
-- Handles compensation group sub-articles: sub-article pack items are merged
-- into the main article's pack, adding IsSubArticle and MainArticleLine to each LineItem.
-- Packs NOT in a compensation group are output as before (backward-compatible).
CREATE OR REPLACE FUNCTION "de.metas.edi".get_desadv_packs_json_fn(p_edi_desadv_id NUMERIC, p_m_inout_id NUMERIC)
    RETURNS JSONB
AS
$$
DECLARE
    v_packs_json JSONB;
BEGIN
    WITH pack_item_comp AS (
        -- For each pack_item, resolve its compensation group via:
        -- pack_item.m_inoutline_id -> m_inoutline.c_orderline_id -> c_orderline.c_order_compensationgroup_id
        SELECT epi.edi_desadv_pack_item_id,
               epi.edi_desadv_pack_id,
               epi.edi_desadvline_id,
               dl.line AS desadv_line,
               ol.c_order_compensationgroup_id AS comp_group_id,
               ol.line AS order_line
        FROM edi_desadv_pack_item epi
                 JOIN edi_desadv_pack ep ON ep.edi_desadv_pack_id = epi.edi_desadv_pack_id
                 JOIN edi_desadvline dl ON dl.edi_desadvline_id = epi.edi_desadvline_id
                 LEFT JOIN m_inoutline iol ON iol.m_inoutline_id = epi.m_inoutline_id
                 LEFT JOIN c_orderline ol ON ol.c_orderline_id = iol.c_orderline_id
            AND ol.c_order_compensationgroup_id IS NOT NULL
                 JOIN m_inoutline iol_filter ON iol_filter.m_inoutline_id = epi.m_inoutline_id
            AND iol_filter.m_inout_id = p_m_inout_id
        WHERE ep.edi_desadv_id = p_edi_desadv_id
          AND ep.isactive = 'Y'
          AND epi.isactive = 'Y'
    ),
         main_per_group AS (
             -- The main line in each comp group = the one with the lowest order_line
             SELECT DISTINCT ON (comp_group_id)
                 comp_group_id,
                 edi_desadvline_id AS main_desadvline_id,
                 desadv_line       AS main_desadv_line
             FROM pack_item_comp
             WHERE comp_group_id IS NOT NULL
             ORDER BY comp_group_id, order_line
         ),
         pack_with_role AS (
             -- Enrich each pack_item with its role (main vs sub-article)
             SELECT ep.edi_desadv_pack_id,
                    ep.seqno,
                    ep.ipa_sscc18,
                    ep.m_hu_packagingcode_id,
                    ep.gtin_packingmaterial,
                    epi.edi_desadv_pack_item_id,
                    epi.edi_desadvline_id,
                    epi.m_inoutline_id,
                    epi.bestbeforedate,
                    epi.lotnumber,
                    epi.qtycuspertu,
                    epi.qtycusperlu,
                    epi.qtycusperlu_ininvoiceuom,
                    epi.qtycuspertu_ininvoiceuom,
                    epi.qtytu,
                    epi.line AS pi_line,
                    epi.gtin_tu_packingmaterial,
                    epi.m_hu_packagingcode_tu_id,
                    pic.comp_group_id,
                    mg.main_desadvline_id,
                    mg.main_desadv_line,
                    COALESCE(pic.comp_group_id IS NOT NULL
                                 AND pic.edi_desadvline_id = mg.main_desadvline_id, false)  AS is_main_article,
                    COALESCE(pic.comp_group_id IS NOT NULL
                                 AND pic.edi_desadvline_id <> mg.main_desadvline_id, false) AS is_sub_article
             FROM edi_desadv_pack ep
                      JOIN edi_desadv_pack_item epi
                           ON epi.edi_desadv_pack_id = ep.edi_desadv_pack_id AND epi.isactive = 'Y'
                      JOIN m_inoutline iol_filter ON iol_filter.m_inoutline_id = epi.m_inoutline_id
                           AND iol_filter.m_inout_id = p_m_inout_id
                      LEFT JOIN pack_item_comp pic ON pic.edi_desadv_pack_item_id = epi.edi_desadv_pack_item_id
                      LEFT JOIN main_per_group mg ON mg.comp_group_id = pic.comp_group_id
             WHERE ep.edi_desadv_id = p_edi_desadv_id
               AND ep.isactive = 'Y'
         ),
         main_packs AS (
             -- Identify the main pack per compensation group
             -- (the pack containing the main article item, i.e. lowest order_line).
             -- Uses DISTINCT ON to pick one main pack per group regardless of seqno ordering.
             SELECT DISTINCT ON (comp_group_id)
                 comp_group_id, edi_desadv_pack_id AS main_pack_id
             FROM pack_with_role
             WHERE is_main_article
             ORDER BY comp_group_id, seqno
         ),
         items_assigned AS (
             -- Sub-article items are reassigned to the main pack in their compensation group
             SELECT pwr.*,
                    CASE
                        WHEN pwr.is_sub_article THEN mp.main_pack_id
                        ELSE pwr.edi_desadv_pack_id
                        END AS effective_pack_id
             FROM pack_with_role pwr
                      LEFT JOIN main_packs mp ON mp.comp_group_id = pwr.comp_group_id
         ),
         pack_header AS (
             -- Use the main pack's header info (SSCC, packaging code) for each effective_pack_id
             SELECT DISTINCT ON (ia.effective_pack_id)
                 ia.effective_pack_id,
                 ep.seqno,
                 ep.ipa_sscc18,
                 ep.m_hu_packagingcode_id,
                 ep.gtin_packingmaterial
             FROM items_assigned ia
                      JOIN edi_desadv_pack ep ON ep.edi_desadv_pack_id = ia.effective_pack_id
             ORDER BY ia.effective_pack_id, ep.seqno
         )
    SELECT JSONB_AGG(
                   JSONB_BUILD_OBJECT(
                           'SeqNo', ph.seqno,
                           'IPA_SSCC18', ph.ipa_sscc18,
                           'M_HU_PackagingCode_Text', pc_lu.packagingcode,
                           'LineItems', COALESCE(items_lat.items_data, '[]'::jsonb),
                           -- Defensive trim: master-data sometimes carries stray whitespace
                           'GTIN_PackingMaterial', NULLIF(btrim(ph.gtin_packingmaterial), '')
                   ) ORDER BY ph.seqno
           )
    INTO v_packs_json
    FROM pack_header ph
             LEFT JOIN m_hu_packagingcode pc_lu
                       ON pc_lu.m_hu_packagingcode_id = ph.m_hu_packagingcode_id
             LEFT JOIN LATERAL (
        -- Build LineItems JSON per effective pack.
        -- Inlines the edi_desadv_line_object_v logic using ia.m_inoutline_id
        -- to get the correct orderline/order context (avoiding 1:N multiplication).
        SELECT JSONB_AGG(
                       JSONB_BUILD_OBJECT(
                               'BestBeforeDate', ia.bestbeforedate,
                               'LotNumber', ia.lotnumber,
                               'QtyCUsPerTU', ia.qtycuspertu,
                               'QtyCUsPerLU', ia.qtycusperlu,
                               'QtyCUsPerLU_InInvoiceUOM', ia.qtycusperlu_ininvoiceuom,
                               'QtyCUsPerTU_InInvoiceUOM', ia.qtycuspertu_ininvoiceuom,
                               'QtyTU', ia.qtytu,
                               'DesadvLine', JSONB_BUILD_OBJECT(
                                       'Product', JSONB_BUILD_OBJECT(
                                               'SupplierProductNo', p.value,
                                               'Name', p.name,
                                               'Description', p.description,
                                               'BuyerProductNo', COALESCE(dl.productno, asi_data.productno),
                                               'GTIN_CU', COALESCE(NULLIF(REGEXP_REPLACE(dl.gtin_cu, '\s+$', ''), ''),
                                                                   NULLIF(REGEXP_REPLACE(asi_data.gtin, '\s+$', ''), ''),
                                                                   NULLIF(REGEXP_REPLACE(asi_data.ean_cu, '\s+$', ''), ''),
                                                                   NULLIF(REGEXP_REPLACE(asi_data.ean13_productcode, '\s+$', ''), ''),
                                                                   REGEXP_REPLACE(p.gtin, '\s+$', '')),
                                               'GTIN_TU', COALESCE(
                                                       NULLIF(REGEXP_REPLACE(dl.gtin_tu, '\s+$', ''), ''),
                                                       NULLIF(REGEXP_REPLACE(pip.gtin, '\s+$', ''), ''),
                                                       REGEXP_REPLACE(pip.ean_tu, '\s+$', '')),
                                               'NetWeight', p.weight,
                                               'GrossWeight', p.grossweight,
                                               'GrossWeightUOM', COALESCE(gw_uom.uom_json, '{}'::jsonb)
                                       ),
                                       'QtyOrderedInDesadvLineUOM', dl.qtyentered,
                                       -- Per-inout qty from edi_desadvline_inoutline; fallback to cumulative
                                       -- dl.qtydeliveredinuom for single-inout DESADVs.
                                       'QtyDeliveredInDesadvLineUOM', COALESCE(diol.qtydeliveredinuom, dl.qtydeliveredinuom),
                                       'DesadvLineUOM', COALESCE(dl_uom.uom_json, '{}'::jsonb),
                                       'QtyDeliveredInInvoicingUOM', dl.qtydeliveredininvoiceuom,
                                       'InvoicingUOM', COALESCE(inv_uom.uom_json, '{}'::jsonb),
                                       'Order_Line', ol.line,
                                       'ORDERS_Line', NULLIF(ol.externalseqno, 0),
                                       'ShipmentLine', iol.line,
                                       'Order_POReference', o.poreference,
                                       'Order_IsPOReferenceBuyerOrderNo', COALESCE(o.IsPOReferenceBuyerOrderNo = 'Y' AND NULLIF(o.poreference, '') IS NOT NULL, FALSE),
                                       'OrderDocumentNo', o.documentno,
                                       'DesadvLine', dl.line,
                                       'LineItemLine', ia.pi_line,
                                       'IsDeliveryClosed', COALESCE(diol.desadvlinetotalqtydelivered >= COALESCE(dl.qtyordered_override, dl.qtyordered), true)
                               ),
                               'M_HU_PackagingCode_TU_Text', pc_tu.packagingcode,
                               'Line', ia.pi_line,
                               'GTIN_TU_PackingMaterial', NULLIF(btrim(ia.gtin_tu_packingmaterial), ''),
                               'IsSubArticle', ia.is_sub_article,
                               'MainArticleLine',
                               CASE WHEN ia.is_sub_article THEN ia.main_desadv_line END
                       ) ORDER BY ia.is_sub_article, ia.pi_line
               ) AS items_data
        FROM items_assigned ia
                 JOIN edi_desadvline dl ON dl.edi_desadvline_id = ia.edi_desadvline_id
                 JOIN edi_desadv d ON d.edi_desadv_id = dl.edi_desadv_id
                 JOIN m_product p ON p.m_product_id = dl.m_product_id
                 JOIN "de.metas.edi".edi_uom_object_v dl_uom ON dl_uom.c_uom_id = dl.c_uom_id
                 LEFT JOIN "de.metas.edi".edi_uom_object_v inv_uom ON inv_uom.c_uom_id = dl.c_uom_invoice_id
                 LEFT JOIN "de.metas.edi".edi_uom_object_v gw_uom ON gw_uom.c_uom_id = p.grossweight_uom_id
            -- Use pack_item's m_inoutline_id for 1:1 join (not desadvline-level N:M)
                 LEFT JOIN m_inoutline iol ON iol.m_inoutline_id = ia.m_inoutline_id
                 LEFT JOIN c_orderline ol ON ol.c_orderline_id = iol.c_orderline_id
                 LEFT JOIN c_order o ON o.c_order_id = ol.c_order_id
            -- Junction table for per-shipment-line delivery totals (used for IsDeliveryClosed)
                 LEFT JOIN edi_desadvline_inoutline diol ON diol.m_inoutline_id = ia.m_inoutline_id AND diol.edi_desadvline_id = dl.edi_desadvline_id
            -- ASI-aware product data lookup (M_Product_ASI_Data with content-based ASI subset matching)
                 LEFT JOIN LATERAL (
            SELECT gtin, ean_cu, ean13_productcode, productno
            FROM m_product_asi_data
            WHERE isactive = 'Y'
              AND m_product_id = p.m_product_id
              AND (c_bpartner_id IS NULL OR c_bpartner_id = d.c_bpartner_id)
              AND IsASIAttributesKeySubset(m_attributesetinstance_id, iol.m_attributesetinstance_id)
            ORDER BY seqno
            LIMIT 1
            ) asi_data ON TRUE
            -- Packing instruction product lookup
                 LEFT JOIN LATERAL (
            SELECT gtin, ean_tu
            FROM m_hu_pi_item_product
            WHERE isactive = 'Y'
              AND m_product_id = p.m_product_id
              AND COALESCE(c_bpartner_id, d.c_bpartner_id) = d.c_bpartner_id
            ORDER BY c_bpartner_id NULLS LAST
            LIMIT 1
            ) pip ON TRUE
                 LEFT JOIN m_hu_packagingcode pc_tu
                           ON pc_tu.m_hu_packagingcode_id = ia.m_hu_packagingcode_tu_id
        WHERE ia.effective_pack_id = ph.effective_pack_id
        ) items_lat ON TRUE;

    RETURN COALESCE(v_packs_json, '[]'::jsonb);
END;
$$
    LANGUAGE plpgsql STABLE
;

/*
 * #%L
 * de.metas.edi
 * %%
 * Copyright (C) 2025 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

-- Function for desadv lines with no pack.
-- Builds the JSON for desadv lines that have no edi_desadv_pack_item: both unshipped lines
-- (must still appear in DESADV with qty 0) and shipped-but-not-packed lines.
--
-- Note: the per-line JSON object was previously assembled via the view
-- edi_desadv_line_object_v. That view had an unguarded LEFT JOIN to m_inoutline and
-- produced row multiplication (and inconsistent GTIN resolution) when one edi_desadvline
-- mapped to multiple m_inoutline rows. The same logic is now inlined here with
-- LATERAL + LIMIT 1 on m_inoutline to guarantee exactly one row per desadv line — the
-- pattern that get_desadv_packs_json_fn already used to side-step the same view.
CREATE OR REPLACE FUNCTION "de.metas.edi".get_desadv_lines_no_pack_json_fn(p_edi_desadv_id NUMERIC,
                                                                           p_m_inout_id    NUMERIC)
    RETURNS JSONB
AS
$$
DECLARE
    v_lines_no_pack_json JSONB;
BEGIN
    SELECT JSONB_AGG(
                   JSONB_BUILD_OBJECT(
                           'QtyCUsPerTU', dl.qtyitemcapacity,
                           'DesadvLine', JSONB_BUILD_OBJECT(
                                   'Product', JSONB_BUILD_OBJECT(
                                   'SupplierProductNo', p.value,
                                   'Name', p.name,
                                   'Description', p.description,
                                   'BuyerProductNo', COALESCE(dl.productno, asi_data.productno),
                                   'GTIN_CU', COALESCE(NULLIF(REGEXP_REPLACE(dl.gtin_cu, '\s+$', ''), ''),
                                                       NULLIF(REGEXP_REPLACE(asi_data.gtin, '\s+$', ''), ''),
                                                       NULLIF(REGEXP_REPLACE(asi_data.ean_cu, '\s+$', ''), ''),
                                                       NULLIF(REGEXP_REPLACE(asi_data.ean13_productcode, '\s+$', ''), ''),
                                                       REGEXP_REPLACE(p.gtin, '\s+$', '')),
                                   'GTIN_TU', COALESCE(
                                           NULLIF(REGEXP_REPLACE(dl.gtin_tu, '\s+$', ''), ''),
                                           NULLIF(REGEXP_REPLACE(pip.gtin, '\s+$', ''), ''),
                                           REGEXP_REPLACE(pip.ean_tu, '\s+$', '')),
                                   'NetWeight', p.weight,
                                   'GrossWeight', p.grossweight,
                                   'GrossWeightUOM', COALESCE(gw_uom.uom_json, '{}'::jsonb)
                                              ),
                                   'QtyOrderedInDesadvLineUOM', dl.qtyentered,
                                   'QtyDeliveredInDesadvLineUOM', dl.qtydeliveredinuom,
                                   'DesadvLineUOM', COALESCE(dl_uom.uom_json, '{}'::jsonb),
                                   'QtyDeliveredInInvoicingUOM', dl.qtydeliveredininvoiceuom,
                                   'InvoicingUOM', COALESCE(inv_uom.uom_json, '{}'::jsonb),
                                   'Order_Line', ol.line,
                                   'ORDERS_Line', NULLIF(ol.externalseqno, 0),
                                   'ShipmentLine', iol.line,
                                   'Order_POReference', o.poreference,
                                   'Order_IsPOReferenceBuyerOrderNo', COALESCE(o.IsPOReferenceBuyerOrderNo = 'Y' AND NULLIF(o.poreference, '') IS NOT NULL, FALSE),
                                   'OrderDocumentNo', o.documentno,
                                   'DesadvLine', dl.line,
                                   'IsDeliveryClosed',
                                   CASE
                                       WHEN diol.desadvlinetotalqtydelivered IS NOT NULL
                                           THEN diol.desadvlinetotalqtydelivered >= COALESCE(dl.qtyordered_override, dl.qtyordered)
                                       WHEN COALESCE(dl.qtyordered_override, dl.qtyordered, 0) = 0
                                           THEN TRUE
                                           ELSE FALSE
                                   END
                                         )
                   ) ORDER BY dl.line
           )
    INTO v_lines_no_pack_json
    FROM edi_desadvline dl
             JOIN m_product p ON p.m_product_id = dl.m_product_id
             JOIN edi_desadv d ON d.edi_desadv_id = dl.edi_desadv_id
             JOIN "de.metas.edi".edi_uom_object_v dl_uom ON dl_uom.c_uom_id = dl.c_uom_id
             LEFT JOIN "de.metas.edi".edi_uom_object_v inv_uom ON inv_uom.c_uom_id = dl.c_uom_invoice_id
             LEFT JOIN "de.metas.edi".edi_uom_object_v gw_uom ON gw_uom.c_uom_id = p.grossweight_uom_id
        -- Pick exactly one m_inoutline per desadv line for this shipment. Without LIMIT 1
        -- a desadv line that maps to multiple m_inoutline rows would multiply the output
        -- and could resolve different GTINs per multiplied row via the asi_data join.
        -- When the line is unshipped (or shipped under a different M_InOut), iol is NULL.
             LEFT JOIN LATERAL (
        SELECT iol_inner.m_inoutline_id,
               iol_inner.line,
               iol_inner.m_attributesetinstance_id
        FROM m_inoutline iol_inner
        WHERE iol_inner.edi_desadvline_id = dl.edi_desadvline_id
          AND iol_inner.m_inout_id = p_m_inout_id
        ORDER BY iol_inner.m_inoutline_id
        LIMIT 1
        ) iol ON TRUE
        -- Resolve Order_Line / ORDERS_Line / Order context DIRECTLY from edi_desadvline -> c_orderline
        -- (not via iol). For unshipped desadv lines, iol is NULL but c_orderline still
        -- exists and we must still expose its line number / order header in the JSON
        -- (test scenario "DESADV export includes unshipped order lines in
        -- DesadvLineWithNoPacking" requires Order_Line=20 for the unshipped line).
        -- LATERAL + LIMIT 1 guards against the same 1:N multiplication risk.
             LEFT JOIN LATERAL (
        SELECT ol_inner.line, ol_inner.externalseqno, ol_inner.c_order_id
        FROM c_orderline ol_inner
        WHERE ol_inner.edi_desadvline_id = dl.edi_desadvline_id
        ORDER BY ol_inner.c_orderline_id
        LIMIT 1
        ) ol ON TRUE
             LEFT JOIN c_order o ON o.c_order_id = ol.c_order_id
        -- Junction table for per-shipment-line delivery totals (used for IsDeliveryClosed).
        -- LATERAL + LIMIT 1 prevents row multiplication when one edi_desadvline maps to
        -- multiple m_inoutline records in the same shipment.
             LEFT JOIN LATERAL (
        SELECT diol_inner.desadvlinetotalqtydelivered
        FROM m_inoutline iol_diol
                 JOIN edi_desadvline_inoutline diol_inner
                      ON diol_inner.m_inoutline_id = iol_diol.m_inoutline_id
                          AND diol_inner.edi_desadvline_id = dl.edi_desadvline_id
        WHERE iol_diol.m_inout_id = p_m_inout_id
          AND iol_diol.edi_desadvline_id = dl.edi_desadvline_id
        LIMIT 1
        ) diol ON TRUE
        -- Packing instruction product lookup (preferred BPartner, fall back to wildcard)
             LEFT JOIN LATERAL (
        SELECT gtin, ean_tu
        FROM m_hu_pi_item_product
        WHERE isactive = 'Y'
          AND m_product_id = p.m_product_id
          AND COALESCE(c_bpartner_id, d.c_bpartner_id) = d.c_bpartner_id
        ORDER BY c_bpartner_id NULLS LAST
        LIMIT 1
        ) pip ON TRUE
        -- ASI-aware product data lookup (M_Product_ASI_Data with content-based ASI
        -- subset matching). When iol is NULL (unshipped line) iol.m_attributesetinstance_id
        -- is NULL and only wildcard records (m_attributesetinstance_id IS NULL in
        -- M_Product_ASI_Data) match — that is the documented fallback for unshipped lines.
             LEFT JOIN LATERAL (
        SELECT gtin, ean_cu, ean13_productcode, productno
        FROM m_product_asi_data
        WHERE isactive = 'Y'
          AND m_product_id = p.m_product_id
          AND (c_bpartner_id IS NULL OR c_bpartner_id = d.c_bpartner_id)
          AND IsASIAttributesKeySubset(m_attributesetinstance_id, iol.m_attributesetinstance_id)
        ORDER BY seqno
        LIMIT 1
        ) asi_data ON TRUE
    WHERE dl.edi_desadv_id = p_edi_desadv_id
      AND dl.isactive = 'Y'
      -- Include lines that either have a shipment line in this InOut (shipped but no pack),
      -- OR have no shipment line at all (not shipped — qty delivered = 0, must still appear in DESADV).
      AND (
        EXISTS (SELECT 1
                FROM m_inoutline iol_exist
                WHERE iol_exist.m_inout_id = p_m_inout_id
                  AND iol_exist.edi_desadvline_id = dl.edi_desadvline_id)
            OR NOT EXISTS (SELECT 1
                           FROM m_inoutline iol_any
                                    JOIN m_inout io_any ON io_any.m_inout_id = iol_any.m_inout_id AND io_any.docstatus IN ('CO', 'CL')
                           WHERE iol_any.edi_desadvline_id = dl.edi_desadvline_id)
        )
      -- Exclude lines that have a pack in this shipment (those are handled by get_desadv_packs_json_fn).
      AND NOT EXISTS (SELECT 1
                      FROM edi_desadv_pack_item edpi_check
                               JOIN edi_desadv_pack edp_check ON edp_check.edi_desadv_pack_id = edpi_check.edi_desadv_pack_id
                          AND edp_check.edi_desadv_id = dl.edi_desadv_id
                          AND edp_check.isactive = 'Y'
                               JOIN m_inoutline iol_check ON iol_check.m_inoutline_id = edpi_check.m_inoutline_id
                          AND iol_check.m_inout_id = p_m_inout_id
                      WHERE edpi_check.edi_desadvline_id = dl.edi_desadvline_id
                        AND edpi_check.isactive = 'Y');

    RETURN COALESCE(v_lines_no_pack_json, '[]'::jsonb);
END;
$$
    LANGUAGE plpgsql STABLE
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
                       'Invoice_TotalLines', invoic_v.TotalLines,
                   -- tax
                       'Invoice_TotalVAT', invoic_v.TotalVAT,
                       'Invoice_TotalVATBaseAmt', invoic_v.TotalTaxBaseAmt,
                   -- surcharge
                       'Invoice_SurchargeAmt', invoic_v.SurchargeAmt,
                       'Invoice_TotalLinesWithSurchargeAmt', invoic_v.TotalLinesWithSurchargeAmt,
                       'Invoice_TotalVATWithSurchargeAmt', invoic_v.TotalVatWithSurchargeAmt,
                       'Invoice_GrandTotalWithSurchargeAmt', invoic_v.GrandTotalWithSurchargeAmt,
                       'Partners', edi_119_v.json_data,
                       'PaymentTerms', edi_120_v.json_data,
                       'PaymentDiscounts', edi_140_v.json_data,
                       'Lines', edi_500_v.json_data,
                       'Sums', edi_901_991_v.json_data,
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
                                            'PriceUOM', v.eancom_price_uom,
                                            'Discount_Amt', v.discount,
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
                                   WHERE v.c_invoice_id = invoic_v.c_invoice_id) edi_500_v ON TRUE
         LEFT JOIN (SELECT c_invoice_id,
                           JSON_AGG(JSON_BUILD_OBJECT(
                                            'TotalAmt', TotalAmt,
                                            'Tax_Amt', TaxAmt,
                                            'Tax_BaseAmt', TaxBaseAmt,
                                            'Tax_Percent', Rate,
                                            'Tax_Exempt', IsTaxExempt = 'Y',
                                            'SurchargeAmt', SurchargeAmt,
                                            'Tax_BaseAmtWithSurchargeAmt', TaxBaseAmtWithSurchargeAmt,
                                            'Tax_AmtWithSurchargeAmt', TaxAmtWithSurchargeAmt
                                        ) ORDER BY rate DESC) AS json_data
                    FROM edi_cctop_901_991_v
                    GROUP BY c_invoice_id) edi_901_991_v ON edi_901_991_v.c_invoice_id = invoic_v.c_invoice_id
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
