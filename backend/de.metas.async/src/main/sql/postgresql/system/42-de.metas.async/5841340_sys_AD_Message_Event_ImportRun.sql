-- AD_Messages for the end of a chained data import run (finished / stopped / finished with unflagged rows).
-- Base text German, English via en_US translation; de_DE and de_CH carry the German text.
-- Params: 0=rows imported, 1=rows failed, 2=records created, 3=records updated, 4=window name,
--         5=error text (stopped) / unflagged rows (finished-unflagged), 6=rows still open (stopped)

-- Value: org.adempiere.impexp.async.Event_ImportRunFinished
-- 2026-12-18 12:00
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546078 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-18 12:00','YYYY-MM-DD HH24:MI'),100,'de.metas.async','Y','Import in {4} abgeschlossen: {0} Importzeilen importiert, {1} Importzeilen fehlerhaft (siehe Spalte Import-Fehlermeldung); {2} Datensätze angelegt, {3} Datensätze aktualisiert.','I',TO_TIMESTAMP('2026-12-18 12:00','YYYY-MM-DD HH24:MI'),100,'org.adempiere.impexp.async.Event_ImportRunFinished')
;

-- Value: org.adempiere.impexp.async.Event_ImportRunStopped
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546079 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-18 12:00','YYYY-MM-DD HH24:MI'),100,'de.metas.async','Y','Import in {4} wegen eines Fehlers abgebrochen: {5}. Bisher {0} Importzeilen importiert, {1} Importzeilen fehlerhaft; {2} Datensätze angelegt, {3} Datensätze aktualisiert; {6} Importzeilen noch offen. Starten Sie den Import erneut, um fortzufahren.','I',TO_TIMESTAMP('2026-12-18 12:00','YYYY-MM-DD HH24:MI'),100,'org.adempiere.impexp.async.Event_ImportRunStopped')
;

-- Value: org.adempiere.impexp.async.Event_ImportRunFinishedUnflagged
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546080 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-18 12:00','YYYY-MM-DD HH24:MI'),100,'de.metas.async','Y','Import in {4} abgeschlossen: {0} Importzeilen importiert, {1} Importzeilen fehlerhaft (siehe Spalte Import-Fehlermeldung); {2} Datensätze angelegt, {3} Datensätze aktualisiert. {5} Importzeilen eines fehlgeschlagenen Teilpakets konnten nicht markiert werden und sind noch offen; starten Sie den Import erneut, um sie zu importieren.','I',TO_TIMESTAMP('2026-12-18 12:00','YYYY-MM-DD HH24:MI'),100,'org.adempiere.impexp.async.Event_ImportRunFinishedUnflagged')
;

-- Seed AD_Message_Trl for all system languages (and the base language) with the German base text
INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID,MsgText,MsgTip,IsTranslated,AD_Client_ID,AD_Org_ID,Created,CreatedBy,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language,t.AD_Message_ID,t.MsgText,t.MsgTip,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.CreatedBy,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Message_ID IN (546078,546079,546080)
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

-- en_US
UPDATE AD_Message_Trl SET IsTranslated='Y',MsgText='Import into {4} finished: {0} import rows imported, {1} import rows failed (see column Import-Fehlermeldung); {2} records created, {3} records updated.',Updated=TO_TIMESTAMP('2026-12-18 12:00','YYYY-MM-DD HH24:MI'),UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Message_ID=546078
;

UPDATE AD_Message_Trl SET IsTranslated='Y',MsgText='Import into {4} stopped after an error: {5}. So far {0} import rows imported, {1} import rows failed; {2} records created, {3} records updated; {6} import rows still open. Start the import again to continue.',Updated=TO_TIMESTAMP('2026-12-18 12:00','YYYY-MM-DD HH24:MI'),UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Message_ID=546079
;

UPDATE AD_Message_Trl SET IsTranslated='Y',MsgText='Import into {4} finished: {0} import rows imported, {1} import rows failed (see column Import-Fehlermeldung); {2} records created, {3} records updated. {5} import rows of a failed batch could not be flagged and are still open; start the import again to import them.',Updated=TO_TIMESTAMP('2026-12-18 12:00','YYYY-MM-DD HH24:MI'),UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Message_ID=546080
;

-- de_DE and de_CH: the German base text is final
UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-18 12:00','YYYY-MM-DD HH24:MI'),UpdatedBy=100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID IN (546078,546079,546080)
;
