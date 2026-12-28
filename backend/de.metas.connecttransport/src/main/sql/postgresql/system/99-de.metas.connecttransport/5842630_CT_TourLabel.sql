-- Connect-Transport (CT): tour labels. One row per piece of a delivery planning (a 4x order line gives 4 rows). The row keeps the
-- label ID (DocumentNo, document sequence DocumentNo_CT_TourLabel with prefix T), so a reprint shows the same ID. The rows are created
-- and printed by the CT module; no window here. No column on a core table.
-- All objects: EntityType de.metas.connecttransport.
-- IDs allocated from the central ID server, one call per ID:
--   AD_MigrationScript 5842630 (file prefix)
--   AD_Table 542669
--   AD_Sequence 556663
--   AD_Element 585775 (CT_TourLabel_ID), 585776 (CT_PieceNo), 585777 (CT_LastPrintedAt), 585778 (CT_PrintCount)
--   AD_Column 594086 - 594099
-- Reuses the AD_Elements DocumentNo (290), M_Delivery_Planning_ID (581677), C_OrderLine_ID (561).

-- 1. Physical objects (DDL first, before any row-DML)
CREATE TABLE CT_TourLabel
(
    CT_TourLabel_ID        NUMERIC(10)              NOT NULL,
    AD_Client_ID           NUMERIC(10)              NOT NULL,
    AD_Org_ID              NUMERIC(10)              NOT NULL,
    IsActive               CHAR(1)                  NOT NULL DEFAULT 'Y',
    Created                TIMESTAMP WITH TIME ZONE NOT NULL,
    CreatedBy              NUMERIC(10)              NOT NULL,
    Updated                TIMESTAMP WITH TIME ZONE NOT NULL,
    UpdatedBy              NUMERIC(10)              NOT NULL,
    DocumentNo             VARCHAR(30)              NOT NULL,
    M_Delivery_Planning_ID NUMERIC(10)              NOT NULL,
    C_OrderLine_ID         NUMERIC(10)              NOT NULL,
    CT_PieceNo             NUMERIC(10)              NOT NULL,
    CT_LastPrintedAt       TIMESTAMP WITH TIME ZONE,
    CT_PrintCount          NUMERIC(10)              NOT NULL DEFAULT 0,
    CONSTRAINT CT_TourLabel_key PRIMARY KEY (CT_TourLabel_ID),
    CONSTRAINT CT_TourLabel_IsActive_check CHECK (IsActive IN ('Y', 'N')),
    CONSTRAINT CT_TourLabel_PieceNo_check CHECK (CT_PieceNo >= 1),
    CONSTRAINT MDeliveryPlanning_CTTourLabel FOREIGN KEY (M_Delivery_Planning_ID) REFERENCES M_Delivery_Planning (M_Delivery_Planning_ID) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT COrderLine_CTTourLabel FOREIGN KEY (C_OrderLine_ID) REFERENCES C_OrderLine (C_OrderLine_ID) DEFERRABLE INITIALLY DEFERRED
);

COMMENT ON TABLE CT_TourLabel IS 'Connect-Transport tour label: one row per piece of a delivery planning; keeps the label ID for reprints.';

-- one label per piece of a planning; the label IDs of a planning are read by this index. Full, not partial on IsActive: a piece keeps its
-- label ID for good (a reprint shows the same ID), the CT module never deactivates a label, it only deletes it with its planning.
CREATE UNIQUE INDEX CT_TourLabel_Planning_Piece_UQ ON CT_TourLabel (M_Delivery_Planning_ID, CT_PieceNo);
-- the labels of an order line (reprint per order)
CREATE INDEX CT_TourLabel_OrderLine ON CT_TourLabel (C_OrderLine_ID);
-- a label ID identifies one label
CREATE UNIQUE INDEX CT_TourLabel_DocumentNo_UQ ON CT_TourLabel (DocumentNo);
-- 2. AD_Table
INSERT INTO AD_Table (AD_Table_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, TableName, AccessLevel, IsView, IsSecurityEnabled, IsChangeLog, IsDeleteable,
                      IsHighVolume, LoadSeq, EntityType, ImportTable)
VALUES (542669 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:02','YYYY-MM-DD HH24:MI:SS'), 100,
        'CT-Tour-Etikett', 'CT_TourLabel', '3', 'N', 'N', 'N', 'Y',
        'N', 0, 'de.metas.connecttransport', 'N');

