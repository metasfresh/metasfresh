-- Master data for transmitting orders to a carrier system (used by the Connect-Transport interface), with vendor-neutral names:
--   M_Shipper.OrderCutOffTime / OrderTransmissionStartTime (optional, no default: a shipper without cut-off time is not transmitted on a schedule),
--   M_Shipper.ShipperGateway list value 'connecttransport' (a shipper is handled by Connect-Transport iff it has this gateway),
--   M_Tour.TourType and its order override C_Order.TourType (neutral list "TourType" 542170, Connect-Transport migration 5838670),
--   C_BPartner_Location.DeliveryInfo (standing delivery note of the address; reuses the existing AD_Element DeliveryInfo 578126, as on C_Order),
--   M_Warehouse.CarrierPlaceId (the warehouse as a place in the carrier system),
--   C_OLCand/C_OrderLine.EndCustomerReference (ONE AD_Element shared by both),
-- plus the Connect-Transport-owned C_BPartner_Location.CT_TourType (integration state, EntityType de.metas.connecttransport, force-included)
-- and table CT_DepotTimeWindow. DeliveryInfo and EndCustomerReference are PersonalDataCategory P: free text that can carry names or number plates.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838710
--   AD_Element 585735
--   AD_Element 585736
--   AD_Element 585737
--   AD_Element 585738
--   AD_Element 585739
--   AD_Element 585704
--   AD_Element 585705
--   AD_Element 585706
--   AD_Ref_List 544423
--   AD_Table 542663
--   AD_Column 593928
--   AD_Column 593998
--   AD_Column 593999
--   AD_Column 594000
--   AD_Column 594001
--   AD_Column 594002
--   AD_Column 594003
--   AD_Column 594004
--   AD_Column 594005
--   AD_Column 593944
--   AD_Column 593945
--   AD_Column 593946
--   AD_Column 593947
--   AD_Column 593948
--   AD_Column 593949
--   AD_Column 593950
--   AD_Column 593951
--   AD_Column 593952
--   AD_Column 593953
--   AD_Column 593954
--   AD_Column 593955

-- 1. Physical objects (DDL first, before any row-DML)
ALTER TABLE C_BPartner_Location ADD COLUMN CT_TourType CHAR(1);
ALTER TABLE C_BPartner_Location ADD COLUMN DeliveryInfo VARCHAR(255);
ALTER TABLE C_Order ADD COLUMN TourType CHAR(1);
ALTER TABLE M_Warehouse ADD COLUMN CarrierPlaceId VARCHAR(20);
ALTER TABLE M_Shipper ADD COLUMN OrderCutOffTime TIMESTAMP WITHOUT TIME ZONE;
ALTER TABLE M_Shipper ADD COLUMN OrderTransmissionStartTime TIMESTAMP WITHOUT TIME ZONE;
ALTER TABLE M_Tour ADD COLUMN TourType CHAR(1);
ALTER TABLE C_OLCand ADD COLUMN EndCustomerReference VARCHAR(255);
ALTER TABLE C_OrderLine ADD COLUMN EndCustomerReference VARCHAR(255);

CREATE TABLE CT_DepotTimeWindow
(
    CT_DepotTimeWindow_ID NUMERIC(10)              NOT NULL,
    AD_Client_ID          NUMERIC(10)              NOT NULL,
    AD_Org_ID             NUMERIC(10)              NOT NULL,
    IsActive              CHAR(1)                  NOT NULL DEFAULT 'Y',
    Created               TIMESTAMP WITH TIME ZONE NOT NULL,
    CreatedBy             NUMERIC(10)              NOT NULL,
    Updated               TIMESTAMP WITH TIME ZONE NOT NULL,
    UpdatedBy             NUMERIC(10)              NOT NULL,
    M_Warehouse_ID        NUMERIC(10)              NOT NULL,
    M_Tour_ID             NUMERIC(10)              NOT NULL,
    CT_TimeEarliest       TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    CT_TimeLatest         TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    CONSTRAINT CT_DepotTimeWindow_key PRIMARY KEY (CT_DepotTimeWindow_ID),
    CONSTRAINT CT_DepotTimeWindow_IsActive_check CHECK (IsActive IN ('Y', 'N')),
    CONSTRAINT MWarehouse_CTDepotTimeWindow FOREIGN KEY (M_Warehouse_ID) REFERENCES M_Warehouse (M_Warehouse_ID) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT MTour_CTDepotTimeWindow FOREIGN KEY (M_Tour_ID) REFERENCES M_Tour (M_Tour_ID) DEFERRABLE INITIALLY DEFERRED
);

COMMENT ON TABLE CT_DepotTimeWindow IS 'Depot time window (earliest/latest) per warehouse and tour for Connect-Transport.';

CREATE UNIQUE INDEX CT_DepotTimeWindow_Warehouse_Tour ON CT_DepotTimeWindow (M_Warehouse_ID, M_Tour_ID);

