-- ExternalSystem_Endpoint, authentication type "FormToken" (the token is sent as a multipart/form-data field instead of a header):
--  * AD_Ref_List value FormToken.
--  * optional column FormTokenReadTimeoutSec: seconds to wait for the response to a FormToken upload; empty = 900 s (15 minutes).
--    Shown for FormToken only (no other authentication type reads it), so its caption does not repeat the authentication type.
--  * the token field is shown for FormToken as well, and is mandatory for it.
--  * the file-upload flag, the array fan-out and the content type are not offered for FormToken: the FormToken upload builds its own
--    multipart body of one file (the interceptor resets the hidden fields to their column defaults).

-- 1. AD_Ref_List FormToken (AuthType column is VARCHAR(10), the value has 9 characters)
INSERT INTO AD_Ref_List (AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy,
    AD_Reference_ID, AD_Ref_List_ID, Value, Name,
    EntityType, ValueName)
VALUES (0, 0, 'Y',
    TO_TIMESTAMP('2026-12-21 10:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-21 10:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    542017, 544424 /*From ID Server*/, 'FormToken', 'Formular-Token',
    'de.metas.externalsystem', 'FormToken');

INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, IsTranslated,
    AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, 'N',
    t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Ref_List_ID=544424
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt
                  WHERE tt.AD_Language=l.AD_Language AND tt.AD_Ref_List_ID=t.AD_Ref_List_ID);

UPDATE AD_Ref_List_Trl SET Name='Form token', IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-21 10:00:01', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Ref_List_ID=544424 AND AD_Language='en_US';

UPDATE AD_Ref_List_Trl SET IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-21 10:00:02', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Ref_List_ID=544424 AND AD_Language IN ('de_DE', 'de_CH');

UPDATE AD_Ref_List_Trl SET Name='Jeton de formulaire', IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-21 10:00:03', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Ref_List_ID=544424 AND AD_Language='fr_CH';

-- 2. AD_Element FormTokenReadTimeoutSec
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy,
    ColumnName, Name, PrintName, Description, Help, EntityType)
VALUES (585766 /*From ID Server*/, 0, 0, 'Y',
    TO_TIMESTAMP('2026-12-21 10:10:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-21 10:10:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    'FormTokenReadTimeoutSec', 'Antwort-Timeout (Sek.)', 'Antwort-Timeout (Sek.)',
    'Wartezeit in Sekunden auf die Antwort beim Upload mit dem Authentifizierungstyp Formular-Token.',
    'Leer: 900 Sekunden (15 Minuten). Wirkt nur beim Authentifizierungstyp Formular-Token.',
    'de.metas.externalsystem');

INSERT INTO AD_Element_Trl (AD_Element_ID, AD_Language, AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy, IsTranslated, Name, PrintName, Description, Help)
SELECT t.AD_Element_ID, l.AD_Language, t.AD_Client_ID, t.AD_Org_ID, 'Y',
    t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'N', t.Name, t.PrintName, t.Description, t.Help
FROM AD_Language l, AD_Element t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Element_ID=585766
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt
                  WHERE tt.AD_Language=l.AD_Language AND tt.AD_Element_ID=t.AD_Element_ID);

UPDATE AD_Element_Trl SET Name='Response timeout (sec)', PrintName='Response timeout (sec)',
    Description='Seconds to wait for the response to an upload with authentication type Form token.',
    Help='Empty: 900 seconds (15 minutes). Only applies to authentication type Form token.', IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-21 10:10:01', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Element_ID=585766;

UPDATE AD_Element_Trl SET IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-21 10:10:02', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID=585766;

-- 3. AD_Column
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
VALUES (594054 /*From ID Server*/, 0, 0, 'Y',
    TO_TIMESTAMP('2026-12-21 10:11:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-21 10:11:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    585766 /*From ID Server*/, 542551, 'FormTokenReadTimeoutSec', 'Antwort-Timeout (Sek.)', NULL, NULL,
    0, 'de.metas.externalsystem', 11,
    'N', 'Y', 'N', 'N', 'N', 'N',
    10, 'N', 'N',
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
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND c.AD_Column_ID=594054
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl ct
                  WHERE ct.AD_Language=l.AD_Language AND ct.AD_Column_ID=c.AD_Column_ID);

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585766, NULL);

SELECT public.db_alter_table('ExternalSystem_Endpoint', 'ALTER TABLE public.ExternalSystem_Endpoint ADD COLUMN FormTokenReadTimeoutSec INTEGER');

