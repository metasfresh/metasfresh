-- EDI DESADV export, follow-up fix to 5839260: the <ShipmentDocumentNo> element is still EMPTY on the
-- aggregated DESADV (OneDesadvPerShipment=N, master record = EDI_Desadv), while <shipment_documentno>
-- correctly carries the comma-joined shipment (delivery note) numbers.
--
-- Root cause: 5839260 Change 1 repointed the <ShipmentDocumentNo> line (EXP_FormatLine 550951, active
-- EXP_Format 540428 'EDI_Exp_Desadv') to EDI_Desadv.ShipmentDocumentNo (AD_Column 586492). That column
-- is a virtual (ColumnSQL) column that is NOT included in the generated EDI_Desadv model (no
-- COLUMNNAME_ShipmentDocumentNo in I_EDI_Desadv), so ExportHelper's masterPO.get_Value("ShipmentDocumentNo")
-- returns null on the EDI_Desadv master record and the element is dropped (a null, non-mandatory line is
-- not emitted). The sibling <shipment_documentno> line (550961) points to EDI_Desadv.Shipment_DocumentNo
-- (AD_Column 588663), which IS in the generated model (COLUMNNAME_Shipment_DocumentNo) and holds the same
-- string_agg(M_InOut.DocumentNo) value. That asymmetry is why only <shipment_documentno> appeared.
--
-- Fix: repoint 550951 to EDI_Desadv.Shipment_DocumentNo (588663), the same resolvable, model-included
-- column the working line already uses. The element NAME stays 'ShipmentDocumentNo' (EXP_FormatLine.Value
-- is untouched), so both <ShipmentDocumentNo> and <shipment_documentno> (two element-name variants
-- that different clearing centers read) now carry the comma-joined delivery note numbers.

UPDATE EXP_FormatLine
SET AD_Column_ID = (SELECT c.AD_Column_ID FROM AD_Column c
                    WHERE c.AD_Table_ID = get_table_id('EDI_Desadv') AND c.ColumnName = 'Shipment_DocumentNo'),
    Updated = now(), UpdatedBy = 100
WHERE EXP_FormatLine_ID = 550951
;

-- Verify: both desadv shipment lines on 540428 now resolve to the model-included column.
-- SELECT fl.EXP_FormatLine_ID, fl.Value AS xml_element, c.ColumnName AS source_column
-- FROM EXP_FormatLine fl JOIN AD_Column c ON c.AD_Column_ID = fl.AD_Column_ID
-- WHERE fl.EXP_Format_ID = 540428 AND fl.Value ILIKE '%shipment%documentno%';
-- expect: 550951 / ShipmentDocumentNo -> Shipment_DocumentNo ; 550961 / shipment_documentno -> Shipment_DocumentNo

-- Revert (restore 5839260's mapping):
-- UPDATE EXP_FormatLine SET AD_Column_ID = (SELECT c.AD_Column_ID FROM AD_Column c
--   WHERE c.AD_Table_ID = get_table_id('EDI_Desadv') AND c.ColumnName = 'ShipmentDocumentNo')
--   WHERE EXP_FormatLine_ID = 550951;
