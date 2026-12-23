-- Cash journal (Kassenbuch, window 540722, tab 542037): show account (Konto) and tax (Steuer) per line.
-- Labels via existing elements: Account_ID (148: de Konto / en Account), C_Tax_ID (213: de Steuer / en Tax).
-- Placement: same element group as C_Payment_ID / C_Invoice_ID (543060). Grid order: C_Payment_ID < Konto < Steuer < C_Invoice_ID.

-- Field: Kassenbuch (window 540722) / tab 542037 -> Konto (C_ValidCombination_ID)
INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Name_ID,AD_Org_ID,AD_Tab_ID,Created,CreatedBy,DisplayLength,EntityType,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,SeqNo,SeqNoGrid,SortNo,SpanX,SpanY,Updated,UpdatedBy) VALUES (0,594052,789585 /*From ID Server*/,148,0,542037,TO_TIMESTAMP('2026-12-23 11:00:00','YYYY-MM-DD HH24:MI:SS'),100,0,'D','Y','Y','Y','N','N','N','N','N','Konto',152,152,0,1,1,TO_TIMESTAMP('2026-12-23 11:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;

INSERT INTO AD_Field_Trl (AD_Language,AD_Field_ID,Description,Help,Name,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language,t.AD_Field_ID,t.Description,t.Help,t.Name,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Field t WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Field_ID=789585 AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Field_ID=t.AD_Field_ID)
;

/* DDL */ select update_FieldTranslation_From_AD_Name_Element(148)
;

-- Field: Kassenbuch (window 540722) / tab 542037 -> Steuer (C_Tax_ID)
INSERT INTO AD_Field (AD_Client_ID,AD_Column_ID,AD_Field_ID,AD_Name_ID,AD_Org_ID,AD_Tab_ID,Created,CreatedBy,DisplayLength,EntityType,IsActive,IsDisplayed,IsDisplayedGrid,IsEncrypted,IsFieldOnly,IsHeading,IsReadOnly,IsSameLine,Name,SeqNo,SeqNoGrid,SortNo,SpanX,SpanY,Updated,UpdatedBy) VALUES (0,594053,789586 /*From ID Server*/,213,0,542037,TO_TIMESTAMP('2026-12-23 11:00:00','YYYY-MM-DD HH24:MI:SS'),100,0,'D','Y','Y','Y','N','N','N','N','N','Steuer',154,154,0,1,1,TO_TIMESTAMP('2026-12-23 11:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;

INSERT INTO AD_Field_Trl (AD_Language,AD_Field_ID,Description,Help,Name,IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language,t.AD_Field_ID,t.Description,t.Help,t.Name,'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Field t WHERE l.IsActive='Y' AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Field_ID=789586 AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Field_ID=t.AD_Field_ID)
;

/* DDL */ select update_FieldTranslation_From_AD_Name_Element(213)
;

-- Grid: make room after C_Payment_ID (relative shift of the elements behind it: CurrencyRate, C_Invoice_ID, C_BPartner_ID, AD_Org_ID)
UPDATE AD_UI_Element SET SeqNoGrid=SeqNoGrid+20, Updated=NOW(), UpdatedBy=100
WHERE AD_Tab_ID=542037 AND IsDisplayedGrid='Y'
  AND SeqNoGrid > (SELECT e.SeqNoGrid FROM AD_UI_Element e JOIN AD_Field f ON f.AD_Field_ID=e.AD_Field_ID WHERE e.AD_Tab_ID=542037 AND f.AD_Column_ID=(SELECT AD_Column_ID FROM AD_Column WHERE AD_Table_ID=393 AND ColumnName='C_Payment_ID'))
;

-- UI elements (form: between C_Payment_ID(80) and CurrencyRate(90); grid: 80 and 90, right after C_Payment_ID(70))
INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,IsActive,IsAdvancedField,IsAllowFiltering,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,IsMultiLine,MultiLine_LinesCount,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,789585,0,542037,543060,657037 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-23 11:00:00','YYYY-MM-DD HH24:MI:SS'),100,'Y','N','N','Y','Y','N','N',0,'Konto',83,80,0,TO_TIMESTAMP('2026-12-23 11:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;

INSERT INTO AD_UI_Element (AD_Client_ID,AD_Field_ID,AD_Org_ID,AD_Tab_ID,AD_UI_ElementGroup_ID,AD_UI_Element_ID,AD_UI_ElementType,Created,CreatedBy,IsActive,IsAdvancedField,IsAllowFiltering,IsDisplayed,IsDisplayedGrid,IsDisplayed_SideList,IsMultiLine,MultiLine_LinesCount,Name,SeqNo,SeqNoGrid,SeqNo_SideList,Updated,UpdatedBy) VALUES (0,789586,0,542037,543060,657038 /*From ID Server*/,'F',TO_TIMESTAMP('2026-12-23 11:00:00','YYYY-MM-DD HH24:MI:SS'),100,'Y','N','N','Y','Y','N','N',0,'Steuer',87,90,0,TO_TIMESTAMP('2026-12-23 11:00:00','YYYY-MM-DD HH24:MI:SS'),100)
;
