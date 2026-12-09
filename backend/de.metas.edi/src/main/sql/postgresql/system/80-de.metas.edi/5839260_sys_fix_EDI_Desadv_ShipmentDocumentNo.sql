-- EDI DESADV export: the active export format (EXP_Format EXP_M_InOut_Desadv_V, id 540428, value 'EDI_Exp_Desadv')
-- maps its ShipmentDocumentNo line (EXP_FormatLine 550951) to the plain DocumentNo column. For an aggregated
-- DESADV (OneDesadvPerShipment=N -> EDI_DESADVExport, master record = EDI_Desadv) ExportHelper reads
-- masterPO.get_Value("DocumentNo"), which is the DESADV document number -- not the shipment (delivery note)
-- number. The format also emits no <shipment_documentno> element, which some clearing centers read instead of
-- <ShipmentDocumentNo>.
--
-- Fix (restores the behaviour of the retired aggregated format EDI_Exp_Desadv id 540405): map both elements to
-- the EDI_Desadv string_agg virtual columns, so <ShipmentDocumentNo> and <shipment_documentno> both carry the
-- comma-joined shipment (delivery note) numbers.
--
-- EXP_FormatLine 550961 /*From ID Server*/ (idserver.metas.de, 2026-12-08).

-- Change 1: repoint 540428's ShipmentDocumentNo line to EDI_Desadv.ShipmentDocumentNo (string_agg(M_InOut.documentno)).
UPDATE EXP_FormatLine
SET AD_Column_ID = (SELECT c.AD_Column_ID FROM AD_Column c
                    WHERE c.AD_Table_ID = get_table_id('EDI_Desadv') AND c.ColumnName = 'ShipmentDocumentNo'),
    Updated = now(), UpdatedBy = 100
WHERE EXP_FormatLine_ID = 550951
;

-- Change 2: add the <shipment_documentno> element to 540428, mapped to EDI_Desadv.Shipment_DocumentNo
-- (string_agg(io.DocumentNo)). Cloned from line 550951 so Type/EntityType/etc. match this format.
INSERT INTO EXP_FormatLine
  (EXP_FormatLine_ID, AD_Client_ID, AD_Org_ID, EXP_Format_ID, AD_Column_ID,
   Name, Value, Type, Position, IsActive, IsMandatory, IsPartUniqueIndex, EntityType,
   Created, CreatedBy, Updated, UpdatedBy)
SELECT 550961 /*From ID Server*/, fl.AD_Client_ID, fl.AD_Org_ID, fl.EXP_Format_ID,
       (SELECT c.AD_Column_ID FROM AD_Column c
        WHERE c.AD_Table_ID = get_table_id('EDI_Desadv') AND c.ColumnName = 'Shipment_DocumentNo'),
       'shipment_documentno', 'shipment_documentno', fl.Type, 116, 'Y', fl.IsMandatory,
       COALESCE(fl.IsPartUniqueIndex,'N'), fl.EntityType,
       now(), 100, now(), 100
FROM EXP_FormatLine fl
WHERE fl.EXP_FormatLine_ID = 550951
  AND NOT EXISTS (SELECT 1 FROM EXP_FormatLine x WHERE x.EXP_FormatLine_ID = 550961)
;

-- Verify: both lines on 540428 now map to the EDI_Desadv string_agg columns.
-- SELECT fl.EXP_FormatLine_ID, fl.Value, c.ColumnName, c.ColumnSQL
-- FROM EXP_FormatLine fl JOIN AD_Column c ON c.AD_Column_ID=fl.AD_Column_ID
-- WHERE fl.EXP_Format_ID=540428 AND fl.Value ILIKE '%shipment%documentno%';

-- Revert:
-- DELETE FROM EXP_FormatLine WHERE EXP_FormatLine_ID=550961;
-- UPDATE EXP_FormatLine SET AD_Column_ID=(SELECT c.AD_Column_ID FROM AD_Column c
--   WHERE c.AD_Table_ID=get_table_id('M_InOut_Desadv_V') AND c.ColumnName='DocumentNo')
--   WHERE EXP_FormatLine_ID=550951;
