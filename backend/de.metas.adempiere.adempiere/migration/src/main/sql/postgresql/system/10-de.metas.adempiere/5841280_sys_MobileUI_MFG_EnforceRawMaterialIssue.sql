-- MobileUI Manufacturing — switch IsEnforceRawMaterialIssue: refuse «finish production» when the main product was received
-- but no raw material that has to be issued by hand was issued (issue component, issue method not "issue only for what was received",
-- QtyRequiered <> 0). Not refused: BOMs without such a component, routings without an issue step.
-- Unset = on at every level:
--  - MobileUI_MFG_Config (542397): global config, YesNo (ref 20), NOT NULL DEFAULT 'Y'.
--  - MobileUI_UserProfile_MFG (542263): per-user override, three-state YesNo (ref 17 + 319), nullable (NULL = inherit global).
-- Shared AD_Element, referenced by both tables' columns. Pattern of 5829760.
-- IDs from the central ID server (2026-12-18): AD_Element 585732; AD_Column 593993 (MobileUI_MFG_Config), 593994 (MobileUI_UserProfile_MFG);
-- AD_Field 789538 (tab 547483), 789539 (tab 546679); AD_UI_Element 656989 (group 551690), 656990 (group 550042); AD_Message 546076.

-- ============================================================================
-- AD_Element: IsEnforceRawMaterialIssue (585732)
-- ============================================================================

