-- German translation for the shared "Notifications" caption element (AD_Element 572526).
--
-- PROBLEM
-- The "Notifications" child tab renders in ENGLISH ("Notifications") in a German session
-- (de_DE / de_CH), on BOTH the Users window (AD_Window 108, tab 549669) and the My-Profile
-- window (AD_Window 53100, tab 541062). Both tabs caption from the shared AD_Element 572526,
-- whose German text was never translated: migration 5504970 created 572526 with the English
-- base text and, for the base language de_DE, created no AD_Element_Trl row at all, so the
-- base-language caption on AD_Tab.Name stayed "Notifications".
--
-- FIX
-- Ensure the AD_Element_Trl rows exist (idempotent skeleton INSERT, base language included),
-- set the de_DE + de_CH text to "Benachrichtigungen", then propagate so AD_Tab / AD_Tab_Trl
-- (and any other dependent) pick up the German caption. Because AD_Element 572526 is SHARED,
-- this single change fixes BOTH windows in de_DE and de_CH at once.
--
-- AFFECTED (AD_Element 572526, shared caption "Notifications"):
--   Lang  | Name (old -> new)
--   ------+------------------------------------
--   de_DE | Notifications -> Benachrichtigungen
--   de_CH | Notifications -> Benachrichtigungen
--   en_US | Notifications (unchanged, correct)
--
--   Rendered on: AD_Tab 549669 (AD_Window 108 "Nutzer"), AD_Tab 541062 (AD_Window 53100 "Mein Profil").
--   NOT affected: en_US sessions; any other language keeps its current value.
--
-- AD_Element 572526 is a NAME-ONLY element (no ColumnName; 5504970 created it with no column
-- binding), used only as a tab caption (AD_Tab.AD_Element_ID), with no AD_Field.AD_Name_ID usages.
-- So the propagation below touches AD_Tab / AD_Tab_Trl only; AD_Column / AD_Field are not bound.
-- Impact-analysis query (run read-only to confirm the full usage set; field/column rows expected empty):
--   SELECT 'tab'    AS kind, tt.ad_tab_id AS id, tt.name, w.ad_window_id, w.name
--     FROM ad_tab tt LEFT JOIN ad_window w ON w.ad_window_id = tt.ad_window_id
--    WHERE tt.ad_element_id = 572526
--   UNION ALL
--   SELECT 'field'  AS kind, f.ad_field_id, f.name, tt.ad_tab_id, tt.name
--     FROM ad_field f LEFT JOIN ad_tab tt ON tt.ad_tab_id = f.ad_tab_id
--    WHERE f.ad_name_id = 572526
--   UNION ALL
--   SELECT 'column' AS kind, c.ad_column_id, c.columnname, t.ad_table_id, t.tablename
--     FROM ad_column c JOIN ad_table t ON t.ad_table_id = c.ad_table_id
--    WHERE c.ad_element_id = 572526;

-- 1) Ensure AD_Element_Trl rows exist for every system language AND the base language.
--    No-op for a language that already has a row (NOT EXISTS guard); creates the base-language
--    (de_DE) row if migration 5504970 left it out, which the propagation in step 4 requires
--    (propagation reads AD_Element_Trl, never AD_Element.Name).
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
  AND t.AD_Element_ID = 572526
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt
                  WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);

-- 2) German text (base language de_DE).
UPDATE AD_Element_Trl
   SET Name='Benachrichtigungen', PrintName='Benachrichtigungen', IsTranslated='Y',
       Updated=TO_TIMESTAMP('2026-12-15 10:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
 WHERE AD_Element_ID=572526 AND AD_Language='de_DE';

-- 3) Swiss German (same text as de_DE; no eszett/ss in this word).
UPDATE AD_Element_Trl
   SET Name='Benachrichtigungen', PrintName='Benachrichtigungen', IsTranslated='Y',
       Updated=TO_TIMESTAMP('2026-12-15 10:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
 WHERE AD_Element_ID=572526 AND AD_Language='de_CH';

-- 4) Propagate to the AD_Element base row + all dependent tables (AD_Tab / AD_Tab_Trl of both
--    windows, AD_Field, AD_Column, ...). Single call covers all languages.
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(572526);
