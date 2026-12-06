-- Connect-Transport (CT): table CT_Tour, M_Delivery_Planning.CT_Tour_ID and M_Tour_Instance.CT_FinalSentAt.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838680 (file prefix)
--   AD_Element 585678
--   AD_Element 585679
--   AD_Element 585680
--   AD_Element 585681
--   AD_Element 585682
--   AD_Element 585683
--   AD_Table 542661
--   AD_Column 593890
--   AD_Column 593891
--   AD_Column 593892
--   AD_Column 593893
--   AD_Column 593894
--   AD_Column 593895
--   AD_Column 593896
--   AD_Column 593897
--   AD_Column 593898
--   AD_Column 593899
--   AD_Column 593900
--   AD_Column 593901
--   AD_Column 593902
--   AD_Column 593903
--   AD_Column 593904
--   AD_Column 593905

-- 1. Physical objects (DDL first, before any row-DML)
CREATE TABLE CT_Tour
(
    CT_Tour_ID                  NUMERIC(10)              NOT NULL,
    AD_Client_ID                NUMERIC(10)              NOT NULL,
    AD_Org_ID                   NUMERIC(10)              NOT NULL,
    IsActive                    CHAR(1)                  NOT NULL DEFAULT 'Y',
    Created                     TIMESTAMP WITH TIME ZONE NOT NULL,
    CreatedBy                   NUMERIC(10)              NOT NULL,
    Updated                     TIMESTAMP WITH TIME ZONE NOT NULL,
    UpdatedBy                   NUMERIC(10)              NOT NULL,
    M_Tour_Instance_ID          NUMERIC(10)              NOT NULL,
    CT_TourRef                  VARCHAR(60)              NOT NULL,
    CT_DriverName               VARCHAR(100),
    CT_DriverEMail              VARCHAR(255),
    CT_TourStart                TIMESTAMP WITH TIME ZONE,
    M_ShipperTransportation_ID  NUMERIC(10),
    CONSTRAINT CT_Tour_key PRIMARY KEY (CT_Tour_ID),
    CONSTRAINT CT_Tour_IsActive_check CHECK (IsActive IN ('Y', 'N')),
    CONSTRAINT MTourInstance_CTTour FOREIGN KEY (M_Tour_Instance_ID) REFERENCES M_Tour_Instance (M_Tour_Instance_ID) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT MShipperTransportation_CTTour FOREIGN KEY (M_ShipperTransportation_ID) REFERENCES M_ShipperTransportation (M_ShipperTransportation_ID) DEFERRABLE INITIALLY DEFERRED
);

COMMENT ON TABLE CT_Tour IS 'Tour as reported by Connect-Transport for a tour instance.';

CREATE UNIQUE INDEX CT_Tour_TourInstance_TourRef ON CT_Tour (M_Tour_Instance_ID, CT_TourRef);

ALTER TABLE M_Delivery_Planning ADD COLUMN CT_Tour_ID NUMERIC(10);
ALTER TABLE M_Delivery_Planning ADD CONSTRAINT CTTour_MDeliveryPlanning FOREIGN KEY (CT_Tour_ID) REFERENCES CT_Tour (CT_Tour_ID) DEFERRABLE INITIALLY DEFERRED;

ALTER TABLE M_Tour_Instance ADD COLUMN CT_FinalSentAt TIMESTAMP WITH TIME ZONE;

-- 2. AD_Table (cloned from X_TableTemplate 540290; CloningEnabled 'D' = a CT tour is not copied with its tour instance)
INSERT INTO AD_Table (AD_Table_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, TableName, AccessLevel, IsView, IsSecurityEnabled, IsChangeLog, IsDeleteable,
                      IsHighVolume, LoadSeq, EntityType, ImportTable, CloningEnabled)
VALUES (542661 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:19','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:19','YYYY-MM-DD HH24:MI:SS'), 100,
        'CT-Tour', 'CT_Tour', '3', 'N', 'Y', 'Y', 'Y',
        'N', 0, 'D', 'N', 'D');

