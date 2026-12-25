-- Connect-Transport (CT): date range quick filter on the tour start of the window "Connect-Transport Tour".
-- IDs allocated from idserver.metas.de (central ID server):
--   AD_MigrationScript 5841980 (file prefix)
-- No new AD_* rows.
UPDATE AD_Column
SET IsSelectionColumn = 'Y', IsRangeFilter = 'Y', Updated = TO_TIMESTAMP('2026-12-22 16:00:01', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Table_ID = (SELECT AD_Table_ID FROM AD_Table WHERE TableName = 'CT_Tour') AND ColumnName = 'TourStart'
;
