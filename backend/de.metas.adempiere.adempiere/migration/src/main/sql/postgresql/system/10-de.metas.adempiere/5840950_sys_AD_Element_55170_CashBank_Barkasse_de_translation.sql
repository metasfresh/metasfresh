-- German translation for the "Cash Bank" flag element (AD_Element 55170, ColumnName IsCashBank).
--
-- PROBLEM
-- The C_Bank flag "Cash Bank" (C_Bank.IsCashBank) renders in ENGLISH ("Cash Bank") in a German
-- session (de_DE / de_CH), e.g. on the Bank window (AD_Window 158). The flag marks a bank as a
-- cash register ("Barkasse"); only such banks' accounts are selectable in the Kassenbuch window
-- (AD_Window 540722: tab WhereClause IsCashBank='Y' + val rule "C_BP_BankAccount ONLY Cash").
-- The shared AD_Element 55170 had no German translation, so the field label stayed English.
--
-- FIX
-- Ensure the AD_Element_Trl rows exist (idempotent skeleton INSERT, base language included),
-- set de_DE + de_CH to "Barkasse", then propagate so AD_Field / AD_Column (and AD_Element base
-- row) pick up the German label. Because AD_Element 55170 is column-bound (C_Bank.IsCashBank),
-- the propagation updates AD_Column / AD_Field (and their Trl), i.e. the Bank-window field label.
--
-- AFFECTED (AD_Element 55170, ColumnName IsCashBank, label "Cash Bank"):
--   Lang  | Name (old -> new)
--   ------+----------------------------
--   de_DE | Cash Bank -> Barkasse
--   de_CH | Cash Bank -> Barkasse
--   en_US | Cash Bank (unchanged, correct)
--
--   Used by: AD_Column 61475 (C_Bank.IsCashBank); AD_Field 61466 (window Bank 158),
--   AD_Field 558167 (window Bankenstamm). en_US/en_GB/it_CH keep "Cash Bank"; fr_CH keeps its own.
--
-- Impact-analysis query (run read-only to confirm the full usage set):
--   SELECT 'column' AS kind, c.ad_column_id AS id, c.columnname, t.ad_table_id, t.tablename
--     FROM ad_column c JOIN ad_table t ON t.ad_table_id = c.ad_table_id
--    WHERE c.ad_element_id = 55170
--   UNION ALL
--   SELECT 'field'  AS kind, f.ad_field_id, f.name, tt.ad_tab_id, tt.name
--     FROM ad_field f LEFT JOIN ad_tab tt ON tt.ad_tab_id = f.ad_tab_id
--    WHERE f.ad_column_id IN (SELECT ad_column_id FROM ad_column WHERE ad_element_id = 55170)
--   UNION ALL
--   SELECT 'tab'    AS kind, tt.ad_tab_id, tt.name, w.ad_window_id, w.name
--     FROM ad_tab tt LEFT JOIN ad_window w ON w.ad_window_id = tt.ad_window_id
--    WHERE tt.ad_element_id = 55170;

-- 1) Ensure AD_Element_Trl rows exist for every system language AND the base language (idempotent).
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, CommitWarning, Description, Help, Name,
                            PO_Description, PO_Help, PO_Name, PO_PrintName, PrintName,
                            WEBUI_NameBrowse, WEBUI_NameNew, WEBUI_NameNewBreadcrumb,
                            IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.CommitWarning, t.Description, t.Help, t.Name,
       t.PO_Description, t.PO_Help, t.PO_Name, t.PO_PrintName, t.PrintName,
       t.WEBUI_NameBrowse, t.WEBUI_NameNew, t.WEBUI_NameNewBreadcrumb,
       'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y')
  AND t.AD_Element_ID = 55170
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt
                  WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

-- 2) German text (base language de_DE).
UPDATE AD_Element_Trl
   SET Name='Barkasse', PrintName='Barkasse', IsTranslated='Y',
       Updated=TO_TIMESTAMP('2026-12-16 10:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
 WHERE AD_Element_ID=55170 AND AD_Language='de_DE';

-- 3) Swiss German (same text as de_DE; no eszett/ss in this word).
UPDATE AD_Element_Trl
   SET Name='Barkasse', PrintName='Barkasse', IsTranslated='Y',
       Updated=TO_TIMESTAMP('2026-12-16 10:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
 WHERE AD_Element_ID=55170 AND AD_Language='de_CH';

-- 4) Propagate to the AD_Element base row + all dependent tables (AD_Column / AD_Field + Trl).
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(55170);
