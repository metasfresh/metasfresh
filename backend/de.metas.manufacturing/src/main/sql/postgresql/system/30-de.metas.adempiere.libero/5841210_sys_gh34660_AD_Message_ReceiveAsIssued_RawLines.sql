-- Message: de.metas.material.planning.pporder.ReceiveAsIssuedService.NoUOMConversion
-- 2026-12-17T18:00:00.000Z
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value) VALUES (0,546074 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-17 18:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','„Empfang wie zugeteilt“ für „{3}“ ist nicht möglich: Für den Rohstoff „{0}“ (Einheit {1}) gibt es keine Umrechnung nach {2}. Bitte beim Produkt die Umrechnung anlegen oder auf beiden Positionen dieselbe Einheit verwenden.','E',TO_TIMESTAMP('2026-12-17 18:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.material.planning.pporder.ReceiveAsIssuedService.NoUOMConversion')
;

-- 2026-12-17T18:00:00.000Z
UPDATE AD_Message SET ErrorCode='RECEIVE_AS_ISSUED_NO_UOM_CONVERSION',Updated=TO_TIMESTAMP('2026-12-17 18:00:01','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Message_ID=546074
;

-- 2026-12-17T18:00:00.000Z
INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID,MsgText,MsgTip,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language,t.AD_Message_ID,t.MsgText,t.MsgTip,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Message t WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Message_ID=546074 AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

-- 2026-12-17T18:00:00.000Z
UPDATE AD_Message_Trl SET MsgText='“Receive as issued” for “{3}” is not possible: there is no unit conversion for the raw material “{0}” (unit {1}) to {2}. Please add the conversion to the product or use the same unit on both lines.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-17 18:00:03','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546074
;

-- 2026-12-17T18:00:00.000Z
UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-17 18:00:04','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546074
;

-- 2026-12-17T18:00:00.000Z
UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-17 18:00:04','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546074
;

-- Message: de.metas.material.planning.pporder.ReceiveAsIssuedService.NoRawQtyPerFinishedGood
-- 2026-12-17T18:00:00.000Z
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value) VALUES (0,546075 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-17 18:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','„Empfang wie zugeteilt“ für „{0}“ ist nicht möglich: Die Rohstoff-Positionen (Komponenten) der Stückliste haben keine Menge je Fertigprodukt, daher lässt sich keine Menge berechnen. Bitte die Menge der Komponenten in der Stückliste eintragen.','E',TO_TIMESTAMP('2026-12-17 18:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.material.planning.pporder.ReceiveAsIssuedService.NoRawQtyPerFinishedGood')
;

-- 2026-12-17T18:00:00.000Z
UPDATE AD_Message SET ErrorCode='RECEIVE_AS_ISSUED_NO_RAW_QTY',Updated=TO_TIMESTAMP('2026-12-17 18:00:01','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Message_ID=546075
;

-- 2026-12-17T18:00:00.000Z
INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID,MsgText,MsgTip,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language,t.AD_Message_ID,t.MsgText,t.MsgTip,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Message t WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Message_ID=546075 AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

-- 2026-12-17T18:00:00.000Z
UPDATE AD_Message_Trl SET MsgText='“Receive as issued” for “{0}” is not possible: the raw material (component) lines of the BOM have no quantity per finished good, so no quantity can be calculated. Please enter the quantity of the components in the BOM.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-17 18:00:03','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546075
;

-- 2026-12-17T18:00:00.000Z
UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-17 18:00:04','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546075
;

-- 2026-12-17T18:00:00.000Z
UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-17 18:00:04','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546075
;
