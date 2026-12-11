-- Connect-Transport (CT): delivery days per business partner (table CT_BPartner_DeliveryDay). No tab on a standard window: the
-- Connect-Transport UI lives in the customer's own override windows; the elements 585707 (tab name) and 585709 (field label) are for those.
-- The weekday reuses the existing reference "Weekdays" (AD_Reference 167; 1 = Montag ... 7 = Sonntag) and the existing element 2458 (WeekDay) for the column.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838720 (file prefix)
--   AD_Element 585707 (tab name), 585708 (CT_BPartner_DeliveryDay_ID), 585709 (field label of WeekDay)
--   AD_Table 542664
--   AD_Column 593956 .. 593965

-- 1. Physical objects (DDL first, before any row-DML)
CREATE TABLE CT_BPartner_DeliveryDay
(
    CT_BPartner_DeliveryDay_ID NUMERIC(10)              NOT NULL,
    AD_Client_ID               NUMERIC(10)              NOT NULL,
    AD_Org_ID                  NUMERIC(10)              NOT NULL,
    IsActive                   CHAR(1)                  NOT NULL DEFAULT 'Y',
    Created                    TIMESTAMP WITH TIME ZONE NOT NULL,
    CreatedBy                  NUMERIC(10)              NOT NULL,
    Updated                    TIMESTAMP WITH TIME ZONE NOT NULL,
    UpdatedBy                  NUMERIC(10)              NOT NULL,
    C_BPartner_ID              NUMERIC(10)              NOT NULL,
    WeekDay                    VARCHAR(1)               NOT NULL,
    CONSTRAINT CT_BPartner_DeliveryDay_key PRIMARY KEY (CT_BPartner_DeliveryDay_ID),
    CONSTRAINT CT_BPartner_DeliveryDay_IsActive_check CHECK (IsActive IN ('Y', 'N')),
    CONSTRAINT CBPartner_CTBPartnerDeliveryDay FOREIGN KEY (C_BPartner_ID) REFERENCES C_BPartner (C_BPartner_ID) DEFERRABLE INITIALLY DEFERRED
);

COMMENT ON TABLE CT_BPartner_DeliveryDay IS 'Weekdays on which a business partner is delivered, as sent to Connect-Transport.';

CREATE UNIQUE INDEX CT_BPartner_DeliveryDay_BPartner_WeekDay ON CT_BPartner_DeliveryDay (C_BPartner_ID, WeekDay);

-- 2. AD_Table (cloned from X_TableTemplate 540290)
INSERT INTO AD_Table (AD_Table_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, TableName, AccessLevel, IsView, IsSecurityEnabled, IsChangeLog, IsDeleteable,
                      IsHighVolume, LoadSeq, EntityType, ImportTable)
VALUES (542664 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 12:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 12:00:01','YYYY-MM-DD HH24:MI:SS'), 100,
        'CT-Liefertag Geschäftspartner', 'CT_BPartner_DeliveryDay', '3', 'N', 'Y', 'Y', 'Y',
        'N', 0, 'D', 'N');

-- 3. AD_Element (+ translations for all system languages)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585707 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 12:00:02','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 12:00:03','YYYY-MM-DD HH24:MI:SS'), 100, NULL, 'Connect-Transport Liefertage', 'Connect-Transport Liefertage', 'Liefertage des Geschäftspartners für Connect-Transport.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585707
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Connect-Transport delivery days', PrintName = 'Connect-Transport delivery days', Description = 'Delivery days of the business partner for Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 12:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585707;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 12:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585707;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585708 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 12:00:06','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 12:00:07','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_BPartner_DeliveryDay_ID', 'CT-Liefertag Geschäftspartner', 'CT-Liefertag Geschäftspartner', 'Liefertag eines Geschäftspartners für Connect-Transport.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585708
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT business partner delivery day', PrintName = 'CT business partner delivery day', Description = 'Delivery day of a business partner for Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 12:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585708;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 12:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585708;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585709 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 12:00:10','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 12:00:11','YYYY-MM-DD HH24:MI:SS'), 100, NULL, 'Liefertag', 'Liefertag', 'Wochentag, an dem der Geschäftspartner beliefert wird.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585709
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Delivery day', PrintName = 'Delivery day', Description = 'Weekday on which the business partner is delivered.', Updated = TO_TIMESTAMP('2026-12-06 12:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585709;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 12:00:13','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585709;

-- 4. AD_Column + AD_Column_Trl skeleton
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES
(593956 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 12:00:14','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 12:00:15','YYYY-MM-DD HH24:MI:SS'), 100,
     542664, 585708, 'CT_BPartner_DeliveryDay_ID', 13, NULL, NULL, 10,
     'Y', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593957 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 12:00:16','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 12:00:17','YYYY-MM-DD HH24:MI:SS'), 100,
     542664, 102, 'AD_Client_ID', 19, NULL, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593958 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 12:00:18','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 12:00:19','YYYY-MM-DD HH24:MI:SS'), 100,
     542664, 113, 'AD_Org_ID', 30, NULL, NULL, 10,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593959 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 12:00:20','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 12:00:21','YYYY-MM-DD HH24:MI:SS'), 100,
     542664, 348, 'IsActive', 20, NULL, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     'Y', 'D', 'NP', 0),
(593960 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 12:00:22','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 12:00:23','YYYY-MM-DD HH24:MI:SS'), 100,
     542664, 245, 'Created', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593961 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 12:00:24','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 12:00:25','YYYY-MM-DD HH24:MI:SS'), 100,
     542664, 246, 'CreatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593962 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 12:00:26','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 12:00:27','YYYY-MM-DD HH24:MI:SS'), 100,
     542664, 607, 'Updated', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593963 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 12:00:28','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 12:00:29','YYYY-MM-DD HH24:MI:SS'), 100,
     542664, 608, 'UpdatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593964 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 12:00:30','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 12:00:31','YYYY-MM-DD HH24:MI:SS'), 100,
     542664, 187, 'C_BPartner_ID', 19, NULL, NULL, 10,
     'N', 'Y', 'Y', 'N', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593965 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 12:00:32','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 12:00:33','YYYY-MM-DD HH24:MI:SS'), 100,
     542664, 2458, 'WeekDay', 17, 167, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'Y', 10,
     'Y', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID = 542664
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 5. Propagate the element translations
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID)
FROM (VALUES (585707), (585708), (585709)) AS x(AD_Element_ID);
