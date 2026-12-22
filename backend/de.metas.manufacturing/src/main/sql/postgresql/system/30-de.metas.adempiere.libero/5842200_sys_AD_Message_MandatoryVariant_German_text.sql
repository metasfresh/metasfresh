-- Message: MandatoryVariant (AD_Message_ID=542060), shown when a BOM line of component type Variant would be left without a variant group.
-- German in the base row, the English text stays as the en_US translation.

UPDATE AD_Message SET MsgText='Eine Position der Art „Variant“ braucht eine Varianten Gruppe. Bitte wählen Sie eine Varianten Gruppe.',Updated=TO_TIMESTAMP('2026-12-22 18:20:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Message_ID=542060
;

UPDATE AD_Message_Trl SET MsgText='Eine Position der Art „Variant“ braucht eine Varianten Gruppe. Bitte wählen Sie eine Varianten Gruppe.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-22 18:20:01','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=542060
;

UPDATE AD_Message_Trl SET MsgText='Eine Position der Art „Variant“ braucht eine Varianten Gruppe. Bitte wählen Sie eine Varianten Gruppe.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-22 18:20:02','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=542060
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-22 18:20:03','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=542060
;
