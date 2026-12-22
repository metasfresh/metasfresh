-- Connect-Transport (CT): send-run table CT_Send (source record of the scripted export) and its document sequence.
-- Reuses AD_Reference 542170 (TourType) and the AD_Elements CT_RunDate, CT_TourType, DeliveryDate, DocumentNo, ErrorMsg, AD_PInstance_ID, M_Tour_Instance_ID.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838690 (file prefix)
--   AD_Element 585684
--   AD_Element 585685
--   AD_Element 585686
--   AD_Element 585687
--   AD_Element 585688
--   AD_Reference 542164
--   AD_Ref_List 544412
--   AD_Ref_List 544413
--   AD_Ref_List 544414
--   AD_Table 542662
--   AD_Column 593906
--   AD_Column 593907
--   AD_Column 593908
--   AD_Column 593909
--   AD_Column 593910
--   AD_Column 593911
--   AD_Column 593912
--   AD_Column 593913
--   AD_Column 593914
--   AD_Column 593915
--   AD_Column 593916
--   AD_Column 593917
--   AD_Column 593918
--   AD_Column 593919
--   AD_Column 593920
--   AD_Column 593921
--   AD_Column 593922
--   AD_Column 593923
--   AD_Column 593924
--   AD_Sequence 556662

-- 1. Physical objects (DDL first, before any row-DML)
CREATE TABLE CT_Send
(
    CT_Send_ID          NUMERIC(10)              NOT NULL,
    AD_Client_ID        NUMERIC(10)              NOT NULL,
    AD_Org_ID           NUMERIC(10)              NOT NULL,
    IsActive            CHAR(1)                  NOT NULL DEFAULT 'Y',
    Created             TIMESTAMP WITH TIME ZONE NOT NULL,
    CreatedBy           NUMERIC(10)              NOT NULL,
    Updated             TIMESTAMP WITH TIME ZONE NOT NULL,
    UpdatedBy           NUMERIC(10)              NOT NULL,
    DocumentNo          VARCHAR(30)              NOT NULL,
    M_Tour_Instance_ID  NUMERIC(10)              NOT NULL,
    CT_RunDate          TIMESTAMP WITHOUT TIME ZONE,
    DeliveryDate        TIMESTAMP WITHOUT TIME ZONE,
    CT_TourType         CHAR(1),
    IsCT_Final          CHAR(1)                  NOT NULL DEFAULT 'N',
    CT_SlotStart        TIMESTAMP WITH TIME ZONE,
    CT_SendStatus       CHAR(1)                  NOT NULL DEFAULT 'P',
    CT_StopCount        NUMERIC(10),
    ErrorMsg            VARCHAR(2000),
    AD_PInstance_ID     NUMERIC(10),
    CONSTRAINT CT_Send_key PRIMARY KEY (CT_Send_ID),
    CONSTRAINT CT_Send_IsActive_check CHECK (IsActive IN ('Y', 'N')),
    CONSTRAINT CT_Send_IsCT_Final_check CHECK (IsCT_Final IN ('Y', 'N')),
    CONSTRAINT CT_Send_CT_TourType_Check CHECK (CT_TourType IN ('N', 'T')),
    CONSTRAINT CT_Send_CT_SendStatus_Check CHECK (CT_SendStatus IN ('P', 'S', 'E')),
    CONSTRAINT MTourInstance_CTSend FOREIGN KEY (M_Tour_Instance_ID) REFERENCES M_Tour_Instance (M_Tour_Instance_ID) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT ADPInstance_CTSend FOREIGN KEY (AD_PInstance_ID) REFERENCES AD_PInstance (AD_PInstance_ID) DEFERRABLE INITIALLY DEFERRED
);

COMMENT ON TABLE CT_Send IS 'Send run to Connect-Transport for a tour instance (source record of the scripted export).';

