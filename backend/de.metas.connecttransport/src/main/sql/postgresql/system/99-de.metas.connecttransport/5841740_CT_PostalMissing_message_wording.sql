-- Connect-Transport (CT): the "address without postcode" notice is raised before the upload, so it must not claim the stop was sent.
-- Reworded to a neutral wording that fits one or several addresses (delivery or pickup): "addresses without postcode are sent without postcode" (DE base, en_US, fr_CH).
-- IDs allocated from idserver.metas.de (central ID server):
--   AD_MigrationScript 5841740 (file prefix)

UPDATE AD_Message SET MsgText = 'Connect-Transport-Lauf {0}: Adressen ohne Postleitzahl werden ohne Postleitzahl gesendet (die Orts-ID besteht nur aus der Kundennummer): {1}', Updated = TO_TIMESTAMP('2026-12-22 15:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546101
;

UPDATE AD_Message_Trl SET MsgText = 'Connect-Transport run {0}: addresses without postcode are sent without postcode (the place ID consists of the customer number only): {1}', Updated = TO_TIMESTAMP('2026-12-22 15:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Message_ID = 546101
;

UPDATE AD_Message_Trl SET MsgText = 'Course Connect-Transport {0} : les adresses sans code postal sont envoyées sans code postal (l''ID de lieu se compose uniquement du numéro de client) : {1}', Updated = TO_TIMESTAMP('2026-12-22 15:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Message_ID = 546101
;

UPDATE AD_Message_Trl SET MsgText = (SELECT MsgText FROM AD_Message WHERE AD_Message_ID = 546101), Updated = TO_TIMESTAMP('2026-12-22 15:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID = 546101
;
