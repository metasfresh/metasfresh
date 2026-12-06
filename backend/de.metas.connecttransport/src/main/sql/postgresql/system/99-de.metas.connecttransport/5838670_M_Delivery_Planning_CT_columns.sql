-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838670 (file prefix)
--   AD_Element 585663
--   AD_Element 585664
--   AD_Element 585665
--   AD_Element 585666
--   AD_Element 585667
--   AD_Element 585668
--   AD_Element 585669
--   AD_Element 585670
--   AD_Element 585671
--   AD_Element 585672
--   AD_Element 585673
--   AD_Element 585674
--   AD_Element 585675
--   AD_Element 585676
--   AD_Element 585677
--   AD_Reference 542162
--   AD_Ref_List 544405
--   AD_Ref_List 544406
--   AD_Reference 542163
--   AD_Ref_List 544407
--   AD_Ref_List 544408
--   AD_Ref_List 544409
--   AD_Ref_List 544410
--   AD_Ref_List 544411
--   AD_Column 593875
--   AD_Column 593876
--   AD_Column 593877
--   AD_Column 593878
--   AD_Column 593879
--   AD_Column 593880
--   AD_Column 593881
--   AD_Column 593882
--   AD_Column 593883
--   AD_Column 593884
--   AD_Column 593885
--   AD_Column 593886
--   AD_Column 593887
--   AD_Column 593888
--   AD_Column 593889
-- Connect-Transport (CT): stop and result columns on M_Delivery_Planning
-- and the new list references "CT Tour Type" (reused by later CT migrations) and "CT Delivery Planning Status".

-- 1. Physical columns, check constraints and index
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_StopKey VARCHAR(48);
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_RunDate TIMESTAMP WITHOUT TIME ZONE;
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_DeliveryDate TIMESTAMP WITHOUT TIME ZONE;
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_TourType CHAR(1);
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_SentAt TIMESTAMP WITH TIME ZONE;
ALTER TABLE M_Delivery_Planning ADD COLUMN IsCT_FinalSent CHAR(1) NOT NULL DEFAULT 'N';
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_AssignedReceivedAt TIMESTAMP WITH TIME ZONE;
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_StopSeqNo NUMERIC(10);
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_ETA_Arrived TIMESTAMP WITH TIME ZONE;
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_ETA_Done TIMESTAMP WITH TIME ZONE;
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_Status CHAR(1);
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_ResultCode VARCHAR(10);
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_ResultAt TIMESTAMP WITH TIME ZONE;
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_ResultText VARCHAR(2000);
ALTER TABLE M_Delivery_Planning ADD COLUMN CT_LastEventAt TIMESTAMP WITH TIME ZONE;
ALTER TABLE M_Delivery_Planning ADD CONSTRAINT CT_TourType_Check CHECK (CT_TourType IN ('N', 'T'));
ALTER TABLE M_Delivery_Planning ADD CONSTRAINT M_Delivery_Planning_IsCT_FinalSent_Check CHECK (IsCT_FinalSent IN ('Y','N'));
ALTER TABLE M_Delivery_Planning ADD CONSTRAINT CT_Status_Check CHECK (CT_Status IN ('O', 'P', 'D', 'F', 'C'));
CREATE INDEX M_Delivery_Planning_CT_StopKey_RunDate ON M_Delivery_Planning (CT_StopKey, CT_RunDate);

