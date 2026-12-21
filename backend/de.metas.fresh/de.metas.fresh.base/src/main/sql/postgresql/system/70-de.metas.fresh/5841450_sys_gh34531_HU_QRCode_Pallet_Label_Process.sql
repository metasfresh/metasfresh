-- Run mode: SWING_CLIENT

-- Value: M_HU_QRCode_Pallet_Label
-- Classname: de.metas.report.jasper.client.process.JasperReportStarter
-- JasperReport: @PREFIX@de/metas/docs/label/QR_Pallet_Label.jasper
-- 2026-12-21T09:47:08.492Z
INSERT INTO AD_Process (AccessLevel,AD_Client_ID,AD_Org_ID,AD_Process_ID,AllowProcessReRun,Classname,CopyFromProcess,Created,CreatedBy,CSVFieldQuote,Description,EntityType,IsActive,IsApplySecuritySettings,IsBetaFunctionality,IsDirectPrint,IsFormatExcelFile,IsIncludeCSVHeaderRow,IsLogWarning,IsNotifyUserAfterExecution,IsOneInstanceOnly,IsPdfA3Output,IsPreventConcurrentExecution,IsReport,IsTranslateExcelHeaders,IsUpdateExportDate,IsUseAutoFilters,IsUseBPartnerLanguage,JasperReport,LockWaitTimeout,Name,PostgrestResponseFormat,RefreshAllAfterExecution,ShowHelp,SpreadsheetFormat,TechnicalNote,Type,Updated,UpdatedBy,Value) VALUES ('3',0,0,585716,'N','de.metas.report.jasper.client.process.JasperReportStarter','N',TO_TIMESTAMP('2026-12-21 09:47:07.395000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'"','','D','Y','N','Y','Y','Y','Y','N','N','N','N','N','Y','Y','N','Y','Y','@PREFIX@de/metas/docs/label/QR_Pallet_Label.jasper',0,'HU QR-Barcode-Paletten Label','json','N','N','xls','Takes the QR Codes as JSON string param and generates the PDF for them.','JasperReportsSQL',TO_TIMESTAMP('2026-12-21 09:47:07.395000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'M_HU_QRCode_Pallet_Label')
;

-- 2026-12-21T09:47:08.558Z
INSERT INTO AD_Process_Trl (AD_Language,AD_Process_ID, Description,Help,Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Process_ID, t.Description,t.Help,t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Process t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Process_ID=585716 AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Process_ID=t.AD_Process_ID)
;

-- Value: M_HU_QRCode_Pallet_Label
-- Classname: de.metas.report.jasper.client.process.JasperReportStarter
-- JasperReport: @PREFIX@de/metas/docs/label/QR_Pallet_Label.jasper
-- 2026-12-21T09:48:41.983Z
UPDATE AD_Process SET Name='HU QR-Barcode-Palettenetikett',Updated=TO_TIMESTAMP('2026-12-21 09:48:41.692000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Process_ID=585716
;

-- 2026-12-21T09:48:42.060Z
UPDATE AD_Process_Trl trl SET Name='HU QR-Barcode-Palettenetikett' WHERE AD_Process_ID=585716 AND AD_Language='de_DE'
;

