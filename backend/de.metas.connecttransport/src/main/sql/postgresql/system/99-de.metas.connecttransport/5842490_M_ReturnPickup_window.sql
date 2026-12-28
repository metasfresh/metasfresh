-- Connect-Transport (CT): window "Rückholung" / "Return pickup" over M_ReturnPickup (the back office enters return pickups here).
-- One tab, two sections:
--   "Rückholung": partner, ship-to, original shipment line, product, qty, UOM (read-only), note; Active; status (read-only), customer
--                 return (read-only); organisation, client. The entry fields are read-only unless the stored status is open
--                 (column ReadOnlyLogic of 5842460).
--   "Connect-Transport": the CT stop state of the pickup, read-only.
-- Partner and ship-to are separate UI elements (not the partner/location combo widget), because the grid shows the ship-to address
-- as a column of its own.
-- Field captions "Lieferposition" / "Shipment line" (element 572945) and "Lieferadresse" / "Delivery address" (element 1000298) via AD_Name_ID.
-- The customer return created from a pickup lists the pickup among its related documents (Return_InOut_ID zoom target).
-- Grid: partner, ship-to, product, qty, UOM, status, CT run date, CT tour type, organisation. No tab where clause, no default filter value.
-- Filters: status and partner (standard filter). Default sort: newest first (created descending); the status is filtered, not sorted.
-- Lookups: ship-to = active ship-to (or handover) locations of the partner (existing AD_Val_Rule 167 "C_BPartner_Loc Ship To");
-- original shipment line = lines of completed customer shipments of the partner (new AD_Val_Rule 540818).
-- Menu: folder 1000016 (Logistik), after menu 542377 "Connect-Transport wartende Ergebnisse" (5841970).
-- Window, tab and menu use the element of the key column (585770 "Rückholung"), as is usual for a table's own window.
--
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5842490 (file prefix)
--   AD_Val_Rule 540818; AD_Window 542207; AD_Tab 549673; AD_Menu 542378
--   AD_UI_Section 548144, 548145; AD_UI_Column 549937, 549938, 549939
--   AD_UI_ElementGroup 556082, 556083, 556084, 556085, 556086
--   AD_Field 789590 .. 789613; AD_UI_Element 657042 .. 657063 (one call each)
-- Reused: AD_Element 585770 (window / tab / menu) and the AD_Elements of the table columns.

-- ============================================================================
-- Lookup restrictions and filters
-- ============================================================================
INSERT INTO AD_Val_Rule (AD_Val_Rule_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, Name, Description, Type, Code, EntityType)
VALUES (540818 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-28 12:00:01', 'YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 12:00:01', 'YYYY-MM-DD HH24:MI:SS'), 100, 'M_InOutLine of completed customer shipments of C_BPartner',
        'Lines of completed (or closed) customer shipments of the business partner.', 'S',
        'M_InOutLine.M_InOut_ID IN (SELECT io.M_InOut_ID FROM M_InOut io WHERE io.C_BPartner_ID=@C_BPartner_ID/-1@ AND io.IsSOTrx=''Y'' AND io.MovementType=''C-'' AND io.DocStatus IN (''CO'',''CL''))',
        'de.metas.connecttransport')
