-- Source DDL: backend/de.metas.edi/src/main/sql/postgresql/ddl/views/desadv_json/M_InOut_Export_EDI_DESADV_JSON_V.sql
--
-- DESADV JSON 0.3: header Order_POReference + Order_IsPOReferenceBuyerOrderNo derived from the emitted lines;
-- the packings / lines-without-packing arrays are computed once and reused.

DROP VIEW IF EXISTS M_InOut_Export_EDI_DESADV_JSON_V$new;

CREATE OR REPLACE VIEW M_InOut_Export_EDI_DESADV_JSON_V$new AS
SELECT io.m_inout_id,
       -- Top-level column so PostgREST can filter by (m_inout_id, edi_desadv_id).
       -- A consolidated shipment links to N DESADVs via edi_desadv_m_inout; view emits N rows.
       d.edi_desadv_id AS edi_desadv_id,
       JSON_BUILD_OBJECT('metasfresh_DESADV', JSONB_BUILD_OBJECT(
               'Version', '0.3',
               -- EdiDesadvRecipientGLN resolved from C_BPartner_EDI_Setting via LATERAL:
               -- lowest SeqNo (then lowest ID) among active rows matching the doc's partner+location
               -- (exact-location OR partner-default), mirroring Java EDIBPartnerConfigMap.resolve.
               'TechnicalRecipientGLN', edi_setting.edidesadvrecipientgln,
               'TechnicalSenderGLN', (SELECT REGEXP_REPLACE(sl.gln::text, '\s+$'::text, ''::text)
                                      FROM c_bpartner_location sl
                                      WHERE sl.c_bpartner_id = org.org_bpartner_id
                                        AND sl.isremitto = 'Y'
                                        AND sl.gln IS NOT NULL
                                        AND sl.gln <> ''
                                        AND sl.isactive = 'Y'
                                      ORDER BY sl.c_bpartner_location_id
                                      LIMIT 1),
               'Parties', JSONB_BUILD_OBJECT(
                       'Supplier', COALESCE(bp_supplier.bpartner_json, '{}'::jsonb),
                       'Supplier_Location', COALESCE(bpl_supplier.bpartner_location_json, '{}'::jsonb),
                       'Buyer', COALESCE(bp_buyer.bpartner_json, '{}'::jsonb),
                       'Buyer_Location', COALESCE(bpl_buyer.bpartner_location_json, '{}'::jsonb),
                       'Invoicee', COALESCE(bp_bill.bpartner_json, '{}'::jsonb),
                       'Invoicee_Location', COALESCE(bpl_bill.bpartner_location_json, '{}'::jsonb),
                       'DeliveryParty', COALESCE(bp_handover.bpartner_json, '{}'::jsonb),
                       'DeliveryParty_Location', COALESCE(bpl_handover.bpartner_location_json, '{}'::jsonb),
                       'UltimateConsignee', COALESCE(bp_dropship.bpartner_json, '{}'::jsonb),
                       'UltimateConsignee_Location', COALESCE(bpl_dropship.bpartner_location_json, '{}'::jsonb)
               ),
               'DateOrdered', d.dateordered,
               'ShipmentDocumentNo', io.documentno,
               'EDI_Desadv_ID', d.edi_desadv_id,
                -- copied from the earlier migration DESADV_JSON_MovementDate_from_EDI_Desadv (prefix 5805740)
               -- MovementDate carries the promised delivery date: EDI_Desadv.MovementDate is set from
               -- C_Order.DatePromised at DESADV creation (DesadvBL.retrieveOrCreateDesadv). This matches the
               -- legacy CCTOP XML export (M_InOut_Desadv_V) and is per-DESADV (correct for consolidated
               -- shipments), unlike io.movementdate which is the single shipment-wide goods-movement date.
               'MovementDate', d.movementdate,
               -- Header order reference + flag are derived from the emitted line JSON, so header and lines cannot disagree:
               -- the one common non-empty line reference; null if the lines carry two or more; else the DESADV's / shipment's reference.
               'Order_POReference', CASE
                                        WHEN line_refs.ref_count = 1 THEN line_refs.ref
                                        WHEN line_refs.ref_count > 1 THEN NULL
                                        ELSE COALESCE(d.poreference, io.poreference)
                                    END,
               -- true iff there is one common line reference and every line with an order that carries it has the flag true
               'Order_IsPOReferenceBuyerOrderNo', (line_refs.ref_count = 1 AND COALESCE(line_refs.all_flags_true, FALSE)),
               'Packings', fn.packs,
               'Currency', COALESCE(curr.currency_json, '{}'::jsonb),
               'InvoicableQtyBasedOn', (SELECT edl_ib.invoicableqtybasedon
                                FROM edi_desadvline edl_ib
                                WHERE edl_ib.edi_desadv_id = d.edi_desadv_id
                                  AND edl_ib.isactive = 'Y'
                                ORDER BY edl_ib.line
                                LIMIT 1),
               'DeliveryViaRule', COALESCE(d.deliveryviarule, io.deliveryviarule),
               'DesadvLineWithNoPacking', fn.nopack,
               'M_InOut_ID', io.m_inout_id,
               'DatePromised', o.datepromised)
       ) as embedded_json
                         FROM m_inout io
                         LEFT JOIN c_order o ON io.c_order_id = o.c_order_id
                         -- Enumerate DESADVs via edi_desadv_m_inout junction.
                         -- View emits one row per (m_inout_id, edi_desadv_id) pair.
                         JOIN edi_desadv_m_inout link
                              ON link.m_inout_id = io.m_inout_id AND link.isactive = 'Y'
                         JOIN edi_desadv d
                              ON d.edi_desadv_id = link.edi_desadv_id
                         -- EDI setting: LATERAL picks the single active row with lowest SeqNo (then lowest ID)
                         -- among rows matching partner+location exactly OR partner-default (location IS NULL).
                         LEFT JOIN LATERAL (
                             SELECT s.*
                             FROM c_bpartner_edi_setting s
                             WHERE s.c_bpartner_id = d.c_bpartner_id
                               AND (s.c_bpartner_location_id = d.c_bpartner_location_id OR s.c_bpartner_location_id IS NULL)
                               AND s.isactive = 'Y'
                             ORDER BY s.seqno, s.c_bpartner_edi_setting_id
                             LIMIT 1
                         ) edi_setting ON TRUE
                         -- Packings and lines without packing, computed once; the same arrays are emitted below
                         LEFT JOIN LATERAL (
                             SELECT "de.metas.edi".get_desadv_packs_json_fn(d.edi_desadv_id, io.m_inout_id)         AS packs,
                                    "de.metas.edi".get_desadv_lines_no_pack_json_fn(d.edi_desadv_id, io.m_inout_id) AS nopack
                         ) fn ON TRUE
                         -- order references of all emitted lines: packs[*].LineItems[*].DesadvLine and nopack[*].DesadvLine
                         LEFT JOIN LATERAL (
                             SELECT COUNT(DISTINCT NULLIF(l.line ->> 'Order_POReference', ''))                      AS ref_count,
                                    MIN(NULLIF(l.line ->> 'Order_POReference', ''))                                 AS ref,
                                    BOOL_AND((l.line ->> 'Order_IsPOReferenceBuyerOrderNo')::boolean)
                                    FILTER (WHERE l.line ->> 'OrderDocumentNo' IS NOT NULL
                                                  AND NULLIF(l.line ->> 'Order_POReference', '') IS NOT NULL)       AS all_flags_true
                             FROM (SELECT li -> 'DesadvLine' AS line
                                   FROM JSONB_ARRAY_ELEMENTS(fn.packs) pack,
                                        JSONB_ARRAY_ELEMENTS(pack -> 'LineItems') li
                                   UNION ALL
                                   SELECT np -> 'DesadvLine' AS line
                                   FROM JSONB_ARRAY_ELEMENTS(fn.nopack) np) l
                         ) line_refs ON TRUE
    -- Joins for other lookup objects
                         LEFT JOIN "de.metas.edi".edi_currency_object_v curr ON curr.c_currency_id = d.c_currency_id
                         LEFT JOIN "de.metas.edi".edi_bpartner_object_v bp_buyer ON bp_buyer.c_bpartner_id = d.c_bpartner_id
                         LEFT JOIN "de.metas.edi".edi_bpartner_location_object_v bpl_buyer ON bpl_buyer.c_bpartner_location_id = d.c_bpartner_location_id
                         LEFT JOIN c_bpartner_location bpl_bill_table ON bpl_bill_table.c_bpartner_location_id = d.bill_location_id -- helper, bc desadv has no direct invoicee
                         LEFT JOIN "de.metas.edi".edi_bpartner_object_v bp_bill ON bp_bill.c_bpartner_id = bpl_bill_table.c_bpartner_id
                         LEFT JOIN "de.metas.edi".edi_bpartner_location_object_v bpl_bill ON bpl_bill.c_bpartner_location_id = d.bill_location_id
                         LEFT JOIN "de.metas.edi".edi_bpartner_object_v bp_handover ON bp_handover.c_bpartner_id = d.handover_partner_id
                         LEFT JOIN "de.metas.edi".edi_bpartner_location_object_v bpl_handover ON bpl_handover.c_bpartner_location_id = d.handover_location_id
                         LEFT JOIN "de.metas.edi".edi_bpartner_object_v bp_dropship ON bp_dropship.c_bpartner_id = d.dropship_bpartner_id
                         LEFT JOIN "de.metas.edi".edi_bpartner_location_object_v bpl_dropship ON bpl_dropship.c_bpartner_location_id = d.dropship_location_id
    -- Joins for the supplier. Note that we not output the m_inout.m_warehouse's partner, because the WH might be owned by a third party
                         LEFT JOIN ad_orginfo org ON org.ad_org_id = io.ad_org_id
                         JOIN "de.metas.edi".edi_bpartner_object_v bp_supplier ON bp_supplier.c_bpartner_id = org.org_bpartner_id
                         JOIN "de.metas.edi".edi_bpartner_location_object_v bpl_supplier ON bpl_supplier.c_bpartner_location_id = org.orgbp_location_id

                         WHERE io.isactive = 'Y'
  AND io.docstatus IN ('CO', 'CL')
;

SELECT db_alter_view(
    'M_InOut_Export_EDI_DESADV_JSON_V',
    (SELECT view_definition
     FROM information_schema.views
     WHERE lower(views.table_name) = lower('M_InOut_Export_EDI_DESADV_JSON_V$new'))
);

DROP VIEW IF EXISTS M_InOut_Export_EDI_DESADV_JSON_V$new;
