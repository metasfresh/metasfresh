-- Source DDL: backend/de.metas.edi/src/main/sql/postgresql/ddl/views/edi_invoic_json_allowancecharge_v.sql
--
-- INVOIC JSON: the bonus and surcharge lines of an invoice (new view).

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
