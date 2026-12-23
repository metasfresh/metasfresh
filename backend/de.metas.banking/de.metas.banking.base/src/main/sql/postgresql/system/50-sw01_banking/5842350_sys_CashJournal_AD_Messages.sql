-- Cash journal: AD_Messages for every refusal (user-facing errors) and the two direction labels used in them.
-- Java constants: de.metas.banking.cashjournal.CashJournalMessages
-- AD_Message base text is German (DE); de_CH = DE text; en_US is the real English text.
-- {0}, {1}, {2} are positional params filled by AdempiereException(MSG, p0, p1, ...).

-- =============================================================================
-- TAX_WITHOUT_ACCOUNT  -> de.metas.banking.CashJournal.TaxWithoutAccount  (AD_Message_ID 546115, ErrorCode CASH_JOURNAL_TAX_WITHOUT_ACCOUNT)
-- =============================================================================
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546115 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Steuer kann nur zusammen mit einem Konto angegeben werden.','E',TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.banking.CashJournal.TaxWithoutAccount')
;

UPDATE AD_Message SET ErrorCode='CASH_JOURNAL_TAX_WITHOUT_ACCOUNT', Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Message_ID=546115 /*From ID Server*/
;

INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID, MsgText,MsgTip, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText,t.MsgTip, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y') AND t.AD_Message_ID=546115 /*From ID Server*/
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET MsgText='Tax can only be set together with an account.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546115 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546115 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546115 /*From ID Server*/
;

-- =============================================================================
-- ACCOUNT_WITH_OTHER_REFERENCE  -> de.metas.banking.CashJournal.AccountWithOtherReference  (AD_Message_ID 546116, ErrorCode CASH_JOURNAL_ACCOUNT_WITH_OTHER_REFERENCE)
-- =============================================================================
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546116 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Eine Zeile mit Konto kann keine Rechnung, keine Zahlung, keinen Geschäftspartner, keine Umbuchung zwischen Bankkonten und keinen Ausgleich durch ein Hauptbuchjournal haben.','E',TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.banking.CashJournal.AccountWithOtherReference')
;

UPDATE AD_Message SET ErrorCode='CASH_JOURNAL_ACCOUNT_OTHER_REFERENCE', Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Message_ID=546116 /*From ID Server*/
;

INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID, MsgText,MsgTip, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText,t.MsgTip, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y') AND t.AD_Message_ID=546116 /*From ID Server*/
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET MsgText='A line with an account can''t have an invoice, a payment, a business partner, a bank transfer or a clearing by a GL journal.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546116 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546116 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546116 /*From ID Server*/
;

-- =============================================================================
-- TAX_DIRECTION_MISMATCH  -> de.metas.banking.CashJournal.TaxDirectionMismatch  (AD_Message_ID 546117, ErrorCode CASH_JOURNAL_TAX_DIRECTION_MISMATCH)
-- params: {0} = tax name, {1} = direction (translated)
-- =============================================================================
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546117 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Die Steuer {0} passt nicht zur Richtung der Zeile: {1}. Erlaubt sind nur Steuern für diese Richtung oder für beide.','E',TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.banking.CashJournal.TaxDirectionMismatch')
;

UPDATE AD_Message SET ErrorCode='CASH_JOURNAL_TAX_DIRECTION_MISMATCH', Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Message_ID=546117 /*From ID Server*/
;

INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID, MsgText,MsgTip, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText,t.MsgTip, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y') AND t.AD_Message_ID=546117 /*From ID Server*/
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET MsgText='Tax {0} doesn''t fit the line''s direction: {1}. Only taxes for this direction or for both are allowed.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546117 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546117 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546117 /*From ID Server*/
;

-- =============================================================================
-- TAX_DIRECTION_MISMATCH_ON_COMPLETE  -> de.metas.banking.CashJournal.TaxDirectionMismatchOnComplete  (AD_Message_ID 546118, ErrorCode CASH_JOURNAL_TAX_DIRECTION_MISMATCH_ON_COMPLETE)
-- params: {0} = line number, {1} = tax name, {2} = direction (translated)
-- =============================================================================
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546118 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Zeile {0}: Die Steuer {1} passt nicht zur Richtung der Zeile: {2}. Bitte die Steuer der Zeile ändern.','E',TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.banking.CashJournal.TaxDirectionMismatchOnComplete')
;

UPDATE AD_Message SET ErrorCode='CASH_JOURNAL_TAX_DIRECTION_ON_COMPLETE', Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Message_ID=546118 /*From ID Server*/
;

INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID, MsgText,MsgTip, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText,t.MsgTip, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y') AND t.AD_Message_ID=546118 /*From ID Server*/
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET MsgText='Line {0}: tax {1} doesn''t fit the line''s direction: {2}. Please change the line''s tax.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546118 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546118 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546118 /*From ID Server*/
;

-- =============================================================================
-- ACCOUNT_TAX_NOT_CASH  -> de.metas.banking.CashJournal.AccountTaxNotCashJournal  (AD_Message_ID 546119, ErrorCode CASH_JOURNAL_ACCOUNT_TAX_NOT_CASH)
-- =============================================================================
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546119 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Konto und Steuer sind nur in einem Kassenbuch möglich.','E',TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.banking.CashJournal.AccountTaxNotCashJournal')
;

UPDATE AD_Message SET ErrorCode='CASH_JOURNAL_ACCOUNT_TAX_NOT_CASH', Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Message_ID=546119 /*From ID Server*/
;

INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID, MsgText,MsgTip, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText,t.MsgTip, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y') AND t.AD_Message_ID=546119 /*From ID Server*/
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET MsgText='Account and tax are only possible on a cash journal.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546119 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546119 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546119 /*From ID Server*/
;

-- =============================================================================
-- DUPLICATE_DAY  -> de.metas.banking.CashJournal.DuplicateDay  (AD_Message_ID 546120, ErrorCode CASH_JOURNAL_DUPLICATE_DAY)
-- params: {0} = cash box name, {1} = day, {2} = existing DocumentNo
-- =============================================================================
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546120 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Für Kasse {0} existiert für den {1} bereits Kassenbuch {2}.','E',TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.banking.CashJournal.DuplicateDay')
;

UPDATE AD_Message SET ErrorCode='CASH_JOURNAL_DUPLICATE_DAY', Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Message_ID=546120 /*From ID Server*/
;

INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID, MsgText,MsgTip, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText,t.MsgTip, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y') AND t.AD_Message_ID=546120 /*From ID Server*/
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET MsgText='For cash box {0}, cash journal {2} already exists for {1}.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546120 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546120 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546120 /*From ID Server*/
;

-- =============================================================================
-- DAY_COMPLETED  -> de.metas.banking.CashJournal.DayCompleted  (AD_Message_ID 546121, ErrorCode CASH_JOURNAL_DAY_COMPLETED)
-- params: {0} = DocumentNo, {1} = cash box name, {2} = day
-- =============================================================================
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546121 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Das Kassenbuch {0} der Kasse {1} für den {2} ist bereits fertiggestellt. Die Zahlung kann nicht hinzugefügt werden.','E',TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.banking.CashJournal.DayCompleted')
;

UPDATE AD_Message SET ErrorCode='CASH_JOURNAL_DAY_COMPLETED', Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Message_ID=546121 /*From ID Server*/
;

INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID, MsgText,MsgTip, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText,t.MsgTip, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y') AND t.AD_Message_ID=546121 /*From ID Server*/
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET MsgText='Cash journal {0} of cash box {1} for {2} is already completed. The payment can''t be added.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546121 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546121 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546121 /*From ID Server*/
;

-- =============================================================================
-- LATER_EXISTS  -> de.metas.banking.CashJournal.LaterExists  (AD_Message_ID 546122, ErrorCode CASH_JOURNAL_LATER_EXISTS)
-- params: {0} = cash box name, {1} = the later cash journal's day, {2} = payment day
-- =============================================================================
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546122 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Für Kasse {0} existiert bereits ein späteres Kassenbuch ({1}). Die Zahlung kann nicht für den {2} gebucht werden.','E',TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.banking.CashJournal.LaterExists')
;

UPDATE AD_Message SET ErrorCode='CASH_JOURNAL_LATER_EXISTS', Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Message_ID=546122 /*From ID Server*/
;

INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID, MsgText,MsgTip, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText,t.MsgTip, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y') AND t.AD_Message_ID=546122 /*From ID Server*/
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET MsgText='Cash box {0} already has a later cash journal ({1}). The payment can''t be booked for {2}.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546122 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546122 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546122 /*From ID Server*/
;

-- =============================================================================
-- BOX_DAY_FIXED  -> de.metas.banking.CashJournal.BoxAndDayFixed  (AD_Message_ID 546123, ErrorCode CASH_JOURNAL_BOX_DAY_FIXED)
-- =============================================================================
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546123 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Das Kassenbuch hat bereits Zeilen; Kasse und Tag können nicht mehr geändert werden. Bitte die Änderung zurücksetzen.','E',TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.banking.CashJournal.BoxAndDayFixed')
;

UPDATE AD_Message SET ErrorCode='CASH_JOURNAL_BOX_DAY_FIXED', Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100 WHERE AD_Message_ID=546123 /*From ID Server*/
;

INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID, MsgText,MsgTip, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText,t.MsgTip, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y') AND t.AD_Message_ID=546123 /*From ID Server*/
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET MsgText='The cash journal already has lines; cash box and day can no longer be changed. Please revert the change.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546123 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546123 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546123 /*From ID Server*/
;

-- =============================================================================
-- DIRECTION_PURCHASE  -> de.metas.banking.CashJournal.Direction.Purchase  (AD_Message_ID 546124, MsgType I: no ErrorCode)
-- Used as a translatable parameter for TAX_DIRECTION_MISMATCH*.
-- =============================================================================
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546124 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Ausgabe (Vorsteuer)','I',TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.banking.CashJournal.Direction.Purchase')
;

INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID, MsgText,MsgTip, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText,t.MsgTip, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y') AND t.AD_Message_ID=546124 /*From ID Server*/
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET MsgText='cash out (input VAT)',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546124 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546124 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546124 /*From ID Server*/
;

-- =============================================================================
-- DIRECTION_SALES  -> de.metas.banking.CashJournal.Direction.Sales  (AD_Message_ID 546125, MsgType I: no ErrorCode)
-- =============================================================================
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546125 /*From ID Server*/,0,TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Einnahme (Umsatzsteuer)','I',TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.banking.CashJournal.Direction.Sales')
;

INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID, MsgText,MsgTip, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText,t.MsgTip, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y') AND t.AD_Message_ID=546125 /*From ID Server*/
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

UPDATE AD_Message_Trl SET MsgText='cash in (output VAT)',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Message_ID=546125 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_DE' AND AD_Message_ID=546125 /*From ID Server*/
;

UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-23 10:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='de_CH' AND AD_Message_ID=546125 /*From ID Server*/
;
