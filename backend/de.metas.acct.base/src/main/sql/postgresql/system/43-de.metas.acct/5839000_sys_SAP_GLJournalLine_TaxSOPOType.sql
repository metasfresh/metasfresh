-- Add SAP_GLJournalLine.TaxSOPOType (VAT direction: S = output VAT / sales, P = input VAT / purchase),
-- nullable CHAR(1), mandatory in the UI only while a tax is set; field placed right after C_Tax_ID.

-- AD_Reference (list container)
INSERT INTO AD_Reference (AD_Client_ID, IsActive, Created, CreatedBy, IsOrderByValue,
  Updated, UpdatedBy, AD_Reference_ID, ValidationType, Name, AD_Org_ID, EntityType)
VALUES (0, 'Y', TO_TIMESTAMP('2026-12-07 13:59:00','YYYY-MM-DD HH24:MI:SS'), 100, 'N',
  TO_TIMESTAMP('2026-12-07 13:59:00','YYYY-MM-DD HH24:MI:SS'), 100,
  542166 /*From ID Server*/, 'L', 'SAP_GLJournalLine_TaxSOPOType', 0, 'de.metas.acct');

INSERT INTO AD_Reference_Trl (AD_Language, AD_Reference_ID, Help, Name, Description,
  IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Reference_ID, t.Help, t.Name, t.Description,
  'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Reference t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y'
  AND t.AD_Reference_ID=542166
  AND NOT EXISTS (SELECT 1 FROM AD_Reference_Trl tt
    WHERE tt.AD_Language=l.AD_Language AND tt.AD_Reference_ID=t.AD_Reference_ID);

-- AD_Ref_List: S = output VAT (sales)
INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy,
  Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542166, 0, 'Y', TO_TIMESTAMP('2026-12-07 13:59:01','YYYY-MM-DD HH24:MI:SS'), 100,
  'Ausgangssteuer (Verkauf)',
  TO_TIMESTAMP('2026-12-07 13:59:01','YYYY-MM-DD HH24:MI:SS'), 100,
  544416 /*From ID Server*/, 'Sales', 'S', 0, 'de.metas.acct');

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description,
  IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description,
  'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y'
  AND t.AD_Ref_List_ID=544416
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt
    WHERE tt.AD_Language=l.AD_Language AND tt.AD_Ref_List_ID=t.AD_Ref_List_ID);