-- 2. AD_Table (cloned from X_TableTemplate 540290)
INSERT INTO AD_Table (AD_Table_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, TableName, AccessLevel, IsView, IsSecurityEnabled, IsChangeLog, IsDeleteable,
                      IsHighVolume, LoadSeq, EntityType, ImportTable)
VALUES (542662 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:26','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:26','YYYY-MM-DD HH24:MI:SS'), 100,
        'CT-Versand', 'CT_Send', '3', 'N', 'Y', 'Y', 'Y',
        'N', 0, 'de.metas.connecttransport', 'N');

-- 3. AD_Element (+ translations for all system languages)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585684 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_Send_ID', 'CT-Versand', 'CT-Versand', 'Versandlauf an Connect-Transport für eine Tourinstanz.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585684
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT send', PrintName = 'CT send', Description = 'Send run to Connect-Transport for a tour instance.', Updated = TO_TIMESTAMP('2026-12-06 10:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585684;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585684;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585685 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:04','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:04','YYYY-MM-DD HH24:MI:SS'), 100, 'IsCT_Final', 'CT endgültig', 'CT endgültig', 'Der Versand ist der endgültige Versand der Tourinstanz.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585685
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT final', PrintName = 'CT final', Description = 'The send is the final send of the tour instance.', Updated = TO_TIMESTAMP('2026-12-06 10:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585685;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585685;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585686 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:07','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:07','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_SlotStart', 'CT-Slot-Start', 'CT-Slot-Start', 'Beginn des Versand-Slots, zu dem dieser Versand gehört.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585686
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT slot start', PrintName = 'CT slot start', Description = 'Start of the send slot this send belongs to.', Updated = TO_TIMESTAMP('2026-12-06 10:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585686;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585686;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585687 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:10','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:10','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_SendStatus', 'CT-Versandstatus', 'CT-Versandstatus', 'Status des Versands an Connect-Transport.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585687
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT send status', PrintName = 'CT send status', Description = 'Status of the send to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585687;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585687;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585688 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:13','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:13','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_StopCount', 'CT-Anzahl Stopps', 'CT-Anzahl Stopps', 'Anzahl der Stopps, die mit diesem Versand gesendet wurden.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585688
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT stop count', PrintName = 'CT stop count', Description = 'Number of stops sent with this send.', Updated = TO_TIMESTAMP('2026-12-06 10:00:14','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585688;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585688;

