-- Connect-Transport (CT): back-office process "release the Connect-Transport lock" on the sales order (C_Order) + its mandatory reason parameter + the two refusal messages.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838800 (file prefix)
--   AD_Process 585704
--   AD_Element 585710
--   AD_Process_Para 543378
--   AD_Table_Process 541709
--   AD_Message 546045, 546046
-- The base-language texts of the process, the parameter and the messages are German (the dialog text is AD_Process.Description, shown as the confirmation); en_US is translated below.

-- 1. AD_Element for the process parameter (label de 'Grund' / en 'Reason'; not named "Description", so the dialog cannot prefill it from the sales order's own Description column)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585710 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_ReleaseReason', 'Grund', 'Grund', 'Grund, warum der Auftrag aus der Connect-Transport-Tour genommen wird.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585710
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Reason', PrintName = 'Reason', Description = 'Reason why the order is taken off the Connect-Transport tour.', Updated = TO_TIMESTAMP('2026-12-07 10:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585710;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-07 10:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585710;

-- 2. AD_Process: no ShowHelp ("don't show help"), so the dialog opens because of the mandatory parameter; its text is the Description (the confirmation)
INSERT INTO AD_Process (AD_Client_ID, AD_Org_ID, AD_Process_ID /*From ID Server*/, AccessLevel, Classname, Created, CreatedBy, Description, EntityType, IsActive, IsBetaFunctionality, IsReport, Name, Type, Updated, UpdatedBy, Value)
VALUES (0, 0, 585704 /*From ID Server*/, '3', 'de.metas.connecttransport.lock.process.C_Order_CT_ReleaseLock', TO_TIMESTAMP('2026-12-07 10:00:03','YYYY-MM-DD HH24:MI:SS'), 100, 'Auftrag aus der Connect-Transport-Tour nehmen? Der Stopp muss in Connect-Transport von Hand gelöscht werden.', 'de.metas.connecttransport', 'Y', 'N', 'N', 'Connect-Transport: Sperre aufheben', 'Java', TO_TIMESTAMP('2026-12-07 10:00:03','YYYY-MM-DD HH24:MI:SS'), 100, 'C_Order_CT_ReleaseLock')
;

INSERT INTO AD_Process_Trl (AD_Language, AD_Process_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Process_ID = 585704
AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_ID = t.AD_Process_ID)
;

UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Connect-Transport: Release lock', Description = 'Take the order off the Connect-Transport tour? The stop must be deleted in Connect-Transport by hand.', Updated = TO_TIMESTAMP('2026-12-07 10:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Process_ID = 585704
;

UPDATE AD_Process_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-07 10:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'de_CH' AND AD_Process_ID = 585704
;

-- 3. The mandatory parameter CT_ReleaseReason (String, centrally maintained from its element)
INSERT INTO AD_Process_Para (AD_Client_ID, AD_Org_ID, AD_Process_Para_ID /*From ID Server*/, AD_Process_ID, AD_Element_ID, AD_Reference_ID, ColumnName, Created, CreatedBy, Description, EntityType, FieldLength, IsActive, IsAutocomplete, IsCentrallyMaintained, IsEncrypted, IsMandatory, IsRange, Name, SeqNo, Updated, UpdatedBy)
VALUES (0, 0, 543378 /*From ID Server*/, 585704, 585710, 10, 'CT_ReleaseReason', TO_TIMESTAMP('2026-12-07 10:00:06','YYYY-MM-DD HH24:MI:SS'), 100, 'Grund, warum der Auftrag aus der Connect-Transport-Tour genommen wird.', 'de.metas.connecttransport', 255, 'Y', 'N', 'Y', 'N', 'Y', 'N', 'Grund', 10, TO_TIMESTAMP('2026-12-07 10:00:06','YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO AD_Process_Para_Trl (AD_Language, AD_Process_Para_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_Para_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process_Para t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Process_Para_ID = 543378
AND NOT EXISTS (SELECT 1 FROM AD_Process_Para_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_Para_ID = t.AD_Process_Para_ID)
;

UPDATE AD_Process_Para_Trl SET IsTranslated = 'Y', Name = 'Reason', Description = 'Reason why the order is taken off the Connect-Transport tour.', Updated = TO_TIMESTAMP('2026-12-07 10:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Process_Para_ID = 543378
;

UPDATE AD_Process_Para_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-07 10:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'de_CH' AND AD_Process_Para_ID = 543378
;

-- 4. The process on the sales order window (table C_Order; the precondition limits it to sales orders)
INSERT INTO AD_Table_Process (AD_Client_ID, AD_Org_ID, AD_Table_Process_ID /*From ID Server*/, AD_Process_ID, AD_Table_ID, Created, CreatedBy, EntityType, IsActive, Updated, UpdatedBy)
SELECT 0, 0, 541709 /*From ID Server*/, 585704, t.AD_Table_ID, TO_TIMESTAMP('2026-12-07 10:00:09','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', TO_TIMESTAMP('2026-12-07 10:00:09','YYYY-MM-DD HH24:MI:SS'), 100
FROM AD_Table t WHERE t.TableName = 'C_Order'
;

-- 5. The two refusal messages ({0} = the order's DocumentNo); German base text, en_US translated
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546045 /*From ID Server*/, TO_TIMESTAMP('2026-12-07 10:00:10','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport hat Auftrag {0} als geliefert gemeldet; eine Lieferung dazu ist noch im Entwurf - bitte zuerst abschließen oder löschen, dann den Rest freigeben', 'E', 'CT_RELEASE_SHIPMENT_IN_DRAFT', TO_TIMESTAMP('2026-12-07 10:00:10','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReleaseDeliveredShipmentInDraft')
;

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546046 /*From ID Server*/, TO_TIMESTAMP('2026-12-07 10:00:11','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport hat Auftrag {0} als geliefert gemeldet; bitte zuerst die Lieferung abschließen, dann den Rest freigeben', 'E', 'CT_RELEASE_COMPLETE_SHIPMENT_FIRST', TO_TIMESTAMP('2026-12-07 10:00:11','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReleaseDeliveredCompleteShipmentFirst')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Message_ID IN (546045, 546046)
AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport reported order {0} delivered; a shipment of it is still in draft - complete or delete it first, then release the remainder', Updated = TO_TIMESTAMP('2026-12-07 10:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546045
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport reported order {0} delivered; complete its shipment first, then release the remainder', Updated = TO_TIMESTAMP('2026-12-07 10:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546046
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-07 10:00:13','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'de_CH' AND AD_Message_ID IN (546045, 546046)
;
