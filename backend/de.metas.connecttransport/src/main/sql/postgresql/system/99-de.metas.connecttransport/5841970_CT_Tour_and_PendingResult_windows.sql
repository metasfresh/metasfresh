-- Connect-Transport (CT): windows "Connect-Transport Tour" and "Connect-Transport waiting results".
--
-- Window 1 "Connect-Transport Tour" / "Connect-Transport tour": header tab over CT_Tour (read-only, filled by the feedback import) with a
-- read-only grid sub-tab "Stopps" / "Stops" over M_Delivery_Planning, bound to the tour by its link column AD_Tab.AD_Column_ID = M_Delivery_Planning.CT_Tour_ID
-- (Parent_Column_ID stays NULL: the parent side is the key CT_Tour_ID). As the other child tabs linked over a non-parent FK, the tab has a hidden field
-- CT_Tour_ID for its link column.
-- Window 2 "Connect-Transport wartende Ergebnisse" / "Connect-Transport waiting results": one read-only tab over CT_PendingResult
-- (stop key, event time, received at, PDF file name, processed, active); the quick filter Processed defaults to No. EventPayload is not shown.
-- Both tabs are read-only and allow no new record, so a pending result cannot be deactivated or deleted from the window.
-- One new AD_Column, virtual: CT_PendingResult.CT_Tour_ID, the tour of the stop of a waiting result (its active plannings by stop key), shown in the
-- waiting-results window as a link to the tour window. The personal-data categories of CT_Tour.DriverName / DriverEMail ('P') are kept as they are.
-- The date-time grid columns of the three tabs get widget size M, so date and time fit in the grid.
-- CT_PendingResult gets identifier columns (CT_StopKey, EventTimestamp), so the breadcrumb of a waiting result is not empty.
-- CT_Tour gets an identifier column (TourRef), because it is the target of the FK M_Delivery_Planning.CT_Tour_ID; IsSelectionColumn is set
-- on CT_Tour.IsFinished (quick filter). The windows are the own windows of the two CT tables.
-- Menu: folder 1000016 (Logistik), next to the delivery planning windows.
--
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5841970 (file prefix)
--   AD_Element 585762 (window 1 / menu), 585763 (tab Stopps), 585764 (window 2 / tab / menu)
--   AD_Window 542205, 542206; AD_Tab 549670, 549671, 549672; AD_UI_Section 548141, 548142, 548143
--   AD_UI_Column 549932, 549933, 549934, 549935, 549936; AD_UI_ElementGroup 556075, 556076, 556077, 556078, 556079, 556080, 556081
--   AD_Menu 542376, 542377; AD_Field and AD_UI_Element: one ID each, see the INSERTs (AD_Field 789614: the hidden link field CT_Tour_ID of tab Stopps)
--   AD_Column 594100 (CT_PendingResult.CT_Tour_ID, virtual), AD_Field 789615, AD_UI_Element 657064, AD_SQLColumn_SourceTableColumn 540264
-- Reused: the AD_Elements of the table columns.

-- ============================================================================
-- AD_Element 585762: Connect-Transport Tour
-- ============================================================================
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                        ColumnName, EntityType, Name, PrintName, Description)
VALUES (585762 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 15:00:01', 'YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 15:00:02', 'YYYY-MM-DD HH24:MI:SS'), 100,
        NULL, 'de.metas.connecttransport', 'Connect-Transport Tour', 'Connect-Transport Tour', 'Touren aus dem Connect-Transport-Austausch mit ihren Stopps.')
;
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, 585762, t.Name, t.PrintName, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y')
  AND t.AD_Element_ID = 585762
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID)
;
UPDATE AD_Element_Trl
SET Name = 'Connect-Transport tour', PrintName = 'Connect-Transport tour', Description = 'Tours from the Connect-Transport exchange with their stops.',
    IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 15:00:03', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Element_ID = 585762 AND AD_Language = 'en_US'
;
-- de_CH mirrors de_DE (copied by the skeleton insert above)
UPDATE AD_Element_Trl
SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 15:00:04', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Element_ID = 585762 AND AD_Language IN ('de_DE', 'de_CH')
;
-- ============================================================================
-- AD_Element 585763: Stopps
-- ============================================================================
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                        ColumnName, EntityType, Name, PrintName, Description)
VALUES (585763 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 15:00:05', 'YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 15:00:06', 'YYYY-MM-DD HH24:MI:SS'), 100,
        NULL, 'de.metas.connecttransport', 'Stopps', 'Stopps', 'Stopps (Lieferplanungen) der Tour.')
;
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, 585763, t.Name, t.PrintName, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y')
  AND t.AD_Element_ID = 585763
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID)
;
UPDATE AD_Element_Trl
SET Name = 'Stops', PrintName = 'Stops', Description = 'Stops (delivery plannings) of the tour.',
    IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 15:00:07', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Element_ID = 585763 AND AD_Language = 'en_US'
;
-- de_CH mirrors de_DE (copied by the skeleton insert above)
UPDATE AD_Element_Trl
SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 15:00:08', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Element_ID = 585763 AND AD_Language IN ('de_DE', 'de_CH')
;
-- ============================================================================
-- AD_Element 585764: Connect-Transport wartende Ergebnisse
-- ============================================================================
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                        ColumnName, EntityType, Name, PrintName, Description)
VALUES (585764 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 15:00:09', 'YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 15:00:10', 'YYYY-MM-DD HH24:MI:SS'), 100,
        NULL, 'de.metas.connecttransport', 'Connect-Transport wartende Ergebnisse', 'Connect-Transport wartende Ergebnisse', 'Ergebnisse von Stopps, die auf ihren Liefernachweis (PDF) warten.')