-- 4. AD_Field
INSERT INTO AD_Field (AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy,
    AD_Field_ID, AD_Tab_ID, AD_Column_ID,
    Name, Description, Help,
    IsDisplayed, IsReadOnly, IsMandatory, IsEncrypted,
    SeqNo, SeqNoGrid, DisplayLogic, EntityType, IsDisplayedGrid)
VALUES (0, 0, 'Y',
    TO_TIMESTAMP('2026-12-21 10:12:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-21 10:12:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    789587 /*From ID Server*/, 548506, 594054,
    'Antwort-Timeout (Sek.)', 'Wartezeit in Sekunden auf die Antwort beim Upload mit dem Authentifizierungstyp Formular-Token.',
    'Leer: 900 Sekunden (15 Minuten). Wirkt nur beim Authentifizierungstyp Formular-Token.',
    'Y', 'N', 'N', 'N',
    0, 0, '@TransportType/X@=''HTTP'' & @AuthType/X@=''FormToken''', 'de.metas.externalsystem', 'N');

INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Name, Description, Help, IsTranslated,
    AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Field_ID, t.Name, t.Description, t.Help, 'N',
    t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Field t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Field_ID=789587
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt
                  WHERE tt.AD_Language=l.AD_Language AND tt.AD_Field_ID=t.AD_Field_ID);

SELECT update_FieldTranslation_From_AD_Name_Element(585766);
DELETE FROM AD_Element_Link WHERE AD_Field_ID=789587;
SELECT AD_Element_Link_Create_Missing_Field(789587);

-- 5. AD_UI_Element in the HTTP group, after the OAuth scope
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID,
    AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive,
    IsAdvancedField, IsAllowFiltering, IsDisplayed, IsDisplayedGrid,
    IsDisplayed_SideList, IsMultiLine, MultiLine_LinesCount,
    Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789587, 0, 548506, 554995,
    657039 /*From ID Server*/, 'F',
    TO_TIMESTAMP('2026-12-21 10:13:00', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y',
    'N', 'N', 'Y', 'N',
    'N', 'N', 0,
    'Antwort-Timeout (Sek.)', 125, 0, 0,
    TO_TIMESTAMP('2026-12-21 10:13:00', 'YYYY-MM-DD HH24:MI:SS'), 100);

-- 6. The token field is shown for AuthType Token and FormToken
UPDATE AD_Field SET DisplayLogic='@TransportType/X@=''HTTP'' & (@AuthType/X@=''Token'' | @AuthType/X@=''FormToken'')',
    Updated=TO_TIMESTAMP('2026-12-21 10:14:00', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Field_ID=755946;

-- 6b. The file-upload flag is not offered for AuthType FormToken: that upload builds its own multipart body, the generic file-upload body
-- would replace it (the interceptor resets the flag when the authentication type changes to FormToken)
UPDATE AD_Field SET DisplayLogic='@TransportType/X@=''HTTP'' & @AuthType/X@!''FormToken''',
    Updated=TO_TIMESTAMP('2026-12-21 10:14:01', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Field_ID=780750;

-- 7. French texts (fr_CH), propagated to the column and field
UPDATE AD_Element_Trl SET IsTranslated = 'Y', Name = 'Délai de réponse (s)', PrintName = 'Délai de réponse (s)',
       Description = 'Temps d''attente en secondes de la réponse à un envoi avec le type d''authentification Jeton de formulaire.',
       Help = 'Vide : 900 secondes (15 minutes). S''applique uniquement au type d''authentification Jeton de formulaire.',
       Updated = TO_TIMESTAMP('2026-12-21 10:15:00', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy = 100
WHERE AD_Element_ID = 585766 AND AD_Language = 'fr_CH';
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585766, 'fr_CH');

-- 8. Array fan-out: hidden for HTTP + FormToken, shown under every other configuration
UPDATE AD_Field SET DisplayLogic='@TransportType/X@!''HTTP'' | @AuthType/X@!''FormToken''',
    Updated=TO_TIMESTAMP('2026-12-21 10:16:00', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Field_ID=7802600;

-- 9. Content type: hidden for FormToken
UPDATE AD_Field SET DisplayLogic='@TransportType/X@=''HTTP'' & @AuthType/X@!''FormToken''',
    Updated=TO_TIMESTAMP('2026-12-21 10:16:01', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Field_ID=774765;

-- 10. ExternalSystem_Endpoint.AuthToken: mandatory for HTTP + FormToken
UPDATE AD_Column SET MandatoryLogic='@TransportType/X@=''HTTP'' & @AuthType/X@=''FormToken''',
    Updated=TO_TIMESTAMP('2026-12-21 10:16:02', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Column_ID=591484;
