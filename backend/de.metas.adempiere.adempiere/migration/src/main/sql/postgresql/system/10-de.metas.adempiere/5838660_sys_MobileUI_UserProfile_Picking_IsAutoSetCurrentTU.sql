-- Run mode: SWING_CLIENT

-- IDs allocated from idserver.metas.de on 2026-12-04:
--   AD_Element    585662 (new IsAutoSetCurrentTU label for MobileUI_UserProfile_Picking)
--   AD_Column     593874 (MobileUI_UserProfile_Picking.IsAutoSetCurrentTU, default 'N', NOT NULL)
--   AD_Field      789482 (picking-profile window 541743 / tab 547258)
--   AD_UI_Element 656938 (group 551252 "flags", SeqNo 200)

-- Element: IsAutoSetCurrentTU
-- 2026-12-04T21:17:00.000Z
INSERT INTO AD_Element (AD_Client_ID,AD_Element_ID,AD_Org_ID,ColumnName,Created,CreatedBy,Description,EntityType,IsActive,Name,PrintName,Updated,UpdatedBy) VALUES (0,585662 /*From ID Server*/,0,'IsAutoSetCurrentTU',TO_TIMESTAMP('2026-12-04 21:17:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'Beim Start eines mobilen Kommissionierauftrags wird die als ''Standard für Kommissionierung'' markierte Packvorschrift als aktuelle TU gesetzt.','D','Y','Aktuelle TU automatisch setzen','Aktuelle TU automatisch setzen',TO_TIMESTAMP('2026-12-04 21:17:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- 2026-12-04T21:17:01.000Z
INSERT INTO AD_Element_Trl (AD_Language,AD_Element_ID, CommitWarning,Description,Help,Name,PO_Description,PO_Help,PO_Name,PO_PrintName,PrintName,WEBUI_NameBrowse,WEBUI_NameNew,WEBUI_NameNewBreadcrumb, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Element_ID, t.CommitWarning,t.Description,t.Help,t.Name,t.PO_Description,t.PO_Help,t.PO_Name,t.PO_PrintName,t.PrintName,t.WEBUI_NameBrowse,t.WEBUI_NameNew,t.WEBUI_NameNewBreadcrumb, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Element t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Element_ID=585662 AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Element_ID=t.AD_Element_ID)
;

-- Element: IsAutoSetCurrentTU (de_CH)
-- 2026-12-04T21:17:02.000Z
UPDATE AD_Element_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-04 21:17:02.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=585662 AND AD_Language='de_CH'
;

-- 2026-12-04T21:17:02.010Z
/* DDL */  select update_ad_element_on_ad_element_trl_update(585662,'de_CH')
;

-- 2026-12-04T21:17:02.100Z
/* DDL */  select update_TRL_Tables_On_AD_Element_TRL_Update(585662,'de_CH')
;

-- Element: IsAutoSetCurrentTU (de_DE, base language)
-- 2026-12-04T21:17:03.000Z
UPDATE AD_Element_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-04 21:17:03.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=585662 AND AD_Language='de_DE'
;

-- 2026-12-04T21:17:03.100Z
/* DDL */  select update_TRL_Tables_On_AD_Element_TRL_Update(585662,'de_DE')
;

-- Element: IsAutoSetCurrentTU (en_US)
-- 2026-12-04T21:17:04.000Z
UPDATE AD_Element_Trl SET IsTranslated='Y', Name='Automatically set current TU', PrintName='Automatically set current TU', Description='When a mobile picking job starts, sets the packing instruction marked ''Default for picking'' as the current TU.', Updated=TO_TIMESTAMP('2026-12-04 21:17:04.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=585662 AND AD_Language='en_US'
;

-- 2026-12-04T21:17:04.100Z
/* DDL */  select update_TRL_Tables_On_AD_Element_TRL_Update(585662,'en_US')
;

-- Column: MobileUI_UserProfile_Picking.IsAutoSetCurrentTU
-- 2026-12-04T21:17:05.000Z
INSERT INTO AD_Column (AD_Client_ID,AD_Column_ID,AD_Element_ID,AD_Org_ID,AD_Reference_ID,AD_Table_ID,CloningStrategy,ColumnName,Created,CreatedBy,DDL_NoForeignKey,DefaultValue,EntityType,FacetFilterSeqNo,FieldLength,IsActive,IsAdvancedText,IsAllowLogging,IsAlwaysUpdateable,IsAutoApplyValidationRule,IsAutocomplete,IsCalculated,IsDimension,IsDLMPartitionBoundary,IsEncrypted,IsExcludeFromZoomTargets,IsFacetFilter,IsForceIncludeInGeneratedModel,IsGenericZoomKeyColumn,IsGenericZoomOrigin,IsIdentifier,IsKey,IsLazyLoading,IsMandatory,IsParent,IsRestAPICustomColumn,IsSelectionColumn,IsShowFilterIncrementButtons,IsShowFilterInline,IsStaleable,IsSyncDatabase,IsTranslated,IsUpdateable,IsUseDocSequence,MaxFacetsToFetch,Name,SelectionColumnSeqNo,SeqNo,Updated,UpdatedBy,PersonalDataCategory,Version) VALUES (0,593874 /*From ID Server*/,585662,0,20,542373,'XX','IsAutoSetCurrentTU',TO_TIMESTAMP('2026-12-04 21:17:05.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'N','N','D',0,1,'Y','N','Y','N','N','N','N','N','N','N','N','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','N','N','Y','N',0,'Aktuelle TU automatisch setzen',0,0,TO_TIMESTAMP('2026-12-04 21:17:05.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'NP',0)
;

-- 2026-12-04T21:17:05.100Z
INSERT INTO AD_Column_Trl (AD_Language,AD_Column_ID, Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Column t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Column_ID=593874 AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Column_ID=t.AD_Column_ID)
;

-- 2026-12-04T21:17:05.200Z
/* DDL */  select update_Column_Translation_From_AD_Element(585662)
;

-- 2026-12-04T21:17:05.300Z
/* DDL */ SELECT public.db_alter_table('MobileUI_UserProfile_Picking','ALTER TABLE public.MobileUI_UserProfile_Picking ADD COLUMN IsAutoSetCurrentTU CHAR(1) DEFAULT ''N'' CHECK (IsAutoSetCurrentTU IN (''Y'',''N'')) NOT NULL')
;

-- Field: Mobile UI Kommissionierprofil(541743,D) -> Mobile UI Kommissionierprofil(547258,D) -> Aktuelle TU automatisch setzen
-- Column: MobileUI_UserProfile_Picking.IsAutoSetCurrentTU
-- 2026-12-04T21:17:06.000Z
INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,Created,CreatedBy,DisplayLength,EntityType,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,Updated,UpdatedBy) VALUES (0,593874,789482 /*From ID Server*/,0,547258,TO_TIMESTAMP('2026-12-04 21:17:06.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,1,'D','Y','N','N','N','N','N','N','N','Aktuelle TU automatisch setzen',TO_TIMESTAMP('2026-12-04 21:17:06.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- 2026-12-04T21:17:06.100Z
INSERT INTO AD_Field_Trl (AD_Language,AD_Field_ID, Description,Help,Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Field_ID, t.Description,t.Help,t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Field t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Field_ID=789482 AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Field_ID=t.AD_Field_ID)
;

-- 2026-12-04T21:17:06.200Z
/* DDL */  select update_FieldTranslation_From_AD_Name_Element(585662)
;

-- 2026-12-04T21:17:06.300Z
DELETE FROM AD_Element_Link WHERE AD_Field_ID=789482
;

-- 2026-12-04T21:17:06.400Z
/* DDL */ select AD_Element_Link_Create_Missing_Field(789482)
;

-- UI Element: Mobile UI Kommissionierprofil(541743,D) -> Mobile UI Kommissionierprofil(547258,D) -> main -> 20 -> flags.Aktuelle TU automatisch setzen
-- Column: MobileUI_UserProfile_Picking.IsAutoSetCurrentTU
-- 2026-12-04T21:17:07.000Z
INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,IsActive,IsAdvancedField,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,789482,0,547258,551252,656938 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-04 21:17:07.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'Y','N','Y','N','N','Aktuelle TU automatisch setzen',200,0,0,TO_TIMESTAMP('2026-12-04 21:17:07.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;
