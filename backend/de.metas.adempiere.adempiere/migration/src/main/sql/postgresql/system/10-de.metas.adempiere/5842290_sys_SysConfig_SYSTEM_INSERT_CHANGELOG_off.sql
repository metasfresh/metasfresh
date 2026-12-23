-- New records shall not be written to AD_ChangeLog (changes and deletions still are): it is the default, and e.g. an import that creates
-- products writes more than 200 entries per product otherwise.
-- Earlier scripts (5577380, on newer branches also 5771480) already did this, but the value was switched back to 'Y' on some instances afterwards.
-- The setting 'K' (log only the key of a new record) is kept.
SELECT backup_table('ad_sysconfig', '_5842290');

UPDATE AD_SysConfig SET
    Value='N',
    Updated=TO_TIMESTAMP('2026-12-23 09:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE Name='SYSTEM_INSERT_CHANGELOG' AND Value='Y'
;
