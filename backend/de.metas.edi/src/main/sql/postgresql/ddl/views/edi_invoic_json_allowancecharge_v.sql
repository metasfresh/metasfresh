/*
 * #%L
 * de.metas.edi
 * %%
 * Copyright (C) 2026 metas GmbH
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

-- View: public.edi_invoic_json_allowancecharge_v
-- The bonus and surcharge lines of the INVOIC JSON: the rows of edi_invoic_json_line_v whose order line is a compensation line.
-- Read by c_invoice_export_edi_invoic_json_v for the header list AllowancesAndCharges and the totals that exclude these lines.
-- Has dependents: c_invoice_export_edi_invoic_json_v (the INVOIC JSON): change it only via db_alter_view in a new migration script.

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
