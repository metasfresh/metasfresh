-- Connect-Transport (CT): M_ReturnPickup = a return pickup the back office enters (one row = one product to fetch from a customer).
-- metasfresh sends it to Connect-Transport together with a delivery to the same address; CT's result comes back onto it; "goods received"
-- creates the customer return from it. Neutral table name (no CT_ prefix); only its Connect-Transport stop-state columns carry CT_.
-- The CT_* / IsCT_FinalSent columns have the same names and AD_Elements as on M_Delivery_Planning.
-- ReturnPickupStatus: O open, S sent, P picked up, R received, X cancelled (R and X are final).
-- The entry columns and IsActive are read-only unless the stored status is open (@ReturnPickupStatus/O@!O): an inactive pickup is in no file
-- and gets no Connect-Transport result.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5842460 (file prefix)
--   AD_Table 542668
--   AD_Element 585770 (M_ReturnPickup_ID), 585771 (ReturnPickupStatus), 585772 (Return_InOut_ID)
--   AD_Reference 542172 (ReturnPickupStatus list)
--   AD_Ref_List 544432 .. 544436 (one call each)
--   AD_Column 594057 .. 594083 (one call each)
-- Reuses AD_Element 187 (C_BPartner_ID), 189 (C_BPartner_Location_ID), 1026 (M_InOutLine_ID), 454 (M_Product_ID), 526 (Qty), 215 (C_UOM_ID),
-- 275 (Description) and the CT elements of M_Delivery_Planning: 585663 (CT_StopKey), 585664 (CT_RunDate), 585665 (CT_DeliveryDate),
-- 585666 (CT_TourType), 585684 (CT_Send_ID), 585668 (IsCT_FinalSent), 585754 (CT_ResultCode), 585755 (CT_ResultAt), 585756 (CT_LastEventAt),
-- 585719 (CT_ReEntryFromRunDate).

-- 1. Physical table (DDL first)
CREATE TABLE M_ReturnPickup
(
    M_ReturnPickup_ID      NUMERIC(10)              NOT NULL,
    AD_Client_ID           NUMERIC(10)              NOT NULL,
    AD_Org_ID              NUMERIC(10)              NOT NULL,
    IsActive               CHAR(1)                  NOT NULL DEFAULT 'Y',
    Created                TIMESTAMP WITH TIME ZONE NOT NULL,
    CreatedBy              NUMERIC(10)              NOT NULL,
    Updated                TIMESTAMP WITH TIME ZONE NOT NULL,
    UpdatedBy              NUMERIC(10)              NOT NULL,
    C_BPartner_ID          NUMERIC(10)              NOT NULL,
    C_BPartner_Location_ID NUMERIC(10)              NOT NULL,
    M_InOutLine_ID         NUMERIC(10),
    M_Product_ID           NUMERIC(10)              NOT NULL,
    Qty                    NUMERIC                  NOT NULL,
    C_UOM_ID               NUMERIC(10)              NOT NULL,
    Description            VARCHAR(1024),
    ReturnPickupStatus     CHAR(1)                  NOT NULL DEFAULT 'O',
    Return_InOut_ID        NUMERIC(10),
    CT_StopKey             VARCHAR(48),
    CT_RunDate             TIMESTAMP WITHOUT TIME ZONE,
    CT_DeliveryDate        TIMESTAMP WITHOUT TIME ZONE,
    CT_TourType            CHAR(1),
    CT_Send_ID             NUMERIC(10),
    IsCT_FinalSent         CHAR(1)                  NOT NULL DEFAULT 'N',
    CT_ResultCode          NUMERIC(10),
    CT_ResultAt            TIMESTAMP WITH TIME ZONE,
    CT_LastEventAt         TIMESTAMP WITH TIME ZONE,
    CT_ReEntryFromRunDate  TIMESTAMP WITHOUT TIME ZONE,
    CONSTRAINT M_ReturnPickup_key PRIMARY KEY (M_ReturnPickup_ID),
    CONSTRAINT M_ReturnPickup_IsActive_check CHECK (IsActive IN ('Y', 'N')),
    CONSTRAINT M_ReturnPickup_IsCT_FinalSent_check CHECK (IsCT_FinalSent IN ('Y', 'N')),
    CONSTRAINT M_ReturnPickup_ReturnPickupStatus_check CHECK (ReturnPickupStatus IN ('O', 'S', 'P', 'R', 'X')),
    CONSTRAINT M_ReturnPickup_CT_TourType_check CHECK (CT_TourType IN ('N', 'T')),
    CONSTRAINT CBPartner_MReturnPickup FOREIGN KEY (C_BPartner_ID) REFERENCES C_BPartner (C_BPartner_ID) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT CBPartnerLocation_MReturnPickup FOREIGN KEY (C_BPartner_Location_ID) REFERENCES C_BPartner_Location (C_BPartner_Location_ID) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT MInOutLine_MReturnPickup FOREIGN KEY (M_InOutLine_ID) REFERENCES M_InOutLine (M_InOutLine_ID) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT MProduct_MReturnPickup FOREIGN KEY (M_Product_ID) REFERENCES M_Product (M_Product_ID) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT CUOM_MReturnPickup FOREIGN KEY (C_UOM_ID) REFERENCES C_UOM (C_UOM_ID) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT ReturnInOut_MReturnPickup FOREIGN KEY (Return_InOut_ID) REFERENCES M_InOut (M_InOut_ID) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT CTSend_MReturnPickup FOREIGN KEY (CT_Send_ID) REFERENCES CT_Send (CT_Send_ID) DEFERRABLE INITIALLY DEFERRED
);
COMMENT ON TABLE M_ReturnPickup IS 'Return pickup: one product to fetch from a customer, sent to Connect-Transport together with a delivery to the same address.';

