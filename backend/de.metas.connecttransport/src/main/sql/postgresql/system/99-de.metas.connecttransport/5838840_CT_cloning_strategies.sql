-- Connect-Transport (CT): copy rules. Columns whose value must NOT follow a copied record get CloningStrategy 'SK' (Skip): the warehouse's
-- place id in the carrier system (unique per warehouse) and the machine-set state of the CT interface (final-sent stamp, schedule lock,
-- planning stop fields), not master data.
-- All other columns keep the default CloningStrategy (Auto => direct copy): BP location delivery info, order tour-type override, shipper
-- order cut-off / transmission start; the table CT_DepotTimeWindow. A copy of the Connect-Transport shipper loses its gateway in code
-- (CTShipperCopyListener), not here: the core column M_Shipper.ShipperGateway is copied for every other gateway. Idempotent: columns already 'SK' (M_Warehouse.CarrierPlaceId, schedule lock) are re-set.
-- No new AD rows, hence no AD_* IDs besides the file prefix:
--   AD_MigrationScript 5838840 (file prefix, from the central ID server)

UPDATE AD_Column SET CloningStrategy = 'SK', Updated = TO_TIMESTAMP('2026-12-07 12:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Table_ID = (SELECT AD_Table_ID FROM AD_Table WHERE TableName = 'M_Warehouse') AND ColumnName IN ('CarrierPlaceId');

UPDATE AD_Column SET CloningStrategy = 'SK', Updated = TO_TIMESTAMP('2026-12-07 12:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Table_ID = (SELECT AD_Table_ID FROM AD_Table WHERE TableName = 'M_Tour_Instance') AND ColumnName IN ('CT_FinalSentAt');

UPDATE AD_Column SET CloningStrategy = 'SK', Updated = TO_TIMESTAMP('2026-12-07 12:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Table_ID = (SELECT AD_Table_ID FROM AD_Table WHERE TableName = 'M_ShipmentSchedule') AND ColumnName IN ('IsCT_Locked');

UPDATE AD_Column SET CloningStrategy = 'SK', Updated = TO_TIMESTAMP('2026-12-07 12:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Table_ID = (SELECT AD_Table_ID FROM AD_Table WHERE TableName = 'M_Delivery_Planning') AND ColumnName IN ('CT_DeliveryDate', 'CT_RunDate', 'CT_Status', 'CT_StopKey', 'CT_TourType', 'IsCT_FinalSent');
