-- Window Rechnung (167), tab Rechnung (263):
-- show "EDI Status" and "EDI Fehlermeldung" in the normal view (group "dates", below "Exportstatus") instead of only in advanced edit.

-- UI Element: Rechnung(167,D) -> Rechnung(263,D) -> main -> 20 -> dates.EDI Status
UPDATE AD_UI_Element SET AD_UI_ElementGroup_ID=540027, SeqNo=37, IsAdvancedField='N',Updated=TO_TIMESTAMP('2026-12-15 09:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_UI_Element_ID=547015
;

-- UI Element: Rechnung(167,D) -> Rechnung(263,D) -> main -> 20 -> dates.EDI Fehlermeldung
UPDATE AD_UI_Element SET AD_UI_ElementGroup_ID=540027, SeqNo=38, IsAdvancedField='N',Updated=TO_TIMESTAMP('2026-12-15 09:00:01','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_UI_Element_ID=547016
;

-- Field: Rechnung(167,D) -> Rechnung(263,D) -> EDI Status
-- show only on completed/closed invoices that take part in EDI (not "Nicht senden")
UPDATE AD_Field SET DisplayLogic='@EDI_ExportStatus/''N''@!''N'' & (@DocStatus/''X''@=''CO'' | @DocStatus/''X''@=''CL'')',Updated=TO_TIMESTAMP('2026-12-15 09:00:02','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Field_ID=551554
;
