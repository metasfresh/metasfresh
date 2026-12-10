-- Removes the Connect-Transport fields and tabs from the standard windows (Sales Order 143, Business Partner 123,
-- Warehouse 139, Shipper 142, Tour 540331, Delivery Planning 541632). The Connect-Transport columns and tables stay;
-- the fields are placed on customer-specific override windows instead.
-- Removed: AD_Tab 549666 (delivery days, window 123) and 549668 (time windows, window 139) with their sections, columns,
-- element groups, fields and translations; the Connect-Transport AD_Field / AD_UI_Element rows on the other tabs
-- (AD_Field 789486-789513, plus the former 789500-789504 on order, business partner and location tabs) and the
-- element groups 556073 / 556074 that only held them.
-- Deleted in FK-safe order: children first. Existing rows are deleted by id, so a database without them is unaffected.

-- 1. dependants of the fields and tabs, including user-saved settings (sort preferences, queries) on a live database;
--    AD_Element_Link is rebuilt on demand
DELETE FROM AD_Element_Link WHERE AD_Field_ID BETWEEN 789483 AND 789518 OR AD_Tab_ID IN (549666, 549668);
DELETE FROM AD_UI_ElementField WHERE AD_Field_ID BETWEEN 789483 AND 789518
   OR AD_UI_Element_ID IN (SELECT AD_UI_Element_ID FROM AD_UI_Element WHERE AD_Field_ID BETWEEN 789483 AND 789518 OR AD_Tab_ID IN (549666, 549668));
DELETE FROM AD_Field_ContextMenu WHERE AD_Field_ID BETWEEN 789483 AND 789518;
DELETE FROM AD_UserDef_Field WHERE AD_Field_ID BETWEEN 789483 AND 789518;
DELETE FROM AD_User_SortPref_Line WHERE AD_Field_ID BETWEEN 789483 AND 789518
   OR AD_User_SortPref_Hdr_ID IN (SELECT AD_User_SortPref_Hdr_ID FROM AD_User_SortPref_Hdr WHERE AD_Tab_ID IN (549666, 549668));
DELETE FROM AD_User_SortPref_Hdr WHERE AD_Tab_ID IN (549666, 549668);
DELETE FROM AD_UserDef_Tab WHERE AD_Tab_ID IN (549666, 549668);
DELETE FROM AD_UserQuery WHERE AD_Tab_ID IN (549666, 549668);
DELETE FROM AD_Tab_Callout WHERE AD_Tab_ID IN (549666, 549668);
DELETE FROM AD_TriggerUI_Action WHERE AD_TriggerUI_ID IN (SELECT AD_TriggerUI_ID FROM AD_TriggerUI WHERE AD_Tab_ID IN (549666, 549668));
DELETE FROM AD_TriggerUI_Criteria WHERE AD_TriggerUI_ID IN (SELECT AD_TriggerUI_ID FROM AD_TriggerUI WHERE AD_Tab_ID IN (549666, 549668));
DELETE FROM AD_TriggerUI WHERE AD_Tab_ID IN (549666, 549668);
DELETE FROM AD_Table_Process WHERE AD_Tab_ID IN (549666, 549668);

-- 2. UI elements (placement) of the fields
DELETE FROM AD_UI_Element WHERE AD_Field_ID BETWEEN 789483 AND 789518 OR AD_Tab_ID IN (549666, 549668);

-- 3. element groups, columns and sections that existed only for Connect-Transport
DELETE FROM AD_UI_ElementGroup WHERE AD_UI_ElementGroup_ID IN (556071, 556072, 556073, 556074);
DELETE FROM AD_UI_Column WHERE AD_UI_Column_ID IN (549929, 549931);
DELETE FROM AD_UI_Section_Trl WHERE AD_UI_Section_ID IN (548138, 548140);
DELETE FROM AD_UI_Section WHERE AD_UI_Section_ID IN (548138, 548140);

-- 4. fields, then the two Connect-Transport tabs
DELETE FROM AD_Field_Trl WHERE AD_Field_ID BETWEEN 789483 AND 789518;
DELETE FROM AD_Field WHERE AD_Field_ID BETWEEN 789483 AND 789518;
DELETE FROM AD_Tab_Trl WHERE AD_Tab_ID IN (549666, 549668);
DELETE FROM AD_Tab WHERE AD_Tab_ID IN (549666, 549668);