;
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, 585764, t.Name, t.PrintName, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y')
  AND t.AD_Element_ID = 585764
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID)
;
UPDATE AD_Element_Trl
SET Name = 'Connect-Transport waiting results', PrintName = 'Connect-Transport waiting results', Description = 'Results of stops that wait for their proof of delivery (PDF).',
    IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 15:00:11', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Element_ID = 585764 AND AD_Language = 'en_US'
;
-- de_CH mirrors de_DE (copied by the skeleton insert above)
UPDATE AD_Element_Trl
SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 15:00:12', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Element_ID = 585764 AND AD_Language IN ('de_DE', 'de_CH')
;
-- ============================================================================
-- AD_Window 542205 (+ own-window pointer on CT_Tour)
-- ============================================================================
INSERT INTO AD_Window (AD_Client_ID, AD_Element_ID, AD_Org_ID, AD_Window_ID, Created, CreatedBy, EntityType, IsActive, IsBetaFunctionality, IsDefault, IsEnableRemoteCacheInvalidation, IsOneInstanceOnly, IsSOTrx, Name, Processing, Updated, UpdatedBy, WindowType, WinHeight, WinWidth)
VALUES (0, 585762, 0, 542205 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 15:00:13', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'N', 'N', 'N', 'N', 'N', 'Connect-Transport Tour', 'N', TO_TIMESTAMP('2026-12-22 15:00:14', 'YYYY-MM-DD HH24:MI:SS'), 100, 'M', 0, 0)
;
INSERT INTO AD_Window_Trl (AD_Language, AD_Window_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Window_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Window t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Window_ID = 542205
  AND NOT EXISTS (SELECT 1 FROM AD_Window_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Window_ID = t.AD_Window_ID)
;
/* DDL */ select update_window_translation_from_ad_element(585762)
;
DELETE FROM AD_Element_Link WHERE AD_Window_ID = 542205
;
/* DDL */ select AD_Element_Link_Create_Missing_Window(542205)
;
UPDATE AD_Table
SET AD_Window_ID = 542205, Updated = TO_TIMESTAMP('2026-12-22 15:00:15', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE TableName = 'CT_Tour'
;
-- ============================================================================
-- AD_Window 542206 (+ own-window pointer on CT_PendingResult)
-- ============================================================================
INSERT INTO AD_Window (AD_Client_ID, AD_Element_ID, AD_Org_ID, AD_Window_ID, Created, CreatedBy, EntityType, IsActive, IsBetaFunctionality, IsDefault, IsEnableRemoteCacheInvalidation, IsOneInstanceOnly, IsSOTrx, Name, Processing, Updated, UpdatedBy, WindowType, WinHeight, WinWidth)
VALUES (0, 585764, 0, 542206 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 15:00:16', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'N', 'N', 'N', 'N', 'N', 'Connect-Transport wartende Ergebnisse', 'N', TO_TIMESTAMP('2026-12-22 15:00:17', 'YYYY-MM-DD HH24:MI:SS'), 100, 'M', 0, 0)
;
INSERT INTO AD_Window_Trl (AD_Language, AD_Window_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Window_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Window t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Window_ID = 542206
  AND NOT EXISTS (SELECT 1 FROM AD_Window_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Window_ID = t.AD_Window_ID)
;
/* DDL */ select update_window_translation_from_ad_element(585764)
;
DELETE FROM AD_Element_Link WHERE AD_Window_ID = 542206
;
/* DDL */ select AD_Element_Link_Create_Missing_Window(542206)
;
UPDATE AD_Table
SET AD_Window_ID = 542206, Updated = TO_TIMESTAMP('2026-12-22 15:00:18', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE TableName = 'CT_PendingResult'
;
-- ============================================================================
-- AD_Tab 549670: CT-Tour (read-only, no new records)
-- ============================================================================
INSERT INTO AD_Tab (AD_Client_ID, AD_Element_ID, AD_Org_ID, AD_Tab_ID, AD_Table_ID, AD_Window_ID, AllowQuickInput, Created, CreatedBy, EntityType, HasTree, ImportFields, InternalName, IsActive, IsAdvancedTab, IsCheckParentsChanged, IsGenericZoomTarget, IsGridModeOnly, IsInfoTab, IsInsertRecord, IsQueryOnLoad, IsReadOnly, IsRefreshAllOnActivate, IsRefreshViewOnChangeEvents, IsSearchActive, IsSearchCollapsed, IsSingleRow, IsSortTab, IsTranslationTab, MaxQueryRecords, Name, Processing, SeqNo, TabLevel, Parent_Column_ID, Updated, UpdatedBy)
VALUES (0, 585744, 0, 549670 /*From ID Server*/, 542666, 542205, 'N', TO_TIMESTAMP('2026-12-22 15:00:19', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'N', 'N', 'CT_Tour', 'Y', 'N', 'Y', 'N', 'N', 'N', 'N', 'Y', 'Y', 'N', 'N', 'Y', 'Y', 'N', 'N', 'N', 0, 'CT-Tour', 'N', 10, 0, NULL, TO_TIMESTAMP('2026-12-22 15:00:20', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Tab_Trl (AD_Language, AD_Tab_ID, CommitWarning, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Tab_ID, t.CommitWarning, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Tab t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Tab_ID = 549670
  AND NOT EXISTS (SELECT 1 FROM AD_Tab_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Tab_ID = t.AD_Tab_ID)
;
/* DDL */ select update_tab_translation_from_ad_element(585744)
;
DELETE FROM AD_Element_Link WHERE AD_Tab_ID = 549670
;
/* DDL */ select AD_Element_Link_Create_Missing_Tab(549670)
;
-- ============================================================================
-- AD_Tab 549671: Stopps (read-only, no new records)
-- ============================================================================
INSERT INTO AD_Tab (AD_Client_ID, AD_Column_ID, AD_Element_ID, AD_Org_ID, AD_Tab_ID, AD_Table_ID, AD_Window_ID, AllowQuickInput, Created, CreatedBy, EntityType, HasTree, ImportFields, InternalName, IsActive, IsAdvancedTab, IsCheckParentsChanged, IsGenericZoomTarget, IsGridModeOnly, IsInfoTab, IsInsertRecord, IsQueryOnLoad, IsReadOnly, IsRefreshAllOnActivate, IsRefreshViewOnChangeEvents, IsSearchActive, IsSearchCollapsed, IsSingleRow, IsSortTab, IsTranslationTab, MaxQueryRecords, Name, Processing, SeqNo, TabLevel, Parent_Column_ID, Updated, UpdatedBy)
VALUES (0, 594026, 585763, 0, 549671 /*From ID Server*/, 542259, 542205, 'N', TO_TIMESTAMP('2026-12-22 15:00:21', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'N', 'N', 'CT_Tour_Stops', 'Y', 'N', 'Y', 'N', 'N', 'N', 'N', 'Y', 'Y', 'N', 'N', 'Y', 'Y', 'N', 'N', 'N', 0, 'Stopps', 'N', 20, 1, NULL, TO_TIMESTAMP('2026-12-22 15:00:22', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Tab_Trl (AD_Language, AD_Tab_ID, CommitWarning, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Tab_ID, t.CommitWarning, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Tab t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Tab_ID = 549671
  AND NOT EXISTS (SELECT 1 FROM AD_Tab_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Tab_ID = t.AD_Tab_ID)
;
/* DDL */ select update_tab_translation_from_ad_element(585763)
;
DELETE FROM AD_Element_Link WHERE AD_Tab_ID = 549671
;
/* DDL */ select AD_Element_Link_Create_Missing_Tab(549671)
;
-- ============================================================================
-- AD_Tab 549672: Connect-Transport wartende Ergebnisse (read-only, no new records)
-- ============================================================================
INSERT INTO AD_Tab (AD_Client_ID, AD_Element_ID, AD_Org_ID, AD_Tab_ID, AD_Table_ID, AD_Window_ID, AllowQuickInput, Created, CreatedBy, EntityType, HasTree, ImportFields, InternalName, IsActive, IsAdvancedTab, IsCheckParentsChanged, IsGenericZoomTarget, IsGridModeOnly, IsInfoTab, IsInsertRecord, IsQueryOnLoad, IsReadOnly, IsRefreshAllOnActivate, IsRefreshViewOnChangeEvents, IsSearchActive, IsSearchCollapsed, IsSingleRow, IsSortTab, IsTranslationTab, MaxQueryRecords, Name, Processing, SeqNo, TabLevel, Parent_Column_ID, Updated, UpdatedBy)
VALUES (0, 585764, 0, 549672 /*From ID Server*/, 542667, 542206, 'N', TO_TIMESTAMP('2026-12-22 15:00:23', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'N', 'N', 'CT_PendingResult', 'Y', 'N', 'Y', 'N', 'N', 'N', 'N', 'Y', 'Y', 'N', 'N', 'Y', 'Y', 'N', 'N', 'N', 0, 'Connect-Transport wartende Ergebnisse', 'N', 10, 0, NULL, TO_TIMESTAMP('2026-12-22 15:00:24', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Tab_Trl (AD_Language, AD_Tab_ID, CommitWarning, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Tab_ID, t.CommitWarning, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Tab t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Tab_ID = 549672
  AND NOT EXISTS (SELECT 1 FROM AD_Tab_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Tab_ID = t.AD_Tab_ID)
;
/* DDL */ select update_tab_translation_from_ad_element(585764)
;
DELETE FROM AD_Element_Link WHERE AD_Tab_ID = 549672
;
/* DDL */ select AD_Element_Link_Create_Missing_Tab(549672)
;
-- ============================================================================
-- AD_Field (SortNo: default grid sort; all fields read-only)
-- ============================================================================
-- Tourreferenz
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594021, 789553 /*From ID Server*/, 0, 549670, TO_TIMESTAMP('2026-12-22 15:00:25', 'YYYY-MM-DD HH24:MI:SS'), 100, 60, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Tourreferenz', TO_TIMESTAMP('2026-12-22 15:00:26', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789553
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585745)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789553
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789553)
;
-- Tourstart
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, SortNo)
VALUES (0, 594024, 789554 /*From ID Server*/, 0, 549670, TO_TIMESTAMP('2026-12-22 15:00:27', 'YYYY-MM-DD HH24:MI:SS'), 100, 29, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Tourstart', TO_TIMESTAMP('2026-12-22 15:00:28', 'YYYY-MM-DD HH24:MI:SS'), 100, -1)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789554
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585748)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789554
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789554)
;
-- Fahrer
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594022, 789555 /*From ID Server*/, 0, 549670, TO_TIMESTAMP('2026-12-22 15:00:29', 'YYYY-MM-DD HH24:MI:SS'), 100, 120, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Fahrer', TO_TIMESTAMP('2026-12-22 15:00:30', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789555
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585746)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789555
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789555)
;
-- Fahrer-E-Mail
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594023, 789556 /*From ID Server*/, 0, 549670, TO_TIMESTAMP('2026-12-22 15:00:31', 'YYYY-MM-DD HH24:MI:SS'), 100, 255, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Fahrer-E-Mail', TO_TIMESTAMP('2026-12-22 15:00:32', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789556
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585747)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789556
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789556)
;
-- Tour Instance
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594020, 789557 /*From ID Server*/, 0, 549670, TO_TIMESTAMP('2026-12-22 15:00:33', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Tour Instance', TO_TIMESTAMP('2026-12-22 15:00:34', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789557
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(542505)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789557
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789557)
;
-- Aktiv
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594015, 789558 /*From ID Server*/, 0, 549670, TO_TIMESTAMP('2026-12-22 15:00:35', 'YYYY-MM-DD HH24:MI:SS'), 100, 1, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Aktiv', TO_TIMESTAMP('2026-12-22 15:00:36', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789558
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(348)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789558
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789558)
;
-- Beendet
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594025, 789559 /*From ID Server*/, 0, 549670, TO_TIMESTAMP('2026-12-22 15:00:37', 'YYYY-MM-DD HH24:MI:SS'), 100, 1, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Beendet', TO_TIMESTAMP('2026-12-22 15:00:38', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789559
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585749)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789559
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789559)
;
-- Sektion
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594014, 789560 /*From ID Server*/, 0, 549670, TO_TIMESTAMP('2026-12-22 15:00:39', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Sektion', TO_TIMESTAMP('2026-12-22 15:00:40', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789560
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(113)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789560
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789560)
;
-- Mandant
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594013, 789561 /*From ID Server*/, 0, 549670, TO_TIMESTAMP('2026-12-22 15:00:41', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'Y', 'N', 'Mandant', TO_TIMESTAMP('2026-12-22 15:00:42', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789561
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(102)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789561
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789561)
;
-- CT-Stopp-Reihenfolge
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, SortNo)
VALUES (0, 594027, 789562 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:00:43', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'CT-Stopp-Reihenfolge', TO_TIMESTAMP('2026-12-22 15:00:44', 'YYYY-MM-DD HH24:MI:SS'), 100, 1)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789562
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585750)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789562
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789562)
;
-- CT-Stopp-Schlüssel
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 593875, 789563 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:00:45', 'YYYY-MM-DD HH24:MI:SS'), 100, 48, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'CT-Stopp-Schlüssel', TO_TIMESTAMP('2026-12-22 15:00:46', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789563
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585663)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789563
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789563)
;
-- Geschäftspartner
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 585012, 789564 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:00:47', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Geschäftspartner', TO_TIMESTAMP('2026-12-22 15:00:48', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789564
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(187)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789564
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789564)
;
-- Auftrag
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 585047, 789565 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:00:49', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Auftrag', TO_TIMESTAMP('2026-12-22 15:00:50', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789565
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(558)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789565
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789565)
;
-- CT-Status
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 593885, 789566 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:00:51', 'YYYY-MM-DD HH24:MI:SS'), 100, 1, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'CT-Status', TO_TIMESTAMP('2026-12-22 15:00:52', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789566
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585673)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789566
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789566)
;
-- CT-Ankunft (Prognose)
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594029, 789567 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:00:53', 'YYYY-MM-DD HH24:MI:SS'), 100, 29, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'CT-Ankunft (Prognose)', TO_TIMESTAMP('2026-12-22 15:00:54', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789567
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585752)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789567
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789567)
;
-- CT-Abschluss (Prognose)
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594030, 789568 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:00:55', 'YYYY-MM-DD HH24:MI:SS'), 100, 29, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'CT-Abschluss (Prognose)', TO_TIMESTAMP('2026-12-22 15:00:56', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789568
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585753)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789568
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789568)
;
-- CT-Ergebniscode
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594031, 789569 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:00:57', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'CT-Ergebniscode', TO_TIMESTAMP('2026-12-22 15:00:58', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789569
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585754)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789569
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789569)
;
-- CT-Ergebniszeitpunkt
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594032, 789570 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:00:59', 'YYYY-MM-DD HH24:MI:SS'), 100, 29, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'CT-Ergebniszeitpunkt', TO_TIMESTAMP('2026-12-22 15:01:00', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789570
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585755)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789570
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789570)
;
-- CT-Zuordnung empfangen
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594028, 789571 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:01:01', 'YYYY-MM-DD HH24:MI:SS'), 100, 29, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'CT-Zuordnung empfangen', TO_TIMESTAMP('2026-12-22 15:01:02', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789571
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585751)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789571
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789571)
;
-- CT-Letztes Ereignis
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594033, 789572 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:01:03', 'YYYY-MM-DD HH24:MI:SS'), 100, 29, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'CT-Letztes Ereignis', TO_TIMESTAMP('2026-12-22 15:01:04', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789572
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585756)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789572
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789572)
;
-- Aktiv
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 584990, 789573 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:01:05', 'YYYY-MM-DD HH24:MI:SS'), 100, 1, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Aktiv', TO_TIMESTAMP('2026-12-22 15:01:06', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789573
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(348)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789573
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789573)
;
-- Sektion
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 584993, 789574 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:01:07', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Sektion', TO_TIMESTAMP('2026-12-22 15:01:08', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789574
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(113)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789574
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789574)
;
-- Mandant
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 584992, 789575 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:01:09', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'Y', 'N', 'Mandant', TO_TIMESTAMP('2026-12-22 15:01:10', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789575
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(102)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789575
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789575)
;
-- CT-Tour: the link column of the tab (AD_Tab.AD_Column_ID), hidden
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594026, 789614 /*From ID Server*/, 0, 549671, TO_TIMESTAMP('2026-12-22 15:01:11', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'N', 'N', 'N', 'N', 'N', 'Y', 'N', 'CT-Tour', TO_TIMESTAMP('2026-12-22 15:01:12', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789614
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585744)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789614
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789614)
;
-- ============================================================================
-- AD_Column 594100: CT_PendingResult.CT_Tour_ID, virtual (the tour of the stop of the waiting result; index m_delivery_planning_ct_stopkey_upper_rundate)
-- Not lazy-loaded (IsLazyLoading N): the column is shown in the grid of the waiting results; one index probe per row.
-- ============================================================================
INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                       AD_Table_ID, AD_Element_ID, ColumnName, AD_Reference_ID, AD_Reference_Value_ID, AD_Val_Rule_ID, FieldLength,
                       IsKey, IsParent, IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, SeqNo,
                       IsSelectionColumn, IsTranslated, IsEncrypted, IsAllowLogging,
                       DefaultValue, EntityType, PersonalDataCategory, Version, IsForceIncludeInGeneratedModel, CloningStrategy, ColumnSQL)
