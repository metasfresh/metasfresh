-- Connect-Transport (CT): feedback state. New table CT_Tour (the tour as reported by Connect-Transport for a tour instance) and, on
-- M_Delivery_Planning, the integration-state columns written by the processing of Connect-Transport feedback events.
-- All objects: EntityType de.metas.connecttransport; the columns on the core table are force-included in its generated model; no defaults
-- on the planning columns; CloningStrategy 'SK' (do not copy). M_Delivery_Planning.ETA / ATA and the send-side CT_* columns are not touched.
-- The existing CT_Status list (AD_Reference 'CT Delivery Planning Status') already carries P (planned) and F (failed / not delivered): no change.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841760 (file prefix)
--   AD_Table 542666
--   AD_Element 585744 (CT_Tour_ID)
--   AD_Element 585745 (TourRef)
--   AD_Element 585746 (DriverName)
--   AD_Element 585747 (DriverEMail)
--   AD_Element 585748 (TourStart)
--   AD_Element 585749 (IsFinished)
--   AD_Element 585750 (CT_StopSeqNo)
--   AD_Element 585751 (CT_AssignedReceivedAt)
--   AD_Element 585752 (CT_ETA_Arrived)
--   AD_Element 585753 (CT_ETA_Done)
--   AD_Element 585754 (CT_ResultCode)
--   AD_Element 585755 (CT_ResultAt)
--   AD_Element 585756 (CT_LastEventAt)

-- 1. Physical objects (DDL first, before any row-DML)
CREATE TABLE CT_Tour
(
    CT_Tour_ID          NUMERIC(10)              NOT NULL,
    AD_Client_ID        NUMERIC(10)              NOT NULL,
    AD_Org_ID           NUMERIC(10)              NOT NULL,
    IsActive            CHAR(1)                  NOT NULL DEFAULT 'Y',
    Created             TIMESTAMP WITH TIME ZONE NOT NULL,
    CreatedBy           NUMERIC(10)              NOT NULL,
    Updated             TIMESTAMP WITH TIME ZONE NOT NULL,
    UpdatedBy           NUMERIC(10)              NOT NULL,
    M_Tour_Instance_ID  NUMERIC(10)              NOT NULL,
    TourRef             VARCHAR(60),
    DriverName          VARCHAR(120),
    DriverEMail         VARCHAR(255),
    TourStart           TIMESTAMP WITH TIME ZONE,
    IsFinished          CHAR(1)                  NOT NULL DEFAULT 'N',
    CONSTRAINT CT_Tour_key PRIMARY KEY (CT_Tour_ID),
    CONSTRAINT CT_Tour_IsActive_check CHECK (IsActive IN ('Y', 'N')),
    CONSTRAINT CT_Tour_IsFinished_check CHECK (IsFinished IN ('Y', 'N')),
    CONSTRAINT MTourInstance_CTTour FOREIGN KEY (M_Tour_Instance_ID) REFERENCES M_Tour_Instance (M_Tour_Instance_ID) DEFERRABLE INITIALLY DEFERRED
);

COMMENT ON TABLE CT_Tour IS 'Tour of a tour instance as reported by Connect-Transport.';

ALTER TABLE M_Delivery_Planning ADD COLUMN CT_Tour_ID NUMERIC(10);
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_StopSeqNo NUMERIC(10);
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_AssignedReceivedAt TIMESTAMP WITH TIME ZONE;
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_ETA_Arrived TIMESTAMP WITH TIME ZONE;
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_ETA_Done TIMESTAMP WITH TIME ZONE;
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_ResultCode NUMERIC(10);
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_ResultAt TIMESTAMP WITH TIME ZONE;
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_LastEventAt TIMESTAMP WITH TIME ZONE;
ALTER TABLE M_Delivery_Planning ADD CONSTRAINT CTTour_MDeliveryPlanning FOREIGN KEY (CT_Tour_ID) REFERENCES CT_Tour (CT_Tour_ID) DEFERRABLE INITIALLY DEFERRED;

-- 2. AD_Table
INSERT INTO AD_Table (AD_Table_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, TableName, AccessLevel, IsView, IsSecurityEnabled, IsChangeLog, IsDeleteable,
                      IsHighVolume, LoadSeq, EntityType, ImportTable)
VALUES (542666 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:02','YYYY-MM-DD HH24:MI:SS'), 100,
        'CT-Tour', 'CT_Tour', '3', 'N', 'Y', 'Y', 'Y',
        'N', 0, 'de.metas.connecttransport', 'N');

