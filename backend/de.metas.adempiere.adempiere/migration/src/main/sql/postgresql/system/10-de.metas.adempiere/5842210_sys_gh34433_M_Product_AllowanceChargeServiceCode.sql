-- M_Product.AllowanceChargeServiceCode: UN/EDIFACT 7161 service code (DI / RAA / FC) of a product whose invoice lines are
-- allowances or charges. Read by the EDI invoice export (INVOIC). Empty = no code.
-- IDs allocated from idserver.metas.de on 2026-12-22: AD_Reference 542171, AD_Ref_List 544427-544429, AD_Element 585765,
-- AD_Column 594049, AD_Field 789584, AD_UI_Element 657036

-- Reference list
INSERT INTO AD_Reference (AD_Client_ID, AD_Org_ID, AD_Reference_ID, Name, ValidationType, IsOrderByValue, EntityType, IsActive, Created, CreatedBy, Updated, UpdatedBy)
VALUES (0, 0, 542171 /*From ID Server*/, 'AllowanceChargeServiceCode', 'L', 'N', 'D', 'Y', TO_TIMESTAMP('2026-12-22 17:30:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 17:30:00','YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO AD_Reference_Trl (AD_Language, AD_Reference_ID, Name, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Reference_ID, t.Name, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Reference t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Reference_ID = 542171
  AND NOT EXISTS (SELECT 1 FROM AD_Reference_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Reference_ID = t.AD_Reference_ID)
;

UPDATE AD_Reference_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 17:30:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Reference_ID = 542171 AND AD_Language = 'de_DE'
;

UPDATE AD_Reference_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 17:30:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Reference_ID = 542171 AND AD_Language = 'de_CH'
;

UPDATE AD_Reference_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 17:30:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Reference_ID = 542171 AND AD_Language = 'en_US'
;

-- List entry DI
INSERT INTO AD_Ref_List (AD_Client_ID, AD_Org_ID, AD_Reference_ID, AD_Ref_List_ID, Value, ValueName, Name, EntityType, IsActive, Created, CreatedBy, Updated, UpdatedBy)
VALUES (0, 0, 542171, 544427 /*From ID Server*/, 'DI', 'DI', 'Rabatt (DI)', 'D', 'Y', TO_TIMESTAMP('2026-12-22 17:31:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 17:31:00','YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Ref_List_ID = 544427
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID)
;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 17:31:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Ref_List_ID = 544427 AND AD_Language IN ('de_DE', 'de_CH')
;
UPDATE AD_Ref_List_Trl SET Name = 'Discount (DI)', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 17:31:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Ref_List_ID = 544427 AND AD_Language = 'en_US'
;

-- List entry RAA
INSERT INTO AD_Ref_List (AD_Client_ID, AD_Org_ID, AD_Reference_ID, AD_Ref_List_ID, Value, ValueName, Name, EntityType, IsActive, Created, CreatedBy, Updated, UpdatedBy)
VALUES (0, 0, 542171, 544428 /*From ID Server*/, 'RAA', 'RAA', 'Rückvergütung (RAA)', 'D', 'Y', TO_TIMESTAMP('2026-12-22 17:32:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 17:32:00','YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Ref_List_ID = 544428
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID)
;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 17:32:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Ref_List_ID = 544428 AND AD_Language IN ('de_DE', 'de_CH')
;
UPDATE AD_Ref_List_Trl SET Name = 'Rebate (RAA)', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 17:32:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Ref_List_ID = 544428 AND AD_Language = 'en_US'
;

-- List entry FC
INSERT INTO AD_Ref_List (AD_Client_ID, AD_Org_ID, AD_Reference_ID, AD_Ref_List_ID, Value, ValueName, Name, EntityType, IsActive, Created, CreatedBy, Updated, UpdatedBy)
VALUES (0, 0, 542171, 544429 /*From ID Server*/, 'FC', 'FC', 'Frachtkosten (FC)', 'D', 'Y', TO_TIMESTAMP('2026-12-22 17:33:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 17:33:00','YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Ref_List_ID = 544429
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Ref_List_ID = t.AD_Ref_List_ID)
;

UPDATE AD_Ref_List_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 17:33:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Ref_List_ID = 544429 AND AD_Language IN ('de_DE', 'de_CH')
;
UPDATE AD_Ref_List_Trl SET Name = 'Freight charge (FC)', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 17:33:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Ref_List_ID = 544429 AND AD_Language = 'en_US'
;

-- AD_Element
INSERT INTO AD_Element (AD_Client_ID, AD_Org_ID, AD_Element_ID, ColumnName, Name, PrintName, Description, EntityType, IsActive, Created, CreatedBy, Updated, UpdatedBy)
VALUES (0, 0, 585765 /*From ID Server*/, 'AllowanceChargeServiceCode', 'EDI-Leistungscode (UN/EDIFACT 7161)', 'EDI-Leistungscode (UN/EDIFACT 7161)',
        'Code, mit dem ein Rabatt oder Zuschlag dieses Produkts im EDI-Rechnungsexport (INVOIC) als Kopf-Rabatt bzw. -Zuschlag gekennzeichnet wird. Leer = kein Code.',
        'D', 'Y', TO_TIMESTAMP('2026-12-22 17:40:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 17:40:00','YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help, PO_Name, PO_PrintName, PO_Description, PO_Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help, t.PO_Name, t.PO_PrintName, t.PO_Description, t.PO_Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Element t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Element_ID = 585765
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Element_ID = t.AD_Element_ID)
;

UPDATE AD_Element_Trl SET IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 17:40:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Element_ID = 585765 AND AD_Language IN ('de_DE', 'de_CH')
;
UPDATE AD_Element_Trl SET Name = 'EDI service code (UN/EDIFACT 7161)', PrintName = 'EDI service code (UN/EDIFACT 7161)', Description = 'Code that marks this product''s allowance or charge as a header allowance / charge in the EDI invoice export (INVOIC). Empty = no code.', IsTranslated = 'Y', Updated = TO_TIMESTAMP('2026-12-22 17:40:18','YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100 WHERE AD_Element_ID = 585765 AND AD_Language = 'en_US'
;

-- AD_Column (M_Product = AD_Table 208). CloningStrategy XX: a product copy keeps the code
INSERT INTO AD_Column (AD_Client_ID, AD_Org_ID, AD_Column_ID, AD_Element_ID, AD_Table_ID, AD_Reference_ID, AD_Reference_Value_ID, ColumnName, Name, Description, EntityType, FieldLength, CloningStrategy, PersonalDataCategory, SeqNo, Version, Created, CreatedBy, Updated, UpdatedBy, IsActive, IsAllowLogging, IsAlwaysUpdateable, IsAutoApplyValidationRule, IsAutocomplete, IsCalculated, IsDimension, IsEncrypted, IsForceIncludeInGeneratedModel, IsGenericZoomKeyColumn, IsGenericZoomOrigin, IsIdentifier, IsKey, IsLazyLoading, IsMandatory, IsParent, IsSelectionColumn, IsStaleable, IsSyncDatabase, IsTranslated, IsUpdateable, IsUseDocSequence)
VALUES (0, 0, 594049 /*From ID Server*/, 585765, 208, 17, 542171, 'AllowanceChargeServiceCode', 'EDI-Leistungscode (UN/EDIFACT 7161)', 'Code, mit dem ein Rabatt oder Zuschlag dieses Produkts im EDI-Rechnungsexport (INVOIC) als Kopf-Rabatt bzw. -Zuschlag gekennzeichnet wird. Leer = kein Code.', 'D', 3, 'XX', 'NP', 0, 0, TO_TIMESTAMP('2026-12-22 17:41:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 17:41:00','YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'Y', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'N', 'Y', 'N')
;

INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Column t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Column_ID = 594049
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Column_ID = t.AD_Column_ID)
;

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585765)
;

-- DDL
/* DDL */ SELECT public.db_alter_table('M_Product', 'ALTER TABLE public.M_Product ADD COLUMN AllowanceChargeServiceCode VARCHAR(3) CONSTRAINT AllowanceChargeServiceCode_Check CHECK (AllowanceChargeServiceCode IN (''DI'', ''RAA'', ''FC''))')
;

-- Field: window 140 "Produkt", tab 180, right after "Deposit Type"; not in grid
INSERT INTO AD_Field (AD_Client_ID, AD_Org_ID, AD_Field_ID, AD_Tab_ID, AD_Column_ID, Name, Description, EntityType, DisplayLength, SeqNo, SeqNoGrid, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly, IsHeading, IsReadOnly, IsSameLine, Created, CreatedBy, Updated, UpdatedBy)
VALUES (0, 0, 789584 /*From ID Server*/, 180, 594049, 'EDI-Leistungscode (UN/EDIFACT 7161)',
        'Code, mit dem ein Rabatt oder Zuschlag dieses Produkts im EDI-Rechnungsexport (INVOIC) als Kopf-Rabatt bzw. -Zuschlag gekennzeichnet wird. Leer = kein Code.',
        'D', 3, 437, 0, 'Y', 'Y', 'N', 'N', 'N', 'N', 'N', 'N', TO_TIMESTAMP('2026-12-22 17:42:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 17:42:00','YYYY-MM-DD HH24:MI:SS'), 100)
;

INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Name, Description, Help, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Field_ID, t.Name, t.Description, t.Help, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Field t
WHERE l.IsActive = 'Y' AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y') AND t.AD_Field_ID = 789584
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.AD_Field_ID = t.AD_Field_ID)
;

SELECT update_FieldTranslation_From_AD_Name_Element(585765)
;
DELETE FROM AD_Element_Link WHERE AD_Field_ID = 789584
;
SELECT AD_Element_Link_Create_Missing_Field(789584)
;

-- UI element: element group 1000015 (GTIN ... Deposit Type), after "Deposit Type" (SeqNo 100)
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Org_ID, AD_UI_Element_ID, AD_Tab_ID, AD_UI_ElementGroup_ID, AD_Field_ID, AD_UI_ElementType, Name, SeqNo, SeqNoGrid, SeqNo_SideList, IsActive, IsAdvancedField, IsDisplayed, IsDisplayedGrid, IsDisplayed_SideList, Created, CreatedBy, Updated, UpdatedBy)
VALUES (0, 0, 657036 /*From ID Server*/, 180, 1000015, 789584, 'F', 'EDI-Leistungscode (UN/EDIFACT 7161)', 110, 0, 0, 'Y', 'N', 'Y', 'N', 'N', TO_TIMESTAMP('2026-12-22 17:43:00','YYYY-MM-DD HH24:MI:SS'), 100, TO_TIMESTAMP('2026-12-22 17:43:00','YYYY-MM-DD HH24:MI:SS'), 100)
;
