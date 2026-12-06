-- Connect-Transport (CT): show the CT fields on the shipment planning window (541632), sales order (143), business partner (123) incl. its location tab,
-- warehouse (139) incl. the new tab "Connect-Transport time windows", shipper (142) and the tour window (540331). Placement only: all columns exist (migrations 5838670 ff.).
-- Layout: new element group "connecttransport" (read-only, left column) on the planning tab, one new group on the shipper tab; single fields are appended to an existing group.
-- EntityType: fields of CT columns on core tables stay 'D' (their columns are 'D', see 5838740); the new warehouse tab, its fields and its element use 'de.metas.connecttransport' (the table's EntityType).
-- No customer override window exists for 541632/143/123/139/142/540331. Related documents (sales order -> shipment planning) already work via the auto-discovered FK M_Delivery_Planning.C_Order_ID (view ad_table_related_windows_v), so no AD_RelationType is added.
-- IDs allocated from idserver.metas.de (central ID server), one call per ID:
--   AD_MigrationScript 5838820 (file prefix)
--   AD_Element 585712
--   AD_Tab 549668
--   AD_UI_Section 548140
--   AD_UI_Column 549931
--   AD_UI_ElementGroup 556072, 556073, 556074
--   AD_Field 789486, 789487, 789488, 789489, 789490, 789491, 789492, 789493, 789494, 789495, 789496, 789497, 789498, 789499, 789500, 789501, 789502, 789503, 789504, 789505, 789506, 789507, 789508, 789509, 789510, 789511, 789512, 789513, 789514, 789515, 789516, 789517, 789518
--   AD_UI_Element 656942, 656943, 656944, 656945, 656946, 656947, 656948, 656949, 656950, 656951, 656952, 656953, 656954, 656955, 656956, 656957, 656958, 656959, 656960, 656961, 656962, 656963, 656964, 656965, 656966, 656967, 656968, 656969, 656970, 656971, 656972, 656973, 656974

-- 1. AD_Element for the new tab name (+ translations)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, ColumnName, Name, PrintName, Description, EntityType)
VALUES (585712 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:02','YYYY-MM-DD HH24:MI:SS'), 100, NULL, 'Connect-Transport Zeitfenster', 'Connect-Transport Zeitfenster', 'Zeitfenster der Anlieferung je Tour am Lager für Connect-Transport.', 'de.metas.connecttransport');
INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Element_ID = 585712
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID);
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Connect-Transport time windows', PrintName = 'Connect-Transport time windows', Description = 'Delivery time windows per tour at the warehouse, for Connect-Transport.', Updated = TO_TIMESTAMP('2026-12-07 10:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language = 'en_US' AND AD_Element_ID = 585712;
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-07 10:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID = 585712;

-- 2. AD_Tab "Connect-Transport time windows" on the warehouse window (139), child of the warehouse tab, bound to its parent via CT_DepotTimeWindow.M_Warehouse_ID
INSERT INTO AD_Tab (AD_Tab_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                    Name, Description, AD_Table_ID, AD_Window_ID, SeqNo, TabLevel, IsSingleRow, IsInfoTab, IsTranslationTab, IsReadOnly,
                    HasTree, Processing, ImportFields, IsSortTab, EntityType, IsInsertRecord, IsAdvancedTab, Parent_Column_ID,
                    IsRefreshAllOnActivate, IsSearchActive, IsSearchCollapsed, IsQueryOnLoad, IsGridModeOnly, IsGenericZoomTarget,
                    IsCheckParentsChanged, MaxQueryRecords, InternalName, AD_Element_ID, AllowQuickInput, IsRefreshViewOnChangeEvents, IsAutoDetectDefaultDateFilter)
SELECT 549668 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:05','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:06','YYYY-MM-DD HH24:MI:SS'), 100,
       'Connect-Transport Zeitfenster', 'Zeitfenster der Anlieferung je Tour am Lager für Connect-Transport.', tb.AD_Table_ID, 139, 80, 1, 'Y', 'N', 'N', 'N',
       'N', 'N', 'N', 'N', 'de.metas.connecttransport', 'Y', 'N', pc.AD_Column_ID,
       'N', 'Y', 'Y', 'Y', 'N', 'N',
       'Y', 0, 'CTDepotTimeWindow', 585712, 'N', 'N', 'Y'
