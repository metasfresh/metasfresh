-- Connect-Transport (CT): TestEmailOverride - when set, the e-mail (Z_EMAIL) of every stop sent to Connect-Transport is this address instead
-- of the customer's. Shipped empty (off). Set it on every instance that uploads to Connect-Transport's test client, never on production:
-- the test client sends real tour and proof-of-delivery mails to the stop's e-mail. System level only (read without client / org).
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5842500 (file prefix)
--   AD_SysConfig 541886

INSERT INTO AD_SysConfig (AD_Client_ID, AD_Org_ID, AD_SysConfig_ID, ConfigurationLevel, Created, CreatedBy, Description, EntityType, IsActive, Name, Updated, UpdatedBy, Value)
SELECT 0, 0, 541886 /*From ID Server*/, 'S', TO_TIMESTAMP('2026-12-28 13:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'Test instances only, never production: when set, every stop sent to Connect-Transport carries this e-mail address (Z_EMAIL) instead of the customer''s, because the Connect-Transport test client sends real tour and proof-of-delivery mails. Empty: off.', 'de.metas.connecttransport', 'Y', 'de.metas.connecttransport.TestEmailOverride', TO_TIMESTAMP('2026-12-28 13:00:00','YYYY-MM-DD HH24:MI:SS'), 100, ''
WHERE NOT EXISTS (SELECT 1 FROM AD_SysConfig WHERE Name = 'de.metas.connecttransport.TestEmailOverride' AND AD_Client_ID = 0 AND AD_Org_ID = 0)
;
