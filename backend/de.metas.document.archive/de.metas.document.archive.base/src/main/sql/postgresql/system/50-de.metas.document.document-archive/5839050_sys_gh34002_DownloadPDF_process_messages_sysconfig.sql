-- Download PDF: AD process, its WebUI view action on C_Doc_Outbound_Log, 3 messages and 3 settings, overridable per client/org.

-- AD_Process 585707 (ID server)
INSERT INTO AD_Process (AccessLevel,AD_Client_ID,AD_Org_ID,AD_Process_ID,AllowProcessReRun,Classname,CopyFromProcess,Created,CreatedBy,EntityType,IsActive,IsApplySecuritySettings,IsBetaFunctionality,IsDirectPrint,IsNotifyUserAfterExecution,IsOneInstanceOnly,IsReport,IsTranslateExcelHeaders,IsUseBPartnerLanguage,LockWaitTimeout,Name,PostgrestResponseFormat,RefreshAllAfterExecution,ShowHelp,Type,Updated,UpdatedBy,Value) VALUES ('3',0,0,585707 /*From ID Server*/,'N','de.metas.archive.process.DownloadOutboundPdfs','N',TO_TIMESTAMP('2026-12-08 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','N','N','N','N','N','N','Y','Y',0,'Download PDF','json','N','N','Java',TO_TIMESTAMP('2026-12-08 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'C_Doc_Outbound_Log_DownloadPDF');

-- AD_Process_Trl: seed every active system language from the base row, then mark the final languages as translated
INSERT INTO AD_Process_Trl (AD_Language,AD_Process_ID,Description,Help,Name,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy)
SELECT l.AD_Language,t.AD_Process_ID,t.Description,t.Help,t.Name,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy
FROM AD_Language l, AD_Process t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Process_ID=585707
  AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Process_ID=t.AD_Process_ID);

UPDATE AD_Process_Trl SET IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-08 10:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Process_ID=585707 AND AD_Language IN ('de_DE','en_US','de_CH');

-- AD_Table_Process 541711 (ID server): WebUI view action on C_Doc_Outbound_Log
INSERT INTO AD_Table_Process (AD_Client_ID,AD_Org_ID,AD_Process_ID,AD_Table_ID,AD_Table_Process_ID,Created,CreatedBy,EntityType,IsActive,Updated,UpdatedBy,WEBUI_ViewAction,WEBUI_ViewQuickAction,WEBUI_ViewQuickAction_Default)
VALUES (0,0,585707,540453,541711 /*From ID Server*/,TO_TIMESTAMP('2026-12-08 10:00:01','YYYY-MM-DD HH24:MI:SS'),100,'D','Y',TO_TIMESTAMP('2026-12-08 10:00:01','YYYY-MM-DD HH24:MI:SS'),100,'Y','N','N');

-- AD_Message 546048 (ID server): SentAsSeparateFiles
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546048 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-08 10:00:02','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','PDFs als einzelne Dateien gesendet: {0}','I',TO_TIMESTAMP('2026-12-08 10:00:02','YYYY-MM-DD HH24:MI:SS'),100,'DownloadOutboundPdfs.SentAsSeparateFiles');

-- AD_Message 546049 (ID server): SentAsOneZip
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546049 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-08 10:00:03','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','PDFs in einer ZIP-Datei gesendet: {0}','I',TO_TIMESTAMP('2026-12-08 10:00:03','YYYY-MM-DD HH24:MI:SS'),100,'DownloadOutboundPdfs.SentAsOneZip');

-- AD_Message 546050 (ID server): SkippedWithoutPdf
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546050 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-08 10:00:04','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Ohne PDF übersprungen ({0}): {1}','I',TO_TIMESTAMP('2026-12-08 10:00:04','YYYY-MM-DD HH24:MI:SS'),100,'DownloadOutboundPdfs.SkippedWithoutPdf');

-- AD_Message_Trl: seed every active system language from the base (German) text
INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID,MsgText,MsgTip,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language,t.AD_Message_ID,t.MsgText,t.MsgTip,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Message_ID IN (546048,546049,546050)
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID);

-- English overrides (strictly later timestamps than the seed rows)
UPDATE AD_Message_Trl SET MsgText='PDFs sent as separate files: {0}', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-08 10:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Message_ID=546048;
UPDATE AD_Message_Trl SET MsgText='PDFs sent in one zip file: {0}', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-08 10:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Message_ID=546049;
UPDATE AD_Message_Trl SET MsgText='Without PDF skipped ({0}): {1}', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-08 10:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Message_ID=546050;

-- German rows are final: mark de_DE and de_CH as translated
UPDATE AD_Message_Trl SET IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-08 10:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID IN (546048,546049,546050);

-- AD_SysConfig 541873, 541874, 541875 (ID server): settings, overridable per client/org
INSERT INTO AD_SysConfig (AD_Client_ID,AD_Org_ID,AD_SysConfig_ID,ConfigurationLevel,Created,CreatedBy,EntityType,IsActive,Name,Updated,UpdatedBy,Value)
VALUES (0,0,541873 /*From ID Server*/,'C',TO_TIMESTAMP('2026-12-08 10:00:10','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','de.metas.archive.download.ZipIfMoreThan',TO_TIMESTAMP('2026-12-08 10:00:10','YYYY-MM-DD HH24:MI:SS'),100,'500');

INSERT INTO AD_SysConfig (AD_Client_ID,AD_Org_ID,AD_SysConfig_ID,ConfigurationLevel,Created,CreatedBy,EntityType,IsActive,Name,Updated,UpdatedBy,Value)
VALUES (0,0,541874 /*From ID Server*/,'C',TO_TIMESTAMP('2026-12-08 10:00:11','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','de.metas.archive.download.MaxSelectionSize',TO_TIMESTAMP('2026-12-08 10:00:11','YYYY-MM-DD HH24:MI:SS'),100,'500');

INSERT INTO AD_SysConfig (AD_Client_ID,AD_Org_ID,AD_SysConfig_ID,ConfigurationLevel,Created,CreatedBy,EntityType,IsActive,Name,Updated,UpdatedBy,Value)
VALUES (0,0,541875 /*From ID Server*/,'C',TO_TIMESTAMP('2026-12-08 10:00:12','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','webui.frontend.process.downloadFiles.pauseMillis',TO_TIMESTAMP('2026-12-08 10:00:12','YYYY-MM-DD HH24:MI:SS'),100,'300');
