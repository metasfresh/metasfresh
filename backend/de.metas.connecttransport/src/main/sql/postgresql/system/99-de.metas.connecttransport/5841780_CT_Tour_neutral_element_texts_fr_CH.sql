-- Connect-Transport (CT): the fr_CH translation rows of the five elements neutralised in 5841770 still hold the earlier seed text; set them to the neutral
-- base text (not yet translated into French, hence IsTranslated stays 'N') and propagate to the column translations.
-- IDs allocated from idserver.metas.de (central ID server):
--   AD_MigrationScript 5841780 (file prefix)
-- No new AD_* rows.

UPDATE AD_Element_Trl SET Name = 'Tourreferenz', PrintName = 'Tourreferenz', Description = 'Referenz der Tour.', IsTranslated = 'N', Updated = TO_TIMESTAMP('2026-12-22 12:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585745;
UPDATE AD_Element_Trl SET Name = 'Fahrer', PrintName = 'Fahrer', Description = 'Name des Fahrers.', IsTranslated = 'N', Updated = TO_TIMESTAMP('2026-12-22 12:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585746;
UPDATE AD_Element_Trl SET Name = 'Fahrer-E-Mail', PrintName = 'Fahrer-E-Mail', Description = 'E-Mail-Adresse des Fahrers.', IsTranslated = 'N', Updated = TO_TIMESTAMP('2026-12-22 12:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585747;
UPDATE AD_Element_Trl SET Name = 'Tourstart', PrintName = 'Tourstart', Description = 'Zeitpunkt, zu dem die Tour gestartet wurde.', IsTranslated = 'N', Updated = TO_TIMESTAMP('2026-12-22 12:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585748;
UPDATE AD_Element_Trl SET Name = 'Beendet', PrintName = 'Beendet', Description = 'Der Datensatz ist beendet.', IsTranslated = 'N', Updated = TO_TIMESTAMP('2026-12-22 12:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585749;

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID, 'fr_CH')
FROM (VALUES (585745), (585746), (585747), (585748), (585749)) AS x(AD_Element_ID);
