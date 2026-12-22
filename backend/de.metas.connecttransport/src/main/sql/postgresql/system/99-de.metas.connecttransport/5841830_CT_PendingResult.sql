-- Connect-Transport (CT): pending results (A3). An order_finished whose proof-of-delivery PDF is not attached yet is stored in the new table
-- CT_PendingResult and applied when the PDF arrives, or by the scheduler process CT_ApplyPendingResults once the wait time has passed
-- (sysconfig de.metas.connecttransport.PodWaitMinutes, shipped 30). The AD_Scheduler stays INACTIVE; it is activated per instance when the
-- instance is configured. CT_StopKey is stored in upper case: the lookups compare it with an equality on the stored value (index friendly).
-- All objects: EntityType de.metas.connecttransport; no window. Column Processed is the standard element (the plan's IsProcessed).
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841830 (file prefix)
--   AD_Table 542667
--   AD_Element 585757 (CT_PendingResult_ID), 585758 (EventTimestamp), 585759 (EventPayload), 585760 (PdfFileName), 585761 (ReceivedAt)
--   AD_Column 594034 - 594047
--   AD_Process 585717
--   AD_Scheduler 550134
--   AD_SysConfig 541885

-- 1. Physical objects (DDL first, before any row-DML)
CREATE TABLE CT_PendingResult
(
    CT_PendingResult_ID NUMERIC(10)              NOT NULL,
    AD_Client_ID        NUMERIC(10)              NOT NULL,
    AD_Org_ID           NUMERIC(10)              NOT NULL,
    IsActive            CHAR(1)                  NOT NULL DEFAULT 'Y',
    Created             TIMESTAMP WITH TIME ZONE NOT NULL,
    CreatedBy           NUMERIC(10)              NOT NULL,
    Updated             TIMESTAMP WITH TIME ZONE NOT NULL,
    UpdatedBy           NUMERIC(10)              NOT NULL,
    CT_StopKey          VARCHAR(60)              NOT NULL,
    EventTimestamp      TIMESTAMP WITH TIME ZONE NOT NULL,
    EventPayload        TEXT                     NOT NULL,
    PdfFileName         VARCHAR(255),
    ReceivedAt          TIMESTAMP WITH TIME ZONE NOT NULL,
    Processed           CHAR(1)                  NOT NULL DEFAULT 'N',
    CONSTRAINT CT_PendingResult_key PRIMARY KEY (CT_PendingResult_ID),
    CONSTRAINT CT_PendingResult_IsActive_check CHECK (IsActive IN ('Y', 'N')),
    CONSTRAINT CT_PendingResult_Processed_check CHECK (Processed IN ('Y', 'N'))
);

COMMENT ON TABLE CT_PendingResult IS 'Result of a Connect-Transport stop that waits for its proof of delivery.';

-- the open rows of a stop (a PDF arrived), and the open rows by age (the scheduler); both only hold what is still open
CREATE INDEX CT_PendingResult_Open_StopKey ON CT_PendingResult (CT_StopKey) WHERE Processed = 'N';
CREATE INDEX CT_PendingResult_Open_ReceivedAt ON CT_PendingResult (ReceivedAt) WHERE Processed = 'N';

-- 2. AD_Table
INSERT INTO AD_Table (AD_Table_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, TableName, AccessLevel, IsView, IsSecurityEnabled, IsChangeLog, IsDeleteable,
                      IsHighVolume, LoadSeq, EntityType, ImportTable)
VALUES (542667 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:02','YYYY-MM-DD HH24:MI:SS'), 100,
        'CT-Ausstehendes Ergebnis', 'CT_PendingResult', '3', 'N', 'Y', 'N', 'Y',
        'N', 0, 'de.metas.connecttransport', 'N');

INSERT INTO AD_Table_Trl (AD_Language, AD_Table_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Table_ID, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Table t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID = 542667
  AND NOT EXISTS (SELECT 1 FROM AD_Table_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Table_ID = t.AD_Table_ID);
UPDATE AD_Table_Trl SET Name = 'CT pending result', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 13:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Table_ID = 542667;
UPDATE AD_Table_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 13:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Table_ID = 542667;

-- 3. AD_Element (+ translations for all system languages)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585757 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:05','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:06','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_PendingResult_ID', 'CT-Ausstehendes Ergebnis', 'CT-Ausstehendes Ergebnis', 'Ergebnis eines Stopps, das auf seinen Liefernachweis wartet.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585757
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT pending result', PrintName = 'CT pending result', Description = 'Result of a stop that waits for its proof of delivery.', Updated = TO_TIMESTAMP('2026-12-22 13:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585757;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 13:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585757;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585758 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:09','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:10','YYYY-MM-DD HH24:MI:SS'), 100, 'EventTimestamp', 'Ereigniszeitpunkt', 'Ereigniszeitpunkt', 'Zeitpunkt des Ereignisses laut Quelle.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585758
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Event time', PrintName = 'Event time', Description = 'Time of the event according to its source.', Updated = TO_TIMESTAMP('2026-12-22 13:00:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585758;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 13:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585758;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585759 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:13','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:14','YYYY-MM-DD HH24:MI:SS'), 100, 'EventPayload', 'Ereignisdaten', 'Ereignisdaten', 'Das Ereignis als JSON.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585759
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Event data', PrintName = 'Event data', Description = 'The event as JSON.', Updated = TO_TIMESTAMP('2026-12-22 13:00:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585759;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 13:00:16','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585759;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585760 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:17','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:18','YYYY-MM-DD HH24:MI:SS'), 100, 'PdfFileName', 'PDF-Dateiname', 'PDF-Dateiname', 'Name der erwarteten PDF-Datei.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585760
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'PDF file name', PrintName = 'PDF file name', Description = 'Name of the expected PDF file.', Updated = TO_TIMESTAMP('2026-12-22 13:00:19','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585760;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 13:00:20','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585760;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585761 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:21','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:22','YYYY-MM-DD HH24:MI:SS'), 100, 'ReceivedAt', 'Empfangen am', 'Empfangen am', 'Zeitpunkt, zu dem das Ereignis empfangen wurde.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585761
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Received at', PrintName = 'Received at', Description = 'Time at which the event was received.', Updated = TO_TIMESTAMP('2026-12-22 13:00:23','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585761;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 13:00:24','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585761;

-- 4. AD_Column + AD_Column_Trl skeleton
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version, IsForceIncludeInGeneratedModel, CloningStrategy)
VALUES
(594034 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:25','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:26','YYYY-MM-DD HH24:MI:SS'), 100,
     542667, 585757, 'CT_PendingResult_ID', 13, NULL, NULL, 10,
     'Y', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594035 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:27','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:28','YYYY-MM-DD HH24:MI:SS'), 100,
     542667, 102, 'AD_Client_ID', 19, NULL, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594036 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:29','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:30','YYYY-MM-DD HH24:MI:SS'), 100,
     542667, 113, 'AD_Org_ID', 30, NULL, NULL, 10,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594037 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:31','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:32','YYYY-MM-DD HH24:MI:SS'), 100,
     542667, 348, 'IsActive', 20, NULL, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     'Y', 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594038 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:33','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:34','YYYY-MM-DD HH24:MI:SS'), 100,
     542667, 245, 'Created', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594039 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:35','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:36','YYYY-MM-DD HH24:MI:SS'), 100,
     542667, 246, 'CreatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594040 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:37','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:38','YYYY-MM-DD HH24:MI:SS'), 100,
     542667, 607, 'Updated', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594041 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:39','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:40','YYYY-MM-DD HH24:MI:SS'), 100,
     542667, 608, 'UpdatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594042 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:41','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:42','YYYY-MM-DD HH24:MI:SS'), 100,
     542667, 585663, 'CT_StopKey', 10, NULL, NULL, 60,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594043 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:43','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:44','YYYY-MM-DD HH24:MI:SS'), 100,
     542667, 585758, 'EventTimestamp', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594044 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:45','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:46','YYYY-MM-DD HH24:MI:SS'), 100,
     542667, 585759, 'EventPayload', 36, NULL, NULL, 0,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594045 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:47','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:48','YYYY-MM-DD HH24:MI:SS'), 100,
     542667, 585760, 'PdfFileName', 10, NULL, NULL, 255,
     'N', 'N', 'N', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594046 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:49','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:50','YYYY-MM-DD HH24:MI:SS'), 100,
     542667, 585761, 'ReceivedAt', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594047 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 13:00:51','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 13:00:52','YYYY-MM-DD HH24:MI:SS'), 100,
     542667, 1047, 'Processed', 20, NULL, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     'N', 'de.metas.connecttransport', 'NP', 0, 'N', 'XX');

INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID IN (594034, 594035, 594036, 594037, 594038, 594039, 594040, 594041, 594042, 594043, 594044, 594045, 594046, 594047)
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 5. Propagate element translations to the columns
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID)
FROM (VALUES (585757), (585758), (585759), (585760), (585761)) AS x(AD_Element_ID);

-- 6. Process CT_ApplyPendingResults and its INACTIVE scheduler (every 5 minutes)
INSERT INTO AD_Process (AD_Client_ID, AD_Org_ID, AD_Process_ID /*From ID Server*/, AccessLevel, Classname, Created, CreatedBy, Description, EntityType, IsActive, IsBetaFunctionality, IsOneInstanceOnly, IsReport, Name, ShowHelp, Type, Updated, UpdatedBy, Value)
VALUES (0, 0, 585717 /*From ID Server*/, '3', 'de.metas.connecttransport.result.process.CT_ApplyPendingResults', TO_TIMESTAMP('2026-12-22 13:00:53','YYYY-MM-DD HH24:MI:SS'), 100, 'Applies the Connect-Transport results that waited for their proof of delivery for longer than the configured wait time (sysconfig de.metas.connecttransport.PodWaitMinutes, default 30). Meant to be run by a scheduler.', 'de.metas.connecttransport', 'Y', 'N', 'Y', 'N', 'Connect-Transport: apply pending results', 'Y', 'Java', TO_TIMESTAMP('2026-12-22 13:00:54','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_ApplyPendingResults')
;

INSERT INTO AD_Process_Trl (AD_Language, AD_Process_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Process_ID = 585717
AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_ID = t.AD_Process_ID)
;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Connect-Transport: Ausstehende Ergebnisse anwenden',
    Description = 'Wendet die Connect-Transport-Ergebnisse an, deren Wartezeit auf den Liefernachweis abgelaufen ist (Systemkonfiguration de.metas.connecttransport.PodWaitMinutes, Standard 30). Zum Aufruf durch einen Scheduler gedacht.',
    Updated = TO_TIMESTAMP('2026-12-22 13:00:55','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Process_ID = 585717
;

INSERT INTO AD_Scheduler (AD_Client_ID, AD_Org_ID, AD_Process_ID, AD_Role_ID, AD_Scheduler_ID, Created, CreatedBy,
                          CronPattern, Description, EntityType, Frequency, FrequencyType, IsActive, IsIgnoreProcessingTime,
                          KeepLogDays, ManageScheduler, Name, Processing, SchedulerProcessType, ScheduleType,
                          Status, Supervisor_ID, Updated, UpdatedBy)
VALUES (1000000, 1000000, 585717, 540024, 550134 /*From ID Server*/,
        TO_TIMESTAMP('2026-12-22 13:00:56','YYYY-MM-DD HH24:MI:SS'), 100,
        '*/5 * * * *', 'Runs CT_ApplyPendingResults every 5 minutes. Inactive template; activate per instance once Connect-Transport is configured.', 'de.metas.connecttransport', 0, 'D', 'N', 'N',
        7, 'N', 'Connect-Transport: apply pending results', 'N', 'P', 'C',
        'NEW', 100, TO_TIMESTAMP('2026-12-22 13:00:57','YYYY-MM-DD HH24:MI:SS'), 100)
;

-- 7. Sysconfig: how long a result waits for its proof of delivery
INSERT INTO AD_SysConfig (AD_Client_ID, AD_Org_ID, AD_SysConfig_ID, ConfigurationLevel, Created, CreatedBy, Description, EntityType, IsActive, Name, Updated, UpdatedBy, Value)
VALUES (0, 0, 541885 /*From ID Server*/, 'O', TO_TIMESTAMP('2026-12-22 13:00:58','YYYY-MM-DD HH24:MI:SS'), 100, 'Connect-Transport: minutes a finished stop waits for its proof-of-delivery PDF before its result is applied without it (the PDF is attached when it arrives later).', 'de.metas.connecttransport', 'Y', 'de.metas.connecttransport.PodWaitMinutes', TO_TIMESTAMP('2026-12-22 13:00:59','YYYY-MM-DD HH24:MI:SS'), 100, '30')
;
