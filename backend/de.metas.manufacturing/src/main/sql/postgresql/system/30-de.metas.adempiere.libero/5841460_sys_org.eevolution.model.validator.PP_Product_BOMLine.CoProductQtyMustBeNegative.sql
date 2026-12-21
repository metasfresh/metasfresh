-- Message: org.eevolution.model.validator.PP_Product_BOMLine.CoProductQtyMustBeNegative
-- Refusal text of PP_Product_BOMLine when a co-product line has a quantity of zero or more.
-- Base text is German; en_US carries the English text.

-- Value: org.eevolution.model.validator.PP_Product_BOMLine.CoProductQtyMustBeNegative
-- 2026-12-21T08:33:50.000Z
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value) VALUES (0,546086 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-21 08:33:50','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Die Rework-Menge muss negativ sein, zum Beispiel -20','E',TO_TIMESTAMP('2026-12-21 08:33:50','YYYY-MM-DD HH24:MI:SS'),100,'org.eevolution.model.validator.PP_Product_BOMLine.CoProductQtyMustBeNegative')
;

INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID, MsgText,MsgTip, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Message_ID, t.MsgText,t.MsgTip, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Message t WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Message_ID=546086 AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET MsgText='Rework quantity must be negative, for example -20',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-21 08:33:52','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546086
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-21 08:33:53','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546086
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-21 08:33:54','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546086
;

UPDATE AD_Message SET ErrorCode='CO_PRODUCT_QTY_MUST_BE_NEGATIVE',Updated=TO_TIMESTAMP('2026-12-21 08:33:55','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Message_ID=546086
;
