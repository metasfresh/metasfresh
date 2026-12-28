-- Connect-Transport (CT): "reprint tour labels" creates labels a failed automatic print left missing, so the only reason for no tour labels is a stop
-- without tour assignment; message de.metas.connecttransport.NoTourLabels (5842700) says just that.
-- IDs allocated from the central ID server:
--   AD_MigrationScript 5842720 (file prefix)
-- No new AD_* rows.

UPDATE AD_Message SET MsgText = 'Keine Tour-Etiketten: Connect-Transport hat noch keine Tour zugeordnet.', Updated = TO_TIMESTAMP('2026-12-28 21:00:00', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546146
;
UPDATE AD_Message_Trl SET MsgText = 'Keine Tour-Etiketten: Connect-Transport hat noch keine Tour zugeordnet.', Updated = TO_TIMESTAMP('2026-12-28 21:00:01', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546146 AND AD_Language IN ('de_DE', 'de_CH')
;
UPDATE AD_Message_Trl SET MsgText = 'No tour labels: Connect-Transport has not assigned a tour yet.', Updated = TO_TIMESTAMP('2026-12-28 21:00:02', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546146 AND AD_Language = 'en_US'
;
UPDATE AD_Message_Trl SET MsgText = 'Pas d''étiquettes de tournée : Connect-Transport n''a pas encore affecté de tournée.', Updated = TO_TIMESTAMP('2026-12-28 21:00:03', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546146 AND AD_Language = 'fr_CH'
;