VALUES (594100 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 15:01:09', 'YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 15:01:10', 'YYYY-MM-DD HH24:MI:SS'), 100,
        542667, 585744, 'CT_Tour_ID', 19, NULL, NULL, 10,
        'N', 'N', 'N', 'N', 'N', 'N', NULL,
        'N', 'N', 'N', 'N',
        NULL, 'de.metas.connecttransport', 'NP', 0, 'N', 'XX',
        '(select max(dp.ct_tour_id) from m_delivery_planning dp where upper(dp.ct_stopkey) = upper(CT_PendingResult.CT_StopKey) and dp.isactive = ''Y'')')
;
-- Source table of the virtual column: a change of a planning refreshes the waiting results of its stop (the two are linked by the stop key only, no FK)
-- CT_PendingResult.CT_StopKey is stored upper-case (CTPendingResultRepository.normalize), so the plain index ct_pendingresult_stopkey serves the lookup
INSERT INTO AD_SQLColumn_SourceTableColumn (AD_SQLColumn_SourceTableColumn_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                                            AD_Table_ID, AD_Column_ID, Source_Table_ID, Source_Column_ID, FetchTargetRecordsMethod, Link_Column_ID,
                                            SQL_GetTargetRecordIdBySourceRecordId)
VALUES (540264 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-22 15:01:10', 'YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 15:01:10', 'YYYY-MM-DD HH24:MI:SS'), 100,
        542667, 594100, 542259, 594026, 'S', NULL,
        'select r.ct_pendingresult_id from ct_pendingresult r inner join m_delivery_planning dp on r.ct_stopkey = upper(dp.ct_stopkey) where dp.m_delivery_planning_id = @Record_ID/-1@')