INSERT INTO AD_Table_Trl (AD_Language, AD_Table_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Table_ID, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Table t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID = 542666
  AND NOT EXISTS (SELECT 1 FROM AD_Table_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Table_ID = t.AD_Table_ID);

-- 3. AD_Element (+ translations for all system languages)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585744 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:03','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:04','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_Tour_ID', 'CT-Tour', 'CT-Tour', 'Tour in der Connect-Transport-Schnittstelle.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585744
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT tour', PrintName = 'CT tour', Description = 'Tour in the Connect-Transport interface.', Updated = TO_TIMESTAMP('2026-12-22 10:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585744;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585744;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585745 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:07','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:08','YYYY-MM-DD HH24:MI:SS'), 100, 'TourRef', 'Tourreferenz', 'Tourreferenz', 'Referenz der Tour in der Connect-Transport-Schnittstelle.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585745
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Tour reference', PrintName = 'Tour reference', Description = 'Reference of the tour in the Connect-Transport interface.', Updated = TO_TIMESTAMP('2026-12-22 10:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585745;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585745;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585746 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:11','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:12','YYYY-MM-DD HH24:MI:SS'), 100, 'DriverName', 'Fahrer', 'Fahrer', 'Name des Fahrers laut Connect-Transport.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585746
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Driver', PrintName = 'Driver', Description = 'Name of the driver according to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-22 10:00:13','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585746;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:14','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585746;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585747 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:15','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:16','YYYY-MM-DD HH24:MI:SS'), 100, 'DriverEMail', 'Fahrer-E-Mail', 'Fahrer-E-Mail', 'E-Mail-Adresse des Fahrers laut Connect-Transport.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585747
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Driver e-mail', PrintName = 'Driver e-mail', Description = 'E-mail address of the driver according to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-22 10:00:17','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585747;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:18','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585747;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585748 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:19','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:20','YYYY-MM-DD HH24:MI:SS'), 100, 'TourStart', 'Tourstart', 'Tourstart', 'Zeitpunkt, zu dem die Tour laut Connect-Transport gestartet wurde.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585748
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Tour start', PrintName = 'Tour start', Description = 'Time at which the tour was started according to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-22 10:00:21','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585748;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:22','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585748;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585749 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:23','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:24','YYYY-MM-DD HH24:MI:SS'), 100, 'IsFinished', 'Beendet', 'Beendet', 'Die Tour wurde laut Connect-Transport beendet.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585749
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Finished', PrintName = 'Finished', Description = 'The tour was finished according to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-22 10:00:25','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585749;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:26','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585749;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585750 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:27','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:28','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_StopSeqNo', 'CT-Stopp-Reihenfolge', 'CT-Stopp-Reihenfolge', 'Position des Stopps in der Tour laut Connect-Transport.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585750
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT stop sequence', PrintName = 'CT stop sequence', Description = 'Position of the stop in the tour according to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-22 10:00:29','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585750;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:30','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585750;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585751 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:31','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:32','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_AssignedReceivedAt', 'CT-Zuordnung empfangen', 'CT-Zuordnung empfangen', 'Zeitpunkt, zu dem die Zuordnung des Stopps zu einer Tour empfangen wurde.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585751
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT assignment received', PrintName = 'CT assignment received', Description = 'Time at which the assignment of the stop to a tour was received.', Updated = TO_TIMESTAMP('2026-12-22 10:00:33','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585751;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:34','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585751;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585752 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:35','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:36','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_ETA_Arrived', 'CT-Ankunft (Prognose)', 'CT-Ankunft (Prognose)', 'Von Connect-Transport prognostizierter Ankunftszeitpunkt beim Stopp.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585752
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT ETA arrival', PrintName = 'CT ETA arrival', Description = 'Arrival time at the stop as estimated by Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-22 10:00:37','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585752;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:38','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585752;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585753 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:39','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:40','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_ETA_Done', 'CT-Abschluss (Prognose)', 'CT-Abschluss (Prognose)', 'Von Connect-Transport prognostizierter Abschlusszeitpunkt des Stopps.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585753
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT ETA completion', PrintName = 'CT ETA completion', Description = 'Completion time of the stop as estimated by Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-22 10:00:41','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585753;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:42','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585753;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585754 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:43','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:44','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_ResultCode', 'CT-Ergebniscode', 'CT-Ergebniscode', 'Ergebniscode des Stopps laut Connect-Transport.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585754
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT result code', PrintName = 'CT result code', Description = 'Result code of the stop according to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-22 10:00:45','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585754;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:46','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585754;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585755 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:47','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:48','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_ResultAt', 'CT-Ergebniszeitpunkt', 'CT-Ergebniszeitpunkt', 'Zeitpunkt des Ergebnisses des Stopps laut Connect-Transport.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585755
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT result time', PrintName = 'CT result time', Description = 'Time of the result of the stop according to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-22 10:00:49','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585755;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:50','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585755;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585756 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:51','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:52','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_LastEventAt', 'CT-Letztes Ereignis', 'CT-Letztes Ereignis', 'Zeitstempel des zuletzt angewendeten Connect-Transport-Ereignisses.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585756
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT last event', PrintName = 'CT last event', Description = 'Timestamp of the last applied Connect-Transport event.', Updated = TO_TIMESTAMP('2026-12-22 10:00:53','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585756;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 10:00:54','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585756;

-- 4. AD_Column + AD_Column_Trl skeleton
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version, IsForceIncludeInGeneratedModel, CloningStrategy)
VALUES
(594012 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:55','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:56','YYYY-MM-DD HH24:MI:SS'), 100,
     542666, 585744, 'CT_Tour_ID', 13, NULL, NULL, 10,
     'Y', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594013 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:57','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:00:58','YYYY-MM-DD HH24:MI:SS'), 100,
     542666, 102, 'AD_Client_ID', 19, NULL, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594014 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:00:59','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:00','YYYY-MM-DD HH24:MI:SS'), 100,
     542666, 113, 'AD_Org_ID', 30, NULL, NULL, 10,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594015 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:02','YYYY-MM-DD HH24:MI:SS'), 100,
     542666, 348, 'IsActive', 20, NULL, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     'Y', 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594016 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:03','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:04','YYYY-MM-DD HH24:MI:SS'), 100,
     542666, 245, 'Created', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594017 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:05','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:06','YYYY-MM-DD HH24:MI:SS'), 100,
     542666, 246, 'CreatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594018 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:07','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:08','YYYY-MM-DD HH24:MI:SS'), 100,
     542666, 607, 'Updated', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594019 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:09','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:10','YYYY-MM-DD HH24:MI:SS'), 100,
     542666, 608, 'UpdatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594020 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:11','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:12','YYYY-MM-DD HH24:MI:SS'), 100,
     542666, 542505, 'M_Tour_Instance_ID', 19, NULL, NULL, 10,
     'N', 'Y', 'Y', 'N', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594021 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:13','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:14','YYYY-MM-DD HH24:MI:SS'), 100,
     542666, 585745, 'TourRef', 10, NULL, NULL, 60,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594022 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:15','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:16','YYYY-MM-DD HH24:MI:SS'), 100,
     542666, 585746, 'DriverName', 10, NULL, NULL, 120,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'P', 0, 'N', 'XX'),
