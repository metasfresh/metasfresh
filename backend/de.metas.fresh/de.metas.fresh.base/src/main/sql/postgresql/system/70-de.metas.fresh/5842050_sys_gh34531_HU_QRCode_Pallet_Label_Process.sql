-- Run mode: SWING_CLIENT

-- Value: M_HU_QRCode_Pallet_Label
-- 2026-12-22T12:55:00.000Z
DELETE FROM M_HU_Process WHERE AD_Process_ID=585716
;

-- Value: M_HU_QRCode_Pallet_Label
-- LU only, offered as user action
-- 2026-12-22T12:55:01.000Z
INSERT INTO M_HU_Process (AD_Client_ID,AD_Org_ID,AD_Process_ID,Created,CreatedBy,IsActive,IsApplyToCUs,IsApplyToLUs,IsApplyToTopLevelHUsOnly,IsApplyToTUs,IsProvideAsUserAction,M_HU_Process_ID,Updated,UpdatedBy) VALUES (1000000,0,585716,TO_TIMESTAMP('2026-12-22 12:55:01.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'Y','N','Y','N','N','Y',584204,TO_TIMESTAMP('2026-12-22 12:55:01.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- Deactivate the generic link to M_HU (if any): it starts the report for every selected HU, without checking the HU type
-- 2026-12-22T12:55:02.000Z
UPDATE AD_Table_Process SET IsActive='N',Updated=TO_TIMESTAMP('2026-12-22 12:55:02.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Process_ID=585716 AND AD_Table_ID=(SELECT AD_Table_ID FROM AD_Table WHERE TableName='M_HU')
;