;
INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.ColumnName, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Column_ID = 594100
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID)
;
/* DDL */ select update_TRL_Tables_On_AD_Element_TRL_Update(585744)
;
-- CT-Stopp-Schlüssel
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594042, 789576 /*From ID Server*/, 0, 549672, TO_TIMESTAMP('2026-12-22 15:01:11', 'YYYY-MM-DD HH24:MI:SS'), 100, 60, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'CT-Stopp-Schlüssel', TO_TIMESTAMP('2026-12-22 15:01:12', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789576
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585663)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789576
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789576)
;
-- Ereigniszeitpunkt
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594043, 789577 /*From ID Server*/, 0, 549672, TO_TIMESTAMP('2026-12-22 15:01:13', 'YYYY-MM-DD HH24:MI:SS'), 100, 29, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Ereigniszeitpunkt', TO_TIMESTAMP('2026-12-22 15:01:14', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789577
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585758)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789577
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789577)
;
-- Empfangen am
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, SortNo)
VALUES (0, 594046, 789578 /*From ID Server*/, 0, 549672, TO_TIMESTAMP('2026-12-22 15:01:15', 'YYYY-MM-DD HH24:MI:SS'), 100, 29, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Empfangen am', TO_TIMESTAMP('2026-12-22 15:01:16', 'YYYY-MM-DD HH24:MI:SS'), 100, -1)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789578
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585761)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789578
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789578)
;
-- PDF-Dateiname
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594045, 789579 /*From ID Server*/, 0, 549672, TO_TIMESTAMP('2026-12-22 15:01:17', 'YYYY-MM-DD HH24:MI:SS'), 100, 255, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'PDF-Dateiname', TO_TIMESTAMP('2026-12-22 15:01:18', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789579
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585760)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789579
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789579)
;
-- CT-Tour (virtual: the tour of the stop)
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594100, 789615 /*From ID Server*/, 0, 549672, TO_TIMESTAMP('2026-12-22 15:01:18', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'CT-Tour', TO_TIMESTAMP('2026-12-22 15:01:19', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789615
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585744)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789615
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789615)
;
-- Aktiv
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594037, 789580 /*From ID Server*/, 0, 549672, TO_TIMESTAMP('2026-12-22 15:01:19', 'YYYY-MM-DD HH24:MI:SS'), 100, 1, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Aktiv', TO_TIMESTAMP('2026-12-22 15:01:20', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789580
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(348)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789580
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789580)
;
-- Verarbeitet
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, IsFilterField, FilterOperator, FilterDefaultValue, IsOverrideFilterDefaultValue)
VALUES (0, 594047, 789581 /*From ID Server*/, 0, 549672, TO_TIMESTAMP('2026-12-22 15:01:21', 'YYYY-MM-DD HH24:MI:SS'), 100, 1, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Verarbeitet', TO_TIMESTAMP('2026-12-22 15:01:22', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'E', 'N', 'Y')
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789581
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(1047)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789581
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789581)
;
-- Sektion
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594036, 789582 /*From ID Server*/, 0, 549672, TO_TIMESTAMP('2026-12-22 15:01:23', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Sektion', TO_TIMESTAMP('2026-12-22 15:01:24', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789582
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(113)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789582
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789582)
;
-- Mandant
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy)
VALUES (0, 594035, 789583 /*From ID Server*/, 0, 549672, TO_TIMESTAMP('2026-12-22 15:01:25', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'Y', 'N', 'Mandant', TO_TIMESTAMP('2026-12-22 15:01:26', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789583
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(102)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789583
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789583)
;
-- ============================================================================
-- Identifier + quick filter on CT_Tour (existing columns)
-- ============================================================================
UPDATE AD_Column SET IsIdentifier = 'Y', SeqNo = 10, Updated = TO_TIMESTAMP('2026-12-22 15:01:27', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Column_ID = 594021 /* CT_Tour.TourRef */
;
UPDATE AD_Column SET IsSelectionColumn = 'Y', Updated = TO_TIMESTAMP('2026-12-22 15:01:28', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Table_ID = 542666 AND ColumnName = 'IsFinished'
;
-- Identifier of CT_PendingResult (existing columns): the stop key and the event time (a stop can have more than one waiting result), so the record breadcrumb shows them
UPDATE AD_Column SET IsIdentifier = 'Y', SeqNo = 10, Updated = TO_TIMESTAMP('2026-12-22 15:01:28', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Column_ID = 594042 /* CT_PendingResult.CT_StopKey */
;
UPDATE AD_Column SET IsIdentifier = 'Y', SeqNo = 20, Updated = TO_TIMESTAMP('2026-12-22 15:01:28', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Column_ID = 594043 /* CT_PendingResult.EventTimestamp */
;
-- ============================================================================
-- UI layout
-- ============================================================================
INSERT INTO AD_UI_Section (AD_Client_ID, AD_Org_ID, AD_Tab_ID, AD_UI_Section_ID, Created, CreatedBy, IsActive, SeqNo, Updated, UpdatedBy, Value)
VALUES (0, 0, 549670, 548141 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 15:01:29', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 10, TO_TIMESTAMP('2026-12-22 15:01:30', 'YYYY-MM-DD HH24:MI:SS'), 100, 'main')
;
INSERT INTO AD_UI_Section_Trl (AD_Language, AD_UI_Section_ID, Description, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_UI_Section_ID, t.Description, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_UI_Section t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_UI_Section_ID = 548141
  AND NOT EXISTS (SELECT 1 FROM AD_UI_Section_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_UI_Section_ID = t.AD_UI_Section_ID)
;
INSERT INTO AD_UI_Column (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_Section_ID, Created, CreatedBy, IsActive, SeqNo, Updated, UpdatedBy)
VALUES (0, 0, 549932 /*From ID Server*/, 548141, TO_TIMESTAMP('2026-12-22 15:01:31', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 10, TO_TIMESTAMP('2026-12-22 15:01:32', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Column (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_Section_ID, Created, CreatedBy, IsActive, SeqNo, Updated, UpdatedBy)
VALUES (0, 0, 549933 /*From ID Server*/, 548141, TO_TIMESTAMP('2026-12-22 15:01:33', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 20, TO_TIMESTAMP('2026-12-22 15:01:34', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_ElementGroup (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_ElementGroup_ID, Created, CreatedBy, IsActive, Name, SeqNo, UIStyle, Updated, UpdatedBy)
VALUES (0, 0, 549932, 556075 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 15:01:35', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'default', 10, 'primary', TO_TIMESTAMP('2026-12-22 15:01:36', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_ElementGroup (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_ElementGroup_ID, Created, CreatedBy, IsActive, Name, SeqNo, UIStyle, Updated, UpdatedBy)
VALUES (0, 0, 549933, 556076 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 15:01:37', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'flags', 10, NULL, TO_TIMESTAMP('2026-12-22 15:01:38', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_ElementGroup (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_ElementGroup_ID, Created, CreatedBy, IsActive, Name, SeqNo, UIStyle, Updated, UpdatedBy)
VALUES (0, 0, 549933, 556077 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 15:01:39', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'org', 20, NULL, TO_TIMESTAMP('2026-12-22 15:01:40', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Section (AD_Client_ID, AD_Org_ID, AD_Tab_ID, AD_UI_Section_ID, Created, CreatedBy, IsActive, SeqNo, Updated, UpdatedBy, Value)
VALUES (0, 0, 549671, 548142 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 15:01:41', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 10, TO_TIMESTAMP('2026-12-22 15:01:42', 'YYYY-MM-DD HH24:MI:SS'), 100, 'main')
;
INSERT INTO AD_UI_Section_Trl (AD_Language, AD_UI_Section_ID, Description, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_UI_Section_ID, t.Description, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_UI_Section t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_UI_Section_ID = 548142
  AND NOT EXISTS (SELECT 1 FROM AD_UI_Section_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_UI_Section_ID = t.AD_UI_Section_ID)
;
INSERT INTO AD_UI_Column (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_Section_ID, Created, CreatedBy, IsActive, SeqNo, Updated, UpdatedBy)
VALUES (0, 0, 549934 /*From ID Server*/, 548142, TO_TIMESTAMP('2026-12-22 15:01:43', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 10, TO_TIMESTAMP('2026-12-22 15:01:44', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_ElementGroup (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_ElementGroup_ID, Created, CreatedBy, IsActive, Name, SeqNo, UIStyle, Updated, UpdatedBy)
VALUES (0, 0, 549934, 556078 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 15:01:45', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'default', 10, 'primary', TO_TIMESTAMP('2026-12-22 15:01:46', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Section (AD_Client_ID, AD_Org_ID, AD_Tab_ID, AD_UI_Section_ID, Created, CreatedBy, IsActive, SeqNo, Updated, UpdatedBy, Value)
VALUES (0, 0, 549672, 548143 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 15:01:47', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 10, TO_TIMESTAMP('2026-12-22 15:01:48', 'YYYY-MM-DD HH24:MI:SS'), 100, 'main')
;
INSERT INTO AD_UI_Section_Trl (AD_Language, AD_UI_Section_ID, Description, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_UI_Section_ID, t.Description, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_UI_Section t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_UI_Section_ID = 548143
  AND NOT EXISTS (SELECT 1 FROM AD_UI_Section_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_UI_Section_ID = t.AD_UI_Section_ID)
;
INSERT INTO AD_UI_Column (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_Section_ID, Created, CreatedBy, IsActive, SeqNo, Updated, UpdatedBy)
VALUES (0, 0, 549935 /*From ID Server*/, 548143, TO_TIMESTAMP('2026-12-22 15:01:49', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 10, TO_TIMESTAMP('2026-12-22 15:01:50', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Column (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_Section_ID, Created, CreatedBy, IsActive, SeqNo, Updated, UpdatedBy)
VALUES (0, 0, 549936 /*From ID Server*/, 548143, TO_TIMESTAMP('2026-12-22 15:01:51', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 20, TO_TIMESTAMP('2026-12-22 15:01:52', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_ElementGroup (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_ElementGroup_ID, Created, CreatedBy, IsActive, Name, SeqNo, UIStyle, Updated, UpdatedBy)
VALUES (0, 0, 549935, 556079 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 15:01:53', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'default', 10, 'primary', TO_TIMESTAMP('2026-12-22 15:01:54', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_ElementGroup (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_ElementGroup_ID, Created, CreatedBy, IsActive, Name, SeqNo, UIStyle, Updated, UpdatedBy)
VALUES (0, 0, 549936, 556080 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 15:01:55', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'flags', 10, NULL, TO_TIMESTAMP('2026-12-22 15:01:56', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_ElementGroup (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_ElementGroup_ID, Created, CreatedBy, IsActive, Name, SeqNo, UIStyle, Updated, UpdatedBy)
VALUES (0, 0, 549936, 556081 /*From ID Server*/, TO_TIMESTAMP('2026-12-22 15:01:57', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'org', 20, NULL, TO_TIMESTAMP('2026-12-22 15:01:58', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789553, 0, 549670, 556075, 657005 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:01:59', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Tourreferenz', 10, 10, 0, TO_TIMESTAMP('2026-12-22 15:02:00', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789554, 0, 549670, 556075, 657006 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:01', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Tourstart', 20, 20, 0, TO_TIMESTAMP('2026-12-22 15:02:02', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789555, 0, 549670, 556075, 657007 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:03', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Fahrer', 30, 30, 0, TO_TIMESTAMP('2026-12-22 15:02:04', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789556, 0, 549670, 556075, 657008 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:05', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Fahrer-E-Mail', 40, 40, 0, TO_TIMESTAMP('2026-12-22 15:02:06', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789557, 0, 549670, 556075, 657009 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:07', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Tour Instance', 50, 50, 0, TO_TIMESTAMP('2026-12-22 15:02:08', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789558, 0, 549670, 556076, 657010 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:09', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Aktiv', 10, 70, 0, TO_TIMESTAMP('2026-12-22 15:02:10', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789559, 0, 549670, 556076, 657011 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:11', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Beendet', 20, 60, 0, TO_TIMESTAMP('2026-12-22 15:02:12', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789560, 0, 549670, 556077, 657012 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:13', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Sektion', 10, 80, 0, TO_TIMESTAMP('2026-12-22 15:02:14', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789561, 0, 549670, 556077, 657013 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:15', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'Mandant', 20, 0, 0, TO_TIMESTAMP('2026-12-22 15:02:16', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789562, 0, 549671, 556078, 657014 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:17', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'CT-Stopp-Reihenfolge', 10, 10, 0, TO_TIMESTAMP('2026-12-22 15:02:18', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789563, 0, 549671, 556078, 657015 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:19', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'CT-Stopp-Schlüssel', 20, 20, 0, TO_TIMESTAMP('2026-12-22 15:02:20', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789564, 0, 549671, 556078, 657016 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:21', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Geschäftspartner', 30, 30, 0, TO_TIMESTAMP('2026-12-22 15:02:22', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789565, 0, 549671, 556078, 657017 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:23', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Auftrag', 40, 40, 0, TO_TIMESTAMP('2026-12-22 15:02:24', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789566, 0, 549671, 556078, 657018 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:25', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'CT-Status', 50, 50, 0, TO_TIMESTAMP('2026-12-22 15:02:26', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789567, 0, 549671, 556078, 657019 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:27', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'CT-Ankunft (Prognose)', 60, 60, 0, TO_TIMESTAMP('2026-12-22 15:02:28', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789568, 0, 549671, 556078, 657020 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:29', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'CT-Abschluss (Prognose)', 70, 70, 0, TO_TIMESTAMP('2026-12-22 15:02:30', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789569, 0, 549671, 556078, 657021 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:31', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'CT-Ergebniscode', 80, 80, 0, TO_TIMESTAMP('2026-12-22 15:02:32', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789570, 0, 549671, 556078, 657022 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:33', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'CT-Ergebniszeitpunkt', 90, 90, 0, TO_TIMESTAMP('2026-12-22 15:02:34', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789571, 0, 549671, 556078, 657023 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:35', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'CT-Zuordnung empfangen', 100, 100, 0, TO_TIMESTAMP('2026-12-22 15:02:36', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789572, 0, 549671, 556078, 657024 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:37', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'CT-Letztes Ereignis', 110, 110, 0, TO_TIMESTAMP('2026-12-22 15:02:38', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789573, 0, 549671, 556078, 657025 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:39', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Aktiv', 120, 120, 0, TO_TIMESTAMP('2026-12-22 15:02:40', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789574, 0, 549671, 556078, 657026 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:41', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Sektion', 130, 130, 0, TO_TIMESTAMP('2026-12-22 15:02:42', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789575, 0, 549671, 556078, 657027 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:43', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'Mandant', 140, 0, 0, TO_TIMESTAMP('2026-12-22 15:02:44', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789576, 0, 549672, 556079, 657028 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:45', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'CT-Stopp-Schlüssel', 10, 10, 0, TO_TIMESTAMP('2026-12-22 15:02:46', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789577, 0, 549672, 556079, 657029 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:47', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Ereigniszeitpunkt', 20, 20, 0, TO_TIMESTAMP('2026-12-22 15:02:48', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789578, 0, 549672, 556079, 657030 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:49', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Empfangen am', 30, 30, 0, TO_TIMESTAMP('2026-12-22 15:02:50', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789579, 0, 549672, 556079, 657031 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:51', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'PDF-Dateiname', 40, 40, 0, TO_TIMESTAMP('2026-12-22 15:02:52', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789615, 0, 549672, 556079, 657064 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:52', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'CT-Tour', 50, 45, 0, TO_TIMESTAMP('2026-12-22 15:02:52', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789580, 0, 549672, 556080, 657032 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:53', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Aktiv', 10, 60, 0, TO_TIMESTAMP('2026-12-22 15:02:54', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789581, 0, 549672, 556080, 657033 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:55', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Verarbeitet', 20, 50, 0, TO_TIMESTAMP('2026-12-22 15:02:56', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789582, 0, 549672, 556081, 657034 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:57', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Sektion', 10, 70, 0, TO_TIMESTAMP('2026-12-22 15:02:58', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789583, 0, 549672, 556081, 657035 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-22 15:02:59', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'Mandant', 20, 0, 0, TO_TIMESTAMP('2026-12-22 15:03:00', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
-- the date-time grid columns of the three tabs: widget size M (without one, a date-time column gets the narrowest grid column and the time is cut off)
UPDATE AD_UI_Element SET WidgetSize = 'M', Updated = TO_TIMESTAMP('2026-12-22 15:03:00', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_UI_Element_ID IN (657006 /* CT_Tour.TourStart */,
                           657019, 657020, 657022, 657023, 657024 /* Stopps: CT_ETA_Arrived, CT_ETA_Done, CT_ResultAt, CT_AssignedReceivedAt, CT_LastEventAt */,
                           657029, 657030 /* CT_PendingResult.EventTimestamp, ReceivedAt */)
;
-- ============================================================================
-- AD_Menu + tree placement (folder 1000016 Logistik)
-- ============================================================================
INSERT INTO AD_Menu (Action, AD_Client_ID, AD_Element_ID, AD_Menu_ID, AD_Org_ID, AD_Window_ID, Created, CreatedBy, EntityType, InternalName, IsActive, IsCreateNew, IsReadOnly, IsSOTrx, IsSummary, Name, Updated, UpdatedBy)
VALUES ('W', 0, 585762, 542376 /*From ID Server*/, 0, 542205, TO_TIMESTAMP('2026-12-22 15:03:01', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'CT_Tour', 'Y', 'N', 'N', 'N', 'N', 'Connect-Transport Tour', TO_TIMESTAMP('2026-12-22 15:03:02', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Menu_Trl (AD_Language, AD_Menu_ID, Description, Name, WEBUI_NameBrowse, WEBUI_NameNew, WEBUI_NameNewBreadcrumb, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Menu_ID, t.Description, t.Name, t.WEBUI_NameBrowse, t.WEBUI_NameNew, t.WEBUI_NameNewBreadcrumb, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Menu t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Menu_ID = 542376
  AND NOT EXISTS (SELECT 1 FROM AD_Menu_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Menu_ID = t.AD_Menu_ID)
;
INSERT INTO AD_TreeNodeMM (AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Tree_ID, Node_ID, Parent_ID, SeqNo)
SELECT t.AD_Client_ID, 0, 'Y', TO_TIMESTAMP('2026-12-22 15:03:03', 'YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 15:03:04', 'YYYY-MM-DD HH24:MI:SS'), 100, t.AD_Tree_ID, 542376, 1000016, 39
FROM AD_Tree t
WHERE t.AD_Client_ID = 0 AND t.IsActive = 'Y' AND t.IsAllNodes = 'Y' AND t.AD_Table_ID = 116
  AND NOT EXISTS (SELECT * FROM AD_TreeNodeMM e WHERE e.AD_Tree_ID = t.AD_Tree_ID AND Node_ID = 542376)
;
/* DDL */ select update_menu_translation_from_ad_element(585762)
;
INSERT INTO AD_Menu (Action, AD_Client_ID, AD_Element_ID, AD_Menu_ID, AD_Org_ID, AD_Window_ID, Created, CreatedBy, EntityType, InternalName, IsActive, IsCreateNew, IsReadOnly, IsSOTrx, IsSummary, Name, Updated, UpdatedBy)
VALUES ('W', 0, 585764, 542377 /*From ID Server*/, 0, 542206, TO_TIMESTAMP('2026-12-22 15:03:05', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'CT_PendingResult', 'Y', 'N', 'N', 'N', 'N', 'Connect-Transport wartende Ergebnisse', TO_TIMESTAMP('2026-12-22 15:03:06', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Menu_Trl (AD_Language, AD_Menu_ID, Description, Name, WEBUI_NameBrowse, WEBUI_NameNew, WEBUI_NameNewBreadcrumb, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Menu_ID, t.Description, t.Name, t.WEBUI_NameBrowse, t.WEBUI_NameNew, t.WEBUI_NameNewBreadcrumb, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Menu t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Menu_ID = 542377
  AND NOT EXISTS (SELECT 1 FROM AD_Menu_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Menu_ID = t.AD_Menu_ID)
;
INSERT INTO AD_TreeNodeMM (AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Tree_ID, Node_ID, Parent_ID, SeqNo)
SELECT t.AD_Client_ID, 0, 'Y', TO_TIMESTAMP('2026-12-22 15:03:07', 'YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 15:03:08', 'YYYY-MM-DD HH24:MI:SS'), 100, t.AD_Tree_ID, 542377, 1000016, 40
FROM AD_Tree t
WHERE t.AD_Client_ID = 0 AND t.IsActive = 'Y' AND t.IsAllNodes = 'Y' AND t.AD_Table_ID = 116
  AND NOT EXISTS (SELECT * FROM AD_TreeNodeMM e WHERE e.AD_Tree_ID = t.AD_Tree_ID AND Node_ID = 542377)
;
/* DDL */ select update_menu_translation_from_ad_element(585764)
;