UPDATE AD_Ref_List_Trl SET IsTranslated='Y',
  Updated=TO_TIMESTAMP('2026-12-07 13:59:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Ref_List_ID=544416 AND AD_Language IN ('de_DE','de_CH');

UPDATE AD_Ref_List_Trl SET IsTranslated='Y', Name='Output VAT (sales)',
  Updated=TO_TIMESTAMP('2026-12-07 13:59:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Ref_List_ID=544416 AND AD_Language='en_US';

-- AD_Ref_List: P = input VAT (purchase)
INSERT INTO AD_Ref_List (AD_Reference_ID, AD_Client_ID, IsActive, Created, CreatedBy,
  Name, Updated, UpdatedBy, AD_Ref_List_ID, ValueName, Value, AD_Org_ID, EntityType)
VALUES (542166, 0, 'Y', TO_TIMESTAMP('2026-12-07 13:59:04','YYYY-MM-DD HH24:MI:SS'), 100,
  'Vorsteuer (Einkauf)',
  TO_TIMESTAMP('2026-12-07 13:59:04','YYYY-MM-DD HH24:MI:SS'), 100,
  544417 /*From ID Server*/, 'Purchase', 'P', 0, 'de.metas.acct');

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, Description,
  IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, t.Description,
  'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y'
  AND t.AD_Ref_List_ID=544417
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt
    WHERE tt.AD_Language=l.AD_Language AND tt.AD_Ref_List_ID=t.AD_Ref_List_ID);

UPDATE AD_Ref_List_Trl SET IsTranslated='Y',
  Updated=TO_TIMESTAMP('2026-12-07 13:59:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Ref_List_ID=544417 AND AD_Language IN ('de_DE','de_CH');

UPDATE AD_Ref_List_Trl SET IsTranslated='Y', Name='Input VAT (purchase)',
  Updated=TO_TIMESTAMP('2026-12-07 13:59:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Ref_List_ID=544417 AND AD_Language='en_US';

-- AD_Element
INSERT INTO AD_Element (AD_Client_ID, AD_Element_ID, AD_Org_ID, ColumnName, Created, CreatedBy,
  EntityType, IsActive, Name, PrintName, Description, Help, Updated, UpdatedBy)
VALUES (0, 585715 /*From ID Server*/, 0, 'TaxSOPOType',
  TO_TIMESTAMP('2026-12-07 14:00:00','YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.acct', 'Y',
  'USt-Richtung', 'USt-Richtung',
  'Ausgangssteuer (Verkauf) oder Vorsteuer (Einkauf)',
  'Legt fest, ob die Steuer der Zeile als Ausgangssteuer (Verkauf) oder als Vorsteuer (Einkauf) gebucht wird. Wird beim Wählen der Steuer automatisch vorgeschlagen und kann geändert werden. Pflicht, sobald eine Steuer gewählt ist.',
  TO_TIMESTAMP('2026-12-07 14:00:00','YYYY-MM-DD HH24:MI:SS'), 100);

INSERT INTO AD_Element_Trl (AD_Language, AD_Element_ID, Name, PrintName, Description, Help,
  IsTranslated, AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Element_ID, t.Name, t.PrintName, t.Description, t.Help,
  'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Element t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y'
  AND t.AD_Element_ID=585715
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt
    WHERE tt.AD_Language=l.AD_Language AND tt.AD_Element_ID=t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated='Y',
  Updated=TO_TIMESTAMP('2026-12-07 14:00:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585715 AND AD_Language IN ('de_DE','de_CH');

UPDATE AD_Element_Trl SET IsTranslated='Y',
  Name='VAT direction', PrintName='VAT direction',
  Description='Output VAT (sales) or input VAT (purchase)',
  Help='Defines whether the tax of the line is posted as output VAT (sales) or as input VAT (purchase). It is suggested automatically when the tax is chosen and can be changed. Required as soon as a tax is chosen.',
  Updated=TO_TIMESTAMP('2026-12-07 14:00:18','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585715 AND AD_Language='en_US';

-- AD_Column
INSERT INTO AD_Column (AD_Client_ID, AD_Column_ID, AD_Element_ID, AD_Org_ID,
  AD_Reference_ID, AD_Reference_Value_ID, AD_Table_ID, ColumnName, Created, CreatedBy,
  EntityType, FieldLength, IsActive, IsAlwaysUpdateable, IsEncrypted, IsIdentifier, IsKey,
  IsMandatory, MandatoryLogic, IsParent, IsSelectionColumn, IsSyncDatabase, IsTranslated, IsUpdateable,
  Name, SeqNo, Updated, UpdatedBy, Version, PersonalDataCategory)
VALUES (0, 593968 /*From ID Server*/, 585715, 0,
  17, 542166, 542276, 'TaxSOPOType',
  TO_TIMESTAMP('2026-12-07 14:01:00','YYYY-MM-DD HH24:MI:SS'), 100,
  'de.metas.acct', 1, 'Y', 'N', 'N', 'N', 'N',
  'N', '@C_Tax_ID/0@>0', 'N', 'N', 'Y', 'N', 'Y',
  'USt-Richtung', 0, TO_TIMESTAMP('2026-12-07 14:01:00','YYYY-MM-DD HH24:MI:SS'), 100, 0, 'NP');

INSERT INTO AD_Column_Trl (AD_Language, AD_Column_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID,
  Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Column_ID, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID,
  t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Column t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y'
  AND t.AD_Column_ID=593968
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl tt
    WHERE tt.AD_Language=l.AD_Language AND tt.AD_Column_ID=t.AD_Column_ID);

/* DDL */ SELECT update_Column_Translation_From_AD_Element(585715);

/* DDL */ SELECT public.db_alter_table('SAP_GLJournalLine', 'ALTER TABLE public.SAP_GLJournalLine ADD COLUMN TaxSOPOType CHAR(1)');

/* DDL */ SELECT public.db_alter_table('SAP_GLJournalLine', 'ALTER TABLE public.SAP_GLJournalLine ADD CONSTRAINT TaxSOPOType_Check CHECK (TaxSOPOType IN (''S'',''P''))');

-- AD_Field on tab 546731 (GL Journal Line (SAP) of window 541656)
INSERT INTO AD_Field (AD_Client_ID, AD_Column_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, Created, CreatedBy,
  DisplayLength, EntityType, IsActive, IsDisplayed, IsDisplayedGrid, IsEncrypted, IsFieldOnly,
  IsHeading, IsReadOnly, IsSameLine, Name, SeqNo, SeqNoGrid, Updated, UpdatedBy)
VALUES (0, 593968, 789524 /*From ID Server*/, 0, 546731,
  TO_TIMESTAMP('2026-12-07 14:02:00','YYYY-MM-DD HH24:MI:SS'), 100,
  1, 'de.metas.acct', 'Y', 'Y', 'Y', 'N', 'N', 'N', 'N', 'N', 'USt-Richtung', 65, 65,
  TO_TIMESTAMP('2026-12-07 14:02:00','YYYY-MM-DD HH24:MI:SS'), 100);

INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Description, Help, Name, IsTranslated,
  AD_Client_ID, AD_Org_ID, Created, Createdby, Updated, UpdatedBy)
SELECT l.AD_Language, t.AD_Field_ID, t.Description, t.Help, t.Name, 'N',
  t.AD_Client_ID, t.AD_Org_ID, t.Created, t.Createdby, t.Updated, t.UpdatedBy
FROM AD_Language l, AD_Field t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y'
  AND t.AD_Field_ID=789524
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt
    WHERE tt.AD_Language=l.AD_Language AND tt.AD_Field_ID=t.AD_Field_ID);

/* DDL */ SELECT update_FieldTranslation_From_AD_Name_Element(585715);

DELETE FROM AD_Element_Link WHERE AD_Field_ID=789524;

/* DDL */ SELECT AD_Element_Link_Create_Missing_Field(789524);

-- Layout: group 550195 (tax): new element directly after C_Tax_ID (single view 10 -> 20, grid 70 -> 80).
-- Make room: Description grid 80 -> 90; Parent_ID, SAP_DetermineTaxBase, SAP_CalculateTax single view +10.
UPDATE AD_UI_Element SET SeqNoGrid=90,
  Updated=TO_TIMESTAMP('2026-12-07 14:02:10','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_UI_Element_ID=614554;

UPDATE AD_UI_Element SET SeqNo=30,
  Updated=TO_TIMESTAMP('2026-12-07 14:02:11','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_UI_Element_ID=614566;

UPDATE AD_UI_Element SET SeqNo=40,
  Updated=TO_TIMESTAMP('2026-12-07 14:02:12','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_UI_Element_ID=614574;

UPDATE AD_UI_Element SET SeqNo=50,
  Updated=TO_TIMESTAMP('2026-12-07 14:02:13','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_UI_Element_ID=619282;

INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID,
  AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive, IsAdvancedField, IsDisplayed,
  IsDisplayedGrid, IsDisplayed_SideList, Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789524, 0, 546731, 550195, 656980 /*From ID Server*/, 'F',
  TO_TIMESTAMP('2026-12-07 14:02:30','YYYY-MM-DD HH24:MI:SS'), 100, 'Y', 'N', 'Y', 'Y', 'N',
  'VAT direction', 20, 80, 0, TO_TIMESTAMP('2026-12-07 14:02:30','YYYY-MM-DD HH24:MI:SS'), 100);
