-- Message: org.eevolution.model.validator.PP_Product_BOMLine.IssueMethodNotAllowedForComponentType
-- 2026-12-16T10:10:00.000Z
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value) VALUES (0,546073 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-16 10:10:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','„{0}“ ist bei einer Position der Art „{1}“ nicht möglich. „{2}“ gilt nur für Neben- und Co-Produkte, „{3}“ nur für alle anderen Positionen. Bitte wählen Sie eine andere Zuteil Methode.','E',TO_TIMESTAMP('2026-12-16 10:10:00','YYYY-MM-DD HH24:MI:SS'),100,'org.eevolution.model.validator.PP_Product_BOMLine.IssueMethodNotAllowedForComponentType')
;

-- 2026-12-16T10:10:01.000Z
UPDATE AD_Message SET ErrorCode='ISSUE_METHOD_NOT_ALLOWED_FOR_COMP_TYPE',Updated=TO_TIMESTAMP('2026-12-16 10:10:01','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Message_ID=546073
;

-- 2026-12-16T10:10:02.000Z
INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID,MsgText,MsgTip,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language,t.AD_Message_ID,t.MsgText,t.MsgTip,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Message t WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Message_ID=546073 AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

-- 2026-12-16T10:10:03.000Z
UPDATE AD_Message_Trl SET MsgText='“{0}” is not possible on a line of type “{1}”. “{2}” is only for by-products and co-products, “{3}” only for all other lines. Please pick another issue method.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-16 10:10:03','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546073
;

-- 2026-12-16T10:10:04.000Z
UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-16 10:10:04','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546073
;

-- 2026-12-16T10:10:05.000Z
UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-16 10:10:05','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546073
;

