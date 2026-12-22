-- Reference: IssueMethod (AD_Reference_ID=53226), new value R "Receive as issued"
-- 2026-12-16T10:00:00.000Z
INSERT INTO AD_Ref_List (AD_Client_ID,AD_Org_ID,AD_Ref_List_ID,AD_Reference_ID,Created,CreatedBy,Description,EntityType,IsActive,Name,Updated,UpdatedBy,Value,ValueName) VALUES (0,0,544420 /*From ID Server*/,53226,TO_TIMESTAMP('2026-12-16 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'Neben- oder Co-Produkt wird bei jeder Zuteilung im Verhältnis zur zugeteilten Menge empfangen.','EE01','Y','Empfang wie zugeteilt',TO_TIMESTAMP('2026-12-16 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'R','ReceiveAsIssued')
;

-- 2026-12-16T10:00:01.000Z
INSERT INTO AD_Ref_List_Trl (AD_Language,AD_Ref_List_ID,Description,Name,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language,t.AD_Ref_List_ID,t.Description,t.Name,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Ref_List t WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Ref_List_ID=544420 AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Ref_List_ID=t.AD_Ref_List_ID)
;

-- 2026-12-16T10:00:02.000Z
UPDATE AD_Ref_List_Trl SET IsTranslated='Y',Name='Receive as issued',Description='The co-/by-product is received at each issue, in proportion to the issued quantity.',Updated=TO_TIMESTAMP('2026-12-16 10:00:02','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Ref_List_ID=544420
;

-- 2026-12-16T10:00:03.000Z
UPDATE AD_Ref_List_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-16 10:00:03','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Ref_List_ID=544420
;

-- 2026-12-16T10:00:04.000Z
UPDATE AD_Ref_List_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-16 10:00:04','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Ref_List_ID=544420
;
