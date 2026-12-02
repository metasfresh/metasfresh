-- Mobile UI picking: optionally limit a pick to what the scanned HU holds, instead of making up the missing qty by a virtual inventory.
-- 1. AD_Message for the backend refusal; {0} = the qty the HU holds
-- 2. AD_SysConfig de.metas.handlingunits.picking.job.BlockPickingAboveHUQty, seeded with 'N' (= off). A customer switches it on with set_sysconfig_value.

-- Value: de.metas.handlingunits.picking.job.PICK_QTY_EXCEEDS_HU_QTY_ERROR_MSG
-- 2026-12-02 12:00
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,ErrorCode,Updated,UpdatedBy,Value)
VALUES (0,546042 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-02 12:00','YYYY-MM-DD HH24:MI'),100,'D','Y','Es kann nicht mehr kommissioniert werden, als die gescannte HU enthält ({0}).','E','PICK_QTY_EXCEEDS_HU_QTY',TO_TIMESTAMP('2026-12-02 12:00','YYYY-MM-DD HH24:MI'),100,'de.metas.handlingunits.picking.job.PICK_QTY_EXCEEDS_HU_QTY_ERROR_MSG')
;
INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID,MsgText,MsgTip,IsTranslated,AD_Client_ID,AD_Org_ID,Created,CreatedBy,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language,t.AD_Message_ID,t.MsgText,t.MsgTip,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.CreatedBy,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Message_ID=546042
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;
UPDATE AD_Message_Trl SET IsTranslated='Y',MsgText='Cannot pick more than the scanned HU contains ({0}).',Updated=TO_TIMESTAMP('2026-12-02 12:00','YYYY-MM-DD HH24:MI'),UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Message_ID=546042
;
UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-02 12:00','YYYY-MM-DD HH24:MI'),UpdatedBy=100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID=546042
;

-- SysConfig: limit a mobile pick to the qty of the scanned HU; off by default
-- 2026-12-02 12:00
INSERT INTO AD_SysConfig (AD_Client_ID,AD_Org_ID,AD_SysConfig_ID,ConfigurationLevel,Created,CreatedBy,Description,EntityType,IsActive,Name,Updated,UpdatedBy,Value)
SELECT 0,0,541869 /*From ID Server*/,'S',TO_TIMESTAMP('2026-12-02 12:00','YYYY-MM-DD HH24:MI'),100,'Y = when a mobile pick takes CUs out of the scanned HU, the backend refuses a qty above what the HU holds, and in CU picking the app proposes and allows at most the HU qty after a plain HU scan. N = a missing qty is made up by a virtual inventory (M_Inventory+).','de.metas.handlingunits','Y','de.metas.handlingunits.picking.job.BlockPickingAboveHUQty',TO_TIMESTAMP('2026-12-02 12:00','YYYY-MM-DD HH24:MI'),100,'N'
WHERE NOT EXISTS (SELECT 1 FROM AD_SysConfig WHERE Name='de.metas.handlingunits.picking.job.BlockPickingAboveHUQty')
;