-- 3. AD_Element (+ translations for all system languages)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585678 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_Tour_ID', 'CT-Tour', 'CT-Tour', 'Tour, wie sie von Connect-Transport für eine Tourinstanz gemeldet wurde.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585678
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT tour', PrintName = 'CT tour', Description = 'Tour as reported by Connect-Transport for a tour instance.', Updated = TO_TIMESTAMP('2026-12-06 10:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585678;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585678;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585679 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:04','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:04','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_TourRef', 'CT-Tour-Referenz', 'CT-Tour-Referenz', 'Referenz der Tour in Connect-Transport.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585679
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT tour reference', PrintName = 'CT tour reference', Description = 'Reference of the tour in Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585679;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585679;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585680 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:07','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:07','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_DriverName', 'CT-Fahrer', 'CT-Fahrer', 'Name des Fahrers laut Connect-Transport.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585680
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT driver', PrintName = 'CT driver', Description = 'Name of the driver according to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585680;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585680;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585681 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:10','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:10','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_DriverEMail', 'CT-Fahrer-E-Mail', 'CT-Fahrer-E-Mail', 'E-Mail-Adresse des Fahrers laut Connect-Transport.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585681
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT driver e-mail', PrintName = 'CT driver e-mail', Description = 'E-mail address of the driver according to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585681;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585681;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585682 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:13','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:13','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_TourStart', 'CT-Tourstart', 'CT-Tourstart', 'Startzeit der Tour laut Connect-Transport.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585682
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT tour start', PrintName = 'CT tour start', Description = 'Start time of the tour according to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:14','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585682;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585682;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585683 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:16','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:16','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_FinalSentAt', 'CT endgültig gesendet am', 'CT endgültig gesendet am', 'Zeitpunkt des endgültigen Versands der Tourinstanz an Connect-Transport.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585683
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT final sent at', PrintName = 'CT final sent at', Description = 'Time at which the tour instance was finally sent to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:17','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585683;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:18','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585683;

-- 4. AD_Column + AD_Column_Trl skeleton (CT_Tour, then the two columns on existing tables)
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES
(593890 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:20','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:20','YYYY-MM-DD HH24:MI:SS'), 100,
     542661, 585678, 'CT_Tour_ID', 13, NULL, NULL, 10,
     'Y', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593891 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:21','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:21','YYYY-MM-DD HH24:MI:SS'), 100,
     542661, 102, 'AD_Client_ID', 19, NULL, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593892 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:22','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:22','YYYY-MM-DD HH24:MI:SS'), 100,
     542661, 113, 'AD_Org_ID', 30, NULL, NULL, 10,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593893 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:23','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:23','YYYY-MM-DD HH24:MI:SS'), 100,
     542661, 348, 'IsActive', 20, NULL, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     'Y', 'D', 'NP', 0),
(593894 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:24','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:24','YYYY-MM-DD HH24:MI:SS'), 100,
     542661, 245, 'Created', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593895 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:25','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:25','YYYY-MM-DD HH24:MI:SS'), 100,
     542661, 246, 'CreatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593896 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:26','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:26','YYYY-MM-DD HH24:MI:SS'), 100,
     542661, 607, 'Updated', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593897 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:27','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:27','YYYY-MM-DD HH24:MI:SS'), 100,
     542661, 608, 'UpdatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593898 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:28','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:28','YYYY-MM-DD HH24:MI:SS'), 100,
     542661, 542505, 'M_Tour_Instance_ID', 19, NULL, NULL, 10,
     'N', 'Y', 'Y', 'Y', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593899 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:29','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:29','YYYY-MM-DD HH24:MI:SS'), 100,
     542661, 585679, 'CT_TourRef', 10, NULL, NULL, 60,
     'N', 'N', 'Y', 'Y', 'N', 'Y', 10,
     'Y', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593900 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:30','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:30','YYYY-MM-DD HH24:MI:SS'), 100,
     542661, 585680, 'CT_DriverName', 10, NULL, NULL, 100,
     'N', 'N', 'N', 'Y', 'N', 'Y', 20,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593901 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:31','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:31','YYYY-MM-DD HH24:MI:SS'), 100,
     542661, 585681, 'CT_DriverEMail', 10, NULL, NULL, 255,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593902 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:32','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:32','YYYY-MM-DD HH24:MI:SS'), 100,
     542661, 585682, 'CT_TourStart', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593903 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:33','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:33','YYYY-MM-DD HH24:MI:SS'), 100,
     542661, 540089, 'M_ShipperTransportation_ID', 19, NULL, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID = 542661
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES
(593904 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:34','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:34','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585678, 'CT_Tour_ID', 19, NULL, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID = 542259
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES
(593905 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:35','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:35','YYYY-MM-DD HH24:MI:SS'), 100,
     540609, 585683, 'CT_FinalSentAt', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID = 540609
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 5. Propagate element translations to the columns
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID)
FROM (VALUES (585678), (585679), (585680), (585681), (585682), (585683)) AS x(AD_Element_ID);
