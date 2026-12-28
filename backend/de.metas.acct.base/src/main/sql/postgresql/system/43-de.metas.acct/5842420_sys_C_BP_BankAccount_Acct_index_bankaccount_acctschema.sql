-- For each new partner bank account, PO.insert_Accounting checks if it already has a C_BP_BankAccount_Acct record.
-- There was no index for that, so each check read the whole table (same gap as in M_Product_Acct, see 5842410).
CREATE INDEX IF NOT EXISTS c_bp_bankaccount_acct_c_bp_bankaccount_id_c_acctschema_id ON C_BP_BankAccount_Acct (C_BP_BankAccount_ID, C_AcctSchema_ID);
