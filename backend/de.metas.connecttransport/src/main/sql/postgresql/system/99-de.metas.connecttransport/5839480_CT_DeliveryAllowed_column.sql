-- Connect-Transport (CT): delivery-location flag C_BPartner_Location.IsCT_DeliveryAllowed (fresh AD_Element + AD_Column).
-- Connect-Transport integration setting: EntityType de.metas.connecttransport, force-included in the core model class.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5839480 (file prefix)
--   AD_Element 585716
--   AD_Column 593969

-- 1. Physical objects
ALTER TABLE C_BPartner_Location ADD COLUMN IsCT_DeliveryAllowed CHAR(1) NOT NULL DEFAULT 'N';
ALTER TABLE C_BPartner_Location ADD CONSTRAINT C_BPartner_Location_IsCT_DeliveryAllowed_Check CHECK (IsCT_DeliveryAllowed IN ('Y','N'));

-- 2. AD_Element (+ translations for all system languages)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585716 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-09 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-09 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'IsCT_DeliveryAllowed', 'CT-Zustellung erlaubt', 'CT-Zustellung erlaubt', 'Der Lieferort darf über Connect-Transport beliefert werden.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585716
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT delivery allowed', PrintName = 'CT delivery allowed', Description = 'The delivery location may be served via Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-09 10:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585716;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-09 10:00:20','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585716;

-- 3. AD_Column (C_BPartner_Location, AD_Table_ID 293) + AD_Column_Trl
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version, IsForceIncludeInGeneratedModel)
VALUES (593969 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-09 10:01:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-09 10:01:00','YYYY-MM-DD HH24:MI:SS'), 100, 293, 585716, 'IsCT_DeliveryAllowed', 20, NULL, NULL, 1, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', 'N', 'de.metas.connecttransport', 'NP', 0, 'Y');
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID = 593969
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 4. Propagate element translations to the column
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585716);
