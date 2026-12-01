-- Per-organisation switch: block completion of a tax-free intra-Community sales invoice when the delivery address has no VAT ID of its own.
-- Core, no customer prefix. Default 'N' (off). All IDs from the central ID server. Field placed next to IsEUOneStopShop on the Organisation window (AD_Window 110 / AD_Tab 143).

-- Element: IsBuyerVATaxIDRequiredOnDelivery
INSERT INTO AD_Element (AD_Client_ID,AD_Element_ID,AD_Org_ID,ColumnName,Created,CreatedBy,Description,EntityType,IsActive,Name,PrintName,Updated,UpdatedBy) VALUES (0,585644 /*From ID Server*/,0,'IsBuyerVATaxIDRequiredOnDelivery',TO_TIMESTAMP('2026-12-01 15:00:00','YYYY-MM-DD HH24:MI:SS'),100,'Rechnung wird bei steuerfreier innergemeinschaftlicher Lieferung nicht fertiggestellt, wenn die Lieferadresse keine eigene USt-IdNr. hat.','D','Y','USt-IdNr. des Lieferempfängers erforderlich','USt-IdNr. des Lieferempfängers erforderlich',TO_TIMESTAMP('2026-12-01 15:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;

INSERT INTO AD_Element_Trl (AD_Language,AD_Element_ID,Description,Help,Name,PO_Description,PO_Help,PO_Name,PO_PrintName,PrintName,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language,t.AD_Element_ID,t.Description,t.Help,t.Name,t.PO_Description,t.PO_Help,t.PO_Name,t.PO_PrintName,t.PrintName,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Element t WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Element_ID=585644 AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Element_ID=t.AD_Element_ID)
;

UPDATE AD_Element_Trl SET Name='Delivery VAT ID required',PrintName='Delivery VAT ID required',Description='The invoice is not completed for a tax-free intra-Community supply if the delivery address has no VAT ID of its own.',IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-01 15:00:01','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Element_ID=585644 AND AD_Language='en_US'
;

/* DDL */ select update_TRL_Tables_On_AD_Element_TRL_Update(585644,'en_US')
;

UPDATE AD_Element_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-01 15:00:02','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Element_ID=585644 AND AD_Language='de_DE'
;

UPDATE AD_Element_Trl SET IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-01 15:00:03','YYYY-MM-DD HH24:MI:SS'),UpdatedBy=100 WHERE AD_Element_ID=585644 AND AD_Language='de_CH'
;

/* DDL */ select update_TRL_Tables_On_AD_Element_TRL_Update(585644,'de_DE')
;

-- Column: AD_Org.IsBuyerVATaxIDRequiredOnDelivery
INSERT INTO AD_Column (AD_Client_ID,AD_Column_ID,AD_Element_ID,AD_Org_ID,AD_Reference_ID,AD_Table_ID,ColumnName,Created,CreatedBy,DDL_NoForeignKey,Description,EntityType,FacetFilterSeqNo,FieldLength,IsActive,IsAdvancedText,IsAllowLogging,IsAlwaysUpdateable,IsAutoApplyValidationRule,IsAutocomplete,IsCalculated,IsDimension,IsDLMPartitionBoundary,IsEncrypted,IsExcludeFromZoomTargets,IsFacetFilter,IsForceIncludeInGeneratedModel,IsGenericZoomKeyColumn,IsGenericZoomOrigin,IsIdentifier,IsKey,IsLazyLoading,IsMandatory,IsParent,IsRestAPICustomColumn,IsSelectionColumn,IsShowFilterIncrementButtons,IsShowFilterInline,IsStaleable,IsSyncDatabase,IsTranslated,IsUpdateable,IsUseDocSequence,MaxFacetsToFetch,Name,PersonalDataCategory,SelectionColumnSeqNo,SeqNo,Updated,UpdatedBy,Version,DefaultValue) VALUES (0,593872 /*From ID Server*/,585644,0,20,155,'IsBuyerVATaxIDRequiredOnDelivery',TO_TIMESTAMP('2026-12-01 15:01:00','YYYY-MM-DD HH24:MI:SS'),100,'N','Rechnung wird bei steuerfreier innergemeinschaftlicher Lieferung nicht fertiggestellt, wenn die Lieferadresse keine eigene USt-IdNr. hat.','D',0,1,'Y','N','Y','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','N','Y','N','N','N','N','N','N','N','N','Y','N',0,'USt-IdNr. des Lieferempfängers erforderlich','NP',0,0,TO_TIMESTAMP('2026-12-01 15:01:00','YYYY-MM-DD HH24:MI:SS'),100,0,'N')
;

INSERT INTO AD_Column_Trl (AD_Language,AD_Column_ID,Name,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language,t.AD_Column_ID,t.Name,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Column t WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Column_ID=593872 AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Column_ID=t.AD_Column_ID)
;

/* DDL */ select update_Column_Translation_From_AD_Element(585644)
;

-- New column on a table that already has rows: DEFAULT populates existing rows (ADD COLUMN ... DEFAULT), so NOT NULL is safe
/* DDL */ SELECT public.db_alter_table('AD_Org','ALTER TABLE public.AD_Org ADD COLUMN IsBuyerVATaxIDRequiredOnDelivery CHAR(1) DEFAULT ''N'' CHECK (IsBuyerVATaxIDRequiredOnDelivery IN (''Y'',''N'')) NOT NULL')
;

-- Field on the Organisation tab
INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,ColumnDisplayLength,Created,CreatedBy,Description,DisplayLength,EntityType,IncludedTabHeight,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,SeqNo,SeqNoGrid,SortNo,SpanX,SpanY,Updated,UpdatedBy) VALUES (0,593872,788242 /*From ID Server*/,0,143,0,TO_TIMESTAMP('2026-12-01 15:03:00','YYYY-MM-DD HH24:MI:SS'),100,'Rechnung wird bei steuerfreier innergemeinschaftlicher Lieferung nicht fertiggestellt, wenn die Lieferadresse keine eigene USt-IdNr. hat.',0,'D',0,'Y','Y','N','N','N','N','N','N','USt-IdNr. des Lieferempfängers erforderlich',90,0,0,1,1,TO_TIMESTAMP('2026-12-01 15:03:00','YYYY-MM-DD HH24:MI:SS'),100)
;

INSERT INTO AD_Field_Trl (AD_Language,AD_Field_ID,Description,Help,Name,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language,t.AD_Field_ID,t.Description,t.Help,t.Name,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Field t WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Field_ID=788242 AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Field_ID=t.AD_Field_ID)
;

/* DDL */ select update_FieldTranslation_From_AD_Name_Element(585644)
;

DELETE FROM AD_Element_Link WHERE AD_Field_ID=788242
;

/* DDL */ select AD_Element_Link_Create_Missing_Field(788242)
;

-- UI element next to IsEUOneStopShop
INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,Description,IsActive,IsAdvancedField,IsAllowFiltering,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,IsMultiLine,MultiLine_LinesCount,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,788242,0,143,540467,656567 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-01 15:03:30','YYYY-MM-DD HH24:MI:SS'),100,'Rechnung wird bei steuerfreier innergemeinschaftlicher Lieferung nicht fertiggestellt, wenn die Lieferadresse keine eigene USt-IdNr. hat.','Y','N','N','Y','N','N','N',0,'USt-IdNr. des Lieferempfängers erforderlich',40,0,0,TO_TIMESTAMP('2026-12-01 15:03:30','YYYY-MM-DD HH24:MI:SS'),100)
;
