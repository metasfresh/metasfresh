-- Mobile UI picking profile: dropdown "Pick above HU qty policy" (MobileUI_UserProfile_Picking.PickAboveHUQtyPolicy)
-- AL (default) = a qty above what the scanned HU holds is made up by a virtual inventory (M_Inventory+), as before.
-- BL = the backend refuses a qty above what the scanned HU holds, and in CU picking the app proposes and allows at most the HU qty after a plain HU scan.

-- Name: Pick above HU qty policy
-- 2026-12-02 15:30
INSERT INTO AD_Reference (AD_Client_ID,AD_Org_ID,AD_Reference_ID,Created,CreatedBy,Description,EntityType,IsActive,IsOrderByValue,Name,Updated,UpdatedBy,ValidationType) VALUES (0,0,542161 /*From ID Server*/,TO_TIMESTAMP('2026-12-02 15:30:01','YYYY-MM-DD HH24:MI:SS'),100,'Pick above HU qty policy - Allow (virtual inventory for the missing qty), Block (limit to the HU qty)','D','Y','N','Pick above HU qty policy',TO_TIMESTAMP('2026-12-02 15:30:01','YYYY-MM-DD HH24:MI:SS'),100,'L')
;
INSERT INTO AD_Reference_Trl (AD_Language,AD_Reference_ID, Description,Help,Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Reference_ID, t.Description,t.Help,t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Reference t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y') AND t.AD_Reference_ID=542161 AND NOT EXISTS (SELECT 1 FROM AD_Reference_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Reference_ID=t.AD_Reference_ID)
;
UPDATE AD_Reference_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-02 15:30:02','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Reference_ID=542161
;
UPDATE AD_Reference_Trl SET Description='Kommissionieren über die Menge der HU hinaus - Erlauben (virtuelle Inventur für die fehlende Menge), Blockieren (auf die Menge der HU begrenzen)', IsTranslated='Y', Name='Richtlinie für Kommissionieren über HU-Menge hinaus',Updated=TO_TIMESTAMP('2026-12-02 15:30:03','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Reference_ID=542161
;

-- Reference: Pick above HU qty policy
-- Value: AL
-- ValueName: ALLOW
INSERT INTO AD_Ref_List (AD_Client_ID,AD_Org_ID,AD_Reference_ID,AD_Ref_List_ID,Created,CreatedBy,EntityType,IsActive,Name,Updated,UpdatedBy,Value,ValueName) VALUES (0,0,542161,544403 /*From ID Server*/,TO_TIMESTAMP('2026-12-02 15:30:04','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Erlauben, fehlende Menge per virtueller Inventur buchen',TO_TIMESTAMP('2026-12-02 15:30:04','YYYY-MM-DD HH24:MI:SS'),100,'AL','ALLOW')
;
INSERT INTO AD_Ref_List_Trl (AD_Language,AD_Ref_List_ID, Description,Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Ref_List_ID, t.Description,t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Ref_List t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y') AND t.AD_Ref_List_ID=544403 AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Ref_List_ID=t.AD_Ref_List_ID)
;
UPDATE AD_Ref_List_Trl SET IsTranslated='Y', Name='Allow, book the missing qty by a virtual inventory',Updated=TO_TIMESTAMP('2026-12-02 15:30:05','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Ref_List_ID=544403
;
UPDATE AD_Ref_List_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-02 15:30:06','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Ref_List_ID=544403
;

-- Reference: Pick above HU qty policy
-- Value: BL
-- ValueName: BLOCK
INSERT INTO AD_Ref_List (AD_Client_ID,AD_Org_ID,AD_Reference_ID,AD_Ref_List_ID,Created,CreatedBy,EntityType,IsActive,Name,Updated,UpdatedBy,Value,ValueName) VALUES (0,0,542161,544404 /*From ID Server*/,TO_TIMESTAMP('2026-12-02 15:30:07','YYYY-MM-DD HH24:MI:SS'),100,'D','Y','Blockieren, auf die Menge der HU begrenzen',TO_TIMESTAMP('2026-12-02 15:30:07','YYYY-MM-DD HH24:MI:SS'),100,'BL','BLOCK')
;
INSERT INTO AD_Ref_List_Trl (AD_Language,AD_Ref_List_ID, Description,Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Ref_List_ID, t.Description,t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Ref_List t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y') AND t.AD_Ref_List_ID=544404 AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Ref_List_ID=t.AD_Ref_List_ID)
;
UPDATE AD_Ref_List_Trl SET IsTranslated='Y', Name='Block, limit the pick to the qty of the HU',Updated=TO_TIMESTAMP('2026-12-02 15:30:08','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Ref_List_ID=544404
;
UPDATE AD_Ref_List_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-02 15:30:09','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Language IN ('de_DE','de_CH') AND AD_Ref_List_ID=544404
;

-- Element: PickAboveHUQtyPolicy
INSERT INTO AD_Element (AD_Client_ID,AD_Element_ID,AD_Org_ID,ColumnName,Created,CreatedBy,Description,EntityType,IsActive,Name,PrintName,Updated,UpdatedBy) VALUES (0,585652 /*From ID Server*/,0,'PickAboveHUQtyPolicy',TO_TIMESTAMP('2026-12-02 15:30:10','YYYY-MM-DD HH24:MI:SS'),100,'Was passiert, wenn mehr kommissioniert wird, als die gescannte HU enthält: Erlauben (fehlende Menge per virtueller Inventur) oder Blockieren','D','Y','Kommissionieren über HU-Menge hinaus','Kommissionieren über HU-Menge hinaus',TO_TIMESTAMP('2026-12-02 15:30:10','YYYY-MM-DD HH24:MI:SS'),100)
;
INSERT INTO AD_Element_Trl (AD_Language,AD_Element_ID, CommitWarning,Description,Help,Name,PO_Description,PO_Help,PO_Name,PO_PrintName,PrintName,WEBUI_NameBrowse,WEBUI_NameNew,WEBUI_NameNewBreadcrumb, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Element_ID, t.CommitWarning,t.Description,t.Help,t.Name,t.PO_Description,t.PO_Help,t.PO_Name,t.PO_PrintName,t.PrintName,t.WEBUI_NameBrowse,t.WEBUI_NameNew,t.WEBUI_NameNewBreadcrumb, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Element t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Element_ID=585652 AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Element_ID=t.AD_Element_ID)
;
UPDATE AD_Element_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-02 15:30:11','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Element_ID=585652 AND AD_Language IN ('de_CH','de_DE')
;
UPDATE AD_Element_Trl SET Description='What happens when more is picked than the scanned HU holds: Allow (the missing qty is made up by a virtual inventory) or Block', IsTranslated='Y', Name='Pick above HU qty policy', PrintName='Pick above HU qty policy',Updated=TO_TIMESTAMP('2026-12-02 15:30:12','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Element_ID=585652 AND AD_Language='en_US'
;
/* DDL */ select update_TRL_Tables_On_AD_Element_TRL_Update(585652,'de_CH')
;
/* DDL */ select update_TRL_Tables_On_AD_Element_TRL_Update(585652,'de_DE')
;
/* DDL */ select update_TRL_Tables_On_AD_Element_TRL_Update(585652,'en_US')
;

-- Column: MobileUI_UserProfile_Picking.PickAboveHUQtyPolicy
INSERT INTO AD_Column (AD_Client_ID,AD_Column_ID,AD_Element_ID,AD_Org_ID,AD_Reference_ID,AD_Reference_Value_ID,AD_Table_ID,ColumnName,Created,CreatedBy,DDL_NoForeignKey,DefaultValue,Description,EntityType,FacetFilterSeqNo,FieldLength,IsActive,IsAdvancedText,IsAllowLogging,IsAlwaysUpdateable,IsAutoApplyValidationRule,IsAutocomplete,IsCalculated,IsDimension,IsDLMPartitionBoundary,IsEncrypted,IsExcludeFromZoomTargets,IsFacetFilter,IsForceIncludeInGeneratedModel,IsGenericZoomKeyColumn,IsGenericZoomOrigin,IsIdentifier,IsKey,IsLazyLoading,IsMandatory,IsParent,IsRestAPICustomColumn,IsSelectionColumn,IsShowFilterIncrementButtons,IsShowFilterInline,IsStaleable,IsSyncDatabase,IsTranslated,IsUpdateable,IsUseDocSequence,MaxFacetsToFetch,Name,SelectionColumnSeqNo,SeqNo,Updated,UpdatedBy,Version,PersonalDataCategory) VALUES (0,593873 /*From ID Server*/,585652,0,17,542161,542373,'PickAboveHUQtyPolicy',TO_TIMESTAMP('2026-12-02 15:30:13','YYYY-MM-DD HH24:MI:SS'),100,'N','AL','Was passiert, wenn mehr kommissioniert wird, als die gescannte HU enthält: Erlauben (fehlende Menge per virtueller Inventur) oder Blockieren','D',0,2,'Y','N','Y','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','N','N','Y','N',0,'Kommissionieren über HU-Menge hinaus',0,0,TO_TIMESTAMP('2026-12-02 15:30:13','YYYY-MM-DD HH24:MI:SS'),100,0,'NP')
;
INSERT INTO AD_Column_Trl (AD_Language,AD_Column_ID, Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Column t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y') AND t.AD_Column_ID=593873 AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Column_ID=t.AD_Column_ID)
;
/* DDL */  select update_Column_Translation_From_AD_Element(585652)
;
/* DDL */ SELECT public.db_alter_table('MobileUI_UserProfile_Picking','ALTER TABLE public.MobileUI_UserProfile_Picking ADD COLUMN PickAboveHUQtyPolicy VARCHAR(2) DEFAULT ''AL'' NOT NULL')
;
ALTER TABLE MobileUI_UserProfile_Picking ADD CONSTRAINT PickAboveHUQtyPolicy_Check CHECK (PickAboveHUQtyPolicy IN ('AL','BL'))
;

-- Field: Mobile UI Kommissionierprofil(541743,D) -> Mobile UI Kommissionierprofil(547258,D) -> Kommissionieren über HU-Menge hinaus
INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,ColumnDisplayLength,Created,CreatedBy,Description,DisplayLength,EntityType,IncludedTabHeight,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,SeqNo,SeqNoGrid,SortNo,SpanX,SpanY,Updated,UpdatedBy) VALUES (0,593873,788245 /*From ID Server*/,0,547258,0,TO_TIMESTAMP('2026-12-02 15:30:14','YYYY-MM-DD HH24:MI:SS'),100,'Was passiert, wenn mehr kommissioniert wird, als die gescannte HU enthält: Erlauben (fehlende Menge per virtueller Inventur) oder Blockieren',0,'D',0,'Y','Y','N','N','N','N','N','N','Kommissionieren über HU-Menge hinaus',0,0,0,1,1,TO_TIMESTAMP('2026-12-02 15:30:14','YYYY-MM-DD HH24:MI:SS'),100)
;
INSERT INTO AD_Field_Trl (AD_Language,AD_Field_ID, Description,Help,Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Field_ID, t.Description,t.Help,t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Field t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y') AND t.AD_Field_ID=788245 AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Field_ID=t.AD_Field_ID)
;
/* DDL */  select update_FieldTranslation_From_AD_Name_Element(585652)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID=788245
;
/* DDL */ select AD_Element_Link_Create_Missing_Field(788245)
;

-- UI Element Group: pick above HU qty (own group: the "flags" group holds only checkboxes)
INSERT INTO AD_UI_ElementGroup (AD_Client_ID,AD_Org_ID,AD_UI_Column_ID,AD_UI_ElementGroup_ID,Created,CreatedBy,IsActive,Name,SeqNo,Updated,UpdatedBy) VALUES (0,0,547137,556024 /*From ID Server*/,TO_TIMESTAMP('2026-12-02 15:30:15','YYYY-MM-DD HH24:MI:SS'),100,'Y','pick above HU qty',15,TO_TIMESTAMP('2026-12-02 15:30:15','YYYY-MM-DD HH24:MI:SS'),100)
;

-- UI Element: Mobile UI Kommissionierprofil(541743,D) -> Mobile UI Kommissionierprofil(547258,D) -> main -> 20 -> pick above HU qty.Kommissionieren über HU-Menge hinaus
INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,Description,IsActive,IsAdvancedField,IsAllowFiltering,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,IsMultiLine,MultiLine_LinesCount,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,788245,0,547258,556024,656574 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-02 15:30:16','YYYY-MM-DD HH24:MI:SS'),100,'Was passiert, wenn mehr kommissioniert wird, als die gescannte HU enthält: Erlauben (fehlende Menge per virtueller Inventur) oder Blockieren','Y','N','N','Y','N','N','N',0,'Kommissionieren über HU-Menge hinaus',10,0,0,TO_TIMESTAMP('2026-12-02 15:30:16','YYYY-MM-DD HH24:MI:SS'),100)
;