FROM AD_Table tb JOIN AD_Column pc ON pc.AD_Table_ID = tb.AD_Table_ID AND pc.ColumnName = 'M_Warehouse_ID'
WHERE tb.TableName = 'CT_DepotTimeWindow';
INSERT INTO AD_Tab_Trl (AD_Tab_ID, AD_Language, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, Name, Description, IsTranslated)
SELECT t.AD_Tab_ID, l.AD_Language, t.AD_Client_ID, t.AD_Org_ID, 'Y', t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, t.Name, t.Description, 'N'
FROM AD_Language l, AD_Tab t
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND t.AD_Tab_ID = 549668
  AND NOT EXISTS (SELECT 1 FROM AD_Tab_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Tab_ID = t.AD_Tab_ID);

-- 3. AD_Field (label/description/help copied from the column's AD_Element)
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789486 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:07','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:08','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 546674, c.AD_Column_ID, 'Y', 'Y', 10, 381, NULL, 'D',
       'Y', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Delivery_Planning' AND c.ColumnName = 'CT_StopKey';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789487 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:09','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:10','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 546674, c.AD_Column_ID, 'Y', 'N', 20, 0, NULL, 'D',
       'Y', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Delivery_Planning' AND c.ColumnName = 'CT_RunDate';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789488 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:11','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:12','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 546674, c.AD_Column_ID, 'Y', 'N', 30, 0, NULL, 'D',
       'Y', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Delivery_Planning' AND c.ColumnName = 'CT_DeliveryDate';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789489 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:13','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:14','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 546674, c.AD_Column_ID, 'Y', 'N', 40, 0, NULL, 'D',
       'Y', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Delivery_Planning' AND c.ColumnName = 'CT_TourType';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789490 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:15','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:16','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 546674, c.AD_Column_ID, 'Y', 'Y', 50, 382, NULL, 'D',
       'Y', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Delivery_Planning' AND c.ColumnName = 'CT_Tour_ID';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789491 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:17','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:18','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 546674, c.AD_Column_ID, 'Y', 'N', 60, 0, NULL, 'D',
       'Y', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Delivery_Planning' AND c.ColumnName = 'CT_StopSeqNo';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789492 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:19','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:20','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 546674, c.AD_Column_ID, 'Y', 'N', 70, 0, NULL, 'D',
       'Y', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Delivery_Planning' AND c.ColumnName = 'CT_ETA_Arrived';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789493 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:21','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:22','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 546674, c.AD_Column_ID, 'Y', 'N', 80, 0, NULL, 'D',
       'Y', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Delivery_Planning' AND c.ColumnName = 'CT_ETA_Done';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789494 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:23','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:24','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 546674, c.AD_Column_ID, 'Y', 'Y', 90, 383, NULL, 'D',
       'Y', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Delivery_Planning' AND c.ColumnName = 'CT_Status';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789495 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:25','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:26','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 546674, c.AD_Column_ID, 'Y', 'N', 100, 0, NULL, 'D',
       'Y', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Delivery_Planning' AND c.ColumnName = 'CT_ResultCode';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789496 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:27','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:28','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 546674, c.AD_Column_ID, 'Y', 'N', 110, 0, NULL, 'D',
       'Y', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Delivery_Planning' AND c.ColumnName = 'CT_ResultAt';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789497 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:29','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:30','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 546674, c.AD_Column_ID, 'Y', 'N', 120, 0, NULL, 'D',
       'Y', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Delivery_Planning' AND c.ColumnName = 'CT_ResultText';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789498 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:31','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:32','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 546674, c.AD_Column_ID, 'Y', 'N', 130, 0, NULL, 'D',
       'Y', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Delivery_Planning' AND c.ColumnName = 'IsCT_FinalSent';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789499 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:33','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:34','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 546674, c.AD_Column_ID, 'Y', 'N', 140, 0, NULL, 'D',
       'Y', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Delivery_Planning' AND c.ColumnName = 'CT_SentAt';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789500 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:35','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:36','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 186, c.AD_Column_ID, 'Y', 'N', 185, 0, NULL, 'D',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'C_Order' AND c.ColumnName = 'CT_TourType';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789501 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:37','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:38','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 220, c.AD_Column_ID, 'Y', 'N', 130, 0, NULL, 'D',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'C_BPartner' AND c.ColumnName = 'IsCT_PriceInItemText';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789502 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:39','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:40','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 222, c.AD_Column_ID, 'Y', 'N', 132, 0, NULL, 'D',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'C_BPartner_Location' AND c.ColumnName = 'CT_TourType';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789503 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:41','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:42','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 222, c.AD_Column_ID, 'Y', 'N', 134, 0, NULL, 'D',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'C_BPartner_Location' AND c.ColumnName = 'IsCT_ReifenexpressAllowed';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789504 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:43','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:44','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 222, c.AD_Column_ID, 'Y', 'N', 136, 0, NULL, 'D',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'C_BPartner_Location' AND c.ColumnName = 'CT_DriverNote';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789505 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:45','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:46','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 177, c.AD_Column_ID, 'Y', 'N', 70, 0, NULL, 'D',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Warehouse' AND c.ColumnName = 'CT_PlaceId';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789506 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:47','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:48','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 185, c.AD_Column_ID, 'Y', 'N', 10, 0, NULL, 'D',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Shipper' AND c.ColumnName = 'IsCT_Enabled';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789507 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:49','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:50','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 185, c.AD_Column_ID, 'Y', 'N', 20, 0, NULL, 'D',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Shipper' AND c.ColumnName = 'CT_CutOffTime';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789508 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:51','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:52','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 185, c.AD_Column_ID, 'Y', 'N', 30, 0, NULL, 'D',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Shipper' AND c.ColumnName = 'CT_SendStartTime';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789509 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:53','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:54','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 185, c.AD_Column_ID, 'Y', 'N', 40, 0, NULL, 'D',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Shipper' AND c.ColumnName = 'CT_FinalSendDelayMin';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789510 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:55','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:56','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 185, c.AD_Column_ID, 'Y', 'N', 50, 0, NULL, 'D',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Shipper' AND c.ColumnName = 'CT_FinalSendRetryMin';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789511 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:57','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:00:58','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 185, c.AD_Column_ID, 'Y', 'N', 60, 0, NULL, 'D',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Shipper' AND c.ColumnName = 'CT_FinalSendDeadlineMin';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789512 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:00:59','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:01:00','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 185, c.AD_Column_ID, 'Y', 'N', 70, 0, NULL, 'D',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Shipper' AND c.ColumnName = 'CT_DeliveryAgreementText';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789513 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:01:01','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:01:02','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 540796, c.AD_Column_ID, 'Y', 'N', 20, 0, NULL, 'D',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'M_Tour' AND c.ColumnName = 'CT_TourType';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789514 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:01:03','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:01:04','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 549668, c.AD_Column_ID, 'Y', 'Y', 10, 10, 1, 'de.metas.connecttransport',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'CT_DepotTimeWindow' AND c.ColumnName = 'M_Tour_ID';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789515 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:01:05','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:01:06','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 549668, c.AD_Column_ID, 'Y', 'Y', 20, 20, NULL, 'de.metas.connecttransport',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'CT_DepotTimeWindow' AND c.ColumnName = 'CT_TimeEarliest';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789516 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:01:07','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:01:08','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 549668, c.AD_Column_ID, 'Y', 'Y', 30, 30, NULL, 'de.metas.connecttransport',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'CT_DepotTimeWindow' AND c.ColumnName = 'CT_TimeLatest';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789517 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:01:09','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:01:10','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 549668, c.AD_Column_ID, 'Y', 'Y', 40, 40, NULL, 'de.metas.connecttransport',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'CT_DepotTimeWindow' AND c.ColumnName = 'IsActive';
INSERT INTO AD_Field (AD_Field_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                      Name, Description, Help, AD_Tab_ID, AD_Column_ID, IsDisplayed, IsDisplayedGrid, SeqNo, SeqNoGrid, SortNo, EntityType,
                      IsReadOnly, IsSameLine, IsHeading, IsFieldOnly, IsEncrypted, SpanX, SpanY, IsHideGridColumnIfEmpty, IsOverrideFilterDefaultValue)
SELECT 789518 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:01:11','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:01:12','YYYY-MM-DD HH24:MI:SS'), 100,
       e.Name, e.Description, e.Help, 549668, c.AD_Column_ID, 'Y', 'N', 50, 0, NULL, 'de.metas.connecttransport',
       'N', 'N', 'N', 'N', 'N', 1, 1, 'N', 'N'
FROM AD_Column c JOIN AD_Table t ON t.AD_Table_ID = c.AD_Table_ID JOIN AD_Element e ON e.AD_Element_ID = c.AD_Element_ID
WHERE t.TableName = 'CT_DepotTimeWindow' AND c.ColumnName = 'AD_Org_ID';

INSERT INTO AD_Field_Trl (AD_Field_ID, AD_Language, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, Name, Description, Help, IsTranslated)
SELECT f.AD_Field_ID, l.AD_Language, f.AD_Client_ID, f.AD_Org_ID, 'Y', f.Created, f.CreatedBy, f.Updated, f.UpdatedBy, f.Name, f.Description, f.Help, 'N'
FROM AD_Language l, AD_Field f
WHERE l.IsActive = 'Y' AND l.IsSystemLanguage = 'Y' AND f.AD_Field_ID IN (789486, 789487, 789488, 789489, 789490, 789491, 789492, 789493, 789494, 789495, 789496, 789497, 789498, 789499, 789500, 789501, 789502, 789503, 789504, 789505, 789506, 789507, 789508, 789509, 789510, 789511, 789512, 789513, 789514, 789515, 789516, 789517, 789518)
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = f.AD_Field_ID);
-- CT fields: translations from the (CT-only) AD_Element of the column; the function takes the AD_Element_ID
SELECT update_FieldTranslation_From_AD_Name_Element(x.AD_Element_ID)
FROM (SELECT DISTINCT c.AD_Element_ID FROM AD_Field f JOIN AD_Column c ON c.AD_Column_ID = f.AD_Column_ID
      WHERE f.AD_Field_ID IN (789486, 789487, 789488, 789489, 789490, 789491, 789492, 789493, 789494, 789495, 789496, 789497, 789498, 789499, 789500, 789501, 789502, 789503, 789504, 789505, 789506, 789507, 789508, 789509, 789510, 789511, 789512, 789513, 789514, 789515, 789516, 789517, 789518) AND (c.ColumnName LIKE 'CT\_%' OR c.ColumnName LIKE 'IsCT\_%')) AS x;
