-- Connect-Transport (CT): French (fr_CH) wording of 5842580 aligned: a Connect-Transport run is a "course", a flag is "coché", the result
-- time is a date and time.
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