-- 2. AD_Table
INSERT INTO AD_Table (AD_Table_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, TableName, AccessLevel, IsView, IsSecurityEnabled, IsChangeLog, IsDeleteable,
                      IsHighVolume, LoadSeq, EntityType, ImportTable)
VALUES (542668 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100,
        'Rückholung', 'M_ReturnPickup', '3', 'N', 'N', 'Y', 'Y',
        'N', 0, 'de.metas.connecttransport', 'N');

-- 3. AD_Elements (de base; en_US and fr_CH translated)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585770 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:02','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:02','YYYY-MM-DD HH24:MI:SS'), 100, 'M_ReturnPickup_ID', 'Rückholung', 'Rückholung', 'Ware, die bei der nächsten Lieferung an die Adresse beim Kunden abgeholt wird (eine Zeile je Produkt).', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585770
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Return pickup', PrintName = 'Return pickup', Description = 'Goods fetched from the customer with the next delivery to the address (one row per product).', Updated = TO_TIMESTAMP('2026-12-28 10:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Element_ID = 585770;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Enlèvement retour', PrintName = 'Enlèvement retour', Description = 'Marchandise enlevée chez le client lors de la prochaine livraison à cette adresse (une ligne par produit).', Updated = TO_TIMESTAMP('2026-12-28 10:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585770;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 10:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585770;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585771 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:06','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:06','YYYY-MM-DD HH24:MI:SS'), 100, 'ReturnPickupStatus', 'Rückholstatus', 'Rückholstatus', 'Offen, übermittelt, abgeholt, erhalten oder storniert. Erhalten und storniert sind endgültig.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585771
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Return pickup status', PrintName = 'Return pickup status', Description = 'Open, sent, picked up, received or cancelled. Received and cancelled are final.', Updated = TO_TIMESTAMP('2026-12-28 10:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Element_ID = 585771;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Statut enlèvement retour', PrintName = 'Statut enlèvement retour', Description = 'Ouvert, transmis, enlevé, reçu ou annulé. Reçu et annulé sont définitifs.', Updated = TO_TIMESTAMP('2026-12-28 10:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585771;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 10:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585771;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585772 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:10','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:10','YYYY-MM-DD HH24:MI:SS'), 100, 'Return_InOut_ID', 'Kundenrücklieferung', 'Kundenrücklieferung', 'Die Kundenrücklieferung, die beim Wareneingang der Rückholung erstellt wurde.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585772
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Customer return', PrintName = 'Customer return', Description = 'The customer return created when the goods of the return pickup were received.', Updated = TO_TIMESTAMP('2026-12-28 10:00:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Element_ID = 585772;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Retour client', PrintName = 'Retour client', Description = 'Le retour client créé à la réception de la marchandise enlevée.', Updated = TO_TIMESTAMP('2026-12-28 10:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585772;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 10:00:13','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585772;

