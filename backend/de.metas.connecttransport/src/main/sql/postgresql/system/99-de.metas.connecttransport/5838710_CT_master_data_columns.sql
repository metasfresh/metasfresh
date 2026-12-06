-- Connect-Transport (CT): master data columns (tour type, cut-off, depot, driver note, commission text) and table CT_DepotTimeWindow.
-- Reuses AD_Reference 542162 (CT Tour Type) and AD_Element CT_TourType 585666 (Connect-Transport migration 5838670).
-- CT_CommissionText: ONE AD_Element shared by C_OLCand and C_OrderLine.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838710
--   AD_Element 585692
--   AD_Element 585693
--   AD_Element 585694
--   AD_Element 585695
--   AD_Element 585696
--   AD_Element 585697
--   AD_Element 585698
--   AD_Element 585699
--   AD_Element 585700
--   AD_Element 585701
--   AD_Element 585702
--   AD_Element 585703
--   AD_Element 585704
--   AD_Element 585705
--   AD_Element 585706
--   AD_Table 542663
--   AD_Column 593928
--   AD_Column 593929
--   AD_Column 593930
--   AD_Column 593931
--   AD_Column 593932
--   AD_Column 593933
--   AD_Column 593934
--   AD_Column 593935
--   AD_Column 593936
--   AD_Column 593937
--   AD_Column 593938
--   AD_Column 593939
--   AD_Column 593940
--   AD_Column 593941
--   AD_Column 593942
--   AD_Column 593943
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
ALTER TABLE C_BPartner_Location ADD COLUMN IsCT_ReifenexpressAllowed CHAR(1) NOT NULL DEFAULT 'N';
ALTER TABLE C_BPartner_Location ADD CONSTRAINT C_BPartner_Location_IsCT_ReifenexpressAllowed_Check CHECK (IsCT_ReifenexpressAllowed IN ('Y','N'));
ALTER TABLE C_BPartner_Location ADD COLUMN CT_DriverNote VARCHAR(255);
ALTER TABLE C_Order ADD COLUMN CT_TourType CHAR(1);
ALTER TABLE M_Warehouse ADD COLUMN CT_PlaceId VARCHAR(20);
ALTER TABLE M_Shipper ADD COLUMN IsCT_Enabled CHAR(1) NOT NULL DEFAULT 'N';
ALTER TABLE M_Shipper ADD CONSTRAINT M_Shipper_IsCT_Enabled_Check CHECK (IsCT_Enabled IN ('Y','N'));
ALTER TABLE M_Shipper ADD COLUMN CT_CutOffTime TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1970-01-01 14:30:00.000000';
ALTER TABLE M_Shipper ADD COLUMN CT_SendStartTime TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1970-01-01 06:30:00.000000';
ALTER TABLE M_Shipper ADD COLUMN CT_FinalSendDelayMin NUMERIC(10) NOT NULL DEFAULT 10;
ALTER TABLE M_Shipper ADD COLUMN CT_FinalSendRetryMin NUMERIC(10) NOT NULL DEFAULT 5;
ALTER TABLE M_Shipper ADD COLUMN CT_FinalSendDeadlineMin NUMERIC(10) NOT NULL DEFAULT 60;
ALTER TABLE M_Shipper ADD COLUMN CT_DeliveryAgreementText VARCHAR(255) NOT NULL DEFAULT 'Wie vertraglich vereinbart';
ALTER TABLE M_Tour ADD COLUMN CT_TourType CHAR(1);
ALTER TABLE C_BPartner ADD COLUMN IsCT_PriceInItemText CHAR(1) NOT NULL DEFAULT 'N';
ALTER TABLE C_BPartner ADD CONSTRAINT C_BPartner_IsCT_PriceInItemText_Check CHECK (IsCT_PriceInItemText IN ('Y','N'));
ALTER TABLE C_OLCand ADD COLUMN CT_CommissionText VARCHAR(255);
ALTER TABLE C_OrderLine ADD COLUMN CT_CommissionText VARCHAR(255);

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
VALUES (585692 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:13','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:13','YYYY-MM-DD HH24:MI:SS'), 100, 'IsCT_ReifenexpressAllowed', 'CT Reifenexpress erlaubt', 'CT Reifenexpress erlaubt', 'Der Lieferort darf per Reifenexpress (Connect-Transport) beliefert werden.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585692
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT Reifenexpress allowed', PrintName = 'CT Reifenexpress allowed', Description = 'The delivery location may be served via Reifenexpress (Connect-Transport).', Updated = TO_TIMESTAMP('2026-12-06 11:00:14','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585692;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585692;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585693 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:16','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:16','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_DriverNote', 'CT Fahrerhinweis', 'CT Fahrerhinweis', 'Hinweis für den Fahrer zu diesem Lieferort.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585693
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT driver note', PrintName = 'CT driver note', Description = 'Note for the driver about this delivery location.', Updated = TO_TIMESTAMP('2026-12-06 11:00:17','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585693;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:18','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585693;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585694 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:19','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:19','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_PlaceId', 'CT Platz-ID', 'CT Platz-ID', 'Platz-ID des Lagers in Connect-Transport.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585694
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT place ID', PrintName = 'CT place ID', Description = 'Place ID of the warehouse in Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 11:00:20','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585694;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:21','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585694;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585695 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:22','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:22','YYYY-MM-DD HH24:MI:SS'), 100, 'IsCT_Enabled', 'CT aktiv', 'CT aktiv', 'Der Lieferweg wird über Connect-Transport abgewickelt.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585695
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT enabled', PrintName = 'CT enabled', Description = 'The shipper is handled via Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 11:00:23','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585695;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:24','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585695;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585696 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:25','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:25','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_CutOffTime', 'CT Annahmeschluss', 'CT Annahmeschluss', 'Uhrzeit des Annahmeschlusses für den Versand an Connect-Transport.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585696
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT cut-off time', PrintName = 'CT cut-off time', Description = 'Cut-off time for the send to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 11:00:26','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585696;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:27','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585696;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585697 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:28','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:28','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_SendStartTime', 'CT Versandbeginn', 'CT Versandbeginn', 'Uhrzeit, ab der stündlich an Connect-Transport gesendet wird.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585697
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT send start time', PrintName = 'CT send start time', Description = 'Time of day from which sends to Connect-Transport run hourly.', Updated = TO_TIMESTAMP('2026-12-06 11:00:29','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585697;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:30','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585697;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585698 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:31','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:31','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_FinalSendDelayMin', 'CT Verzögerung Endversand (Min.)', 'CT Verzögerung Endversand (Min.)', 'Minuten nach Annahmeschluss bis zum endgültigen Versand.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585698
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT final send delay (min)', PrintName = 'CT final send delay (min)', Description = 'Minutes after the cut-off until the final send.', Updated = TO_TIMESTAMP('2026-12-06 11:00:32','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585698;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:33','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585698;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585699 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:34','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:34','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_FinalSendRetryMin', 'CT Wiederholung Endversand (Min.)', 'CT Wiederholung Endversand (Min.)', 'Minuten zwischen Wiederholungen des endgültigen Versands bei Fehlern.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585699
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT final send retry (min)', PrintName = 'CT final send retry (min)', Description = 'Minutes between retries of a failed final send.', Updated = TO_TIMESTAMP('2026-12-06 11:00:35','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585699;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:36','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585699;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585700 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:37','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:37','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_FinalSendDeadlineMin', 'CT Frist Endversand (Min.)', 'CT Frist Endversand (Min.)', 'Minuten nach Annahmeschluss, bis zu denen der endgültige Versand wiederholt wird.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585700
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT final send deadline (min)', PrintName = 'CT final send deadline (min)', Description = 'Minutes after the cut-off until which the final send is retried.', Updated = TO_TIMESTAMP('2026-12-06 11:00:38','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585700;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:39','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585700;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585701 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:40','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:40','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_DeliveryAgreementText', 'CT Liefervereinbarung', 'CT Liefervereinbarung', 'Text zur Liefervereinbarung, der an Connect-Transport übergeben wird.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585701
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT delivery agreement text', PrintName = 'CT delivery agreement text', Description = 'Delivery agreement text passed to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 11:00:41','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585701;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:42','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585701;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585702 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:43','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:43','YYYY-MM-DD HH24:MI:SS'), 100, 'IsCT_PriceInItemText', 'CT Preis im Artikeltext', 'CT Preis im Artikeltext', 'Der Preis wird im Artikeltext an Connect-Transport übergeben.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585702
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT price in item text', PrintName = 'CT price in item text', Description = 'The price is passed to Connect-Transport in the item text.', Updated = TO_TIMESTAMP('2026-12-06 11:00:44','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585702;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:45','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585702;
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585703 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:46','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:46','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_CommissionText', 'CT Kommissionstext', 'CT Kommissionstext', 'Kommissionstext der Auftragsposition für Connect-Transport.', 'D');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585703
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT commission text', PrintName = 'CT commission text', Description = 'Commission text of the order line for Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 11:00:47','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585703;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 11:00:48','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585703;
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

-- 4. AD_Column + AD_Column_Trl
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593928 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:58','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:58','YYYY-MM-DD HH24:MI:SS'), 100, 293, 585666, 'CT_TourType', 17, 542162, NULL, 1, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593929 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:00:59','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:00:59','YYYY-MM-DD HH24:MI:SS'), 100, 293, 585692, 'IsCT_ReifenexpressAllowed', 20, NULL, NULL, 1, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', 'N', 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593930 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:00','YYYY-MM-DD HH24:MI:SS'), 100, 293, 585693, 'CT_DriverNote', 10, NULL, NULL, 255, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593931 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:01','YYYY-MM-DD HH24:MI:SS'), 100, 259, 585666, 'CT_TourType', 17, 542162, NULL, 1, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version, CloningStrategy)
VALUES (593932 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:02','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:02','YYYY-MM-DD HH24:MI:SS'), 100, 190, 585694, 'CT_PlaceId', 10, NULL, NULL, 20, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0, 'SK');
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version, CloningStrategy)
VALUES (593933 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:03','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:03','YYYY-MM-DD HH24:MI:SS'), 100, 253, 585695, 'IsCT_Enabled', 20, NULL, NULL, 1, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', 'N', 'D', 'NP', 0, 'SK');
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593934 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:04','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:04','YYYY-MM-DD HH24:MI:SS'), 100, 253, 585696, 'CT_CutOffTime', 24, NULL, NULL, 7, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', '1970-01-01 14:30:00.000000', 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593935 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:05','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:05','YYYY-MM-DD HH24:MI:SS'), 100, 253, 585697, 'CT_SendStartTime', 24, NULL, NULL, 7, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', '1970-01-01 06:30:00.000000', 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593936 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:06','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:06','YYYY-MM-DD HH24:MI:SS'), 100, 253, 585698, 'CT_FinalSendDelayMin', 11, NULL, NULL, 10, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', '10', 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593937 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:07','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:07','YYYY-MM-DD HH24:MI:SS'), 100, 253, 585699, 'CT_FinalSendRetryMin', 11, NULL, NULL, 10, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', '5', 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593938 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:08','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:08','YYYY-MM-DD HH24:MI:SS'), 100, 253, 585700, 'CT_FinalSendDeadlineMin', 11, NULL, NULL, 10, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', '60', 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593939 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:09','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:09','YYYY-MM-DD HH24:MI:SS'), 100, 253, 585701, 'CT_DeliveryAgreementText', 10, NULL, NULL, 255, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', 'Wie vertraglich vereinbart', 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593940 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:10','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:10','YYYY-MM-DD HH24:MI:SS'), 100, 540294, 585666, 'CT_TourType', 17, 542162, NULL, 1, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES (593941 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:11','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:11','YYYY-MM-DD HH24:MI:SS'), 100, 291, 585702, 'IsCT_PriceInItemText', 20, NULL, NULL, 1, 'N', 'N', 'Y', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', 'N', 'D', 'NP', 0);
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version, IsRestAPICustomColumn)
VALUES (593942 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:12','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:12','YYYY-MM-DD HH24:MI:SS'), 100, 540244, 585703, 'CT_CommissionText', 10, NULL, NULL, 255, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0, 'Y');
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength, IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo, IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, DefaultValue, EntityType, PersonalDataCategory, Version, IsRestAPICustomColumn)
VALUES (593943 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 11:01:13','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 11:01:13','YYYY-MM-DD HH24:MI:SS'), 100, 260, 585703, 'CT_CommissionText', 10, NULL, NULL, 255, 'N', 'N', 'N', 'Y', 'N', 'N', NULL, 'N', 'N', 'N', 'Y', NULL, 'D', 'NP', 0, 'Y');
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
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID IN (190, 253, 259, 260, 291, 293, 540244, 540294, 542663)
  AND t.AD_Column_ID IN (593928, 593929, 593930, 593931, 593932, 593933, 593934, 593935, 593936, 593937, 593938, 593939, 593940, 593941, 593942, 593943, 593944, 593945, 593946, 593947, 593948, 593949, 593950, 593951, 593952, 593953, 593954, 593955)
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 5. Propagate element translations to the columns
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID)
FROM (VALUES (585692), (585693), (585694), (585695), (585696), (585697), (585698), (585699), (585700), (585701), (585702), (585703), (585704), (585705), (585706), (585666)) AS x(AD_Element_ID);
