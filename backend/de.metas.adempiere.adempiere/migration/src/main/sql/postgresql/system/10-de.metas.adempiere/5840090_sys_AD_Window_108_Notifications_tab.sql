-- Run mode: SWING_CLIENT
--
-- Add the "Notifications" child tab (table AD_User_NotificationGroup) to the standard
-- Users window (AD_Window 108), so an admin can manage any user's notification groups
-- centrally. Mirrors the existing My-Profile tab (AD_Tab 541062 on window 53100), which
-- is a plain AD_Field tab (no AD_UI_* section layer) and renders correctly.
--
-- IDs allocated from idserver.metas.de on 2026-12-14:
--   AD_Tab   549669                      (the new Notifications tab on window 108)  /*From ID Server*/
--   AD_Field 789526..789532              (7 fields, mapped by column from template 541062)  /*From ID Server*/
-- Reused (shared) caption element: AD_Element 572526 ("Notifications"/"Benachrichtigungen").
--
-- Built by CLONING AD_Tab 541062 + its AD_Fields, so every attribute matches the proven
-- template; only AD_Tab_ID / AD_Window_ID / SeqNo / AD_Field_ID / ownership are overridden.
-- The new tab id (549669) and field ids (789526..789532) have no pre-existing rows on any
-- instance, so the AD_Tab_Trl / AD_Field_Trl clones cannot collide on (Name, AD_Language).
-- Validated on 3todev (structural verify + live WebUI render) before landing.

-- ---------------------------------------------------------------------------
-- 1) The tab: clone 541062 -> new id 549669, on window 108, SeqNo 140 (after the last child tab at 130)
-- ---------------------------------------------------------------------------
INSERT INTO AD_Tab
  (AD_Tab_ID, AD_Window_ID, SeqNo, AD_Client_ID, AD_Org_ID, IsActive,
   Created, CreatedBy, Updated, UpdatedBy,
   Name, AD_Element_ID, AD_Table_ID, TabLevel, AD_Column_ID, Parent_Column_ID,
   HasTree, IsSingleRow, IsInfoTab, IsTranslationTab, IsReadOnly, Processing, IsSortTab,
   ImportFields, EntityType, IsInsertRecord, IsAdvancedTab, IsRefreshAllOnActivate,
   IsSearchActive, IsSearchCollapsed, IsQueryOnLoad, IsGridModeOnly, IsGenericZoomTarget,
   IsCheckParentsChanged, MaxQueryRecords)
SELECT 549669, 108, 140, 0, 0, 'Y',
   now(), 100, now(), 100,
   Name, AD_Element_ID, AD_Table_ID, TabLevel, AD_Column_ID, Parent_Column_ID,
   HasTree, IsSingleRow, IsInfoTab, IsTranslationTab, IsReadOnly, Processing, IsSortTab,
   ImportFields, EntityType, IsInsertRecord, IsAdvancedTab, IsRefreshAllOnActivate,
   IsSearchActive, IsSearchCollapsed, IsQueryOnLoad, IsGridModeOnly, IsGenericZoomTarget,
   IsCheckParentsChanged, MaxQueryRecords
FROM AD_Tab WHERE AD_Tab_ID = 541062;

-- ---------------------------------------------------------------------------
-- 2) Tab translations: clone 541062's AD_Tab_Trl onto the new tab
-- ---------------------------------------------------------------------------
INSERT INTO AD_Tab_Trl
  (AD_Tab_ID, AD_Language, Name, Description, Help, CommitWarning, IsTranslated,
   AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT 549669, AD_Language, Name, Description, Help, CommitWarning, IsTranslated,
   0, 0, now(), 100, now(), 100
FROM AD_Tab_Trl WHERE AD_Tab_ID = 541062;

-- ---------------------------------------------------------------------------
-- 3) The 7 fields: clone 541062's AD_Fields, assigning fresh ids mapped by column.
--    559638 client -> 789526   559639 org -> 789527   559642 active -> 789528
--    559645 PK     -> 789529   559646 user -> 789530  559647 group -> 789531
--    559648 type   -> 789532
--    (displayed = AD_NotificationGroup_ID + NotificationType, exactly as the template)
-- ---------------------------------------------------------------------------
INSERT INTO AD_Field
  (AD_Field_ID, AD_Tab_ID, AD_Column_ID, Name, Description, Help,
   IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo,
   AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
   EntityType, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, IsReadOnly, DisplayLength, AD_Name_ID)
SELECT (CASE f.AD_Column_ID
          WHEN 559638 THEN 789526 WHEN 559639 THEN 789527 WHEN 559642 THEN 789528
          WHEN 559645 THEN 789529 WHEN 559646 THEN 789530 WHEN 559647 THEN 789531
          WHEN 559648 THEN 789532 END),
       549669, f.AD_Column_ID, f.Name, f.Description, f.Help,
       f.IsDisplayed, f.IsDisplayedGrid, f.SeqNo, f.SeqNoGrid, f.SortNo,
       0, 0, 'Y', now(), 100, now(), 100,
       f.EntityType, f.IsSameLine, f.IsHeading, f.IsFieldOnly, f.IsEncrypted, f.IsReadOnly,
       f.DisplayLength, f.AD_Name_ID
FROM AD_Field f WHERE f.AD_Tab_ID = 541062;

-- ---------------------------------------------------------------------------
-- 4) Field translations: clone, mapping template field id -> fresh field id
--    563175->789526 563176->789527 563177->789528 563178->789529
--    563179->789530 563180->789531 563181->789532
-- ---------------------------------------------------------------------------
INSERT INTO AD_Field_Trl
  (AD_Field_ID, AD_Language, Name, Description, Help, IsTranslated,
   AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT (CASE ft.AD_Field_ID
          WHEN 563175 THEN 789526 WHEN 563176 THEN 789527 WHEN 563177 THEN 789528
          WHEN 563178 THEN 789529 WHEN 563179 THEN 789530 WHEN 563180 THEN 789531
          WHEN 563181 THEN 789532 END),
       ft.AD_Language, ft.Name, ft.Description, ft.Help, ft.IsTranslated,
       0, 0, now(), 100, now(), 100
FROM AD_Field_Trl ft
WHERE ft.AD_Field_ID IN (563175,563176,563177,563178,563179,563180,563181);
