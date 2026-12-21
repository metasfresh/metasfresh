-- AD_Message for the refusal of a pick above the qty the pick-from HU holds; {0} = the qty the HU holds, {1} = the requested qty, {2} = product (value_name), {3} = the HU's M_HU.Value

-- Value: de.metas.handlingunits.picking.job.PICK_QTY_EXCEEDS_HU_QTY_ERROR_MSG
-- 2026-12-02 12:00
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,ErrorCode,Updated,UpdatedBy,Value)
VALUES (0,546042 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-02 12:00:01','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Von Produkt {2} können nicht {1} aus HU {3} kommissioniert werden, sie enthält nur {0}.','E','PICK_QTY_EXCEEDS_HU_QTY',TO_TIMESTAMP('2026-12-02 12:00:01','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.handlingunits.picking.job.PICK_QTY_EXCEEDS_HU_QTY_ERROR_MSG')
;
INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID,MsgText,MsgTip,IsTranslated,AD_Client_ID,AD_Org_ID,Created,CreatedBy,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language,t.AD_Message_ID,t.MsgText,t.MsgTip,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.CreatedBy,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Message_ID=546042
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;
UPDATE AD_Message_Trl SET IsTranslated='Y',MsgText='Cannot pick {1} of product {2} from HU {3}: it contains only {0}.',Updated=TO_TIMESTAMP('2026-12-02 12:00:02','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Message_ID=546042
;
UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-02 12:00:03','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID=546042
;
