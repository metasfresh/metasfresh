-- Reference: IssueMethod (AD_Reference_ID=53226), value 9 "Issue only for what was received": German name and description.
-- German in the base row, the English text stays as the en_US translation. Wording follows "Empfang wie zugeteilt" of the same list
-- and "Nur Entnommenes zuteilen" (PP_Activity_Type IssueOnlyWhatWasReceived).

UPDATE AD_Ref_List SET Name='Nur Empfangenes zuteilen',Description='Es wird nur so viel zugeteilt, wie für die empfangene Menge benötigt wird.',Updated=TO_TIMESTAMP('2026-12-22 18:10:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Ref_List_ID=540824
;

UPDATE AD_Ref_List_Trl SET Name='Nur Empfangenes zuteilen',Description='Es wird nur so viel zugeteilt, wie für die empfangene Menge benötigt wird.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-22 18:10:01','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Ref_List_ID=540824
;

UPDATE AD_Ref_List_Trl SET Name='Nur Empfangenes zuteilen',Description='Es wird nur so viel zugeteilt, wie für die empfangene Menge benötigt wird.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-22 18:10:02','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Ref_List_ID=540824
;

UPDATE AD_Ref_List_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-22 18:10:03','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Ref_List_ID=540824
;
