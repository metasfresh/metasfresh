-- ExternalSystem_Endpoint window, AuthType FormToken:
--  * "Array-Fan-Out" is not offered: one FormToken upload is one file.
--  * "Content type" is not offered: the FormToken upload sends the file as text/plain.
--  * the token is mandatory.
--  * the response timeout gets a caption that fits its column; the field is shown for FormToken only, so the caption does not repeat it.
-- The interceptor resets the hidden fields to their column defaults (ExternalSystemEndpointService holds a copy of the display logics).
--
--   AD_MigrationScript 5842440 /*From ID Server*/ (this script)

-- 1. Array-Fan-Out: hidden for HTTP + FormToken, shown under every other configuration
UPDATE AD_Field SET DisplayLogic='@TransportType/X@!''HTTP'' | @AuthType/X@!''FormToken''',
    Updated=TO_TIMESTAMP('2026-12-23 18:00:00', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Field_ID=7802600;

-- 2. Content type: hidden for FormToken
UPDATE AD_Field SET DisplayLogic='@TransportType/X@=''HTTP'' & @AuthType/X@!''FormToken''',
    Updated=TO_TIMESTAMP('2026-12-23 18:00:01', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Field_ID=774765;

-- 3. ExternalSystem_Endpoint.AuthToken: mandatory for HTTP + FormToken
UPDATE AD_Column SET MandatoryLogic='@TransportType/X@=''HTTP'' & @AuthType/X@=''FormToken''',
    Updated=TO_TIMESTAMP('2026-12-23 18:00:02', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Column_ID=591484;

-- 4. Shorter caption of the response timeout
UPDATE AD_Element_Trl SET Name='Antwort-Timeout (Sek.)', PrintName='Antwort-Timeout (Sek.)',
    Updated=TO_TIMESTAMP('2026-12-23 18:00:03', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585766 AND AD_Language IN ('de_DE', 'de_CH');

UPDATE AD_Element_Trl SET Name='Response timeout (sec)', PrintName='Response timeout (sec)',
    Updated=TO_TIMESTAMP('2026-12-23 18:00:04', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585766 AND AD_Language='en_US';

UPDATE AD_Element_Trl SET Name='Délai de réponse (s)', PrintName='Délai de réponse (s)',
    Updated=TO_TIMESTAMP('2026-12-23 18:00:05', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585766 AND AD_Language='fr_CH';

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585766, NULL);

UPDATE AD_UI_Element SET Name='Antwort-Timeout (Sek.)',
    Updated=TO_TIMESTAMP('2026-12-23 18:00:06', 'YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_UI_Element_ID=657039;
