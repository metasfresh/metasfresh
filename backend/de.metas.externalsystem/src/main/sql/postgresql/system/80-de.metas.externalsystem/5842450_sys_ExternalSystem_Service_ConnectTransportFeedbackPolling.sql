-- Register the Connect-Transport feedback polling service for ScriptedImportConversion.
-- A scripted-import child with an SFTP endpoint and the script ct2m_events is started and stopped with these commands
-- instead of enableSftpPolling / disableSftpPolling: the camel scripted adapter then runs the Connect-Transport feedback poller
-- (one SFTP login per poll for the CSV/, PDF/ and ZIP/ subfolders, a file verdict from metasfresh before anything is deleted).
-- The Value must equal the service value of the camel route, the commands its enable / disable route ids.

INSERT INTO ExternalSystem_Service
	(AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive,
	 ExternalSystem_Service_ID, ExternalSystem_ID, Value, Name, Description, EnableCommand, DisableCommand)
VALUES
	(1000000, 1000000, TO_TIMESTAMP('2026-12-23 21:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-23 21:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y',
	 540020 /*From ID Server*/, 540058, 'connectTransportFeedbackPollingScriptedImportConversion', 'Connect-Transport feedback polling',
	 '/scriptedimportconversion', 'enableConnectTransportFeedbackPolling', 'disableConnectTransportFeedbackPolling')
;
