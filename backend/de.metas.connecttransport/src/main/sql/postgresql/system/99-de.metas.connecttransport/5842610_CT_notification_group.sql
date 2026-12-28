-- Connect-Transport dispatcher notices go to the users of every role that contains this notification group
-- (role window, notification group tab); each user can unsubscribe in their own notification settings.
INSERT INTO AD_NotificationGroup (AD_Client_ID,AD_NotificationGroup_ID,AD_Org_ID,Created,CreatedBy,Description,EntityType,InternalName,IsActive,Name,Updated,UpdatedBy)
VALUES (0,540029 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-28 12:00:00','YYYY-MM-DD HH24:MI:SS'),100,'Hinweise von Connect-Transport an die Disposition: Fehler beim Senden und Abrufen der Dateien, zurückgehaltene oder erneut eingeplante Aufträge, Rückmeldungen der Touren.','de.metas.connecttransport','de.metas.connecttransport','Y','Connect-Transport',TO_TIMESTAMP('2026-12-28 12:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;

-- The notices no longer go to the role of sysconfig de.metas.connecttransport.NotifyRoleId (created by 5838780_CT_sysconfig_notify_role.sql)
SELECT backup_table('AD_SysConfig', '_34380_NotifyRoleId')
;

DELETE FROM AD_SysConfig WHERE AD_SysConfig_ID=541872
;
