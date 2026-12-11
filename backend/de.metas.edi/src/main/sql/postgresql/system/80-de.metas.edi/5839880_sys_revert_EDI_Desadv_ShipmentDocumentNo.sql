-- EDI DESADV export: revert the EXP_FormatLine changes of 5839260 + 5839860.
--
-- Decision: the aggregated-DESADV "carry the delivery-note numbers in the DESADV"
-- approach is withdrawn. The DESADV is matched to its INVOIC via the DESADV document number
-- (DESADV DocumentNo <-> INVOIC EDIDesadvDocumentNo), so the individual shipment (delivery note)
-- numbers do not belong in the DESADV export. The clearing center maps from those fields instead.
--
-- Restores the original EXP_Format 540428 ('EDI_Exp_Desadv') state:
--   * delete the added <shipment_documentno> line (EXP_FormatLine 550961, added by 5839260)
--   * repoint the <ShipmentDocumentNo> line (550951) back to M_InOut_Desadv_V.DocumentNo
-- Safe on every branch state: on hotfix/release both migrations were applied (550951 -> 588663),
-- on new_dawn_uat only 5839260 (550951 -> 586492); either way this sets 550951 -> DocumentNo and
-- removes 550961, i.e. the pre-issue state. The 550961 DELETE is a no-op where the row is absent.

DELETE FROM EXP_FormatLine WHERE EXP_FormatLine_ID = 550961;

UPDATE EXP_FormatLine
SET AD_Column_ID = (SELECT c.AD_Column_ID FROM AD_Column c
                    WHERE c.AD_Table_ID = get_table_id('M_InOut_Desadv_V') AND c.ColumnName = 'DocumentNo'),
    Updated = TO_TIMESTAMP('2026-12-11 16:30:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE EXP_FormatLine_ID = 550951;
