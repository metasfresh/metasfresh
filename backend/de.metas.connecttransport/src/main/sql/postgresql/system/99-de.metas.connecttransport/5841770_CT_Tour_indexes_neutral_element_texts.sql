-- Connect-Transport (CT): follow-up to the feedback-state migration (CT_Tour, planning integration columns).
-- 1. Indexes: one active CT_Tour per tour reference in a tour instance, lookup of a tour by its reference, lookup of the plannings of a tour.
-- 2. The generic AD_Element names TourRef, DriverName, DriverEMail, TourStart and IsFinished get neutral texts (the element is unique per ColumnName system-wide).
-- 3. M_Delivery_Planning.CT_Tour_ID is updateable like the other CT_* planning columns; the table name of CT_Tour is translated to English.
-- IDs allocated from idserver.metas.de (central ID server):
--   AD_MigrationScript 5841770 (file prefix)
-- No new AD_* rows; existing rows are updated.

CREATE UNIQUE INDEX CT_Tour_TourRef_TourInstance ON CT_Tour (TourRef, M_Tour_Instance_ID) WHERE IsActive = 'Y';
CREATE INDEX CT_Tour_TourRef ON CT_Tour (TourRef);
CREATE INDEX M_Delivery_Planning_CT_Tour_ID ON M_Delivery_Planning (CT_Tour_ID) WHERE CT_Tour_ID IS NOT NULL;

UPDATE AD_Element_Trl SET Name = 'Tourreferenz', PrintName = 'Tourreferenz', Description = 'Referenz der Tour.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 11:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585745;
UPDATE AD_Element_Trl SET Name = 'Tour reference', PrintName = 'Tour reference', Description = 'Reference of the tour.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 11:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Element_ID = 585745;
UPDATE AD_Element_Trl SET Name = 'Fahrer', PrintName = 'Fahrer', Description = 'Name des Fahrers.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 11:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585746;
UPDATE AD_Element_Trl SET Name = 'Driver', PrintName = 'Driver', Description = 'Name of the driver.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 11:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Element_ID = 585746;
UPDATE AD_Element_Trl SET Name = 'Fahrer-E-Mail', PrintName = 'Fahrer-E-Mail', Description = 'E-Mail-Adresse des Fahrers.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 11:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585747;
UPDATE AD_Element_Trl SET Name = 'Driver e-mail', PrintName = 'Driver e-mail', Description = 'E-mail address of the driver.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 11:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Element_ID = 585747;
UPDATE AD_Element_Trl SET Name = 'Tourstart', PrintName = 'Tourstart', Description = 'Zeitpunkt, zu dem die Tour gestartet wurde.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 11:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585748;
UPDATE AD_Element_Trl SET Name = 'Tour start', PrintName = 'Tour start', Description = 'Time at which the tour was started.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 11:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Element_ID = 585748;
UPDATE AD_Element_Trl SET Name = 'Beendet', PrintName = 'Beendet', Description = 'Der Datensatz ist beendet.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 11:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585749;
UPDATE AD_Element_Trl SET Name = 'Finished', PrintName = 'Finished', Description = 'The record is finished.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 11:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Element_ID = 585749;

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID)
FROM (VALUES (585745), (585746), (585747), (585748), (585749)) AS x(AD_Element_ID);

UPDATE AD_Column SET IsUpdateable = 'Y', Updated = TO_TIMESTAMP('2026-12-22 11:00:30','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Column_ID = 594026;
UPDATE AD_Table_Trl SET Name = 'CT tour', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 11:00:31','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Table_ID = 542666;