-- 4. List reference ReturnPickupStatus
INSERT INTO AD_Reference (AD_Client_ID, IsActive, Created, CreatedBy, IsOrderByValue, Updated, UpdatedBy, AD_Reference_ID, ValidationType, Name, Description, AD_Org_ID, EntityType)
VALUES (0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:14','YYYY-MM-DD HH24:MI:SS'), 100, 'N', TO_TIMESTAMP('2026-12-28 10:00:14','YYYY-MM-DD HH24:MI:SS'), 100, 542172 /*From ID Server*/, 'L', 'ReturnPickupStatus', 'Status of a return pickup', 0, 'de.metas.connecttransport');
INSERT INTO AD_Reference_Trl (AD_Language, AD_Reference_ID, Help, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Reference_ID, t.Help, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Reference t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Reference_ID = 542172
  AND NOT EXISTS (SELECT 1 FROM AD_Reference_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Reference_ID = t.AD_Reference_ID);

INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542172, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:15','YYYY-MM-DD HH24:MI:SS'), 100, 'Offen', TO_TIMESTAMP('2026-12-28 10:00:15','YYYY-MM-DD HH24:MI:SS'), 100, 544432 /*From ID Server*/, 'Open', 'O', 0, 'de.metas.connecttransport');
INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544432
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Open', Updated = TO_TIMESTAMP('2026-12-28 10:00:16','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544432;
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Ouvert', Updated = TO_TIMESTAMP('2026-12-28 10:00:17','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Ref_List_ID = 544432;
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 10:00:18','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Ref_List_ID = 544432;

INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542172, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:19','YYYY-MM-DD HH24:MI:SS'), 100, 'Übermittelt', TO_TIMESTAMP('2026-12-28 10:00:19','YYYY-MM-DD HH24:MI:SS'), 100, 544433 /*From ID Server*/, 'Sent', 'S', 0, 'de.metas.connecttransport');
INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544433
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Sent', Updated = TO_TIMESTAMP('2026-12-28 10:00:20','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544433;
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Transmis', Updated = TO_TIMESTAMP('2026-12-28 10:00:21','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Ref_List_ID = 544433;
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 10:00:22','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Ref_List_ID = 544433;

INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542172, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:23','YYYY-MM-DD HH24:MI:SS'), 100, 'Abgeholt', TO_TIMESTAMP('2026-12-28 10:00:23','YYYY-MM-DD HH24:MI:SS'), 100, 544434 /*From ID Server*/, 'PickedUp', 'P', 0, 'de.metas.connecttransport');
INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544434
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Picked up', Updated = TO_TIMESTAMP('2026-12-28 10:00:24','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544434;
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Enlevé', Updated = TO_TIMESTAMP('2026-12-28 10:00:25','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Ref_List_ID = 544434;
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 10:00:26','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Ref_List_ID = 544434;

INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542172, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:27','YYYY-MM-DD HH24:MI:SS'), 100, 'Erhalten', TO_TIMESTAMP('2026-12-28 10:00:27','YYYY-MM-DD HH24:MI:SS'), 100, 544435 /*From ID Server*/, 'Received', 'R', 0, 'de.metas.connecttransport');
INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544435
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Received', Updated = TO_TIMESTAMP('2026-12-28 10:00:28','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544435;
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Reçu', Updated = TO_TIMESTAMP('2026-12-28 10:00:29','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Ref_List_ID = 544435;
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 10:00:30','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Ref_List_ID = 544435;

INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542172, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:31','YYYY-MM-DD HH24:MI:SS'), 100, 'Storniert', TO_TIMESTAMP('2026-12-28 10:00:31','YYYY-MM-DD HH24:MI:SS'), 100, 544436 /*From ID Server*/, 'Cancelled', 'X', 0, 'de.metas.connecttransport');
INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544436
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Cancelled', Updated = TO_TIMESTAMP('2026-12-28 10:00:32','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544436;
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Annulé', Updated = TO_TIMESTAMP('2026-12-28 10:00:33','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Ref_List_ID = 544436;
UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 10:00:34','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Ref_List_ID = 544436;

-- 5. AD_Column (all NP: ids, quantities, codes and dates; Description is a free note, NP as on M_InOut)
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging, IsForceIncludeInGeneratedModel,
                       DefaultValue, ReadOnlyLogic, EntityType, PersonalDataCategory, Version)
VALUES
(594057 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:35','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:35','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 585770, 'M_ReturnPickup_ID', 13, NULL, NULL, 10,
     'Y', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594058 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:36','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:36','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 102, 'AD_Client_ID', 19, NULL, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594059 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:37','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:37','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 113, 'AD_Org_ID', 30, NULL, NULL, 10,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594060 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:38','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:38','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 348, 'IsActive', 20, NULL, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     'Y', '@ReturnPickupStatus/O@!O', 'de.metas.connecttransport', 'NP', 0),
(594061 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:39','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:39','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 245, 'Created', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594062 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:40','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:40','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 246, 'CreatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594063 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:41','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:41','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 607, 'Updated', 16, NULL, NULL, 29,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594064 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:42','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:42','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 608, 'UpdatedBy', 18, 110, NULL, 10,
     'N', 'N', 'Y', 'N', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594065 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:43','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:43','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 187, 'C_BPartner_ID', 30, NULL, NULL, 10,
     'N', 'N', 'Y', 'Y', 'N', 'Y', 1,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, '@ReturnPickupStatus/O@!O', 'de.metas.connecttransport', 'NP', 0),
(594066 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:44','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:44','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 189, 'C_BPartner_Location_ID', 19, NULL, NULL, 10,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, '@ReturnPickupStatus/O@!O', 'de.metas.connecttransport', 'NP', 0),
(594067 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:45','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:45','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 1026, 'M_InOutLine_ID', 30, NULL, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, '@ReturnPickupStatus/O@!O', 'de.metas.connecttransport', 'NP', 0),
(594068 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:46','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:46','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 454, 'M_Product_ID', 30, NULL, NULL, 10,
     'N', 'N', 'Y', 'Y', 'N', 'Y', 2,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, '@ReturnPickupStatus/O@!O', 'de.metas.connecttransport', 'NP', 0),
(594069 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:47','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:47','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 526, 'Qty', 29, NULL, NULL, 14,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, '@ReturnPickupStatus/O@!O', 'de.metas.connecttransport', 'NP', 0),
(594070 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:48','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:48','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 215, 'C_UOM_ID', 19, NULL, NULL, 10,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594071 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:49','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:49','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 275, 'Description', 14, NULL, NULL, 1024,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, '@ReturnPickupStatus/O@!O', 'de.metas.connecttransport', 'NP', 0),
(594072 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:50','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:50','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 585771, 'ReturnPickupStatus', 17, 542172, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     'O', NULL, 'de.metas.connecttransport', 'NP', 0),
(594073 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:51','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:51','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 585772, 'Return_InOut_ID', 30, 337, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594074 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:52','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:52','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 585663, 'CT_StopKey', 10, NULL, NULL, 48,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594075 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:53','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:53','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 585664, 'CT_RunDate', 15, NULL, NULL, 7,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594076 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:54','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:54','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 585665, 'CT_DeliveryDate', 15, NULL, NULL, 7,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594077 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:55','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:55','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 585666, 'CT_TourType', 17, 542170, NULL, 1,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594078 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:56','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:56','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 585684, 'CT_Send_ID', 19, NULL, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594079 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:57','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:57','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 585668, 'IsCT_FinalSent', 20, NULL, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     'N', NULL, 'de.metas.connecttransport', 'NP', 0),
(594080 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:58','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:58','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 585754, 'CT_ResultCode', 11, NULL, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594081 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:00:59','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:00:59','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 585755, 'CT_ResultAt', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594082 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:01:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:01:00','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 585756, 'CT_LastEventAt', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0),
(594083 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 10:01:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 10:01:01','YYYY-MM-DD HH24:MI:SS'), 100,
     542668, 585719, 'CT_ReEntryFromRunDate', 15, NULL, NULL, 7,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y', 'Y',
     NULL, NULL, 'de.metas.connecttransport', 'NP', 0);
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID = 542668
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 6. Propagate element translations to the columns
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(t.AD_Element_ID)
FROM (SELECT DISTINCT AD_Element_ID FROM AD_Column WHERE AD_Table_ID = 542668) t;
