-- C_Payment.C_BP_BankAccount_ID: the default bank account is taken only from the business partner linked to the payment's org
-- (C_BPartner.AD_OrgBP_ID), like the validation rule 540276 of this column already does;
-- accounts of org * are skipped, as in the dropdown (reference 541614).
-- Before, the default took any bank account with IsDefault='Y' of any org.
-- Column: C_Payment.C_BP_BankAccount_ID
UPDATE AD_Column SET DefaultValue='@SQL=SELECT ba.C_BP_BankAccount_ID FROM C_BP_BankAccount ba JOIN C_BPartner bp ON bp.C_BPartner_ID=ba.C_BPartner_ID WHERE ba.IsDefault=''Y'' AND ba.IsActive=''Y'' AND ba.AD_Org_ID<>0 AND bp.AD_OrgBP_ID=@AD_Org_ID/-1@ ORDER BY ba.C_BP_BankAccount_ID LIMIT 1',Updated=TO_TIMESTAMP('2026-12-17 12:00:00','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Column_ID=5298
;
