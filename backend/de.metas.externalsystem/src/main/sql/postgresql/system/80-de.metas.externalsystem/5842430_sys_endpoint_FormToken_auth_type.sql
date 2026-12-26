-- ExternalSystem_Endpoint, authentication type "FormToken" (the token is sent as a multipart/form-data field instead of a header):
--  * AD_Ref_List value FormToken.
--  * optional column FormTokenReadTimeoutSec: seconds to wait for the response to a FormToken upload; empty = 900 s (15 minutes).
--    Shown for FormToken only (no other authentication type reads it), so its caption does not repeat the authentication type.
--  * the token field is shown for FormToken as well, and is mandatory for it.
--  * the file-upload flag and the array fan-out are not offered for FormToken: the FormToken upload builds its own multipart body of one
--    file (the interceptor resets the hidden fields to their column defaults).
--  * the settings of the uploaded file: optional columns HttpFilenamePattern and HttpCharset (shown for FormToken only), and the content
--    type, shown for FormToken as for every HTTP endpoint but not mandatory for it. Empty = {table}_{recordid}_{timestamp}.csv, UTF-8,
--    text/plain. The content type list gets text/plain and text/csv. A charset this system cannot write in is refused when it is saved
--    (AD_Message de.metas.externalsystem.endpoint.ExternalSystemEndpointService.UnknownHttpCharset).
--  * the physical column ContentType loses its database default (AD_Column.DefaultValue stays): a new FormToken endpoint is stored
--    without a content type instead of getting application/json from the database.
--  * the help of the endpoint URL says that a FormToken URL must be https: the token and the file travel in the form. Not checked by
--    the system.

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

