-- ExternalSystem_Endpoint: optional SftpCharset column -- the charset the outbound SFTP file is written in.
-- Empty = Camel's default (unchanged behaviour); e.g. cp1252 for partners that require windows-1252.
--
-- IDs allocated from idserver.metas.de on 2026-12-07:
--   AD_Element 585713 /*From ID Server*/ (SftpCharset)
--   AD_Column  593966 /*From ID Server*/ (ExternalSystem_Endpoint.SftpCharset)
--   AD_Field   789519 /*From ID Server*/ (field on tab 548506)
--   AD_UI_Element 656975 /*From ID Server*/ (in SFTP group 554996, SeqNo 75)
--   AD_MigrationScript 5838910 (this script)

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy,
    ColumnName, Name, PrintName, Description, Help, EntityType)
VALUES (585713 /*From ID Server*/, 0, 0, 'Y',
    TO_TIMESTAMP('2026-12-07 10:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-07 10:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    'SftpCharset', 'SFTP-Zeichensatz', 'SFTP-Zeichensatz',
    'Zeichensatz, in dem die ausgehende SFTP-Datei geschrieben wird.', 'Name eines Java-Zeichensatzes, z.B. cp1252 oder UTF-8. Leer: Standard-Zeichensatz des Camel-SFTP-Endpunkts (unverändertes Verhalten). Nur für ausgehende Dateien.', 'de.metas.externalsystem')
ON CONFLICT (AD_Element_ID) DO NOTHING;

INSERT INTO AD_Element_Trl (AD_Element_ID, AD_Language, AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy, IsTranslated, Name, PrintName, Description, Help)
SELECT t.AD_Element_ID, l.AD_Language, t.AD_Client_ID, t.AD_Org_ID, 'Y',
    t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'N', t.Name, t.PrintName, t.Description, t.Help
FROM AD_Language l, AD_Element t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Element_ID=585713
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt
                  WHERE tt.AD_Language=l.AD_Language AND tt.AD_Element_ID=t.AD_Element_ID);

UPDATE AD_Element_Trl SET Name='SFTP Charset', PrintName='SFTP Charset',
    Description='Charset the outbound SFTP file is written in.', Help='Name of a Java charset, e.g. cp1252 or UTF-8. Empty: the default charset of the Camel SFTP endpoint (unchanged behaviour). Outbound files only.', IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-07 10:00:01', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Element_ID=585713;

UPDATE AD_Element_Trl SET IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-07 10:00:02', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID=585713;

INSERT INTO AD_Column (AD_Column_ID, AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy,
    AD_Element_ID, AD_Table_ID, ColumnName, Name, Description, Help,
    Version, EntityType, AD_Reference_ID,
    IsMandatory, IsUpdateable, IsAlwaysUpdateable, IsIdentifier, IsKey, IsParent,
    FieldLength, IsTranslated, IsSelectionColumn,
    PersonalDataCategory,
    CloningStrategy, FacetFilterSeqNo, IsAdvancedText, IsAllowLogging,
    IsAutoApplyValidationRule, IsAutocomplete, IsCalculated, IsDimension,
    IsDLMPartitionBoundary, IsEncrypted, IsExcludeFromZoomTargets, IsFacetFilter,
    IsForceIncludeInGeneratedModel, IsGenericZoomKeyColumn, IsGenericZoomOrigin,
    IsLazyLoading, IsRestAPICustomColumn, IsShowFilterIncrementButtons,
    IsShowFilterInline, IsStaleable, IsSyncDatabase, IsUseDocSequence, MaxFacetsToFetch,
    SelectionColumnSeqNo, SeqNo)