-- 2. AD_Table (cloned from X_TableTemplate 540290)
INSERT INTO AD_Table (AD_Table_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, TableName, AccessLevel, IsView, IsSecurityEnabled, IsChangeLog, IsDeleteable,
                      IsHighVolume, LoadSeq, EntityType, ImportTable)
VALUES (542663 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:12','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:12','YYYY-MM-DD HH24:MI:SS'), 100,
        'CT-Depot-Zeitfenster', 'CT_DepotTimeWindow', '3', 'N', 'Y', 'Y', 'Y',
        'N', 0, 'D', 'N');

-- 3. AD_Element (+ translations for all system languages)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585738 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:19','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:19','YYYY-MM-DD HH24:MI:SS'), 100, 'CarrierPlaceId', 'Platz-ID beim Transportdienstleister', 'Platz-ID beim Transportdienstleister', 'Kennung dieses Lagers als Platz (Depot) im System des Transportdienstleisters.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585738
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Carrier place ID', PrintName = 'Carrier place ID', Description = 'Identifier of this warehouse as a place (depot) in the system of the carrier.', Updated = TO_TIMESTAMP('2026-12-06 11:00:20','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585738;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:21','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585738;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585737 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:22','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:22','YYYY-MM-DD HH24:MI:SS'), 100, 'TourType', 'Tourart', 'Tourart', 'Art der Tour: Tagtour oder Nachttour.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585737
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Tour type', PrintName = 'Tour type', Description = 'Type of the tour: day tour or night tour.', Updated = TO_TIMESTAMP('2026-12-06 11:00:23','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585737;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:24','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585737;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585735 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:25','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:25','YYYY-MM-DD HH24:MI:SS'), 100, 'OrderCutOffTime', 'Auftragsannahmeschluss', 'Auftragsannahmeschluss', 'Uhrzeit, bis zu der Aufträge für die Tour des Tages an den Transportdienstleister übermittelt werden. Leer: für diesen Lieferweg werden keine Aufträge nach Zeitplan übermittelt.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585735
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Order cut-off time', PrintName = 'Order cut-off time', Description = 'Time of day until which orders are transmitted to the carrier for the tour of the day. Empty: no orders of this shipper are transmitted on a schedule.', Updated = TO_TIMESTAMP('2026-12-06 11:00:26','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585735;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:27','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585735;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585736 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:28','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:28','YYYY-MM-DD HH24:MI:SS'), 100, 'OrderTransmissionStartTime', 'Beginn Auftragsübermittlung', 'Beginn Auftragsübermittlung', 'Uhrzeit, ab der Aufträge an den Transportdienstleister übermittelt werden.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585736
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Order transmission start time', PrintName = 'Order transmission start time', Description = 'Time of day from which orders are transmitted to the carrier.', Updated = TO_TIMESTAMP('2026-12-06 11:00:29','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585736;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:30','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585736;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585739 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:46','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:46','YYYY-MM-DD HH24:MI:SS'), 100, 'EndCustomerReference', 'Kommission', 'Kommission', 'Referenz des Endkunden zur Auftragsposition (z. B. Name oder Kennzeichen), die an den Transportdienstleister übergeben wird.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585739
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'End customer reference', PrintName = 'End customer reference', Description = 'Reference of the end customer for the order line (e.g. name or number plate), passed on to the carrier.', Updated = TO_TIMESTAMP('2026-12-06 11:00:47','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585739;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:48','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585739;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585704 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:49','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:49','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_DepotTimeWindow_ID', 'CT Depot-Zeitfenster', 'CT Depot-Zeitfenster', 'Zeitfenster eines Depots für eine Tour in Connect-Transport.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585704
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT depot time window', PrintName = 'CT depot time window', Description = 'Time window of a depot for a tour in Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 11:00:50','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585704;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:51','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585704;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585705 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:52','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:52','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_TimeEarliest', 'CT frühestens', 'CT frühestens', 'Früheste Uhrzeit des Zeitfensters.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585705
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT earliest', PrintName = 'CT earliest', Description = 'Earliest time of the window.', Updated = TO_TIMESTAMP('2026-12-06 11:00:53','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585705;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:54','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585705;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585706 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:55','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:55','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_TimeLatest', 'CT spätestens', 'CT spätestens', 'Späteste Uhrzeit des Zeitfensters.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585706
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT latest', PrintName = 'CT latest', Description = 'Latest time of the window.', Updated = TO_TIMESTAMP('2026-12-06 11:00:56','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585706;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:57','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585706;

-- 3b. M_Shipper.ShipperGateway list value: Connect-Transport
INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (540808, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:57','YYYY-MM-DD HH24:MI:SS'), 100, 'Connect-Transport', TO_TIMESTAMP('2026-12-06 11:00:57','YYYY-MM-DD HH24:MI:SS'), 100, 544423 /*From ID Server*/, 'ConnectTransport', 'connecttransport', 0, 'de.metas.connecttransport');
INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'Y', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544423
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);

-- 4. AD_Column + AD_Column_Trl
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version, IsForceIncludeInGeneratedModel)
VALUES (593928 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:58','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:58','YYYY-MM-DD HH24:MI:SS'), 100, 293, 585666, 'CT_TourType', 17, 542170, NULL, 1, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'de.metas.connecttransport', 'NP', 0, 'Y');
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (594003 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:00','YYYY-MM-DD HH24:MI:SS'), 100, 293, 578126, 'DeliveryInfo', 10, NULL, NULL, 255, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'P', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (594001 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:01','YYYY-MM-DD HH24:MI:SS'), 100, 259, 585737, 'TourType', 17, 542170, NULL, 1, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version, CloningStrategy)
VALUES (594002 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:02','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:02','YYYY-MM-DD HH24:MI:SS'), 100, 190, 585738, 'CarrierPlaceId', 10, NULL, NULL, 20, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0, 'SK');
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593998 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:04','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:04','YYYY-MM-DD HH24:MI:SS'), 100, 253, 585735, 'OrderCutOffTime', 24, NULL, NULL, 7, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593999 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:05','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:05','YYYY-MM-DD HH24:MI:SS'), 100, 253, 585736, 'OrderTransmissionStartTime', 24, NULL, NULL, 7, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (594000 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:10','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:10','YYYY-MM-DD HH24:MI:SS'), 100, 540294, 585737, 'TourType', 17, 542170, NULL, 1, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version, IsRestAPICustomColumn)
VALUES (594004 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:12','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:12','YYYY-MM-DD HH24:MI:SS'), 100, 540244, 585739, 'EndCustomerReference', 10, NULL, NULL, 255, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'P', 0, 'Y');
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version, IsRestAPICustomColumn)
VALUES (594005 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:13','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:13','YYYY-MM-DD HH24:MI:SS'), 100, 260, 585739, 'EndCustomerReference', 10, NULL, NULL, 255, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'P', 0, 'Y');
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593944 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:14','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:14','YYYY-MM-DD HH24:MI:SS'), 100, 542663, 585704, 'CT_DepotTimeWindow_ID', 13, NULL, NULL, 10, 'Y', 'N', 'Y', 'N', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593945 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:15','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:15','YYYY-MM-DD HH24:MI:SS'), 100, 542663, 102, 'AD_Client_ID', 19, NULL, NULL, 10, 'N', 'N', 'Y', 'N', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593946 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:16','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:16','YYYY-MM-DD HH24:MI:SS'), 100, 542663, 113, 'AD_Org_ID', 30, NULL, NULL, 10, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'Y', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593947 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:17','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:17','YYYY-MM-DD HH24:MI:SS'), 100, 542663, 348, 'IsActive', 20, NULL, NULL, 1, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', 'Y', 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593948 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:18','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:18','YYYY-MM-DD HH24:MI:SS'), 100, 542663, 245, 'Created', 16, NULL, NULL, 29, 'N', 'N', 'Y', 'N', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593949 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:19','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:19','YYYY-MM-DD HH24:MI:SS'), 100, 542663, 246, 'CreatedBy', 18, 110, NULL, 10, 'N', 'N', 'Y', 'N', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593950 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:20','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:20','YYYY-MM-DD HH24:MI:SS'), 100, 542663, 607, 'Updated', 16, NULL, NULL, 29, 'N', 'N', 'Y', 'N', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593951 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:21','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:21','YYYY-MM-DD HH24:MI:SS'), 100, 542663, 608, 'UpdatedBy', 18, 110, NULL, 10, 'N', 'N', 'Y', 'N', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593952 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:22','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:22','YYYY-MM-DD HH24:MI:SS'), 100, 542663, 459, 'M_Warehouse_ID', 19, NULL, NULL, 10, 'N', 'Y', 'Y', 'N', 'N', 'N', NULL, 'Y', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593953 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:23','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:23','YYYY-MM-DD HH24:MI:SS'), 100, 542663, 541366, 'M_Tour_ID', 19, NULL, NULL, 10, 'N', 'N', 'Y', 'N', 'N', 'Y', 10, 'Y', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593954 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:24','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:24','YYYY-MM-DD HH24:MI:SS'), 100, 542663, 585705, 'CT_TimeEarliest', 24, NULL, NULL, 7, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593955 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:25','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:25','YYYY-MM-DD HH24:MI:SS'), 100, 542663, 585706, 'CT_TimeLatest', 24, NULL, NULL, 7, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID IN (190, 253, 259, 260, 293, 540244, 540294, 542663)
  AND t.AD_Column_ID IN (593928, 594003, 594001, 594002, 593998, 593999, 594000, 594004, 594005, 593944, 593945, 593946, 593947, 593948, 593949, 593950, 593951, 593952, 593953, 593954, 593955)
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 5. Propagate element translations to the columns
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID)
FROM (VALUES (578126), (585738), (585737), (585735), (585736), (585739), (585704), (585705), (585706), (585666)) AS x(AD_Element_ID);
