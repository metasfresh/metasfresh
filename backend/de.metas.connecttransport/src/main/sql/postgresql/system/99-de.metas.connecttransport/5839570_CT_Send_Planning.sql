-- Connect-Transport (CT): CT_Send_Planning = the snapshot of a send, i.e. the delivery plannings its file was built from (ids only, no
-- personal data). Written in the send's own transaction under the run's lock. The file, the lock of a successful final send and the
-- re-upload notice are all derived from this snapshot, so an overlapping send of the same run that re-keys the plannings
-- (M_Delivery_Planning.CT_Send_ID) can neither shrink an earlier file nor leave an order of a successful final file unlocked.
-- A child table instead of an id-list column: the usual metasfresh way to hold a set of record references (FKs, joins, sub-queries).
-- Internal technical table: written by the send code, read by the export / lock / notice code only; no window (like CT_Send), no AD_Field.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5839570 (file prefix)
--   AD_Table 542665
--   AD_Element 585722 (CT_Send_Planning_ID)
--   AD_Column 593974 .. 593983 (one call each)
-- Reuses AD_Element 585684 (CT_Send_ID) and 581677 (M_Delivery_Planning_ID).

-- 1. Physical table (DDL first)
CREATE TABLE CT_Send_Planning
(
    CT_Send_Planning_ID    NUMERIC(10)              NOT NULL,
    AD_Client_ID           NUMERIC(10)              NOT NULL,
    AD_Org_ID              NUMERIC(10)              NOT NULL,
    IsActive               CHAR(1)                  NOT NULL DEFAULT 'Y',
    Created                TIMESTAMP WITH TIME ZONE NOT NULL,
    CreatedBy              NUMERIC(10)              NOT NULL,
    Updated                TIMESTAMP WITH TIME ZONE NOT NULL,
    UpdatedBy              NUMERIC(10)              NOT NULL,
    CT_Send_ID             NUMERIC(10)              NOT NULL,
    M_Delivery_Planning_ID NUMERIC(10)              NOT NULL,
    CONSTRAINT CT_Send_Planning_key PRIMARY KEY (CT_Send_Planning_ID),
    CONSTRAINT CT_Send_Planning_IsActive_check CHECK (IsActive IN ('Y', 'N')),
    CONSTRAINT CTSend_CTSendPlanning FOREIGN KEY (CT_Send_ID) REFERENCES CT_Send (CT_Send_ID) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT MDeliveryPlanning_CTSendPlanning FOREIGN KEY (M_Delivery_Planning_ID) REFERENCES M_Delivery_Planning (M_Delivery_Planning_ID) DEFERRABLE INITIALLY DEFERRED
);
CREATE UNIQUE INDEX CT_Send_Planning_Send_Planning_UQ ON CT_Send_Planning (CT_Send_ID, M_Delivery_Planning_ID);
COMMENT ON TABLE CT_Send_Planning IS 'The delivery plannings a Connect-Transport send was built from (snapshot of the send, ids only).';

-- 2. AD_Table
INSERT INTO AD_Table (AD_Table_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, TableName, AccessLevel, IsView, IsSecurityEnabled, IsChangeLog, IsDeleteable,
                      IsHighVolume, LoadSeq, EntityType, ImportTable)
VALUES (542665 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100,
        'CT-Versand Lieferplanung', 'CT_Send_Planning', '3', 'N', 'N', 'N', 'Y',
        'N', 0, 'de.metas.connecttransport', 'N');

-- 3. AD_Element of the key
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585722 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_Send_Planning_ID', 'CT-Versand Lieferplanung', 'CT-Versand Lieferplanung', 'Eine Lieferplanung, aus der die Datei eines Connect-Transport-Versands erstellt wurde.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585722
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT send planning', PrintName = 'CT send planning', Description = 'A delivery planning the file of a Connect-Transport send was built from.', Updated = TO_TIMESTAMP('2026-12-10 10:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585722;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-10 10:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585722;

-- 4. AD_Column (all NP: ids and standard columns only)
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES
(593974 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 10:00:04','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 10:00:04','YYYY-MM-DD HH24:MI:SS'), 100,
     542665, 585722, 'CT_Send_Planning_ID', 13, NULL, NULL, 10,
     'Y', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593975 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 10:00:05','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 10:00:05','YYYY-MM-DD HH24:MI:SS'), 100,
     542665, 102, 'AD_Client_ID', 19, NULL, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593976 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 10:00:06','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 10:00:06','YYYY-MM-DD HH24:MI:SS'), 100,
     542665, 113, 'AD_Org_ID', 30, NULL, NULL, 10,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593977 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 10:00:07','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 10:00:07','YYYY-MM-DD HH24:MI:SS'), 100,
     542665, 348, 'IsActive', 20, NULL, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     'Y', 'de.metas.connecttransport', 'NP', 0),
(593978 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 10:00:08','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 10:00:08','YYYY-MM-DD HH24:MI:SS'), 100,
     542665, 245, 'Created', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593979 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 10:00:09','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 10:00:09','YYYY-MM-DD HH24:MI:SS'), 100,
     542665, 246, 'CreatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593980 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 10:00:10','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 10:00:10','YYYY-MM-DD HH24:MI:SS'), 100,
     542665, 607, 'Updated', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593981 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 10:00:11','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 10:00:11','YYYY-MM-DD HH24:MI:SS'), 100,
     542665, 608, 'UpdatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593982 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 10:00:12','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 10:00:12','YYYY-MM-DD HH24:MI:SS'), 100,
     542665, 585684, 'CT_Send_ID', 19, NULL, NULL, 10,
     'N', 'Y', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0),
(593983 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-10 10:00:13','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-10 10:00:13','YYYY-MM-DD HH24:MI:SS'), 100,
     542665, 581677, 'M_Delivery_Planning_ID', 19, NULL, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'de.metas.connecttransport', 'NP', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID = 542665
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 5. Propagate element translations to the columns
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID)
FROM (VALUES (585722), (585684), (581677)) AS x(AD_Element_ID);