(594023 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:17','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:18','YYYY-MM-DD HH24:MI:SS'), 100,
     542666, 585747, 'DriverEMail', 10, NULL, NULL, 255,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'P', 0, 'N', 'XX'),
(594024 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:19','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:20','YYYY-MM-DD HH24:MI:SS'), 100,
     542666, 585748, 'TourStart', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594025 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:21','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:22','YYYY-MM-DD HH24:MI:SS'), 100,
     542666, 585749, 'IsFinished', 20, NULL, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     'N', 'de.metas.connecttransport', 'NP', 0, 'N', 'XX'),
(594026 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:23','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:24','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585744, 'CT_Tour_ID', 19, NULL, NULL, 10,
     'N', 'N', 'N', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'SK'),
(594027 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:25','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:26','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585750, 'CT_StopSeqNo', 11, NULL, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'SK'),
(594028 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:27','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:28','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585751, 'CT_AssignedReceivedAt', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'SK'),
(594029 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:29','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:30','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585752, 'CT_ETA_Arrived', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'SK'),
(594030 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:31','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:32','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585753, 'CT_ETA_Done', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'SK'),
(594031 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:33','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:34','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585754, 'CT_ResultCode', 11, NULL, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'SK'),
(594032 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:35','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:36','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585755, 'CT_ResultAt', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'SK'),
(594033 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 10:01:37','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 10:01:38','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585756, 'CT_LastEventAt', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'SK');

INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID IN (594012, 594013, 594014, 594015, 594016, 594017, 594018, 594019, 594020, 594021, 594022, 594023, 594024, 594025, 594026, 594027, 594028, 594029, 594030, 594031, 594032, 594033)
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 5. Propagate element translations to the columns
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID)
FROM (VALUES (585744), (585745), (585746), (585747), (585748), (585749), (585750), (585751), (585752), (585753), (585754), (585755), (585756)) AS x(AD_Element_ID);
