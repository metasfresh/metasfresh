-- Error message of the SAP GL Journal completion check: lines with a tax but without a VAT direction (SAP_GLJournalLine.TaxSOPOType).
-- {0} = the affected lines.

INSERT INTO AD_Message (
    AD_Message_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
    Value, MsgText, MsgType, EntityType
) VALUES (
    546047 /*From ID Server*/, 0, 0, 'Y',
    TO_TIMESTAMP('2026-12-07 14:30:00','YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-07 14:30:00','YYYY-MM-DD HH24:MI:SS'), 100,
    'SAP_GLJournal_TaxSOPOTypeMissing',
    'USt-Richtung fehlt auf diesen Zeilen: {0}',
    'E', 'de.metas.acct'
);

-- Other active system languages: base-language fallback (untranslated)
INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated,
    AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, m.AD_Message_ID, m.MsgText, m.MsgTip, 'N',
    m.AD_Client_ID, m.AD_Org_ID, m.Created, m.CreatedBy, m.Updated, m.UpdatedBy, 'Y'
FROM AD_Language l
CROSS JOIN AD_Message m
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y')
  AND m.AD_Message_ID = 546047
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Message_ID = m.AD_Message_ID);

UPDATE AD_Message_Trl SET IsTranslated = 'Y',
    Updated = TO_TIMESTAMP('2026-12-07 14:30:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546047 AND AD_Language IN ('de_DE', 'de_CH');

UPDATE AD_Message_Trl SET IsTranslated = 'Y', MsgText = 'VAT direction is missing on these lines: {0}',
    Updated = TO_TIMESTAMP('2026-12-07 14:30:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Message_ID = 546047 AND AD_Language = 'en_US';
