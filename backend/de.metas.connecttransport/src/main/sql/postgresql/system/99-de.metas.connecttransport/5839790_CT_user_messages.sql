-- Connect-Transport (CT): user-facing texts as AD_Message: notifications, the comment of a back-office lock release, process
-- rejections and errors, and the results of the scheduled processes. Base-language texts are German, en_US is translated.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5839790 (file prefix)
--   AD_Message 546054, 546055, 546056, 546057, 546058, 546059, 546060, 546061, 546062, 546063, 546064, 546065, 546066, 546067, 546068, 546069, 546070, 546071

-- de.metas.connecttransport.UploadFailed: notification; {0} = document no. of the send, {1} = error
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546054 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Übertragung {0} ist fehlgeschlagen: {1}', 'I', NULL, TO_TIMESTAMP('2026-12-10 23:10:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.UploadFailed')
;

-- de.metas.connecttransport.FinalSendDeadlinePassed: notification; {0} = run (run date and tour type)
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546055 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:01','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Der endgültige Connect-Transport-Versand des Laufs {0} war bis zu seiner Frist nicht erfolgreich', 'I', NULL, TO_TIMESTAMP('2026-12-10 23:10:01','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.FinalSendDeadlinePassed')
;

-- de.metas.connecttransport.RunNotSendable: notification; {0} = run, {1} = order numbers
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546056 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:02','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Lauf {0}: nicht sendbar, die Lieferadresse ist für Connect-Transport nicht zugelassen: Aufträge {1}', 'I', NULL, TO_TIMESTAMP('2026-12-10 23:10:02','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.RunNotSendable')
;

-- de.metas.connecttransport.WarehouseWithoutPlaceId: notification; {0} = run, {1} = order numbers
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546057 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:03','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Lauf {0}: nicht gesendet, das Lager hat keine Connect-Transport-Platz-ID (Depotcode, CT_PlaceId): Aufträge {1}', 'I', NULL, TO_TIMESTAMP('2026-12-10 23:10:03','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.WarehouseWithoutPlaceId')
;

-- de.metas.connecttransport.OrdersWithoutTourType: notification; {0} = run, {1} = order numbers
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546058 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:04','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Lauf {0}: nicht gesendet, weder der Auftrag noch die Lieferadresse hat eine Connect-Transport-Tourart (CT_TourType): Aufträge {1}', 'I', NULL, TO_TIMESTAMP('2026-12-10 23:10:04','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.OrdersWithoutTourType')
;

-- de.metas.connecttransport.OrdersReEntered: notification; {0} = order numbers, {1} = order numbers of waiting remainders
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546059 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:05','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport: Aufträge wieder zur Kommissionierung eingeplant: {0}; wartende Restmengen: {1}', 'I', NULL, TO_TIMESTAMP('2026-12-10 23:10:05','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.OrdersReEntered')
;

-- de.metas.connecttransport.ImportError: notification; {0} = error
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546060 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:06','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Importfehler: {0}', 'I', NULL, TO_TIMESTAMP('2026-12-10 23:10:06','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ImportError')
;

-- de.metas.connecttransport.FetchFailed: notification; {0} = endpoint, {1} = file name or -, {2} = error
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546061 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:07','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Datei abholen / importieren fehlgeschlagen: {0} {1}: {2}', 'I', NULL, TO_TIMESTAMP('2026-12-10 23:10:07','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.FetchFailed')
;

-- de.metas.connecttransport.ReUploadedAfterPickingStarted: notification; {0} = order number
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546062 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:08','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport: Auftrag {0} nach Kommissionierbeginn geändert: erneut an Connect-Transport hochgeladen; Änderungen müssen ggf. mit dem Lager abgestimmt werden', 'I', NULL, TO_TIMESTAMP('2026-12-10 23:10:08','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReUploadedAfterPickingStarted')
;

-- de.metas.connecttransport.LockReleasedComment: comment on the sales order; {0} = user, {1} = date and time, {2} = reason
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546063 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:09','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Connect-Transport-Sperre aufgehoben von {0} am {1}: {2}', 'I', NULL, TO_TIMESTAMP('2026-12-10 23:10:09','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.LockReleasedComment')
;

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546064 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:10','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Die Tourinstanz gehört zu keiner Connect-Transport-Tour', 'E', 'CT_NOT_A_CT_TOUR_INSTANCE', TO_TIMESTAMP('2026-12-10 23:10:10','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.NotACTTourInstance')
;

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546065 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:11','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Der Lauf kann nicht erneut hochgeladen werden: er hat noch keinen erfolgreichen Endversand, oder seine Lieferung ist vorbei', 'E', 'CT_REUPLOAD_NOT_ALLOWED', TO_TIMESTAMP('2026-12-10 23:10:11','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReUploadNotAllowed')
;

-- de.metas.connecttransport.NoTourForTourType: {0} = tour type code
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546066 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:12','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Es gibt keine aktive Tour mit der Connect-Transport-Tourart {0}; Connect-Transport braucht eine je Tourart', 'E', 'CT_NO_TOUR_FOR_TOUR_TYPE', TO_TIMESTAMP('2026-12-10 23:10:12','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.NoTourForTourType')
;