-- 9. Content type: not mandatory for FormToken, where it is the content type of the uploaded file and empty means text/plain
--    (the field stays shown for every HTTP endpoint)
UPDATE AD_Column SET MandatoryLogic='@TransportType/X@=''HTTP'' & @AuthType/X@!''FormToken''',
    Updated=TO_TIMESTAMP('2026-12-21 10:16:01', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Column_ID=592116;

-- 10. ExternalSystem_Endpoint.AuthToken: mandatory for HTTP + FormToken
UPDATE AD_Column SET MandatoryLogic='@TransportType/X@=''HTTP'' & @AuthType/X@=''FormToken''',
    Updated=TO_TIMESTAMP('2026-12-21 10:16:02', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Column_ID=591484;

-- 11. Content type list: text/plain and text/csv, the content types of an uploaded text file
INSERT INTO AD_Ref_List (AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy,
    AD_Reference_ID, AD_Ref_List_ID, Value, Name,
    EntityType, ValueName)
VALUES (0, 0, 'Y',
    TO_TIMESTAMP('2026-12-21 10:17:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-21 10:17:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    542065, 544430 /*From ID Server*/, 'text/plain', 'text/plain',
    'de.metas.externalsystem', 'text_plain');

INSERT INTO AD_Ref_List (AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy,
    AD_Reference_ID, AD_Ref_List_ID, Value, Name,
    EntityType, ValueName)
VALUES (0, 0, 'Y',
    TO_TIMESTAMP('2026-12-21 10:17:01', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-21 10:17:01', 'YYYY-MM-DD HH24:MI:SS'), 100,
    542065, 544431 /*From ID Server*/, 'text/csv', 'text/csv',
    'de.metas.externalsystem', 'text_csv');

-- a content type reads the same in every language, so every row is final
INSERT INTO AD_Ref_List_Trl (AD_Language, AD_Ref_List_ID, Name, IsTranslated,
    AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Ref_List_ID, t.Name, 'Y',
    t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Ref_List t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Ref_List_ID IN (544430, 544431)
  AND NOT EXISTS (SELECT 1 FROM AD_Ref_List_Trl tt
                  WHERE tt.AD_Language=l.AD_Language AND tt.AD_Ref_List_ID=t.AD_Ref_List_ID);

-- 12. Content type field (its own element 585112): what it means for FormToken
UPDATE AD_Element_Trl SET Description='Content-Type der ausgehenden HTTP-Anfrage, beim Authentifizierungstyp Formular-Token der hochgeladenen Datei (nur Export).',
    Help='Beim Authentifizierungstyp Formular-Token: Content-Type der hochgeladenen Datei; leer: text/plain.', IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-21 10:17:10', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585112 AND AD_Language IN ('de_DE', 'de_CH');

UPDATE AD_Element_Trl SET Description='Content type of the outbound HTTP request, with authentication type Form token of the uploaded file (export only).',
    Help='With authentication type Form token: the content type of the uploaded file; empty: text/plain.', IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-21 10:17:11', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585112 AND AD_Language='en_US';

UPDATE AD_Element_Trl SET Description='Type de contenu de la requête HTTP sortante, avec le type d''authentification Jeton de formulaire du fichier envoyé (export uniquement).',
    Help='Avec le type d''authentification Jeton de formulaire : type de contenu du fichier envoyé ; vide : text/plain.', IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-21 10:17:12', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585112 AND AD_Language='fr_CH';

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585112, NULL);

-- 13. AD_Element HttpFilenamePattern and HttpCharset (named for the transport like the SFTP pair; shown for FormToken only)
INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy,
    ColumnName, Name, PrintName, Description, Help, EntityType)
VALUES (585768 /*From ID Server*/, 0, 0, 'Y',
    TO_TIMESTAMP('2026-12-21 10:18:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-21 10:18:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    'HttpFilenamePattern', 'Upload-Dateinamensmuster', 'Upload-Dateinamensmuster',
    'Muster für den Namen der hochgeladenen Datei beim Authentifizierungstyp Formular-Token. Platzhalter: {timestamp} = Sendezeitpunkt (yyyyMMdd_HHmmss), {documentno} = Belegnummer, {table} = Tabellenname, {recordid} = Datensatz-ID.',
    'Leer: {table}_{recordid}_{timestamp}.csv. Platzhalter in geschweiften Klammern werden beim Senden ersetzt, unbekannte bleiben unverändert. Beispiel: Export_{recordid}_{timestamp}.csv. Der Dateiname darf nur Zeichen aus ISO-8859-1 enthalten (Umlaute ja, z.B. kein €); sonst schlägt das Senden fehl.',
    'de.metas.externalsystem');

INSERT INTO AD_Element (AD_Element_ID, AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy,
    ColumnName, Name, PrintName, Description, Help, EntityType)
VALUES (585769 /*From ID Server*/, 0, 0, 'Y',
    TO_TIMESTAMP('2026-12-21 10:18:01', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-21 10:18:01', 'YYYY-MM-DD HH24:MI:SS'), 100,
    'HttpCharset', 'Upload-Zeichensatz', 'Upload-Zeichensatz',
    'Zeichensatz, in dem die Datei beim Authentifizierungstyp Formular-Token hochgeladen wird.',
    'Name eines Java-Zeichensatzes, z.B. windows-1252 oder UTF-8. Leer: UTF-8.',
    'de.metas.externalsystem');

INSERT INTO AD_Element_Trl (AD_Element_ID, AD_Language, AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy, IsTranslated, Name, PrintName, Description, Help)
SELECT t.AD_Element_ID, l.AD_Language, t.AD_Client_ID, t.AD_Org_ID, 'Y',
    t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'N', t.Name, t.PrintName, t.Description, t.Help
FROM AD_Language l, AD_Element t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Element_ID IN (585768, 585769)
  AND NOT EXISTS (SELECT 1 FROM AD_Element_Trl tt
                  WHERE tt.AD_Language=l.AD_Language AND tt.AD_Element_ID=t.AD_Element_ID);

UPDATE AD_Element_Trl SET IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-21 10:18:10', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language IN ('de_DE', 'de_CH') AND AD_Element_ID IN (585768, 585769);

UPDATE AD_Element_Trl SET Name='Upload file name pattern', PrintName='Upload file name pattern',
    Description='Pattern for the name of the uploaded file with authentication type Form token. Placeholders: {timestamp} = send time (yyyyMMdd_HHmmss), {documentno} = document number, {table} = table name, {recordid} = record ID.',
    Help='Empty: {table}_{recordid}_{timestamp}.csv. Placeholders in curly braces are replaced when the file is sent, unknown ones are left unchanged. Example: Export_{recordid}_{timestamp}.csv. The file name may only contain ISO-8859-1 characters (umlauts yes, € e.g. no); otherwise the send fails.',
    IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-21 10:18:11', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Element_ID=585768;

UPDATE AD_Element_Trl SET Name='Upload charset', PrintName='Upload charset',
    Description='Charset the file is uploaded in with authentication type Form token.',
    Help='Name of a Java charset, e.g. windows-1252 or UTF-8. Empty: UTF-8.',
    IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-21 10:18:12', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='en_US' AND AD_Element_ID=585769;

UPDATE AD_Element_Trl SET Name='Modèle de nom du fichier envoyé', PrintName='Modèle de nom du fichier envoyé',
    Description='Modèle pour le nom du fichier envoyé avec le type d''authentification Jeton de formulaire. Espaces réservés : {timestamp} = heure d''envoi (yyyyMMdd_HHmmss), {documentno} = numéro de document, {table} = nom de table, {recordid} = ID d''enregistrement.',
    Help='Vide : {table}_{recordid}_{timestamp}.csv. Les espaces réservés entre accolades sont remplacés à l''envoi, les inconnus restent inchangés. Exemple : Export_{recordid}_{timestamp}.csv. Le nom de fichier ne peut contenir que des caractères ISO-8859-1 (accents oui, € p. ex. non) ; sinon l''envoi échoue.',
    IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-21 10:18:13', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='fr_CH' AND AD_Element_ID=585768;

UPDATE AD_Element_Trl SET Name='Jeu de caractères de l''envoi', PrintName='Jeu de caractères de l''envoi',
    Description='Jeu de caractères dans lequel le fichier est envoyé avec le type d''authentification Jeton de formulaire.',
    Help='Nom d''un jeu de caractères Java, p. ex. windows-1252 ou UTF-8. Vide : UTF-8.',
    IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-21 10:18:14', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Language='fr_CH' AND AD_Element_ID=585769;

-- 14. AD_Column HttpFilenamePattern and HttpCharset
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
VALUES (594055 /*From ID Server*/, 0, 0, 'Y',
    TO_TIMESTAMP('2026-12-21 10:19:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-21 10:19:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    585768 /*From ID Server*/, 542551, 'HttpFilenamePattern', 'Upload-Dateinamensmuster', NULL, NULL,
    0, 'de.metas.externalsystem', 10,
    'N', 'Y', 'N', 'N', 'N', 'N',
    255, 'N', 'N',
    'NP',
    'DC', 0, 'N', 'Y',
    'N', 'N', 'N', 'N',
    'N', 'N', 'Y', 'N',
    'N', 'N', 'N',
    'N', 'N', 'N',
    'N', 'N', 'N', 'N', 0,
    0, 0);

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
VALUES (594056 /*From ID Server*/, 0, 0, 'Y',
    TO_TIMESTAMP('2026-12-21 10:19:01', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-21 10:19:01', 'YYYY-MM-DD HH24:MI:SS'), 100,
    585769 /*From ID Server*/, 542551, 'HttpCharset', 'Upload-Zeichensatz', NULL, NULL,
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
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND c.AD_Column_ID IN (594055, 594056)
  AND NOT EXISTS (SELECT 1 FROM AD_Column_Trl ct
                  WHERE ct.AD_Language=l.AD_Language AND ct.AD_Column_ID=c.AD_Column_ID);

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585768, NULL);
SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585769, NULL);

SELECT public.db_alter_table('ExternalSystem_Endpoint', 'ALTER TABLE public.ExternalSystem_Endpoint ADD COLUMN HttpFilenamePattern VARCHAR(255)');
SELECT public.db_alter_table('ExternalSystem_Endpoint', 'ALTER TABLE public.ExternalSystem_Endpoint ADD COLUMN HttpCharset VARCHAR(40)');

-- 15. AD_Field HttpFilenamePattern and HttpCharset: shown for FormToken only, the one HTTP authentication type that uploads a file of its own
INSERT INTO AD_Field (AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy,
    AD_Field_ID, AD_Tab_ID, AD_Column_ID,
    Name, Description, Help,
    IsDisplayed, IsReadOnly, IsMandatory, IsEncrypted,
    SeqNo, SeqNoGrid, DisplayLogic, EntityType, IsDisplayedGrid)
VALUES (0, 0, 'Y',
    TO_TIMESTAMP('2026-12-21 10:20:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-21 10:20:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    789588 /*From ID Server*/, 548506, 594055,
    'Upload-Dateinamensmuster', NULL, NULL,
    'Y', 'N', 'N', 'N',
    0, 0, '@TransportType/X@=''HTTP'' & @AuthType/X@=''FormToken''', 'de.metas.externalsystem', 'N');

INSERT INTO AD_Field (AD_Client_ID, AD_Org_ID, IsActive,
    Created, CreatedBy, Updated, UpdatedBy,
    AD_Field_ID, AD_Tab_ID, AD_Column_ID,
    Name, Description, Help,
    IsDisplayed, IsReadOnly, IsMandatory, IsEncrypted,
    SeqNo, SeqNoGrid, DisplayLogic, EntityType, IsDisplayedGrid)
VALUES (0, 0, 'Y',
    TO_TIMESTAMP('2026-12-21 10:20:01', 'YYYY-MM-DD HH24:MI:SS'), 100,
    TO_TIMESTAMP('2026-12-21 10:20:01', 'YYYY-MM-DD HH24:MI:SS'), 100,
    789589 /*From ID Server*/, 548506, 594056,
    'Upload-Zeichensatz', NULL, NULL,
    'Y', 'N', 'N', 'N',
    0, 0, '@TransportType/X@=''HTTP'' & @AuthType/X@=''FormToken''', 'de.metas.externalsystem', 'N');

INSERT INTO AD_Field_Trl (AD_Language, AD_Field_ID, Name, Description, Help, IsTranslated,
    AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Field_ID, t.Name, t.Description, t.Help, 'N',
    t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Field t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Field_ID IN (789588, 789589)
  AND NOT EXISTS (SELECT 1 FROM AD_Field_Trl tt
                  WHERE tt.AD_Language=l.AD_Language AND tt.AD_Field_ID=t.AD_Field_ID);

SELECT update_FieldTranslation_From_AD_Name_Element(585768);
SELECT update_FieldTranslation_From_AD_Name_Element(585769);
DELETE FROM AD_Element_Link WHERE AD_Field_ID IN (789588, 789589);
SELECT AD_Element_Link_Create_Missing_Field(789588);
SELECT AD_Element_Link_Create_Missing_Field(789589);

-- 16. AD_UI_Element in the HTTP group, after the response timeout
INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID,
    AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive,
    IsAdvancedField, IsAllowFiltering, IsDisplayed, IsDisplayedGrid,
    IsDisplayed_SideList, IsMultiLine, MultiLine_LinesCount,
    Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789588, 0, 548506, 554995,
    657040 /*From ID Server*/, 'F',
    TO_TIMESTAMP('2026-12-21 10:21:00', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y',
    'N', 'N', 'Y', 'N',
    'N', 'N', 0,
    'Upload-Dateinamensmuster', 130, 0, 0,
    TO_TIMESTAMP('2026-12-21 10:21:00', 'YYYY-MM-DD HH24:MI:SS'), 100);

INSERT INTO AD_UI_Element (AD_Client_ID, AD_Field_ID, AD_Org_ID, AD_Tab_ID, AD_UI_ElementGroup_ID,
    AD_UI_Element_ID, AD_UI_ElementType, Created, CreatedBy, IsActive,
    IsAdvancedField, IsAllowFiltering, IsDisplayed, IsDisplayedGrid,
    IsDisplayed_SideList, IsMultiLine, MultiLine_LinesCount,
    Name, SeqNo, SeqNoGrid, SeqNo_SideList, Updated, UpdatedBy)
VALUES (0, 789589, 0, 548506, 554995,
    657041 /*From ID Server*/, 'F',
    TO_TIMESTAMP('2026-12-21 10:21:01', 'YYYY-MM-DD HH24:MI:SS'), 100, 'Y',
    'N', 'N', 'Y', 'N',
    'N', 'N', 0,
    'Upload-Zeichensatz', 135, 0, 0,
    TO_TIMESTAMP('2026-12-21 10:21:01', 'YYYY-MM-DD HH24:MI:SS'), 100);

-- 17. AD_Message: a charset this system cannot write in is refused when the endpoint is saved ({0} = the charset name as saved).
--     The text is a java.text.MessageFormat pattern: a plain apostrophe would start a quoted section and swallow {0}, so the French text
--     uses the typographic apostrophe.
INSERT INTO AD_Message (AD_Client_ID, AD_Message_ID, AD_Org_ID, Created, CreatedBy, EntityType, IsActive, MsgText, MsgType, ErrorCode,
    Updated, UpdatedBy, Value)
VALUES (0, 546129 /*From ID Server*/, 0, TO_TIMESTAMP('2026-12-26 12:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100, 'de.metas.externalsystem', 'Y',
    'Upload-Zeichensatz "{0}" ist kein Zeichensatz, in dem dieses System schreiben kann. Bitte einen gültigen angeben, z.B. UTF-8 oder windows-1252.', 'E', 'EXTERNAL_SYSTEM_UNKNOWN_HTTP_CHARSET',
    TO_TIMESTAMP('2026-12-26 12:00:00', 'YYYY-MM-DD HH24:MI:SS'), 100,
    'de.metas.externalsystem.endpoint.ExternalSystemEndpointService.UnknownHttpCharset');

INSERT INTO AD_Message_Trl (AD_Language, AD_Message_ID, MsgText, MsgTip, IsTranslated,
    AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
SELECT l.AD_Language, t.AD_Message_ID, t.MsgText, t.MsgTip, 'N',
    t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
FROM AD_Language l, AD_Message t
WHERE l.IsActive='Y' AND l.IsSystemLanguage='Y' AND t.AD_Message_ID=546129
  AND NOT EXISTS (SELECT 1 FROM AD_Message_Trl tt
                  WHERE tt.AD_Language=l.AD_Language AND tt.AD_Message_ID=t.AD_Message_ID);

UPDATE AD_Message_Trl SET IsTranslated='Y',
    Updated=TO_TIMESTAMP('2026-12-26 12:00:01', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Message_ID=546129 AND AD_Language IN ('de_DE', 'de_CH');

UPDATE AD_Message_Trl SET MsgText='Upload charset "{0}" is no charset this system can write in. Please enter a valid one, e.g. UTF-8 or windows-1252.',
    IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-26 12:00:02', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Message_ID=546129 AND AD_Language='en_US';

UPDATE AD_Message_Trl SET MsgText='Le jeu de caractères de l’envoi « {0} » n’est pas un jeu de caractères dans lequel ce système peut écrire. Veuillez en indiquer un valide, p. ex. UTF-8 ou windows-1252.',
    IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-26 12:00:03', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Message_ID=546129 AND AD_Language='fr_CH';

-- 18. Endpoint URL (its own element 585109): a FormToken URL must be https, the token and the file travel in the form (not checked)
UPDATE AD_Element_Trl SET Help='Beim Authentifizierungstyp Formular-Token muss die URL mit https:// beginnen: Token und Datei gehen im Formular mit und wären über http unverschlüsselt. Das System prüft das nicht.',
    IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-26 12:01:00', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585109 AND AD_Language IN ('de_DE', 'de_CH');

UPDATE AD_Element_Trl SET Help='With authentication type Form token the URL must start with https://: the token and the file travel in the form and would be unencrypted over http. The system does not check this.',
    IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-26 12:01:01', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585109 AND AD_Language='en_US';

UPDATE AD_Element_Trl SET Help='Avec le type d''authentification Jeton de formulaire, l''URL doit commencer par https:// : le jeton et le fichier sont envoyés dans le formulaire et ne seraient pas chiffrés en http. Le système ne le vérifie pas.',
    IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-26 12:01:02', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585109 AND AD_Language='fr_CH';

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585109, NULL);

-- 19. ExternalSystem_Endpoint.ContentType: no database default, so a new FormToken endpoint is stored without a content type.
--     The interceptor empties the content type of a new FormToken endpoint, and the persistence layer leaves an empty column out of the
--     INSERT, so the database default application/json came back. AD_Column.DefaultValue stays application/json: the window still
--     pre-fills it, and every other HTTP authentication type requires a content type (MandatoryLogic). Existing rows are not changed.
--     nullclause (4th value) is SQL NULL: the column stays nullable; defaultclause (5th value) is the string 'NULL': DROP DEFAULT.
--     Note: running "synchronize column" on this column would derive the database default from AD_Column.DefaultValue again;
--     externalSystemEndpointDisplayLogic.feature then fails (a new FormToken endpoint stored with application/json).
INSERT INTO t_alter_column VALUES ('externalsystem_endpoint', 'ContentType', 'VARCHAR(40)', null, 'NULL');
