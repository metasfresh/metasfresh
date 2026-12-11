-- Connect-Transport (CT): the element of the tab name "Connect-Transport time windows" (table CT_DepotTimeWindow, per warehouse). No tab or
-- field on a standard window: the Connect-Transport UI lives in the customer's own override windows; the element is kept as the tab name for them.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838820 (file prefix)
--   AD_Element 585712

-- AD_Element for the tab name (+ translations)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585712 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:02','YYYY-MM-DD HH24:MI:SS'), 100, NULL, 'Connect-Transport Zeitfenster', 'Connect-Transport Zeitfenster', 'Zeitfenster der Anlieferung je Tour am Lager für Connect-Transport.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585712
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Connect-Transport time windows', PrintName = 'Connect-Transport time windows', Description = 'Delivery time windows per tour at the warehouse, for Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-07 10:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585712;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-07 10:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585712;

-- Propagate the element translation
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585712);
