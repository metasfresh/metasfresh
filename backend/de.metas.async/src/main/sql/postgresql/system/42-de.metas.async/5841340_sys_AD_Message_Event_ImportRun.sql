-- AD_Messages for the end of a chained data import run (finished / stopped / finished with unflagged rows).
-- AD_Message_IDs allocated from the central ID server on 2026-12-18.
-- Params: 0=rows imported, 1=rows failed, 2=records created, 3=records updated, 4=window name,
--         5=error text (stopped) / unflagged rows (finished-unflagged), 6=rows still open (stopped)

INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value) VALUES (0,546078 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-18 12:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.async','Y','Import into {4} finished: {0} import rows imported, {1} import rows failed (see column Import-Fehlermeldung); {2} records created, {3} records updated.','I',TO_TIMESTAMP('2026-12-18 12:00:00','YYYY-MM-DD HH24:MI:SS'),100,'org.adempiere.impexp.async.Event_ImportRunFinished')
;

INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value) VALUES (0,546079 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-18 12:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.async','Y','Import into {4} stopped after an error: {5}. So far {0} import rows imported, {1} import rows failed; {2} records created, {3} records updated; {6} import rows still open. Start the import again to continue.','I',TO_TIMESTAMP('2026-12-18 12:00:00','YYYY-MM-DD HH24:MI:SS'),100,'org.adempiere.impexp.async.Event_ImportRunStopped')
;

INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value) VALUES (0,546080 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-18 12:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.async','Y','Import into {4} finished: {0} import rows imported, {1} import rows failed (see column Import-Fehlermeldung); {2} records created, {3} records updated. {5} import rows of a failed batch could not be flagged and are still open; start the import again to import them.','I',TO_TIMESTAMP('2026-12-18 12:00:00','YYYY-MM-DD HH24:MI:SS'),100,'org.adempiere.impexp.async.Event_ImportRunFinishedUnflagged')
;

-- Translation rows for all system languages, including the base language de_DE (the tool lists it as a system language)
INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID, MsgText,MsgTip, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy) SELECT l.AD_Language,t.AD_Message_ID, t.MsgText,t.MsgTip, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy FROM AD_Language l, AD_Message t WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Message_ID IN (546078,546079,546080) AND NOT EXISTS (SELECT * FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

-- de_DE
UPDATE AD_Message_Trl SET MsgText='Import in {4} abgeschlossen: {0} Importzeilen importiert, {1} Importzeilen fehlerhaft (siehe Spalte Import-Fehlermeldung); {2} Datensätze angelegt, {3} Datensätze aktualisiert.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-18 12:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546078
;

UPDATE AD_Message_Trl SET MsgText='Import in {4} wegen eines Fehlers abgebrochen: {5}. Bisher {0} Importzeilen importiert, {1} Importzeilen fehlerhaft; {2} Datensätze angelegt, {3} Datensätze aktualisiert; {6} Importzeilen noch offen. Starten Sie den Import erneut, um fortzufahren.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-18 12:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546079
;

UPDATE AD_Message_Trl SET MsgText='Import in {4} abgeschlossen: {0} Importzeilen importiert, {1} Importzeilen fehlerhaft (siehe Spalte Import-Fehlermeldung); {2} Datensätze angelegt, {3} Datensätze aktualisiert. {5} Importzeilen eines fehlgeschlagenen Teilpakets konnten nicht markiert werden und sind noch offen; starten Sie den Import erneut, um sie zu importieren.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-18 12:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546080
;
