-- Connect-Transport (CT): copy rules (AC32). Columns whose value must NOT follow a copied record get CloningStrategy 'SK' (Skip): they are
-- machine-set state of the CT interface (place id, enable flag, final-sent stamp, schedule flags, planning status fields), not master data.
-- All other CT columns keep the default CloningStrategy (Auto => direct copy): BP location driver note / allowed / tour type, C_BPartner.IsCT_PriceInItemText,
-- order tour-type override, shipper cut-off / start / delay / retry / deadline / agreement text; the child tables CT_DepotTimeWindow and CT_BPartner_DeliveryDay
-- follow their parent. CT_Tour is not copyable (Task 4). Idempotent: columns already 'SK' (M_Warehouse.CT_PlaceId, M_Shipper.IsCT_Enabled, schedule flags) are re-set.
-- No new AD rows, hence no AD_* IDs besides the file prefix:
--   AD_MigrationScript 5838840 (file prefix, from the central ID server)

UPDATE AD_Column SET CloningStrategy = 'SK', Updated = TO_TIMESTAMP('2026-12-07 12:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Table_ID = (SELECT AD_Table_ID FROM AD_Table WHERE TableName = 'M_Warehouse') AND ColumnName IN ('CT_PlaceId');

UPDATE AD_Column SET CloningStrategy = 'SK', Updated = TO_TIMESTAMP('2026-12-07 12:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Table_ID = (SELECT AD_Table_ID FROM AD_Table WHERE TableName = 'M_Shipper') AND ColumnName IN ('IsCT_Enabled');

UPDATE AD_Column SET CloningStrategy = 'SK', Updated = TO_TIMESTAMP('2026-12-07 12:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Table_ID = (SELECT AD_Table_ID FROM AD_Table WHERE TableName = 'M_Tour_Instance') AND ColumnName IN ('CT_FinalSentAt');

UPDATE AD_Column SET CloningStrategy = 'SK', Updated = TO_TIMESTAMP('2026-12-07 12:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Table_ID = (SELECT AD_Table_ID FROM AD_Table WHERE TableName = 'M_ShipmentSchedule') AND ColumnName IN ('IsCT_Locked', 'IsCT_Relevant', 'IsCT_ReadyForPicking');

UPDATE AD_Column SET CloningStrategy = 'SK', Updated = TO_TIMESTAMP('2026-12-07 12:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Table_ID = (SELECT AD_Table_ID FROM AD_Table WHERE TableName = 'M_Delivery_Planning') AND ColumnName IN ('CT_AssignedReceivedAt', 'CT_DeliveryDate', 'CT_ETA_Arrived', 'CT_ETA_Done', 'CT_LastEventAt', 'CT_ResultAt', 'CT_ResultCode', 'CT_ResultText', 'CT_RunDate', 'CT_SentAt', 'CT_Status', 'CT_StopKey', 'CT_StopSeqNo', 'CT_Tour_ID', 'CT_TourType', 'IsCT_FinalSent');