-- 2026-12-18 10:00:00
INSERT INTO AD_Element (AD_Client_ID,AD_Element_ID,AD_Org_ID,ColumnName,Created,CreatedBy,Description,EntityType,IsActive,Name,PrintName,Updated,UpdatedBy) VALUES (0,585732 /*From ID Server*/,0,'IsEnforceRawMaterialIssue',TO_TIMESTAMP('2026-12-18 10:00:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'Verweigert „Produktion abschliessen“, wenn das Hauptprodukt empfangen, aber kein von Hand zuzuteilendes Rohmaterial zugeteilt wurde. Ausgenommen: Stücklisten ohne solches Rohmaterial und Arbeitspläne ohne Zuteilungsschritt.','D','Y','Rohmaterial zuteilen erzwingen','Rohmaterial zuteilen erzwingen',TO_TIMESTAMP('2026-12-18 10:00:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- 2026-12-18 10:00:00 (seed _Trl rows for all system/base languages — copies element time)
INSERT INTO AD_Element_Trl (AD_Language,AD_Element_ID, CommitWarning,Description,Help,Name,PO_Description,PO_Help,PO_Name,PO_PrintName,PrintName,WEBUI_NameBrowse,WEBUI_NameNew,WEBUI_NameNewBreadcrumb, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Element_ID, t.CommitWarning,t.Description,t.Help,t.Name,t.PO_Description,t.PO_Help,t.PO_Name,t.PO_PrintName,t.PrintName,t.WEBUI_NameBrowse,t.WEBUI_NameNew,t.WEBUI_NameNewBreadcrumb, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Element t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Element_ID=585732 AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Element_ID=t.AD_Element_ID)
;

-- 2026-12-18 10:00:12 (en_US override — strictly later than the element INSERT)
UPDATE AD_Element_Trl SET Name='Enforce raw material issue', PrintName='Enforce raw material issue', Description='Refuses "Finish production" when the main product was received but no raw material that has to be issued by hand was issued. Not refused: BOMs without such raw material and routings without an issue step.', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-18 10:00:12.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC', UpdatedBy=100 WHERE AD_Element_ID=585732 AND AD_Language='en_US'
;

-- 2026-12-18 10:00:13 (de_DE override — set description/help + flip IsTranslated)
UPDATE AD_Element_Trl SET Name='Rohmaterial zuteilen erzwingen', PrintName='Rohmaterial zuteilen erzwingen', Description='Verweigert „Produktion abschliessen“, wenn das Hauptprodukt empfangen, aber kein von Hand zuzuteilendes Rohmaterial zugeteilt wurde. Ausgenommen: Stücklisten ohne solches Rohmaterial und Arbeitspläne ohne Zuteilungsschritt.', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-18 10:00:13.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC', UpdatedBy=100 WHERE AD_Element_ID=585732 AND AD_Language='de_DE'
;

-- 2026-12-18 10:00:14 (de_CH override — set description/help + flip IsTranslated)
UPDATE AD_Element_Trl SET Name='Rohmaterial zuteilen erzwingen', PrintName='Rohmaterial zuteilen erzwingen', Description='Verweigert „Produktion abschliessen“, wenn das Hauptprodukt empfangen, aber kein von Hand zuzuteilendes Rohmaterial zugeteilt wurde. Ausgenommen: Stücklisten ohne solches Rohmaterial und Arbeitspläne ohne Zuteilungsschritt.', IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-18 10:00:14.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC', UpdatedBy=100 WHERE AD_Element_ID=585732 AND AD_Language='de_CH'
;

-- ============================================================================
-- AD_Column
-- ============================================================================

-- Column: MobileUI_MFG_Config.IsEnforceRawMaterialIssue (593993) — global config, YesNo (20), NOT NULL, DefaultValue='Y'
-- 2026-12-18 10:01:00
INSERT INTO AD_Column (AD_Client_ID,AD_Column_ID,AD_Element_ID,AD_Org_ID,AD_Reference_ID,AD_Table_ID,CloningStrategy,ColumnName,Created,CreatedBy,DDL_NoForeignKey,DefaultValue,EntityType,FacetFilterSeqNo,FieldLength,IsActive,IsAdvancedText,IsAllowLogging,IsAlwaysUpdateable,IsAutoApplyValidationRule,IsAutocomplete,IsCalculated,IsDimension,IsDLMPartitionBoundary,IsEncrypted,IsExcludeFromZoomTargets,IsFacetFilter,IsForceIncludeInGeneratedModel,IsGenericZoomKeyColumn,IsGenericZoomOrigin,IsIdentifier,IsKey,IsLazyLoading,IsMandatory,IsParent,IsRestAPICustomColumn,IsSelectionColumn,IsShowFilterIncrementButtons,IsShowFilterInline,IsStaleable,IsSyncDatabase,IsTranslated,IsUpdateable,IsUseDocSequence,MaxFacetsToFetch,Name,PersonalDataCategory,SelectionColumnSeqNo,SeqNo,Updated,UpdatedBy,Version) VALUES (0,593993 /*From ID Server*/,585732,0,20,542397,'XX','IsEnforceRawMaterialIssue',TO_TIMESTAMP('2026-12-18 10:01:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'N','Y','D',0,1,'Y','N','Y','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','N','N','Y','N',0,'Rohmaterial zuteilen erzwingen','NP',0,0,TO_TIMESTAMP('2026-12-18 10:01:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,0)
;

-- 2026-12-18 10:01:00 (seed _Trl)
INSERT INTO AD_Column_Trl (AD_Language,AD_Column_ID, Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Column t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Column_ID=593993 AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Column_ID=t.AD_Column_ID)
;

-- Column: MobileUI_UserProfile_MFG.IsEnforceRawMaterialIssue (593994) — per-user override, three-state YesNo (17 + 319), nullable
-- 2026-12-18 10:01:10
INSERT INTO AD_Column (AD_Client_ID,AD_Column_ID,AD_Element_ID,AD_Org_ID,AD_Reference_ID,AD_Reference_Value_ID,AD_Table_ID,CloningStrategy,ColumnName,Created,CreatedBy,DDL_NoForeignKey,DefaultValue,EntityType,FacetFilterSeqNo,FieldLength,IsActive,IsAdvancedText,IsAllowLogging,IsAlwaysUpdateable,IsAutoApplyValidationRule,IsAutocomplete,IsCalculated,IsDimension,IsDLMPartitionBoundary,IsEncrypted,IsExcludeFromZoomTargets,IsFacetFilter,IsForceIncludeInGeneratedModel,IsGenericZoomKeyColumn,IsGenericZoomOrigin,IsIdentifier,IsKey,IsLazyLoading,IsMandatory,IsParent,IsRestAPICustomColumn,IsSelectionColumn,IsShowFilterIncrementButtons,IsShowFilterInline,IsStaleable,IsSyncDatabase,IsTranslated,IsUpdateable,IsUseDocSequence,MaxFacetsToFetch,Name,PersonalDataCategory,SelectionColumnSeqNo,SeqNo,Updated,UpdatedBy,Version) VALUES (0,593994 /*From ID Server*/,585732,0,17,319,542263,'XX','IsEnforceRawMaterialIssue',TO_TIMESTAMP('2026-12-18 10:01:10.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'N','','D',0,1,'Y','N','Y','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','N','N','N','N','N','N','N','N','N','N','Y','N',0,'Rohmaterial zuteilen erzwingen','NP',0,0,TO_TIMESTAMP('2026-12-18 10:01:10.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,0)
;

-- 2026-12-18 10:01:10 (seed _Trl)
INSERT INTO AD_Column_Trl (AD_Language,AD_Column_ID, Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Column t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Column_ID=593994 AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Column_ID=t.AD_Column_ID)
;

-- 2026-12-18 10:02:00 (propagate element translations to the column _Trl rows)
/* DDL */ select update_TRL_Tables_On_AD_Element_TRL_Update(585732)
;

-- ============================================================================
-- Physical DB columns
-- ============================================================================

-- 2026-12-18 10:03:00
/* DDL */ SELECT public.db_alter_table('MobileUI_MFG_Config','ALTER TABLE public.MobileUI_MFG_Config ADD COLUMN IsEnforceRawMaterialIssue CHAR(1) DEFAULT ''Y'' CHECK (IsEnforceRawMaterialIssue IN (''Y'',''N'')) NOT NULL')
;

-- 2026-12-18 10:03:01
/* DDL */ SELECT public.db_alter_table('MobileUI_UserProfile_MFG','ALTER TABLE public.MobileUI_UserProfile_MFG ADD COLUMN IsEnforceRawMaterialIssue CHAR(1) CHECK (IsEnforceRawMaterialIssue IN (''Y'',''N''))')
;

-- ============================================================================
-- AD_Field
-- ============================================================================

-- Field: MobileUI Manufacturing Configuration(541788,D) -> MobileUI Manufacturing Configuration(547483,D) -> Rohmaterial zuteilen erzwingen (789538)
-- Column: MobileUI_MFG_Config.IsEnforceRawMaterialIssue
-- 2026-12-18 10:04:00
INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,Created,CreatedBy,DisplayLength,EntityType,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,Updated,UpdatedBy) VALUES (0,593993,789538 /*From ID Server*/,0,547483,TO_TIMESTAMP('2026-12-18 10:04:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,1,'D','Y','N','N','N','N','N','N','N','Rohmaterial zuteilen erzwingen',TO_TIMESTAMP('2026-12-18 10:04:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- 2026-12-18 10:04:00 (seed _Trl)
INSERT INTO AD_Field_Trl (AD_Language,AD_Field_ID, Description,Help,Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Field_ID, t.Description,t.Help,t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Field t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Field_ID=789538 AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Field_ID=t.AD_Field_ID)
;

-- Field: Nutzer(108,D) -> Mobile UI Nutzerprofil - Produktion(546679,D) -> Rohmaterial zuteilen erzwingen (789539)
-- Column: MobileUI_UserProfile_MFG.IsEnforceRawMaterialIssue
-- 2026-12-18 10:04:10
INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,Created,CreatedBy,DisplayLength,EntityType,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,Updated,UpdatedBy) VALUES (0,593994,789539 /*From ID Server*/,0,546679,TO_TIMESTAMP('2026-12-18 10:04:10.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,1,'D','Y','N','N','N','N','N','N','N','Rohmaterial zuteilen erzwingen',TO_TIMESTAMP('2026-12-18 10:04:10.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- 2026-12-18 10:04:10 (seed _Trl)
INSERT INTO AD_Field_Trl (AD_Language,AD_Field_ID, Description,Help,Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Field_ID, t.Description,t.Help,t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Field t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Field_ID=789539 AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Field_ID=t.AD_Field_ID)
;

-- ============================================================================
-- Propagate element translations to field _Trl rows + rebuild element links
-- ============================================================================

-- 2026-12-18 10:05:00
/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585732)
;

-- 2026-12-18 10:05:01
DELETE FROM AD_Element_Link WHERE AD_Field_ID IN (789538,789539)
;

-- 2026-12-18 10:05:02
/* DDL */ select AD_Element_Link_Create_Missing_Field(789538)
;

-- 2026-12-18 10:05:03
/* DDL */ select AD_Element_Link_Create_Missing_Field(789539)
;

-- ============================================================================
-- AD_UI_Element — after the last element (SeqNo 110) of both groups
-- ============================================================================

-- UI Element: MobileUI Manufacturing Configuration -> config group -> 120 -> Rohmaterial zuteilen erzwingen (656989)
-- Column: MobileUI_MFG_Config.IsEnforceRawMaterialIssue
-- 2026-12-18 10:06:00
INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,IsActive,IsAdvancedField,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,789538,0,547483,551690,656989 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-18 10:06:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'Y','N','Y','Y','N','Rohmaterial zuteilen erzwingen',120,120,0,TO_TIMESTAMP('2026-12-18 10:06:00.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- UI Element: Nutzer -> Mobile UI Nutzerprofil - Produktion -> primary group -> 120 -> Rohmaterial zuteilen erzwingen (656990)
-- Column: MobileUI_UserProfile_MFG.IsEnforceRawMaterialIssue
-- 2026-12-18 10:06:10
INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,IsActive,IsAdvancedField,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,789539,0,546679,550042,656990 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-18 10:06:10.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'Y','N','Y','Y','N','Rohmaterial zuteilen erzwingen',120,120,0,TO_TIMESTAMP('2026-12-18 10:06:10.000000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;


-- ============================================================================
-- AD_Message: the operator's error when the finish is refused (base text = German)
-- ============================================================================

-- 2026-12-18 10:07:00
INSERT INTO AD_Message (AD_Client_ID,AD_Message_ID,AD_Org_ID,Created,CreatedBy,EntityType,IsActive,MsgText,MsgType,Updated,UpdatedBy,Value)
VALUES (0,546076/*From ID Server*/,0,TO_TIMESTAMP('2026-12-18 10:07:00','YYYY-MM-DD HH24:MI:SS'),100,'D','Y',
        'Produktion kann nicht abgeschlossen werden: Das Hauptprodukt wurde empfangen, aber kein Rohmaterial von Hand zugeteilt. Bitte das Rohmaterial zuteilen.',
        'E',TO_TIMESTAMP('2026-12-18 10:07:00','YYYY-MM-DD HH24:MI:SS'),100,'de.metas.manufacturing.job.service.FinishRefused_ReceivedWithoutIssue')
;

-- 2026-12-18 10:07:00 (seed _Trl for all active system languages with the base text)
INSERT INTO AD_Message_Trl (AD_Language,AD_Message_ID,MsgText,MsgTip,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive)
SELECT l.AD_Language,t.AD_Message_ID,t.MsgText,t.MsgTip,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Message_ID=546076
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID)
;

-- 2026-12-18 10:07:01 (en_US)
UPDATE AD_Message_Trl SET MsgText='Production cannot be finished: the main product was received, but no raw material was issued by hand. Issue the raw material.',
       IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-18 10:07:01','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Message_ID=546076
;

-- 2026-12-18 10:07:02 (de_DE + de_CH carry the base text)
UPDATE AD_Message_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-18 10:07:02','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Message_ID=546076
;