INSERT INTO AD_Table_Trl (AD_Language, AD_Table_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Table_ID, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Table t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID = 542669
  AND NOT EXISTS (SELECT 1 FROM AD_Table_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Table_ID = t.AD_Table_ID);
UPDATE AD_Table_Trl SET Name = 'CT tour label', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 14:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Table_ID = 542669;
UPDATE AD_Table_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 14:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Table_ID = 542669;
-- 3. AD_Element (+ translations for all system languages)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585775 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:05','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:06','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_TourLabel_ID', 'CT-Tour-Etikett', 'CT-Tour-Etikett', 'Etikett eines Packstücks für die Connect-Transport-Tour.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585775
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT tour label', PrintName = 'CT tour label', Description = 'Label of one piece for the Connect-Transport tour.', Updated = TO_TIMESTAMP('2026-12-28 14:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585775;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 14:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585775;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585776 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:09','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:10','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_PieceNo', 'Stück-Nr.', 'Stück-Nr.', 'Nummer des Packstücks innerhalb der Auftragszeile der Lieferplanung (1, 2, …).', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585776
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Piece no.', PrintName = 'Piece no.', Description = 'Number of the piece within the order line of the delivery planning (1, 2, …).', Updated = TO_TIMESTAMP('2026-12-28 14:00:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585776;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 14:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585776;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585777 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:13','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:14','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_LastPrintedAt', 'Zuletzt gedruckt am', 'Zuletzt gedruckt am', 'Zeitpunkt des letzten Drucks des Etiketts.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585777
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Last printed at', PrintName = 'Last printed at', Description = 'Time the label was last printed.', Updated = TO_TIMESTAMP('2026-12-28 14:00:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585777;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 14:00:16','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585777;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585778 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:17','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:18','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_PrintCount', 'Anzahl Drucke', 'Anzahl Drucke', 'Wie oft das Etikett gedruckt wurde.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585778
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Print count', PrintName = 'Print count', Description = 'How often the label was printed.', Updated = TO_TIMESTAMP('2026-12-28 14:00:19','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585778;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 14:00:20','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585778;

-- 4. AD_Column + AD_Column_Trl skeleton
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version, IsForceIncludeInGeneratedModel, CloningStrategy)
VALUES
(594086 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:21','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:22','YYYY-MM-DD HH24:MI:SS'), 100,
     542669, 585775, 'CT_TourLabel_ID', 13, NULL, NULL, 10,
     'Y', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'XX'),
(594087 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:23','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:24','YYYY-MM-DD HH24:MI:SS'), 100,
     542669, 102, 'AD_Client_ID', 19, NULL, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'XX'),
(594088 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:25','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:26','YYYY-MM-DD HH24:MI:SS'), 100,
     542669, 113, 'AD_Org_ID', 30, NULL, NULL, 10,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'XX'),
(594089 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:27','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:28','YYYY-MM-DD HH24:MI:SS'), 100,
     542669, 348, 'IsActive', 20, NULL, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     'Y', 'de.metas.connecttransport', 'NP', 0, 'Y', 'XX'),
(594090 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:29','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:30','YYYY-MM-DD HH24:MI:SS'), 100,
     542669, 245, 'Created', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'XX'),
(594091 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:31','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:32','YYYY-MM-DD HH24:MI:SS'), 100,
     542669, 246, 'CreatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'XX'),
(594092 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:33','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:34','YYYY-MM-DD HH24:MI:SS'), 100,
     542669, 607, 'Updated', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'XX'),
(594093 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:35','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:36','YYYY-MM-DD HH24:MI:SS'), 100,
     542669, 608, 'UpdatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'XX'),
(594094 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:37','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:38','YYYY-MM-DD HH24:MI:SS'), 100,
     542669, 290, 'DocumentNo', 10, NULL, NULL, 30,
     'N', 'N', 'Y', 'N', 'N', 'Y', 10,
     'Y', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'XX'),
(594095 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:39','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:40','YYYY-MM-DD HH24:MI:SS'), 100,
     542669, 581677, 'M_Delivery_Planning_ID', 30, NULL, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'XX'),
(594096 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:41','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:42','YYYY-MM-DD HH24:MI:SS'), 100,
     542669, 561, 'C_OrderLine_ID', 30, NULL, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'XX'),
(594097 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:43','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:44','YYYY-MM-DD HH24:MI:SS'), 100,
     542669, 585776, 'CT_PieceNo', 11, NULL, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'XX'),
(594098 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:45','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:46','YYYY-MM-DD HH24:MI:SS'), 100,
     542669, 585777, 'CT_LastPrintedAt', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0, 'Y', 'XX'),
(594099 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 14:00:47','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:48','YYYY-MM-DD HH24:MI:SS'), 100,
     542669, 585778, 'CT_PrintCount', 11, NULL, NULL, 10,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     '0', 'de.metas.connecttransport', 'NP', 0, 'Y', 'XX');

INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID = 542669
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 5. Label ID: document sequence for CT_TourLabel.DocumentNo with prefix T (PO.saveNew needs an AD_Sequence named DocumentNo_<TableName>
-- when IsUseDocSequence = 'Y'); T1000000, T1000001, ...
INSERT INTO AD_Sequence (AD_Client_ID, AD_Org_ID, AD_Sequence_ID, Created, CreatedBy, Updated, UpdatedBy,
                         CurrentNext, CurrentNextSys, IncrementNo, IsActive, IsAudited, IsAutoSequence, IsTableID,
                         Name, Description, Prefix, StartNo)
VALUES (0, 0, 556663 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 14:00:49','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 14:00:50','YYYY-MM-DD HH24:MI:SS'), 100,
        1000000, 50000, 1, 'Y', 'N', 'Y', 'N',
        'DocumentNo_CT_TourLabel', 'Label ID of the Connect-Transport tour labels', 'T', 1000000);

UPDATE AD_Column SET IsUseDocSequence = 'Y', Updated = TO_TIMESTAMP('2026-12-28 14:00:51','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Column_ID = 594094;

-- 6. Propagate element translations to the columns
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID)
FROM (VALUES (585775), (585776), (585777), (585778)) AS x(AD_Element_ID);
