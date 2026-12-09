-- Connect-Transport (CT): tour-notification e-mail of a delivery location; first source of the stop's Z_EMAIL
-- (chain: this column -> C_BPartner_Location.EMail -> the partner's invoice e-mail). Personal data (PersonalDataCategory P, as C_BPartner_Location.EMail).
-- No core window field: the field is placed in a customer-specific business-partner window.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5839590 (file prefix)
--   AD_Element 585723
--   AD_Column 593984

ALTER TABLE C_BPartner_Location ADD COLUMN CT_TourNotificationEMail VARCHAR(255);

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585723 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_TourNotificationEMail', 'CT Tour-Benachrichtigungs-E-Mail', 'CT Tour-Benachrichtigungs-E-Mail', 'E-Mail-Adresse für die Tour-Benachrichtigung dieses Lieferorts; hat Vorrang vor der E-Mail des Lieferorts und der Rechnungs-E-Mail.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585723
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT tour notification e-mail', PrintName = 'CT tour notification e-mail', Description = 'E-mail address for the tour notification of this delivery location; takes precedence over the location e-mail and the invoice e-mail.', Updated = TO_TIMESTAMP('2026-12-10 10:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585723;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-10 10:00:20','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585723;

INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593984 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 10:01:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 10:01:00','YYYY-MM-DD HH24:MI:SS'), 100, 293, 585723, 'CT_TourNotificationEMail', 10, NULL, NULL, 255, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'P', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID = 593984
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585723);
