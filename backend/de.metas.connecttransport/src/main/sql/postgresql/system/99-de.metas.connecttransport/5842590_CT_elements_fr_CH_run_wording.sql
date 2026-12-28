-- Connect-Transport (CT): French (fr_CH) wording of 5842580 aligned: a Connect-Transport run is a "course", a flag is "coché", the result
-- time is a date and time.
-- The descriptions of "CT endgültig gesendet" (585668) and "CT-Rückkehr aus Lauf" (585719), shown as tooltips on orders and now also on return
-- pickups, speak of the stop (order or pickup) and for the user, in all languages.
-- IDs allocated from idserver.metas.de (central ID server):
--   AD_MigrationScript 5842590 (file prefix)
-- No new AD_* rows.

UPDATE AD_Element_Trl SET Name = 'Date de course CT', PrintName = 'Date de course CT', Description = 'Date de la course Connect-Transport dans laquelle l’arrêt a été transmis.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 15:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585664;
UPDATE AD_Element_Trl SET Description = 'Course de transmission vers Connect-Transport pour une instance de tournée.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 15:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585684;
UPDATE AD_Element_Trl SET Name = 'Réintégration CT depuis la course', PrintName = 'Réintégration CT depuis la course', Description = 'Date de la course de laquelle la commande a été retirée par annulation, échec ou libération ; aucune autre transmission de cette course (horaire, finale, nouvel envoi) ne la contient. Vidée dès qu’une course ultérieure la contient.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 15:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585719;
UPDATE AD_Element_Trl SET Description = 'Coché lorsque la transmission finale de l’arrêt a réussi. Indicateur indexé pour la sélection et la réintégration nocturne ; même fait que l’instantané de la transmission finale.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 15:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585668;
UPDATE AD_Element_Trl SET Name = 'Date et heure du résultat CT', PrintName = 'Date et heure du résultat CT', Description = 'Date et heure du résultat de l’arrêt selon Connect-Transport.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 15:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585755;

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID, 'fr_CH')
FROM (VALUES (585664), (585684), (585719), (585668), (585755)) AS x(AD_Element_ID);

-- 585668 CT endgültig gesendet / CT final sent
UPDATE AD_Element SET Description = 'Gesetzt, wenn die Datei des Endversands mit diesem Stopp an Connect-Transport übertragen wurde: spätere Übertragungen des Laufs nehmen ihn nicht mehr heraus.', Updated = TO_TIMESTAMP('2026-12-28 15:00:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Element_ID = 585668;
UPDATE AD_Element_Trl SET Description = 'Gesetzt, wenn die Datei des Endversands mit diesem Stopp an Connect-Transport übertragen wurde: spätere Übertragungen des Laufs nehmen ihn nicht mehr heraus.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 15:00:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585668;
UPDATE AD_Element_Trl SET Description = 'Set when the file of the final send with this stop was uploaded to Connect-Transport: later sends of the run no longer take it out.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 15:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Element_ID = 585668;
UPDATE AD_Element_Trl SET Description = 'Coché lorsque le fichier de la transmission finale contenant cet arrêt a été transmis à Connect-Transport : les transmissions suivantes de la course ne le retirent plus.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 15:00:13','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585668;

-- 585719 CT-Rückkehr aus Lauf / CT re-entry from run
UPDATE AD_Element SET Description = 'Laufdatum, aus dem der Stopp (Auftrag oder Rückholung) durch Storno, Fehlschlag oder Freigabe herausgenommen wurde; keine weitere Übertragung dieses Laufs enthält ihn. Wird geleert, sobald ein späterer Lauf ihn enthält.', Updated = TO_TIMESTAMP('2026-12-28 15:00:14','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Element_ID = 585719;
UPDATE AD_Element_Trl SET Description = 'Laufdatum, aus dem der Stopp (Auftrag oder Rückholung) durch Storno, Fehlschlag oder Freigabe herausgenommen wurde; keine weitere Übertragung dieses Laufs enthält ihn. Wird geleert, sobald ein späterer Lauf ihn enthält.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 15:00:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585719;
UPDATE AD_Element_Trl SET Description = 'Run date the stop (order or return pickup) was taken out of by a cancel, a failure or a release; no later send of that run carries it. Cleared when a later run includes it.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 15:00:16','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'en_US' AND AD_Element_ID = 585719;
UPDATE AD_Element_Trl SET Description = 'Date de la course de laquelle l’arrêt (commande ou enlèvement retour) a été retiré par annulation, échec ou libération ; aucune autre transmission de cette course ne le contient. Vidée dès qu’une course ultérieure le contient.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 15:00:17','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585719;

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(x.AD_Element_ID, x.AD_Language)
FROM (VALUES (585668, 'de_DE'), (585668, 'de_CH'), (585668, 'en_US'), (585668, 'fr_CH'),
             (585719, 'de_DE'), (585719, 'de_CH'), (585719, 'en_US'), (585719, 'fr_CH')) AS x(AD_Element_ID, AD_Language);
SELECT update_Column_Translation_From_AD_Element(585668);
SELECT update_Column_Translation_From_AD_Element(585719);
