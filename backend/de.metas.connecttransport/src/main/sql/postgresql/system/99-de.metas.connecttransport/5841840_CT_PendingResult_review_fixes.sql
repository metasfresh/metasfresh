-- Connect-Transport (CT): follow-up to 5841830 (CT_PendingResult).
-- 1. EventPayload carries the whole event: driver name and e-mail, the signee, the driver's free text -> PersonalDataCategory 'P' (as DriverName / DriverEMail).
-- 2. EventPayload is cleared once a result is processed (the row stays as the record): the column is optional.
-- 3. Plain indexes instead of the partial ones: the open rows are queried with a bound Processed parameter, which a generic plan cannot match to a partial index.
--    Added: PdfFileName (a PDF finds its waiting result by the name the event carried).
-- 4. AD_Process CT_ApplyPendingResults: German base texts (de_DE is the base language), English in the en_US translation.
-- IDs allocated from idserver.metas.de (central ID server):
--   AD_MigrationScript 5841840 (file prefix)
-- No new AD_* rows; existing rows are updated.

UPDATE AD_Column SET PersonalDataCategory = 'P', IsMandatory = 'N', Updated = TO_TIMESTAMP('2026-12-22 15:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Column_ID = 594044;
INSERT INTO t_alter_column values('ct_pendingresult','EventPayload','TEXT',null,null);
INSERT INTO t_alter_column values('ct_pendingresult','EventPayload',null,'NULL',null);

DROP INDEX IF EXISTS CT_PendingResult_Open_StopKey;
DROP INDEX IF EXISTS CT_PendingResult_Open_ReceivedAt;
CREATE INDEX CT_PendingResult_StopKey ON CT_PendingResult (CT_StopKey, Processed);
CREATE INDEX CT_PendingResult_Processed_ReceivedAt ON CT_PendingResult (Processed, ReceivedAt);
CREATE INDEX CT_PendingResult_PdfFileName ON CT_PendingResult (PdfFileName);

UPDATE AD_Process SET Name = 'Connect-Transport: Ausstehende Ergebnisse anwenden',
    Description = 'Wendet die Connect-Transport-Ergebnisse an, deren Wartezeit auf den Liefernachweis abgelaufen ist (Systemkonfiguration de.metas.connecttransport.PodWaitMinutes, Standard 30). Zum Aufruf durch einen Scheduler gedacht.',
    Updated = TO_TIMESTAMP('2026-12-22 15:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Process_ID = 585717;
UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Connect-Transport: apply pending results',
    Description = 'Applies the Connect-Transport results that waited for their proof of delivery for the configured wait time (sysconfig de.metas.connecttransport.PodWaitMinutes, default 30). Meant to be run by a scheduler.',
    Updated = TO_TIMESTAMP('2026-12-22 15:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Process_ID = 585717;
UPDATE AD_Process_Trl SET Name = 'Connect-Transport: Ausstehende Ergebnisse anwenden',
    Description = 'Wendet die Connect-Transport-Ergebnisse an, deren Wartezeit auf den Liefernachweis abgelaufen ist (Systemkonfiguration de.metas.connecttransport.PodWaitMinutes, Standard 30). Zum Aufruf durch einen Scheduler gedacht.',
    Updated = TO_TIMESTAMP('2026-12-22 15:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Process_ID = 585717;
