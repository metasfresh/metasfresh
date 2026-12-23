-- Cash journal: lists of the account (Konto) and tax (Steuer) of a Kassenbuch line (C_BankStatementLine.C_ValidCombination_ID / C_Tax_ID).
-- The two rules are used only by these two columns; AD_Val_Rule 540695 and other rules are untouched.

-- =============================================================================
-- C_BankStatementLine_CashJournal_Account (AD_Val_Rule_ID 540816)
-- Plain accounts of the line's accounting schema and organisation (dimensions: same list as AD_Val_Rule 540695,
-- C_Valid_Combination_OnlyNonSpecificSet), without open-item accounts (a Kassenbuch line has no invoice to settle) and without the
-- cash box's own asset / in-transit accounts (B_Asset_Acct, B_InTransit_Acct of the journal's bank account).
-- Only change to the dimension list of 540695: the accounting schema comes from getC_AcctSchema_ID(@AD_Client_ID@,@AD_Org_ID@) instead of @C_AcctSchema_ID@,
-- because a bank statement (line) has no accounting-schema field, so @C_AcctSchema_ID@ is not in the context.
-- =============================================================================
INSERT INTO AD_Val_Rule (AD_Client_ID,AD_Org_ID,AD_Val_Rule_ID,Code,Created,CreatedBy,EntityType,IsActive,Name,Type,Updated,UpdatedBy)
VALUES (0,0,540816 /*From ID Server*/,
'C_ValidCombination.AD_Client_ID=@AD_Client_ID@ AND C_ValidCombination.C_AcctSchema_ID=getC_AcctSchema_ID(@AD_Client_ID@,@AD_Org_ID@) AND C_ValidCombination.AD_Org_ID IN (@AD_Org_ID@,0)'
|| ' AND C_ValidCombination.m_product_id IS NULL AND C_ValidCombination.c_bpartner_id IS NULL AND C_ValidCombination.ad_orgtrx_id IS NULL AND C_ValidCombination.c_locfrom_id IS NULL AND C_ValidCombination.c_locto_id IS NULL AND C_ValidCombination.c_salesregion_id IS NULL AND C_ValidCombination.c_project_id IS NULL AND C_ValidCombination.c_campaign_id IS NULL AND C_ValidCombination.c_activity_id IS NULL AND C_ValidCombination.user1_id IS NULL AND C_ValidCombination.user2_id IS NULL AND C_ValidCombination.userelement1_id IS NULL AND C_ValidCombination.userelement2_id IS NULL AND C_ValidCombination.userelementstring1 IS NULL AND C_ValidCombination.userelementstring2 IS NULL AND C_ValidCombination.userelementstring3 IS NULL AND C_ValidCombination.userelementstring4 IS NULL AND C_ValidCombination.userelementstring5 IS NULL AND C_ValidCombination.userelementstring6 IS NULL AND C_ValidCombination.userelementstring7 IS NULL AND C_ValidCombination.c_orderso_id IS NULL'
|| ' AND NOT EXISTS (SELECT 1 FROM C_ElementValue ev WHERE ev.C_ElementValue_ID=C_ValidCombination.Account_ID AND ev.IsOpenItem=''Y'')'
|| ' AND C_ValidCombination.Account_ID NOT IN (SELECT vc.Account_ID FROM C_BankStatement bs JOIN C_BP_BankAccount_Acct ba ON ba.C_BP_BankAccount_ID=bs.C_BP_BankAccount_ID JOIN C_ValidCombination vc ON vc.C_ValidCombination_ID IN (ba.B_Asset_Acct, ba.B_InTransit_Acct) WHERE bs.C_BankStatement_ID=@C_BankStatement_ID/0@)',
TO_TIMESTAMP('2026-12-23 13:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','C_BankStatementLine_CashJournal_Account','S',TO_TIMESTAMP('2026-12-23 13:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;

UPDATE AD_Column SET AD_Val_Rule_ID=540816 /*From ID Server*/, Updated=TO_TIMESTAMP('2026-12-23 13:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Column_ID=594052 /*C_BankStatementLine.C_ValidCombination_ID*/
;

-- =============================================================================
-- C_BankStatementLine_CashJournal_Tax (AD_Val_Rule_ID 540817)
-- Only plain taxes (no summary, no reverse-charge tax) that fit the direction of the line: a cash out (TrxAmt<0) is a purchase (P or B),
-- a cash in (TrxAmt>0) a sale (S or B), a zero amount has no direction.
-- The same direction rule is checked on save / completion by de.metas.banking.cashjournal.CashJournalLineChecks#isTaxFitting - keep both in sync.
-- Needs TrxAmt in the context of the line (it is a field of tab 542037); without it @TrxAmt/0@ would be 0 and offer every direction.
-- =============================================================================
INSERT INTO AD_Val_Rule (AD_Client_ID,AD_Org_ID,AD_Val_Rule_ID,Code,Created,CreatedBy,EntityType,IsActive,Name,Type,Updated,UpdatedBy)
VALUES (0,0,540817 /*From ID Server*/,
'C_Tax.IsSummary=''N'' AND C_Tax.IsReverseCharge=''N'' AND (C_Tax.SOPOType=''B'' OR (C_Tax.SOPOType=''P'' AND @TrxAmt/0@<=0) OR (C_Tax.SOPOType=''S'' AND @TrxAmt/0@>=0))',
TO_TIMESTAMP('2026-12-23 13:00:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','C_BankStatementLine_CashJournal_Tax','S',TO_TIMESTAMP('2026-12-23 13:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;

UPDATE AD_Column SET AD_Val_Rule_ID=540817 /*From ID Server*/, Updated=TO_TIMESTAMP('2026-12-23 13:00:00','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Column_ID=594053 /*C_BankStatementLine.C_Tax_ID*/
;
