-- MobileUI Manufacturing — switch IsEnforceComponentIssue («Komponenten zuteilen erzwingen»): refuse «finish production» when the main
-- product was received but no component that has to be issued by hand was issued (issue line of type component, packaging or variant,
-- issue method not "issue only for what was received", QtyRequiered <> 0). Not refused: BOMs without such a line, routings without an issue step.
-- Unset = on at every level:
--  - MobileUI_MFG_Config (542397): global config, YesNo (ref 20), NOT NULL DEFAULT 'Y'.
--  - MobileUI_UserProfile_MFG (542263): per-user override, three-state YesNo (ref 17 + 319), nullable (NULL = inherit global).
-- Shared AD_Element, referenced by both tables' columns. Pattern of 5829760.
-- IDs from the central ID server (2026-12-18): AD_Element 585733; AD_Column 593995 (MobileUI_MFG_Config), 593996 (MobileUI_UserProfile_MFG);
-- AD_Field 789540 (tab 547483), 789541 (tab 546679); AD_UI_Element 656991 (group 551690), 656992 (group 550042); AD_Message 546077.

-- ============================================================================
-- AD_Element: IsEnforceComponentIssue (585733)
-- ============================================================================

-- 2026-12-18 10:00:00
INSERT INTO AD_Element (AD_Client_ID,AD_Element_ID,AD_Org_ID,ColumnName,Created,CreatedBy,Description,EntityType,IsActive,Name,PrintName,Updated,UpdatedBy) VALUES (0,585733 /*From ID Server*/,0,'IsEnforceComponentIssue',TO_TIMESTAMP('2026-12-18 10:00:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'Verweigert „Produktion abschliessen“, wenn das Hauptprodukt empfangen, aber keine von Hand zuzuteilende Komponente (auch Verpackung) zugeteilt wurde.','D','Y','Komponenten zuteilen erzwingen','Komponenten zuteilen erzwingen',TO_TIMESTAMP('2026-12-18 10:00:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- 2026-12-18 10:00:00 (seed _Trl rows for all system/base languages — copies element time)
INSERT INTO AD_Element_Trl (AD_Language,AD_Element_ID, CommitWarning,Description,Help,Name,PO_Description,PO_Help,PO_Name,PO_PrintName,PrintName,WEBUI_NameBrowse,WEBUI_NameNew,WEBUI_NameNewBreadcrumb, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Element_ID, t.CommitWarning,t.Description,t.Help,t.Name,t.PO_Description,t.PO_Help,t.PO_Name,t.PO_PrintName,t.PrintName,t.WEBUI_NameBrowse,t.WEBUI_NameNew,t.WEBUI_NameNewBreadcrumb, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Element t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Element_ID=585733 AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Element_ID=t.AD_Element_ID)
;

-- 2026-12-18 10:00:12 (en_US override — strictly later than the element INSERT)
UPDATE AD_Element_Trl SET Name='Enforce component issue', PrintName='Enforce component issue', Description='Refuses "Finish production" when the main product was received but no component that has to be issued by hand (packaging included) was issued.', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-18 10:00:12.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC', UpdatedBy=100 WHERE AD_Element_ID=585733 AND AD_Language='en_US'
;

-- 2026-12-18 10:00:13 (de_DE override — set description/help + flip IsTranslated)
UPDATE AD_Element_Trl SET Name='Komponenten zuteilen erzwingen', PrintName='Komponenten zuteilen erzwingen', Description='Verweigert „Produktion abschliessen“, wenn das Hauptprodukt empfangen, aber keine von Hand zuzuteilende Komponente (auch Verpackung) zugeteilt wurde.', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-18 10:00:13.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC', UpdatedBy=100 WHERE AD_Element_ID=585733 AND AD_Language='de_DE'
;

-- 2026-12-18 10:00:14 (de_CH override — set description/help + flip IsTranslated)
UPDATE AD_Element_Trl SET Name='Komponenten zuteilen erzwingen', PrintName='Komponenten zuteilen erzwingen', Description='Verweigert „Produktion abschliessen“, wenn das Hauptprodukt empfangen, aber keine von Hand zuzuteilende Komponente (auch Verpackung) zugeteilt wurde.', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-18 10:00:14.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC', UpdatedBy=100 WHERE AD_Element_ID=585733 AND AD_Language='de_CH'
;

-- ============================================================================
-- AD_Column
-- ============================================================================

-- Column: MobileUI_MFG_Config.IsEnforceComponentIssue (593995) — global config, YesNo (20), NOT NULL, DefaultValue='Y'
-- 2026-12-18 10:01:00
INSERT INTO AD_Column (AD_Client_ID,AD_Column_ID,AD_Element_ID,AD_Org_ID,AD_Reference_ID,AD_Table_ID,CloningStrategy,ColumnName,Created,CreatedBy,DDL_NoForeignKey,DefaultValue,EntityType,FacetFilterSeqNo,FieldLength,IsActive,IsAdvancedText,IsAllowLogging,IsAlwaysUpdateable,IsAutoApplyValidationRule,IsAutocomplete,IsCalculated,IsDimension,IsDLMPartitionBoundary,IsEncrypted,IsExcludeFromZoomTargets,IsFacetFilter,IsForceIncludeInGeneratedModel,IsGenericZoomKeyColumn,IsGenericZoomOrigin,IsIdentifier,IsKey,IsLazyLoading,IsMandatory,IsParent,IsRestAPICustomColumn,IsSelectionColumn,IsShowFilterIncrementButtons,IsShowFilterInline,IsStaleable,IsSyncDatabase,IsTranslated,IsUpdateable,IsUseDocSequence,MaxFacetsToFetch,Name,PersonalDataCategory,SelectionColumnSeqNo,SeqNo,Updated,UpdatedBy,Version) VALUES (0,593995 /*From ID Server*/,585733,0,20,542397,'XX','IsEnforceComponentIssue',TO_TIMESTAMP('2026-12-18 10:01:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'N','Y','D',0,1,'Y','N','Y','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','N','N','Y','N',0,'Komponenten zuteilen erzwingen','NP',0,0,TO_TIMESTAMP('2026-12-18 10:01:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,0)
;

-- 2026-12-18 10:01:00 (seed _Trl)
INSERT INTO AD_Column_Trl (AD_Language,AD_Column_ID, Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Column t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Column_ID=593995 AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Column_ID=t.AD_Column_ID)
;

-- Column: MobileUI_UserProfile_MFG.IsEnforceComponentIssue (593996) — per-user override, three-state YesNo (17 + 319), nullable
-- 2026-12-18 10:01:10
INSERT INTO AD_Column (AD_Client_ID,AD_Column_ID,AD_Element_ID,AD_Org_ID,AD_Reference_ID,AD_Reference_Value_ID,AD_Table_ID,CloningStrategy,ColumnName,Created,CreatedBy,DDL_NoForeignKey,DefaultValue,EntityType,FacetFilterSeqNo,FieldLength,IsActive,IsAdvancedText,IsAllowLogging,IsAlwaysUpdateable,IsAutoApplyValidationRule,IsAutocomplete,IsCalculated,IsDimension,IsDLMPartitionBoundary,IsEncrypted,IsExcludeFromZoomTargets,IsFacetFilter,IsForceIncludeInGeneratedModel,IsGenericZoomKeyColumn,IsGenericZoomOrigin,IsIdentifier,IsKey,IsLazyLoading,IsMandatory,IsParent,IsRestAPICustomColumn,IsSelectionColumn,IsShowFilterIncrementButtons,IsShowFilterInline,IsStaleable,IsSyncDatabase,IsTranslated,IsUpdateable,IsUseDocSequence,MaxFacetsToFetch,Name,PersonalDataCategory,SelectionColumnSeqNo,SeqNo,Updated,UpdatedBy,Version) VALUES (0,593996 /*From ID Server*/,585733,0,17,319,542263,'XX','IsEnforceComponentIssue',TO_TIMESTAMP('2026-12-18 10:01:10.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'N','','D',0,1,'Y','N','Y','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','N','N','N','N','N','N','N','N','N','N','Y','N',0,'Komponenten zuteilen erzwingen','NP',0,0,TO_TIMESTAMP('2026-12-18 10:01:10.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,0)
;

-- 2026-12-18 10:01:10 (seed _Trl)
INSERT INTO AD_Column_Trl (AD_Language,AD_Column_ID, Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Column t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Column_ID=593996 AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Column_ID=t.AD_Column_ID)
;

-- 2026-12-18 10:02:00 (propagate element translations to the column _Trl rows)
/* DDL */ select update_TRL_Tables_On_AD_Element_TRL_Update(585733)
;

-- ============================================================================
-- Physical DB columns
-- ============================================================================

-- 2026-12-18 10:03:00
/* DDL */ SELECT public.db_alter_table('MobileUI_MFG_Config','ALTER TABLE public.MobileUI_MFG_Config ADD COLUMN IsEnforceComponentIssue CHAR(1) DEFAULT ''Y'' CHECK (IsEnforceComponentIssue IN (''Y'',''N'')) NOT NULL')
;

-- 2026-12-18 10:03:01
/* DDL */ SELECT public.db_alter_table('MobileUI_UserProfile_MFG','ALTER TABLE public.MobileUI_UserProfile_MFG ADD COLUMN IsEnforceComponentIssue CHAR(1) CHECK (IsEnforceComponentIssue IN (''Y'',''N''))')
;

-- ============================================================================
-- AD_Field
-- ============================================================================

-- Field: MobileUI Manufacturing Configuration(541788,D) -> MobileUI Manufacturing Configuration(547483,D) -> Komponenten zuteilen erzwingen (789540)
-- Column: MobileUI_MFG_Config.IsEnforceComponentIssue
-- 2026-12-18 10:04:00
INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,Created,CreatedBy,DisplayLength,EntityType,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,Updated,UpdatedBy) VALUES (0,593995,789540 /*From ID Server*/,0,547483,TO_TIMESTAMP('2026-12-18 10:04:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,1,'D','Y','N','N','N','N','N','N','N','Komponenten zuteilen erzwingen',TO_TIMESTAMP('2026-12-18 10:04:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- 2026-12-18 10:04:00 (seed _Trl)
INSERT INTO AD_Field_Trl (AD_Language,AD_Field_ID, Description,Help,Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Field_ID, t.Description,t.Help,t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Field t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Field_ID=789540 AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Field_ID=t.AD_Field_ID)
;

-- Field: Nutzer(108,D) -> Mobile UI Nutzerprofil - Produktion(546679,D) -> Komponenten zuteilen erzwingen (789541)
-- Column: MobileUI_UserProfile_MFG.IsEnforceComponentIssue
-- 2026-12-18 10:04:10
INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,Created,CreatedBy,DisplayLength,EntityType,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,Updated,UpdatedBy) VALUES (0,593996,789541 /*From ID Server*/,0,546679,TO_TIMESTAMP('2026-12-18 10:04:10.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,1,'D','Y','N','N','N','N','N','N','N','Komponenten zuteilen erzwingen',TO_TIMESTAMP('2026-12-18 10:04:10.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- 2026-12-18 10:04:10 (seed _Trl)
INSERT INTO AD_Field_Trl (AD_Language,AD_Field_ID, Description,Help,Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Field_ID, t.Description,t.Help,t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Field t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Field_ID=789541 AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Field_ID=t.AD_Field_ID)
;

-- ============================================================================
-- Propagate element translations to field _Trl rows + rebuild element links
-- ============================================================================

-- 2026-12-18 10:05:00
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585733)
;

-- 2026-12-18 10:05:01
DELETE FROM AD_Element_Link WHERE AD_Field_ID IN (789540,789541)
;

-- 2026-12-18 10:05:02
/* DDL */ select AD_Element_Link_Create_Missing_Field(789540)
;

-- 2026-12-18 10:05:03
/* DDL */ select AD_Element_Link_Create_Missing_Field(789541)
;

-- ============================================================================
-- AD_UI_Element — after the last element (SeqNo 110) of both groups
-- ============================================================================

-- UI Element: MobileUI Manufacturing Configuration -> config group -> 120 -> Komponenten zuteilen erzwingen (656991)
-- Column: MobileUI_MFG_Config.IsEnforceComponentIssue
-- 2026-12-18 10:06:00
INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,IsActive,IsAdvancedField,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,789540,0,547483,551690,656991 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-18 10:06:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'Y','N','Y','Y','N','Komponenten zuteilen erzwingen',120,120,0,TO_TIMESTAMP('2026-12-18 10:06:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- UI Element: Nutzer -> Mobile UI Nutzerprofil - Produktion -> primary group -> 120 -> Komponenten zuteilen erzwingen (656992)
-- Column: MobileUI_UserProfile_MFG.IsEnforceComponentIssue
-- 2026-12-18 10:06:10
INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,IsActive,IsAdvancedField,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,789541,0,546679,550042,656992 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-18 10:06:10.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'Y','N','Y','Y','N','Komponenten zuteilen erzwingen',120,120,0,TO_TIMESTAMP('2026-12-18 10:06:10.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;


-- ============================================================================
-- AD_Message: the operator's error when the finish is refused (base text = German)
-- ============================================================================

-- 2026-12-18 10:07:00
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,ErrorCode,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546077/*From ID Server*/,0,TO_TIMESTAMP('2026-12-18 10:07:00','YYYY-MM-DD HH24:MI:SS'),100,'D','ERR_FINISH_REFUSED_RECEIVED_WITHOUT_ISSUE','Y',
        'Produktion kann nicht abgeschlossen werden: Das Hauptprodukt wurde empfangen, aber keine Komponente von Hand zugeteilt. Bitte die Komponenten zuteilen.',
        'E',TO_TIMESTAMP('2026-12-18 10:07:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.manufacturing.job.service.FinishRefused_ReceivedWithoutIssue')
;

-- 2026-12-18 10:07:00 (seed _Trl for all active system languages with the base text)
INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID,MsgText,MsgTip,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language,t.AD_Message_ID,t.MsgText,t.MsgTip,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Message_ID=546077
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

-- 2026-12-18 10:07:01 (en_US)
UPDATE AD_Message_Trl SET MsgText='Production cannot be finished: the main product was received, but no component was issued by hand. Issue the components.',
       IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-18 10:07:01','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Message_ID=546077
;

-- 2026-12-18 10:07:02 (de_DE + de_CH carry the base text)
UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-18 10:07:02','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID=546077
;