-- de.metas.connecttransport.ShipperColumnNotSet: {0} = field name
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546067 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:13','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', '{0} ist am Connect-Transport-Lieferweg nicht gesetzt', 'E', 'CT_SHIPPER_COLUMN_NOT_SET', TO_TIMESTAMP('2026-12-10 23:10:13','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ShipperColumnNotSet')
;

INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546068 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:14','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Keine Lieferdisposition des Auftrags ist für Connect-Transport relevant', 'E', 'CT_ORDER_NOT_CT_RELEVANT', TO_TIMESTAMP('2026-12-10 23:10:14','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.OrderNotCTRelevant')
;

-- de.metas.connecttransport.ExportFailed: error text of a send whose export failed without a reason
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546069 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:15','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Export fehlgeschlagen', 'E', 'CT_EXPORT_FAILED', TO_TIMESTAMP('2026-12-10 23:10:15','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ExportFailed')
;

-- de.metas.connecttransport.SendIfDueResult: result of the scheduled send
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546070 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:16','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Lieferwege: {0}, erfolgreiche Übertragungen: {1}, fehlgeschlagen: {2}', 'I', NULL, TO_TIMESTAMP('2026-12-10 23:10:16','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.SendIfDueResult')
;

-- de.metas.connecttransport.ReEntryNightlyResult: result of the nightly re-entry
INSERT INTO AD_Message (AD_Client_ID, AD_Org_ID, AD_Message_ID /*From ID Server*/, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode, Updated, UpdatedBy, Value)
VALUES (0, 0, 546071 /*From ID Server*/, TO_TIMESTAMP('2026-12-10 23:10:17','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'Wieder eingeplante Lieferplanungen: {0}, wartende Restmengen: {1}', 'I', NULL, TO_TIMESTAMP('2026-12-10 23:10:17','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport.ReEntryNightlyResult')
;

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Message_ID IN (546054, 546055, 546056, 546057, 546058, 546059, 546060, 546061, 546062, 546063, 546064, 546065, 546066, 546067, 546068, 546069, 546070, 546071)
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport send {0} failed: {1}', Updated = TO_TIMESTAMP('2026-12-10 23:10:18','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546054
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport final send of run {0} has not succeeded before its deadline', Updated = TO_TIMESTAMP('2026-12-10 23:10:19','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546055
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport run {0}: not sendable, delivery address not allowed for Connect-Transport: orders {1}', Updated = TO_TIMESTAMP('2026-12-10 23:10:20','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546056
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport run {0}: not sent, the warehouse has no Connect-Transport place id (depot code, CT_PlaceId): orders {1}', Updated = TO_TIMESTAMP('2026-12-10 23:10:21','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546057
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport run {0}: not sent, neither the order nor the delivery address has a Connect-Transport tour type (CT_TourType): orders {1}', Updated = TO_TIMESTAMP('2026-12-10 23:10:22','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546058
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport: orders re-entered for picking: {0}; waiting remainders: {1}', Updated = TO_TIMESTAMP('2026-12-10 23:10:23','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546059
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport import error: {0}', Updated = TO_TIMESTAMP('2026-12-10 23:10:24','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546060
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport file fetch / import failed: {0} {1}: {2}', Updated = TO_TIMESTAMP('2026-12-10 23:10:25','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546061
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport: order {0} changed after picking started: re-uploaded to Connect-Transport; changes may need to be aligned with the warehouse', Updated = TO_TIMESTAMP('2026-12-10 23:10:26','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546062
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport lock released by {0} on {1}: {2}', Updated = TO_TIMESTAMP('2026-12-10 23:10:27','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546063
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The tour instance does not belong to a Connect-Transport tour', Updated = TO_TIMESTAMP('2026-12-10 23:10:28','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546064
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'The run cannot be re-uploaded: it has no successful final send yet, or its delivery is over', Updated = TO_TIMESTAMP('2026-12-10 23:10:29','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546065
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'No active tour has the Connect-Transport tour type {0}; Connect-Transport needs one per tour type', Updated = TO_TIMESTAMP('2026-12-10 23:10:30','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546066
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = '{0} is not set on the Connect-Transport shipper', Updated = TO_TIMESTAMP('2026-12-10 23:10:31','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546067
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'No shipment schedule of the order is Connect-Transport relevant', Updated = TO_TIMESTAMP('2026-12-10 23:10:32','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546068
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Export failed', Updated = TO_TIMESTAMP('2026-12-10 23:10:33','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546069
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Shippers: {0}, sends succeeded: {1}, failed: {2}', Updated = TO_TIMESTAMP('2026-12-10 23:10:34','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546070
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Plannings re-entered: {0}, waiting remainders: {1}', Updated = TO_TIMESTAMP('2026-12-10 23:10:35','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546071
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-10 23:10:36','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Message_ID IN (546054, 546055, 546056, 546057, 546058, 546059, 546060, 546061, 546062, 546063, 546064, 546065, 546066, 546067, 546068, 546069, 546070, 546071)
;
