-- Message: de.metas.manufacturing.NothingLeftToIssue
-- Shown in the mobile UI when an HU is scanned for a BOM line whose quantity is already issued completely.
-- Base text is German; en_US carries the English text.

INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value) VALUES (0,546114 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-22 16:25:01','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Für {0} ist nichts mehr zuzuteilen','E',TO_TIMESTAMP('2026-12-22 16:25:01','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.manufacturing.NothingLeftToIssue')
;

INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID, MsgText,MsgTip, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Message_ID, t.MsgText,t.MsgTip, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Message t WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Message_ID=546114 AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET MsgText='Nothing left to issue for {0}',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-22 16:25:02','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546114
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-22 16:25:03','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546114
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-22 16:25:04','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546114
;

UPDATE AD_Message SET ErrorCode='NOTHING_LEFT_TO_ISSUE',Updated=TO_TIMESTAMP('2026-12-22 16:25:05','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Message_ID=546114
;