-- standard fields (Tour, Active, Organisation) on the new tab: copy the translations of the same standard fields on existing tabs (186 Tour, EDI tab 549287 Active/Organisation)
UPDATE AD_Field_Trl t SET Name = s.Name, Description = s.Description, Help = s.Help, IsTranslated = s.IsTranslated, Updated = TO_TIMESTAMP('2026-12-07 10:01:13','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
FROM AD_Field_Trl s
WHERE s.AD_Field_ID = 593493 AND s.AD_Language = t.AD_Language AND t.AD_Field_ID = 789514;
UPDATE AD_Field_Trl t SET Name = s.Name, Description = s.Description, Help = s.Help, IsTranslated = s.IsTranslated, Updated = TO_TIMESTAMP('2026-12-07 10:01:14','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
FROM AD_Field_Trl s
WHERE s.AD_Field_ID = 780676 AND s.AD_Language = t.AD_Language AND t.AD_Field_ID = 789517;
UPDATE AD_Field_Trl t SET Name = s.Name, Description = s.Description, Help = s.Help, IsTranslated = s.IsTranslated, Updated = TO_TIMESTAMP('2026-12-07 10:01:15','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
FROM AD_Field_Trl s
WHERE s.AD_Field_ID = 780677 AND s.AD_Language = t.AD_Language AND t.AD_Field_ID = 789518;
DELETE FROM AD_Element_Link WHERE AD_Field_ID IN (789486, 789487, 789488, 789489, 789490, 789491, 789492, 789493, 789494, 789495, 789496, 789497, 789498, 789499, 789500, 789501, 789502, 789503, 789504, 789505, 789506, 789507, 789508, 789509, 789510, 789511, 789512, 789513, 789514, 789515, 789516, 789517, 789518);
SELECT AD_Element_Link_Create_Missing_Field(f.AD_Field_ID) FROM AD_Field f WHERE f.AD_Field_ID IN (789486, 789487, 789488, 789489, 789490, 789491, 789492, 789493, 789494, 789495, 789496, 789497, 789498, 789499, 789500, 789501, 789502, 789503, 789504, 789505, 789506, 789507, 789508, 789509, 789510, 789511, 789512, 789513, 789514, 789515, 789516, 789517, 789518);

-- 4. UI layout
-- 4a. new tab: one section, one column, ONE element group (detail tab)
INSERT INTO AD_UI_Section (AD_UI_Section_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_Tab_ID, SeqNo, Value, Name)
VALUES (548140 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:01:16','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:01:17','YYYY-MM-DD HH24:MI:SS'), 100, 549668, 10, 'main', 'default');
INSERT INTO AD_UI_Column (AD_UI_Column_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_UI_Section_ID, SeqNo)
VALUES (549931 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:01:18','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:01:19','YYYY-MM-DD HH24:MI:SS'), 100, 548140, 10);
INSERT INTO AD_UI_ElementGroup (AD_UI_ElementGroup_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_UI_Column_ID, SeqNo, UIStyle, Name)
VALUES (556072 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:01:20','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:01:21','YYYY-MM-DD HH24:MI:SS'), 100, 549931, 10, 'primary', 'default');
-- 4b. planning tab 546674: new read-only group "connecttransport" in the left column (546454), after the Receipt/Shipment group (SeqNo 30)
INSERT INTO AD_UI_ElementGroup (AD_UI_ElementGroup_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_UI_Column_ID, SeqNo, UIStyle, Name)
VALUES (556073 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:01:22','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:01:23','YYYY-MM-DD HH24:MI:SS'), 100, 546454, 40, NULL, 'connecttransport');
-- 4c. shipper tab 185: new group "connecttransport" in the left column (540578), after the tracking group (SeqNo 20)
INSERT INTO AD_UI_ElementGroup (AD_UI_ElementGroup_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy, AD_UI_Column_ID, SeqNo, UIStyle, Name)
VALUES (556074 /*From ID Server*/, 0, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:01:24','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-07 10:01:25','YYYY-MM-DD HH24:MI:SS'), 100, 540578, 30, NULL, 'connecttransport');
-- 4d. AD_UI_Element for every new field (grid: planning StopKey/Tour/Status and the time-window tab; Organisation of the new tab form only)
INSERT INTO AD_UI_Element (AD_UI_Element_ID, AD_Client_ID, AD_Org_ID, IsActive, Created, CreatedBy, Updated, UpdatedBy,
                           AD_Tab_ID, AD_Field_ID, AD_UI_ElementGroup_ID, AD_UI_ElementType, Name,
                           IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, SeqNo, SeqNoGrid, SeqNo_SideList,
                           IsAllowFiltering, IsMultiLine)
SELECT x.AD_UI_Element_ID, 0, 0, 'Y', x.Ts, 100, x.Ts, 100, f.AD_Tab_ID, f.AD_Field_ID, x.AD_UI_ElementGroup_ID, 'F', f.Name,
       'N', 'Y', CASE WHEN x.SeqNoGrid > 0 THEN 'Y' ELSE 'N' END, 'N', x.SeqNo, x.SeqNoGrid, 0, 'N', x.IsMultiLine
FROM (VALUES
  (656942 /*From ID Server*/, 789486, 556073, 10, 381, 'N', TO_TIMESTAMP('2026-12-07 10:01:26','YYYY-MM-DD HH24:MI:SS')),
  (656943 /*From ID Server*/, 789487, 556073, 20, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:27','YYYY-MM-DD HH24:MI:SS')),
  (656944 /*From ID Server*/, 789488, 556073, 30, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:28','YYYY-MM-DD HH24:MI:SS')),
  (656945 /*From ID Server*/, 789489, 556073, 40, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:29','YYYY-MM-DD HH24:MI:SS')),
  (656946 /*From ID Server*/, 789490, 556073, 50, 382, 'N', TO_TIMESTAMP('2026-12-07 10:01:30','YYYY-MM-DD HH24:MI:SS')),
  (656947 /*From ID Server*/, 789491, 556073, 60, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:31','YYYY-MM-DD HH24:MI:SS')),
  (656948 /*From ID Server*/, 789492, 556073, 70, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:32','YYYY-MM-DD HH24:MI:SS')),
  (656949 /*From ID Server*/, 789493, 556073, 80, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:33','YYYY-MM-DD HH24:MI:SS')),
  (656950 /*From ID Server*/, 789494, 556073, 90, 383, 'N', TO_TIMESTAMP('2026-12-07 10:01:34','YYYY-MM-DD HH24:MI:SS')),
  (656951 /*From ID Server*/, 789495, 556073, 100, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:35','YYYY-MM-DD HH24:MI:SS')),
  (656952 /*From ID Server*/, 789496, 556073, 110, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:36','YYYY-MM-DD HH24:MI:SS')),
  (656953 /*From ID Server*/, 789497, 556073, 120, 0, 'Y', TO_TIMESTAMP('2026-12-07 10:01:37','YYYY-MM-DD HH24:MI:SS')),
  (656954 /*From ID Server*/, 789498, 556073, 130, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:38','YYYY-MM-DD HH24:MI:SS')),
  (656955 /*From ID Server*/, 789499, 556073, 140, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:39','YYYY-MM-DD HH24:MI:SS')),
  (656956 /*From ID Server*/, 789500, 540005, 185, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:40','YYYY-MM-DD HH24:MI:SS')),
  (656957 /*From ID Server*/, 789501, 1000011, 130, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:41','YYYY-MM-DD HH24:MI:SS')),
  (656958 /*From ID Server*/, 789502, 1000034, 132, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:42','YYYY-MM-DD HH24:MI:SS')),
  (656959 /*From ID Server*/, 789503, 1000034, 134, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:43','YYYY-MM-DD HH24:MI:SS')),
  (656960 /*From ID Server*/, 789504, 1000034, 136, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:44','YYYY-MM-DD HH24:MI:SS')),
  (656961 /*From ID Server*/, 789505, 540173, 70, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:45','YYYY-MM-DD HH24:MI:SS')),
  (656962 /*From ID Server*/, 789506, 556074, 10, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:46','YYYY-MM-DD HH24:MI:SS')),
  (656963 /*From ID Server*/, 789507, 556074, 20, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:47','YYYY-MM-DD HH24:MI:SS')),
  (656964 /*From ID Server*/, 789508, 556074, 30, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:48','YYYY-MM-DD HH24:MI:SS')),
  (656965 /*From ID Server*/, 789509, 556074, 40, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:49','YYYY-MM-DD HH24:MI:SS')),
  (656966 /*From ID Server*/, 789510, 556074, 50, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:50','YYYY-MM-DD HH24:MI:SS')),
  (656967 /*From ID Server*/, 789511, 556074, 60, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:51','YYYY-MM-DD HH24:MI:SS')),
  (656968 /*From ID Server*/, 789512, 556074, 70, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:52','YYYY-MM-DD HH24:MI:SS')),
  (656969 /*From ID Server*/, 789513, 540254, 20, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:53','YYYY-MM-DD HH24:MI:SS')),
  (656970 /*From ID Server*/, 789514, 556072, 10, 10, 'N', TO_TIMESTAMP('2026-12-07 10:01:54','YYYY-MM-DD HH24:MI:SS')),
  (656971 /*From ID Server*/, 789515, 556072, 20, 20, 'N', TO_TIMESTAMP('2026-12-07 10:01:55','YYYY-MM-DD HH24:MI:SS')),
  (656972 /*From ID Server*/, 789516, 556072, 30, 30, 'N', TO_TIMESTAMP('2026-12-07 10:01:56','YYYY-MM-DD HH24:MI:SS')),
  (656973 /*From ID Server*/, 789517, 556072, 40, 40, 'N', TO_TIMESTAMP('2026-12-07 10:01:57','YYYY-MM-DD HH24:MI:SS')),
  (656974 /*From ID Server*/, 789518, 556072, 50, 0, 'N', TO_TIMESTAMP('2026-12-07 10:01:58','YYYY-MM-DD HH24:MI:SS'))
) AS x(AD_UI_Element_ID, AD_Field_ID, AD_UI_ElementGroup_ID, SeqNo, SeqNoGrid, IsMultiLine, Ts)
JOIN AD_Field f ON f.AD_Field_ID = x.AD_Field_ID;

-- 5. Propagate the element translation to the new tab
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585712);
