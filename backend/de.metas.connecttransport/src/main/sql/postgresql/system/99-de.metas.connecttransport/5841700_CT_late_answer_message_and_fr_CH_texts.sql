-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841700 (file prefix)
-- 1. The result-unknown text no longer sends the dispatcher to a mail (the dispatcher checks the orders in Connect-Transport)
-- 2. fr_CH texts of the Connect-Transport messages 546090-546095 and of the re-upload confirmation (fr_CH was left on the English/German text)


UPDATE AD_Message SET MsgText = 'Connect-Transport-Übertragung {0}: Ergebnis unbekannt, bitte den Stand der Aufträge in Connect-Transport prüfen', Updated = TO_TIMESTAMP('2026-12-22 11:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546093
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport-Übertragung {0}: Ergebnis unbekannt, bitte den Stand der Aufträge in Connect-Transport prüfen', Updated = TO_TIMESTAMP('2026-12-22 11:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'de_DE' AND AD_Message_ID = 546093
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport-Übertragung {0}: Ergebnis unbekannt, bitte den Stand der Aufträge in Connect-Transport prüfen', Updated = TO_TIMESTAMP('2026-12-22 11:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'de_CH' AND AD_Message_ID = 546093
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport transmission {0}: result unknown, please check the state of the orders in Connect-Transport', Updated = TO_TIMESTAMP('2026-12-22 11:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546093
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Une transmission à Connect-Transport attend encore la réponse. Veuillez réessayer dans quelques minutes', Updated = TO_TIMESTAMP('2026-12-22 11:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546090
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Connect-Transport a rejeté la transmission {0} : {1}', Updated = TO_TIMESTAMP('2026-12-22 11:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546091
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'La transmission Connect-Transport {0} a été importée partiellement, échec : {1}', Updated = TO_TIMESTAMP('2026-12-22 11:00:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546092
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Transmission Connect-Transport {0} : résultat inconnu, veuillez vérifier l''état des commandes dans Connect-Transport', Updated = TO_TIMESTAMP('2026-12-22 11:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546093
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'L''envoi final Connect-Transport de la course {0} a été importé', Updated = TO_TIMESTAMP('2026-12-22 11:00:13','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546094
;

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'La course n''est pas retransmise : la confirmation que la planification dans Connect-Transport n''a pas encore commencé est manquante', Updated = TO_TIMESTAMP('2026-12-22 11:00:14','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546095
;

-- re-upload confirmation parameter: fr_CH

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Planification dans Connect-Transport pas encore commencée', PrintName = 'Planification dans Connect-Transport pas encore commencée', Description = 'Confirmation que la planification des tournées de cette course dans Connect-Transport n''a pas encore commencé', Updated = TO_TIMESTAMP('2026-12-22 11:00:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585741
;

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585741, 'fr_CH');

UPDATE AD_Process_Para_Trl SET IsTranslated = 'Y', Name = 'Planification dans Connect-Transport pas encore commencée', Description = 'Confirmation que la planification des tournées de cette course dans Connect-Transport n''a pas encore commencé', Updated = TO_TIMESTAMP('2026-12-22 11:00:16','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Process_Para_ID = 543385
;

UPDATE AD_Process_Trl SET IsTranslated = 'Y', Description = 'Renvoyer le fichier à Connect-Transport ? Toutes les commandes ouvertes de cette course sont incluses, y compris celles saisies après l''heure limite. Connect-Transport n''accepte plus de fichier touchant une tournée dont la planification a commencé : ne confirmer que si la planification n''a pas encore commencé.', Updated = TO_TIMESTAMP('2026-12-22 11:00:17','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Process_ID = 585711
;
