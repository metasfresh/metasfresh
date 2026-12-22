-- client/org 1000000 and AD_Role_ID 540024 (the WebUI role of core migration 5456600) follow the core scheduler precedent, e.g. 5819060; the row is an inactive template
-- Connect-Transport (CT): process CT_SendIfDue (sends whatever is due, for every CT-enabled shipper) and an INACTIVE AD_Scheduler (cron every 5 minutes).
-- The scheduler stays inactive; it is activated per instance when the instance is configured.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838770 (file prefix)
--   AD_Process 585702
--   AD_Scheduler 550131

INSERT INTO AD_Process (AD_Client_ID, AD_Org_ID, AD_Process_ID /*From ID Server*/, AccessLevel, Classname, Created, CreatedBy, Description, EntityType, IsActive, IsBetaFunctionality, IsOneInstanceOnly, IsReport, Name, ShowHelp, Type, Updated, UpdatedBy, Value)
VALUES (0, 0, 585702 /*From ID Server*/, '3', 'de.metas.connecttransport.send.process.CT_SendIfDue', TO_TIMESTAMP('2026-12-06 20:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'Sends the Connect-Transport runs that are due now, for every Connect-Transport shipper. Meant to be run by a scheduler.', 'de.metas.connecttransport', 'Y', 'N', 'Y', 'N', 'Connect-Transport: Send if due', 'Y', 'Java', TO_TIMESTAMP('2026-12-06 20:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'CT_SendIfDue')
;

INSERT INTO AD_Process_Trl (AD_Language, AD_Process_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Process_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Process t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND l.IsBaseLanguage = 'N' AND t.AD_Process_ID = 585702
AND NOT EXISTS (SELECT 1 FROM AD_Process_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Process_ID = t.AD_Process_ID)
;

INSERT INTO AD_Scheduler (AD_Client_ID, AD_Org_ID, AD_Process_ID, AD_Role_ID, AD_Scheduler_ID, Created, CreatedBy,
                          CronPattern, Description, EntityType, Frequency, FrequencyType, IsActive, IsIgnoreProcessingTime,
                          KeepLogDays, ManageScheduler, Name, Processing, SchedulerProcessType, ScheduleType,
                          Status, Supervisor_ID, Updated, UpdatedBy)
VALUES (1000000, 1000000, 585702, 540024, 550131 /*From ID Server*/,
        TO_TIMESTAMP('2026-12-06 20:00:00','YYYY-MM-DD HH24:MI:SS'), 100,
        '*/5 * * * *', 'Runs CT_SendIfDue every 5 minutes. Inactive template; activate per instance once Connect-Transport is configured.', 'de.metas.connecttransport', 0, 'D', 'N', 'N',
        7, 'N', 'Connect-Transport: send if due', 'N', 'P', 'C',
        'NEW', 100, TO_TIMESTAMP('2026-12-06 20:00:00','YYYY-MM-DD HH24:MI:SS'), 100)
;