;
UPDATE AD_Column SET AD_Val_Rule_ID = 540818, Updated = TO_TIMESTAMP('2026-12-28 12:00:02', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Column_ID = 594067
;
-- The customer return lists the pickup it was created from among its related documents
UPDATE AD_Column SET IsExcludeFromZoomTargets = 'N', Updated = TO_TIMESTAMP('2026-12-28 12:00:03', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Column_ID = 594073
;
UPDATE AD_Column SET AD_Val_Rule_ID = 167, Updated = TO_TIMESTAMP('2026-12-28 12:00:04', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Column_ID = 594066
;
UPDATE AD_Column SET IsSelectionColumn = 'Y', SelectionColumnSeqNo = 10, Updated = TO_TIMESTAMP('2026-12-28 12:00:05', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Column_ID = 594072
;
UPDATE AD_Column SET IsSelectionColumn = 'Y', SelectionColumnSeqNo = 20, Updated = TO_TIMESTAMP('2026-12-28 12:00:06', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Column_ID = 594065
;
-- ============================================================================
-- AD_Window 542207 (+ own-window pointer on M_ReturnPickup)
-- ============================================================================
INSERT INTO AD_Window (AD_Client_ID, AD_Element_ID, AD_Org_ID, AD_Window_ID, Created, CreatedBy, EntityType, IsActive, IsBetaFunctionality, IsDefault, IsEnableRemoteCacheInvalidation, IsOneInstanceOnly, IsSOTrx, Name, Processing, Updated, UpdatedBy, WindowType, WinHeight, WinWidth)
VALUES (0, 585770, 0, 542207 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 12:00:07', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'Y', 'N', 'N', 'N', 'N', 'Y', 'Rückholung', 'N', TO_TIMESTAMP('2026-12-28 12:00:08', 'YYYY-MM-DD HH24:MI:SS'), 100, 'M', 0, 0)
;
INSERT INTO AD_Window_Trl (AD_Language, AD_Window_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Window_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Window t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Window_ID = 542207
  AND NOT EXISTS (SELECT 1 FROM AD_Window_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Window_ID = t.AD_Window_ID)
;
/* DDL */ select update_window_translation_from_ad_element(585770)
;
DELETE FROM AD_Element_Link WHERE AD_Window_ID = 542207
;
/* DDL */ select AD_Element_Link_Create_Missing_Window(542207)
;
UPDATE AD_Table SET AD_Window_ID = 542207, Updated = TO_TIMESTAMP('2026-12-28 12:00:09', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Table_ID = 542668
;
-- ============================================================================
-- AD_Tab 549673
-- ============================================================================
INSERT INTO AD_Tab (AD_Client_ID, AD_Element_ID, AD_Org_ID, AD_Tab_ID, AD_Table_ID, AD_Window_ID, AllowQuickInput, Created, CreatedBy, EntityType, HasTree, ImportFields, InternalName, IsActive, IsAdvancedTab, IsCheckParentsChanged, IsGenericZoomTarget, IsGridModeOnly, IsInfoTab, IsInsertRecord, IsQueryOnLoad, IsReadOnly, IsRefreshAllOnActivate, IsRefreshViewOnChangeEvents, IsSearchActive, IsSearchCollapsed, IsSingleRow, IsSortTab, IsTranslationTab, MaxQueryRecords, Name, Processing, SeqNo, TabLevel, Parent_Column_ID, Updated, UpdatedBy)
VALUES (0, 585770, 0, 549673 /*From ID Server*/, 542668, 542207, 'N', TO_TIMESTAMP('2026-12-28 12:00:10', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'N', 'N', 'M_ReturnPickup', 'Y', 'N', 'Y', 'N', 'N', 'N', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'Y', 'N', 'N', 'N', 0, 'Rückholung', 'N', 10, 0, NULL, TO_TIMESTAMP('2026-12-28 12:00:11', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Tab_Trl (AD_Language, AD_Tab_ID, CommitWarning, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Tab_ID, t.CommitWarning, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Tab t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Tab_ID = 549673
  AND NOT EXISTS (SELECT 1 FROM AD_Tab_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Tab_ID = t.AD_Tab_ID)
;
/* DDL */ select update_tab_translation_from_ad_element(585770)
;
DELETE FROM AD_Element_Link WHERE AD_Tab_ID = 549673
;
/* DDL */ select AD_Element_Link_Create_Missing_Tab(549673)
;
-- ============================================================================
-- AD_Field (SortNo: created descending; status is a filter field without default value)
-- ============================================================================
-- Geschäftspartner
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594065, 789590 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:12', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'N', 'N', 'Geschäftspartner', TO_TIMESTAMP('2026-12-28 12:00:13', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789590
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(187)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789590
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789590)
;
-- Lieferadresse
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594066, 789591 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:14', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'N', 'N', 'Lieferadresse', TO_TIMESTAMP('2026-12-28 12:00:15', 'YYYY-MM-DD HH24:MI:SS'), 100, 1000298, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789591
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(1000298)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789591
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789591)
;
-- Lieferposition
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594067, 789592 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:16', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'N', 'N', 'Lieferposition', TO_TIMESTAMP('2026-12-28 12:00:17', 'YYYY-MM-DD HH24:MI:SS'), 100, 572945, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789592
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(572945)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789592
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789592)
;
-- Produkt
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594068, 789593 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:18', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'N', 'N', 'Produkt', TO_TIMESTAMP('2026-12-28 12:00:19', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789593
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(454)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789593
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789593)
;
-- Menge
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594069, 789594 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:20', 'YYYY-MM-DD HH24:MI:SS'), 100, 14, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'N', 'N', 'Menge', TO_TIMESTAMP('2026-12-28 12:00:21', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789594
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(526)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789594
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789594)
;
-- Maßeinheit
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594070, 789595 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:22', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Maßeinheit', TO_TIMESTAMP('2026-12-28 12:00:23', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789595
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(215)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789595
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789595)
;
-- Beschreibung
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594071, 789596 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:24', 'YYYY-MM-DD HH24:MI:SS'), 100, 1024, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'N', 'N', 'Beschreibung', TO_TIMESTAMP('2026-12-28 12:00:25', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789596
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(275)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789596
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789596)
;
-- Aktiv
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594060, 789597 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:26', 'YYYY-MM-DD HH24:MI:SS'), 100, 1, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'N', 'N', 'Aktiv', TO_TIMESTAMP('2026-12-28 12:00:27', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789597
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(348)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789597
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789597)
;
-- Rückholstatus
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594072, 789598 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:28', 'YYYY-MM-DD HH24:MI:SS'), 100, 1, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'Rückholstatus', TO_TIMESTAMP('2026-12-28 12:00:29', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, 'Y', 'E')
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789598
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585771)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789598
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789598)
;
-- Kundenrücklieferung
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594073, 789599 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:30', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'Y', 'N', 'Kundenrücklieferung', TO_TIMESTAMP('2026-12-28 12:00:31', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789599
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585772)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789599
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789599)
;
-- Sektion
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594059, 789600 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:32', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'N', 'N', 'Sektion', TO_TIMESTAMP('2026-12-28 12:00:33', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789600
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(113)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789600
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789600)
;
-- Mandant
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594058, 789601 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:34', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'Y', 'N', 'Mandant', TO_TIMESTAMP('2026-12-28 12:00:35', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789601
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(102)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789601
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789601)
;
-- CT-Stopp-Schlüssel
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594074, 789602 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:36', 'YYYY-MM-DD HH24:MI:SS'), 100, 48, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'Y', 'N', 'CT-Stopp-Schlüssel', TO_TIMESTAMP('2026-12-28 12:00:37', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789602
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585663)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789602
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789602)
;
-- CT-Laufdatum
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594075, 789603 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:38', 'YYYY-MM-DD HH24:MI:SS'), 100, 7, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'CT-Laufdatum', TO_TIMESTAMP('2026-12-28 12:00:39', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789603
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585664)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789603
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789603)
;
-- CT-Lieferdatum
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594076, 789604 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:40', 'YYYY-MM-DD HH24:MI:SS'), 100, 7, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'Y', 'N', 'CT-Lieferdatum', TO_TIMESTAMP('2026-12-28 12:00:41', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789604
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585665)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789604
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789604)
;
-- CT-Tourart
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594077, 789605 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:42', 'YYYY-MM-DD HH24:MI:SS'), 100, 1, 'de.metas.connecttransport', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'Y', 'N', 'CT-Tourart', TO_TIMESTAMP('2026-12-28 12:00:43', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789605
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585666)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789605
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789605)
;
-- CT-Versand
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594078, 789606 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:44', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'Y', 'N', 'CT-Versand', TO_TIMESTAMP('2026-12-28 12:00:45', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789606
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585684)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789606
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789606)
;
-- CT endgültig gesendet
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594079, 789607 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:46', 'YYYY-MM-DD HH24:MI:SS'), 100, 1, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'Y', 'N', 'CT endgültig gesendet', TO_TIMESTAMP('2026-12-28 12:00:47', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789607
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585668)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789607
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789607)
;
-- CT-Ergebniscode
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594080, 789608 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:48', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'Y', 'N', 'CT-Ergebniscode', TO_TIMESTAMP('2026-12-28 12:00:49', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789608
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585754)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789608
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789608)
;
-- CT-Ergebniszeitpunkt
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594081, 789609 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:50', 'YYYY-MM-DD HH24:MI:SS'), 100, 29, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'Y', 'N', 'CT-Ergebniszeitpunkt', TO_TIMESTAMP('2026-12-28 12:00:51', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789609
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585755)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789609
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789609)
;
-- CT-Letztes Ereignis
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594082, 789610 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:52', 'YYYY-MM-DD HH24:MI:SS'), 100, 29, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'Y', 'N', 'CT-Letztes Ereignis', TO_TIMESTAMP('2026-12-28 12:00:53', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789610
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585756)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789610
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789610)
;
-- CT-Rückkehr aus Lauf
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594083, 789611 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:54', 'YYYY-MM-DD HH24:MI:SS'), 100, 7, 'de.metas.connecttransport', 'Y', 'Y', 'N', 'N', 'N', 'N', 'Y', 'N', 'CT-Rückkehr aus Lauf', TO_TIMESTAMP('2026-12-28 12:00:55', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789611
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585719)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789611
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789611)
;
-- Rückholung
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594057, 789612 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:56', 'YYYY-MM-DD HH24:MI:SS'), 100, 10, 'de.metas.connecttransport', 'Y', 'N', 'N', 'N', 'N', 'N', 'Y', 'N', 'Rückholung', TO_TIMESTAMP('2026-12-28 12:00:57', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, 0, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789612
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585770)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789612
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789612)
;
-- Erstellt
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy, DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Name, Updated, UpdatedBy, AD_Name_ID, SortNo, IsFilterField, FilterOperator)
VALUES (0, 594061, 789613 /*From ID Server*/, 0, 549673, TO_TIMESTAMP('2026-12-28 12:00:58', 'YYYY-MM-DD HH24:MI:SS'), 100, 29, 'de.metas.connecttransport', 'Y', 'N', 'N', 'N', 'N', 'N', 'Y', 'N', 'Erstellt', TO_TIMESTAMP('2026-12-28 12:00:59', 'YYYY-MM-DD HH24:MI:SS'), 100, NULL, -1, NULL, NULL)
;
INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789613
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(245)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789613
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(789613)
;
-- ============================================================================
-- Layout: section "Rückholung" (left: entry; right: flags, status, organisation) and section "Connect-Transport"
-- ============================================================================
INSERT INTO AD_UI_Section (AD_Client_ID, AD_Org_ID, AD_Tab_ID, AD_UI_Section_ID, Created, CreatedBy, IsActive, Name, SeqNo, Updated, UpdatedBy, Value)
VALUES (0, 0, 549673, 548144 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 12:01:00', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'Rückholung', 10, TO_TIMESTAMP('2026-12-28 12:01:01', 'YYYY-MM-DD HH24:MI:SS'), 100, 'main')
;
INSERT INTO AD_UI_Section_Trl (AD_Language, AD_UI_Section_ID, Description, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_UI_Section_ID, t.Description, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_UI_Section t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_UI_Section_ID = 548144
  AND NOT EXISTS (SELECT 1 FROM AD_UI_Section_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_UI_Section_ID = t.AD_UI_Section_ID)
;
UPDATE AD_UI_Section_Trl SET Name = 'Return pickup', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 12:01:02', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_UI_Section_ID = 548144 AND AD_Language = 'en_US'
;
UPDATE AD_UI_Section_Trl SET Name = 'Enlèvement retour', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 12:01:03', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_UI_Section_ID = 548144 AND AD_Language = 'fr_CH'
;
UPDATE AD_UI_Section_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 12:01:04', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_UI_Section_ID = 548144 AND AD_Language IN ('de_DE', 'de_CH')
;
INSERT INTO AD_UI_Section (AD_Client_ID, AD_Org_ID, AD_Tab_ID, AD_UI_Section_ID, Created, CreatedBy, IsActive, Name, SeqNo, Updated, UpdatedBy, Value)
VALUES (0, 0, 549673, 548145 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 12:01:05', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'Connect-Transport', 20, TO_TIMESTAMP('2026-12-28 12:01:06', 'YYYY-MM-DD HH24:MI:SS'), 100, 'connect-transport')
;
INSERT INTO AD_UI_Section_Trl (AD_Language, AD_UI_Section_ID, Description, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_UI_Section_ID, t.Description, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_UI_Section t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_UI_Section_ID = 548145
  AND NOT EXISTS (SELECT 1 FROM AD_UI_Section_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_UI_Section_ID = t.AD_UI_Section_ID)
;
UPDATE AD_UI_Section_Trl SET Name = 'Connect-Transport', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 12:01:07', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_UI_Section_ID = 548145 AND AD_Language = 'en_US'
;
UPDATE AD_UI_Section_Trl SET Name = 'Connect-Transport', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 12:01:08', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_UI_Section_ID = 548145 AND AD_Language = 'fr_CH'
;
UPDATE AD_UI_Section_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-28 12:01:09', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_UI_Section_ID = 548145 AND AD_Language IN ('de_DE', 'de_CH')
;
INSERT INTO AD_UI_Column (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_Section_ID, Created, CreatedBy, IsActive, SeqNo, Updated, UpdatedBy)
VALUES (0, 0, 549937 /*From ID Server*/, 548144, TO_TIMESTAMP('2026-12-28 12:01:10', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 10, TO_TIMESTAMP('2026-12-28 12:01:11', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Column (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_Section_ID, Created, CreatedBy, IsActive, SeqNo, Updated, UpdatedBy)
VALUES (0, 0, 549938 /*From ID Server*/, 548144, TO_TIMESTAMP('2026-12-28 12:01:12', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 20, TO_TIMESTAMP('2026-12-28 12:01:13', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Column (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_Section_ID, Created, CreatedBy, IsActive, SeqNo, Updated, UpdatedBy)
VALUES (0, 0, 549939 /*From ID Server*/, 548145, TO_TIMESTAMP('2026-12-28 12:01:14', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 10, TO_TIMESTAMP('2026-12-28 12:01:15', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_ElementGroup (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_ElementGroup_ID, Created, CreatedBy, IsActive, Name, SeqNo, UIStyle, Updated, UpdatedBy)
VALUES (0, 0, 549937, 556082 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 12:01:16', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'default', 10, 'primary', TO_TIMESTAMP('2026-12-28 12:01:17', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_ElementGroup (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_ElementGroup_ID, Created, CreatedBy, IsActive, Name, SeqNo, UIStyle, Updated, UpdatedBy)
VALUES (0, 0, 549938, 556083 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 12:01:18', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'flags', 10, NULL, TO_TIMESTAMP('2026-12-28 12:01:19', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_ElementGroup (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_ElementGroup_ID, Created, CreatedBy, IsActive, Name, SeqNo, UIStyle, Updated, UpdatedBy)
VALUES (0, 0, 549938, 556084 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 12:01:20', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'status', 20, NULL, TO_TIMESTAMP('2026-12-28 12:01:21', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_ElementGroup (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_ElementGroup_ID, Created, CreatedBy, IsActive, Name, SeqNo, UIStyle, Updated, UpdatedBy)
VALUES (0, 0, 549938, 556085 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 12:01:22', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'org', 30, NULL, TO_TIMESTAMP('2026-12-28 12:01:23', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_ElementGroup (AD_Client_ID, AD_Org_ID, AD_UI_Column_ID, AD_UI_ElementGroup_ID, Created, CreatedBy, IsActive, Name, SeqNo, UIStyle, Updated, UpdatedBy)
VALUES (0, 0, 549939, 556086 /*From ID Server*/, TO_TIMESTAMP('2026-12-28 12:01:24', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'connect-transport', 10, NULL, TO_TIMESTAMP('2026-12-28 12:01:25', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789590, 0, 549673, 556082, 657042 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:26', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Geschäftspartner', 10, 10, 0, TO_TIMESTAMP('2026-12-28 12:01:27', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789591, 0, 549673, 556082, 657043 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:28', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Lieferadresse', 20, 20, 0, TO_TIMESTAMP('2026-12-28 12:01:29', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789592, 0, 549673, 556082, 657044 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:30', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'Lieferposition', 30, 0, 0, TO_TIMESTAMP('2026-12-28 12:01:31', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789593, 0, 549673, 556082, 657045 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:32', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Produkt', 40, 30, 0, TO_TIMESTAMP('2026-12-28 12:01:33', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789594, 0, 549673, 556082, 657046 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:34', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Menge', 50, 40, 0, TO_TIMESTAMP('2026-12-28 12:01:35', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789595, 0, 549673, 556082, 657047 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:36', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Maßeinheit', 60, 50, 0, TO_TIMESTAMP('2026-12-28 12:01:37', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789596, 0, 549673, 556082, 657048 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:38', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'Beschreibung', 70, 0, 0, TO_TIMESTAMP('2026-12-28 12:01:39', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789597, 0, 549673, 556083, 657049 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:40', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'Aktiv', 10, 0, 0, TO_TIMESTAMP('2026-12-28 12:01:41', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789598, 0, 549673, 556084, 657050 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:42', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Rückholstatus', 10, 60, 0, TO_TIMESTAMP('2026-12-28 12:01:43', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789599, 0, 549673, 556084, 657051 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:44', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'Kundenrücklieferung', 20, 0, 0, TO_TIMESTAMP('2026-12-28 12:01:45', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789600, 0, 549673, 556085, 657052 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:46', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'Sektion', 10, 90, 0, TO_TIMESTAMP('2026-12-28 12:01:47', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789601, 0, 549673, 556085, 657053 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:48', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'Mandant', 20, 0, 0, TO_TIMESTAMP('2026-12-28 12:01:49', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789602, 0, 549673, 556086, 657054 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:50', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'CT-Stopp-Schlüssel', 10, 0, 0, TO_TIMESTAMP('2026-12-28 12:01:51', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789603, 0, 549673, 556086, 657055 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:52', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'CT-Laufdatum', 20, 70, 0, TO_TIMESTAMP('2026-12-28 12:01:53', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789604, 0, 549673, 556086, 657056 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:54', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'CT-Lieferdatum', 30, 0, 0, TO_TIMESTAMP('2026-12-28 12:01:55', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789605, 0, 549673, 556086, 657057 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:56', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N', 'CT-Tourart', 40, 80, 0, TO_TIMESTAMP('2026-12-28 12:01:57', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789606, 0, 549673, 556086, 657058 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:01:58', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'CT-Versand', 50, 0, 0, TO_TIMESTAMP('2026-12-28 12:01:59', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789607, 0, 549673, 556086, 657059 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:02:00', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'CT endgültig gesendet', 60, 0, 0, TO_TIMESTAMP('2026-12-28 12:02:01', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789608, 0, 549673, 556086, 657060 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:02:02', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'CT-Ergebniscode', 70, 0, 0, TO_TIMESTAMP('2026-12-28 12:02:03', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789609, 0, 549673, 556086, 657061 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:02:04', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'CT-Ergebniszeitpunkt', 80, 0, 0, TO_TIMESTAMP('2026-12-28 12:02:05', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789610, 0, 549673, 556086, 657062 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:02:06', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'CT-Letztes Ereignis', 90, 0, 0, TO_TIMESTAMP('2026-12-28 12:02:07', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789611, 0, 549673, 556086, 657063 /*From ID Server*/, 'F', TO_TIMESTAMP('2026-12-28 12:02:08', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'N', 'N', 'CT-Rückkehr aus Lauf', 100, 0, 0, TO_TIMESTAMP('2026-12-28 12:02:09', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
-- ============================================================================
-- AD_Menu + tree placement (folder 1000016 Logistik, after 542377)
-- ============================================================================
INSERT INTO AD_Menu (Action, AD_Client_ID, AD_Element_ID, AD_Menu_ID, AD_Org_ID, AD_Window_ID, Created, CreatedBy, EntityType, InternalName, IsActive, IsCreateNew, IsReadOnly, IsSOTrx, IsSummary, Name, Updated, UpdatedBy)
VALUES ('W', 0, 585770, 542378 /*From ID Server*/, 0, 542207, TO_TIMESTAMP('2026-12-28 12:02:10', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.connecttransport', 'M_ReturnPickup', 'Y', 'N', 'N', 'Y', 'N', 'Rückholung', TO_TIMESTAMP('2026-12-28 12:02:11', 'YYYY-MM-DD HH24:MI:SS'), 100)
;
INSERT INTO AD_Menu_Trl (AD_Language, AD_Menu_ID, Description, Name, WEBUI_NameBrowse, WEBUI_NameNew, WEBUI_NameNewBreadcrumb, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Menu_ID, t.Description, t.Name, t.WEBUI_NameBrowse, t.WEBUI_NameNew, t.WEBUI_NameNewBreadcrumb, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Menu t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Menu_ID = 542378
  AND NOT EXISTS (SELECT 1 FROM AD_Menu_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Menu_ID = t.AD_Menu_ID)
;
INSERT INTO AD_TreeNodeMM (AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Tree_ID, Node_ID, Parent_ID, SeqNo)
SELECT t.AD_Client_ID, 0, 'Y', TO_TIMESTAMP('2026-12-28 12:02:12', 'YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-28 12:02:13', 'YYYY-MM-DD HH24:MI:SS'), 100, t.AD_Tree_ID, 542378, 1000016,
       COALESCE((SELECT e.SeqNo + 1 FROM AD_TreeNodeMM e WHERE e.AD_Tree_ID = t.AD_Tree_ID AND e.Node_ID = 542377), 41)
FROM AD_Tree t
WHERE t.AD_Client_ID = 0 AND t.IsActive = 'Y' AND t.IsAllNodes = 'Y' AND t.AD_Table_ID = 116
  AND NOT EXISTS (SELECT * FROM AD_TreeNodeMM e WHERE e.AD_Tree_ID = t.AD_Tree_ID AND Node_ID = 542378)
;
/* DDL */ select update_menu_translation_from_ad_element(585770)
;
