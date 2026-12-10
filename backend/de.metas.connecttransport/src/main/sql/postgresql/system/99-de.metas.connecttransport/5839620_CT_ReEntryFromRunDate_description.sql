-- Connect-Transport (CT): the description of M_Delivery_Planning.CT_ReEntryFromRunDate matches the sends.
-- Every send of the run the order left (hourly, final, re-upload) leaves it out; the field is cleared when a later run includes the order.
-- Texts only, no structure change. AD_MigrationScript 5839620 (file prefix) allocated from idserver.metas.de (central ID server).
-- Base-language texts are German, en_US is translated.

UPDATE AD_Element SET Description = 'Laufdatum, aus dem der Auftrag durch Storno, Fehlschlag oder Freigabe herausgenommen wurde; keine weitere Übertragung dieses Laufs (stündlich, final, erneuter Upload) enthält ihn. Wird geleert, sobald ein späterer Lauf ihn enthält.',
    Updated = TO_TIMESTAMP('2026-12-10 10:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Element_ID = 585719;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Description = 'Run date the order was taken out of by a cancel, a failure or a release; no later send of that run (hourly, final, re-upload) carries it. Cleared when a later run includes it.',
    Updated = TO_TIMESTAMP('2026-12-10 10:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585719;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Description = 'Laufdatum, aus dem der Auftrag durch Storno, Fehlschlag oder Freigabe herausgenommen wurde; keine weitere Übertragung dieses Laufs (stündlich, final, erneuter Upload) enthält ihn. Wird geleert, sobald ein späterer Lauf ihn enthält.',
    Updated = TO_TIMESTAMP('2026-12-10 10:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585719;

UPDATE AD_Element_Trl SET Description = 'Laufdatum, aus dem der Auftrag durch Storno, Fehlschlag oder Freigabe herausgenommen wurde; keine weitere Übertragung dieses Laufs (stündlich, final, erneuter Upload) enthält ihn. Wird geleert, sobald ein späterer Lauf ihn enthält.',
    Updated = TO_TIMESTAMP('2026-12-10 10:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'fr_CH' AND AD_Element_ID = 585719;

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585719);