VALUES (593966 /*From ID Server*/, 0, 0, 'Y',
    TO_TIMESTAMP('2026-12-07 10:01:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-07 10:01:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    585713 /*From ID Server*/, 542551, 'SftpCharset', 'SFTP-Zeichensatz', NULL, NULL,
    0, 'de.metas.externalsystem', 10,
    'N', 'Y', 'N', 'N', 'N', 'N',
    40, 'N', 'N',
    'NP',
    'DC', 0, 'N', 'Y',
    'N', 'N', 'N', 'N',
    'N', 'N', 'Y', 'N',
    'N', 'N', 'N',
    'N', 'N', 'N',
    'N', 'N', 'N', 'N', 0,
    0, 0);

INSERT INTO AD_Column_Trl (AD_Column_ID, AD_Language, AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy, IsTranslated, Name)
SELECT c.AD_Column_ID, l.AD_Language, c.AD_Client_ID, c.AD_Org_ID, 'Y',
    c.Created, c.CreatedBy, c.Updated, c.UpdatedBy, 'N', c.Name
FROM AD_Language l, AD_Column c
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND c.AD_Column_ID=593966
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl ct
                  WHERE ct.AD_Language=l.AD_Language AND ct.AD_Column_ID=c.AD_Column_ID);

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585713, NULL);

ALTER TABLE ExternalSystem_Endpoint ADD COLUMN IF NOT EXISTS SftpCharset VARCHAR(40);

INSERT INTO AD_Field (AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy,
    AD_Field_ID, AD_Tab_ID, AD_Column_ID,
    Name, Description, Help,
    IsDisplayed, IsReadOnly, IsMandatory, IsEncrypted,
    SeqNo, SeqNoGrid, DisplayLogic, EntityType, IsDisplayedGrid)
VALUES (0, 0, 'Y',
    TO_TIMESTAMP('2026-12-07 10:02:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-07 10:02:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    789519 /*From ID Server*/, 548506, 593966,
    'SFTP-Zeichensatz', 'Zeichensatz, in dem die ausgehende SFTP-Datei geschrieben wird.', 'Name eines Java-Zeichensatzes, z.B. cp1252 oder UTF-8. Leer: Standard-Zeichensatz des Camel-SFTP-Endpunkts (unverändertes Verhalten). Nur für ausgehende Dateien.',
    'Y', 'N', 'N', 'N',
    0, 0, '@TransportType/X@=''SFTP''', 'de.metas.externalsystem', 'N');

INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Name, Description, Help, IsTranslated,
    AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Field_ID, t.Name, t.Description, t.Help, 'N',
    t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Field t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Field_ID=789519
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt
                  WHERE tt.AD_Language=l.AD_Language AND tt.AD_Field_ID=t.AD_Field_ID);

SELECT update_FieldTranslation_From_AD_Name_Element(585713);
DELETE FROM AD_Element_Link WHERE AD_Field_ID=789519;
SELECT AD_Element_Link_Create_Missing_Field(789519);

INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID,
    AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive,
    IsAdvancedField, IsAllowFiltering, IsDisplayed, IsDisplayedGrid,
    IsDisplayed_SideList, IsMultiLine, MultiLine_LinesCount,
    Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789519, 0, 548506, 554996,
    656975 /*From ID Server*/, 'F',
    TO_TIMESTAMP('2026-12-07 10:03:00', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y',
    'N', 'N', 'Y', 'N',
    'N', 'N', 0,
    'SFTP-Zeichensatz', 75, 0, 0,
    TO_TIMESTAMP('2026-12-07 10:03:00', 'YYYY-MM-DD HH24:MI:SS'), 100);

-- French texts of the element (fr_CH), propagated to the column and field
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Jeu de caractères SFTP', PrintName = 'Jeu de caractères SFTP',
       Description = 'Jeu de caractères dans lequel le fichier SFTP sortant est écrit.',
       Help = 'Nom d''un jeu de caractères Java, p. ex. cp1252 ou UTF-8. Vide : jeu de caractères par défaut du point de terminaison SFTP Camel (comportement inchangé). Uniquement pour les fichiers sortants.',
       Updated = TO_TIMESTAMP('2026-12-07 10:04:00', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Element_ID = 585713 AND AD_Language = 'fr_CH';
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585713, 'fr_CH');
