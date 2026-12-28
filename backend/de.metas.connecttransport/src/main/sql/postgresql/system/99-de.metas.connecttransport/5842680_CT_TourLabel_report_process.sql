-- Connect-Transport (CT): the tour label report (AC27). One 100 x 50 mm page per piece; the data comes as JSON from the CT module
-- (de.metas.connecttransport.label.CTTourLabelReportData, process parameter $JSON_DATA), the layout is
-- de/metas/docs/label/ct_tour_label/report.jrxml (de.metas.fresh.base). The CT module prints it without preview; which printer it goes to is
-- the printer routing of this process (per instance).
-- IDs allocated from the central ID server:
--   AD_MigrationScript 5842680 (file prefix)
--   AD_Process 585721

INSERT INTO AD_Process (AccessLevel, AD_Client_ID, AD_Org_ID, AD_Process_ID, AllowProcessReRun, Classname, CopyFromProcess, Created, CreatedBy, Description, EntityType,
                        IsActive, IsApplySecuritySettings, IsBetaFunctionality, IsDirectPrint, IsFormatExcelFile, IsNotifyUserAfterExecution, IsOneInstanceOnly,
                        IsReport, IsTranslateExcelHeaders, IsUpdateExportDate, IsUseBPartnerLanguage, JasperReport, LockWaitTimeout, Name, PostgrestResponseFormat,
                        RefreshAllAfterExecution, ShowHelp, SpreadsheetFormat, Type, Updated, UpdatedBy, Value)
VALUES ('3', 0, 0, 585721 /*From ID Server*/, 'N', 'de.metas.report.jasper.client.process.JasperReportStarter', 'N', TO_TIMESTAMP('2026-12-28 16:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
        'Tour label of Connect-Transport: one 100 x 50 mm label per piece. Printed by Connect-Transport without preview; the printer is set by the printer routing of this process.',
        'de.metas.connecttransport',
        'Y', 'N', 'N', 'N', 'N', 'N', 'N',
        'Y', 'N', 'N', 'N', '@PREFIX@de/metas/docs/label/ct_tour_label/report.jasper', 0, 'Connect-Transport: tour label', 'json',
        'N', 'N', 'xls', 'JasperReportsJSON', TO_TIMESTAMP('2026-12-28 16:00:01', 'YYYY-MM-DD HH24:MI:SS'), 100, 'CT_TourLabel_Report')
;

INSERT INTO AD_Process_Trl (AD_Language, AD_Process_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Process_ID = 585721
  AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_ID = t.AD_Process_ID)
;

UPDATE AD_Process_Trl SET IsTranslated = 'Y', Name = 'Connect-Transport: Tour-Etikett',
    Description = 'Tour-Etikett von Connect-Transport: ein Etikett 100 x 50 mm pro Stück. Wird von Connect-Transport ohne Vorschau gedruckt; der Drucker ergibt sich aus dem Drucker-Routing dieses Prozesses.',
    Updated = TO_TIMESTAMP('2026-12-28 16:00:02', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Process_ID = 585721
;

UPDATE AD_Process_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 16:00:03', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Process_ID = 585721
;