-- 2. AD_Element + AD_Reference/AD_Ref_List (translations seeded for all system languages)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585663 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_StopKey', 'CT-Stopp-Schlüssel', 'CT-Stopp-Schlüssel', 'Schlüssel des Stopps in der Connect-Transport-Schnittstelle.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585663
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT stop key', PrintName = 'CT stop key', Description = 'Key of the stop in the Connect-Transport interface.', Updated = TO_TIMESTAMP('2026-12-06 10:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585663;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585663;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585664 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:04','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:04','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_RunDate', 'CT-Laufdatum', 'CT-Laufdatum', 'Datum des Connect-Transport-Laufs, in dem der Stopp gesendet wurde.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585664
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT run date', PrintName = 'CT run date', Description = 'Date of the Connect-Transport run in which the stop was sent.', Updated = TO_TIMESTAMP('2026-12-06 10:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585664;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585664;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585665 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:07','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:07','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_DeliveryDate', 'CT-Lieferdatum', 'CT-Lieferdatum', 'Lieferdatum, mit dem der Stopp an Connect-Transport gesendet wurde.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585665
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT delivery date', PrintName = 'CT delivery date', Description = 'Delivery date with which the stop was sent to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585665;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585665;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585666 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:10','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:10','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_TourType', 'CT-Tourart', 'CT-Tourart', 'Tourart (Nachttour oder Tagtour) in Connect-Transport.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585666
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT tour type', PrintName = 'CT tour type', Description = 'Tour type (night tour or day tour) in Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585666;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585666;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585667 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:13','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:13','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_SentAt', 'CT-Gesendet am', 'CT-Gesendet am', 'Zeitpunkt, zu dem der Stopp an Connect-Transport gesendet wurde.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585667
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT sent at', PrintName = 'CT sent at', Description = 'Time at which the stop was sent to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:14','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585667;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585667;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585668 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:16','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:16','YYYY-MM-DD HH24:MI:SS'), 100, 'IsCT_FinalSent', 'CT endgültig gesendet', 'CT endgültig gesendet', 'Der Stopp wurde mit dem endgültigen Versand an Connect-Transport gesendet.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585668
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT final sent', PrintName = 'CT final sent', Description = 'The stop was sent to Connect-Transport with the final send.', Updated = TO_TIMESTAMP('2026-12-06 10:00:17','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585668;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:18','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585668;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585669 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:19','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:19','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_AssignedReceivedAt', 'CT-Tourzuordnung empfangen am', 'CT-Tourzuordnung empfangen am', 'Zeitpunkt, zu dem die Tourzuordnung von Connect-Transport empfangen wurde.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585669
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT assignment received at', PrintName = 'CT assignment received at', Description = 'Time at which the tour assignment was received from Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:20','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585669;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:21','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585669;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585670 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:22','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:22','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_StopSeqNo', 'CT-Stopp-Reihenfolge', 'CT-Stopp-Reihenfolge', 'Reihenfolge des Stopps in der Tour von Connect-Transport.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585670
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT stop sequence', PrintName = 'CT stop sequence', Description = 'Position of the stop in the Connect-Transport tour.', Updated = TO_TIMESTAMP('2026-12-06 10:00:23','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585670;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:24','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585670;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585671 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:25','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:25','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_ETA_Arrived', 'CT-Ankunft (ETA)', 'CT-Ankunft (ETA)', 'Von Connect-Transport gemeldete voraussichtliche oder tatsächliche Ankunftszeit am Stopp.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585671
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT ETA arrived', PrintName = 'CT ETA arrived', Description = 'Expected or actual arrival time at the stop as reported by Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:26','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585671;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:27','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585671;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585672 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:28','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:28','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_ETA_Done', 'CT-Abschluss (ETA)', 'CT-Abschluss (ETA)', 'Von Connect-Transport gemeldete voraussichtliche oder tatsächliche Zeit des Abschlusses am Stopp.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585672
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT ETA done', PrintName = 'CT ETA done', Description = 'Expected or actual time of completion at the stop as reported by Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:29','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585672;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:30','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585672;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585673 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:31','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:31','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_Status', 'CT-Status', 'CT-Status', 'Status des Stopps laut Connect-Transport.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585673
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT status', PrintName = 'CT status', Description = 'Status of the stop according to Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:32','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585673;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:33','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585673;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585674 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:34','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:34','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_ResultCode', 'CT-Ergebniscode', 'CT-Ergebniscode', 'Ergebniscode des Stopps, von Connect-Transport gemeldet.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585674
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT result code', PrintName = 'CT result code', Description = 'Result code of the stop as reported by Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:35','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585674;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:36','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585674;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585675 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:37','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:37','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_ResultAt', 'CT-Ergebnis am', 'CT-Ergebnis am', 'Zeitpunkt, zu dem Connect-Transport das Ergebnis des Stopps gemeldet hat.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585675
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT result at', PrintName = 'CT result at', Description = 'Time at which Connect-Transport reported the result of the stop.', Updated = TO_TIMESTAMP('2026-12-06 10:00:38','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585675;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:39','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585675;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585676 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:40','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:40','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_ResultText', 'CT-Ergebnistext', 'CT-Ergebnistext', 'Ergebnistext des Stopps, von Connect-Transport gemeldet.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585676
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT result text', PrintName = 'CT result text', Description = 'Result text of the stop as reported by Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-06 10:00:41','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585676;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:42','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585676;

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585677 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:43','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:00:43','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_LastEventAt', 'CT-Letztes Ereignis am', 'CT-Letztes Ereignis am', 'Zeitpunkt des letzten von Connect-Transport empfangenen Ereignisses zum Stopp.', 'D');

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585677
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'CT last event at', PrintName = 'CT last event at', Description = 'Time of the last event received from Connect-Transport for the stop.', Updated = TO_TIMESTAMP('2026-12-06 10:00:44','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585677;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:45','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585677;

INSERT INTO AD_Reference (AD_Client_ID, IsActive, Created, CreatedBy, IsOrderByValue, Updated, UpdatedBy, AD_Reference_ID, ValidationType, Name, AD_Org_ID, EntityType)
VALUES (0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:46','YYYY-MM-DD HH24:MI:SS'), 100, 'N', TO_TIMESTAMP('2026-12-06 10:00:46','YYYY-MM-DD HH24:MI:SS'), 100, 542162 /*From ID Server*/, 'L', 'CT Tour Type', 0, 'D');

INSERT INTO AD_Reference_Trl (AD_Language, AD_Reference_ID, Help, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Reference_ID, t.Help, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Reference t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Reference_ID = 542162
  AND NOT EXISTS (SELECT 1 FROM AD_Reference_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Reference_ID = t.AD_Reference_ID);

INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542162, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:47','YYYY-MM-DD HH24:MI:SS'), 100, 'Nachttour', TO_TIMESTAMP('2026-12-06 10:00:47','YYYY-MM-DD HH24:MI:SS'), 100, 544405 /*From ID Server*/, 'N', 'N', 0, 'D');

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544405
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Night tour', Updated = TO_TIMESTAMP('2026-12-06 10:00:48','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544405;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:49','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Ref_List_ID = 544405;

INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542162, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:50','YYYY-MM-DD HH24:MI:SS'), 100, 'Tagtour', TO_TIMESTAMP('2026-12-06 10:00:50','YYYY-MM-DD HH24:MI:SS'), 100, 544406 /*From ID Server*/, 'T', 'T', 0, 'D');

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544406
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Day tour', Updated = TO_TIMESTAMP('2026-12-06 10:00:51','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544406;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:52','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Ref_List_ID = 544406;

INSERT INTO AD_Reference (AD_Client_ID, IsActive, Created, CreatedBy, IsOrderByValue, Updated, UpdatedBy, AD_Reference_ID, ValidationType, Name, AD_Org_ID, EntityType)
VALUES (0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:53','YYYY-MM-DD HH24:MI:SS'), 100, 'N', TO_TIMESTAMP('2026-12-06 10:00:53','YYYY-MM-DD HH24:MI:SS'), 100, 542163 /*From ID Server*/, 'L', 'CT Delivery Planning Status', 0, 'D');

INSERT INTO AD_Reference_Trl (AD_Language, AD_Reference_ID, Help, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Reference_ID, t.Help, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Reference t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Reference_ID = 542163
  AND NOT EXISTS (SELECT 1 FROM AD_Reference_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Reference_ID = t.AD_Reference_ID);

INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542163, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:54','YYYY-MM-DD HH24:MI:SS'), 100, 'Wartet auf Tour', TO_TIMESTAMP('2026-12-06 10:00:54','YYYY-MM-DD HH24:MI:SS'), 100, 544407 /*From ID Server*/, 'O', 'O', 0, 'D');

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544407
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Waiting for tour', Updated = TO_TIMESTAMP('2026-12-06 10:00:55','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544407;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:56','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Ref_List_ID = 544407;

INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542163, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:00:57','YYYY-MM-DD HH24:MI:SS'), 100, 'Geplant', TO_TIMESTAMP('2026-12-06 10:00:57','YYYY-MM-DD HH24:MI:SS'), 100, 544408 /*From ID Server*/, 'P', 'P', 0, 'D');

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544408
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Planned', Updated = TO_TIMESTAMP('2026-12-06 10:00:58','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544408;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:00:59','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Ref_List_ID = 544408;

INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542163, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:00','YYYY-MM-DD HH24:MI:SS'), 100, 'Geliefert', TO_TIMESTAMP('2026-12-06 10:01:00','YYYY-MM-DD HH24:MI:SS'), 100, 544409 /*From ID Server*/, 'D', 'D', 0, 'D');

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544409
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Delivered', Updated = TO_TIMESTAMP('2026-12-06 10:01:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544409;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:01:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Ref_List_ID = 544409;

INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542163, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:03','YYYY-MM-DD HH24:MI:SS'), 100, 'Fehlgeschlagen', TO_TIMESTAMP('2026-12-06 10:01:03','YYYY-MM-DD HH24:MI:SS'), 100, 544410 /*From ID Server*/, 'F', 'F', 0, 'D');

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544410
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Failed', Updated = TO_TIMESTAMP('2026-12-06 10:01:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544410;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:01:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Ref_List_ID = 544410;

INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy, Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542163, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:06','YYYY-MM-DD HH24:MI:SS'), 100, 'Storniert', TO_TIMESTAMP('2026-12-06 10:01:06','YYYY-MM-DD HH24:MI:SS'), 100, 544411 /*From ID Server*/, 'C', 'C', 0, 'D');

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Ref_List_ID = 544411
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID);

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Name = 'Cancelled', Updated = TO_TIMESTAMP('2026-12-06 10:01:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Ref_List_ID = 544411;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-06 10:01:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Ref_List_ID = 544411;

-- 3. AD_Column + AD_Column_Trl skeleton
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version)
VALUES
(593875 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:09','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:09','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585663, 'CT_StopKey', 10, NULL, NULL, 48,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593876 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:10','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:10','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585664, 'CT_RunDate', 15, NULL, NULL, 7,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'Y', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593877 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:11','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:11','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585665, 'CT_DeliveryDate', 15, NULL, NULL, 7,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593878 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:12','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:12','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585666, 'CT_TourType', 17, 542162, NULL, 1,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593879 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:13','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:13','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585667, 'CT_SentAt', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593880 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:14','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:14','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585668, 'IsCT_FinalSent', 20, NULL, NULL, 1,
     'N', 'N', 'Y', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     'N', 'D', 'NP', 0),
(593881 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:15','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:15','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585669, 'CT_AssignedReceivedAt', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593882 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:16','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:16','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585670, 'CT_StopSeqNo', 11, NULL, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593883 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:17','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:17','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585671, 'CT_ETA_Arrived', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593884 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:18','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:18','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585672, 'CT_ETA_Done', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593885 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:19','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:19','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585673, 'CT_Status', 17, 542163, NULL, 1,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593886 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:20','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:20','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585674, 'CT_ResultCode', 10, NULL, NULL, 10,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593887 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:21','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:21','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585675, 'CT_ResultAt', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593888 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:22','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:22','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585676, 'CT_ResultText', 14, NULL, NULL, 2000,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0),
(593889 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-06 10:01:23','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-06 10:01:23','YYYY-MM-DD HH24:MI:SS'), 100,
     542259, 585677, 'CT_LastEventAt', 16, NULL, NULL, 29,
     'N', 'N', 'N', 'Y', 'N', 'N', NULL,
     'N', 'N', 'N', 'Y',
     NULL, 'D', 'NP', 0);

INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Table_ID = 542259
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID);

-- 4. Propagate element translations to the columns
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID)
FROM (VALUES (585663), (585664), (585665), (585666), (585667), (585668), (585669), (585670), (585671), (585672), (585673), (585674), (585675), (585676), (585677)) AS x(AD_Element_ID);
