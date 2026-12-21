-- Error message of the SAP GL Journal line callout: the line Amount / PostingSign cannot be converted while the header SAP_GLJournal.DateAcct is empty.

INSERT INTO AD_Message (
    AD_Message_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
    Value, MsgText, MsgType, EntityType, ErrorCode
) VALUES (
    546052 /*From ID Server*/, 0, 0, 'Y',
    TO_TIMESTAMP('2026-12-08 10:30:00','YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-08 10:30:00','YYYY-MM-DD HH24:MI:SS'), 100,
    'SAP_GLJournal_DateAcctNotSet',
    'Bitte zuerst das Buchungsdatum im Kopf angeben.',
    'E', 'de.metas.acct', 'SAP_GLJOURNAL_DATEACCT_NOT_SET'
);

-- Other active system languages: base-language fallback (untranslated)
INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated,
    AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, m.AD_Message_ID, m.MsgText, m.MsgTip, 'N',
    m.AD_Client_ID, m.AD_Org_ID, m.Created, m.CreatedBy, m.Updated, m.UpdatedBy, 'Y'
FROM AD_Language l
CROSS JOIN AD_Message m
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y')
  AND m.AD_Message_ID = 546052
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = m.AD_Message_ID);

UPDATE AD_Message_Trl SET IsTranslated = 'Y',
    Updated = TO_TIMESTAMP('2026-12-08 10:30:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546052 AND AD_Language IN ('de_DE', 'de_CH');

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'Please set the accounting date in the header first.',
    Updated = TO_TIMESTAMP('2026-12-08 10:30:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546052 AND AD_Language = 'en_US';