-- 4. AD_Reference / AD_Ref_List CT Send Status
INSERT INTO AD_Reference (AD_Client_ID, IsActive, Created, CreatedBy, IsOrderByValue, Updated, UpdatedBy, AD_Reference_ID, ValidationType, Name, AD_Org_ID, EntityType)
VALUES (0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:16','YYYY-MM-DD HH24:MI:SS'), 100, 'N', TO_TIMESTAMP('2026-12-06 10:00:16','YYYY-MM-DD HH24:MI:SS'), 100, 542164 /*From ID Server*/, 'L', 'CT Send Status', 0, 'D');
INSERT INTO AD_Reference_Trl (AD_Language, AD_Reference_ID, Help, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Reference_ID, t.Help, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Reference t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Reference_ID = 542164
  AND NOT EXISTS (SELECT 1 FROM AD_Reference_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Reference_ID = t.AD_Reference_ID);
INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542164, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:17','YYYY-MM-DD HH24:MI:SS'), 100, 'Ausstehend', TO_TIMESTAMP('2026-12-06 10:00:17','YYYY-MM-DD HH24:MI:SS'), 100, 544412 /*From ID Server*/, 'P', 'P', 0, 'D');
INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544412
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Pending', Updated = TO_TIMESTAMP('2026-12-06 10:00:18','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544412;
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:19','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Ref_List_ID = 544412;
INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542164, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:20','YYYY-MM-DD HH24:MI:SS'), 100, 'Gesendet', TO_TIMESTAMP('2026-12-06 10:00:20','YYYY-MM-DD HH24:MI:SS'), 100, 544413 /*From ID Server*/, 'S', 'S', 0, 'D');
INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544413
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Sent', Updated = TO_TIMESTAMP('2026-12-06 10:00:21','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544413;
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:22','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Ref_List_ID = 544413;
INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542164, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:23','YYYY-MM-DD HH24:MI:SS'), 100, 'Fehler', TO_TIMESTAMP('2026-12-06 10:00:23','YYYY-MM-DD HH24:MI:SS'), 100, 544414 /*From ID Server*/, 'E', 'E', 0, 'D');
INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544414
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Error', Updated = TO_TIMESTAMP('2026-12-06 10:00:24','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544414;
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:25','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Ref_List_ID = 544414;

-- 5. AD_Column + AD_Column_Trl skeleton
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES
(593906 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:27','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:27','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 585684, 'CT_Send_ID', 13, NULL, NULL, 10,
     'Y', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593907 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:28','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:28','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 102, 'AD_Client_ID', 19, NULL, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593908 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:29','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:29','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 113, 'AD_Org_ID', 30, NULL, NULL, 10,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593909 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:30','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:30','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 348, 'IsActive', 20, NULL, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     'Y', 'de.metas.connecttransport', 'NP', 0),
(593910 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:31','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:31','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 245, 'Created', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593911 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:32','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:32','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 246, 'CreatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593912 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:33','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:33','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 607, 'Updated', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593913 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:34','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:34','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 608, 'UpdatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593914 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:35','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:35','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 290, 'DocumentNo', 10, NULL, NULL, 30,
     'N', 'N', 'Y', 'Y', 'N', 'Y', 10,
     'Y', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593915 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:36','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:36','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 542505, 'M_Tour_Instance_ID', 19, NULL, NULL, 10,
     'N', 'Y', 'Y', 'N', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593916 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:37','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:37','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 585664, 'CT_RunDate', 15, NULL, NULL, 7,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593917 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:38','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:38','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 541376, 'DeliveryDate', 15, NULL, NULL, 7,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593918 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:39','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:39','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 585666, 'CT_TourType', 17, 542170, NULL, 1,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593919 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:40','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:40','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 585685, 'IsCT_Final', 20, NULL, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     'N', 'de.metas.connecttransport', 'NP', 0),
(593920 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:41','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:41','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 585686, 'CT_SlotStart', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593921 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:42','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:42','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 585687, 'CT_SendStatus', 17, 542164, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     'P', 'de.metas.connecttransport', 'NP', 0),
(593922 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:43','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:43','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 585688, 'CT_StopCount', 11, NULL, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593923 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:44','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:44','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 1021, 'ErrorMsg', 14, NULL, NULL, 2000,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593924 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:45','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:45','YYYY-MM-DD HH24:MI:SS'), 100,
     542662, 114, 'AD_PInstance_ID', 19, NULL, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID = 542662
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 6. Document sequence
-- Document sequence for CT_Send.DocumentNo (PO.saveNew needs an AD_Sequence named DocumentNo_<TableName> when IsUseDocSequence = 'Y')
INSERT INTO AD_Sequence (AD_Client_ID, AD_Org_ID, AD_Sequence_ID, Created, CreatedBy, Updated, UpdatedBy,
                         CurrentNext, CurrentNextSys, IncrementNo, IsActive, IsAudited, IsAutoSequence, IsTableID,
                         Name, Description, StartNo)
VALUES (0, 0, 556662 /*From ID Server*/, TO_TIMESTAMP('2026-12-06 10:00:46','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:46','YYYY-MM-DD HH24:MI:SS'), 100,
        1000000, 50000, 1, 'Y', 'N', 'Y', 'N',
        'DocumentNo_CT_Send', 'DocumentNo/Value for Table CT_Send', 1000000);

UPDATE AD_Column SET IsUseDocSequence = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:47','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Table_ID = 542662 AND ColumnName = 'DocumentNo';

-- 7. Propagate element translations to the columns
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID)
FROM (VALUES (585684), (585685), (585686), (585687), (585688)) AS x(AD_Element_ID);
