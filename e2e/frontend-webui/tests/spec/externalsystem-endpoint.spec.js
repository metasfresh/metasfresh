import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import { FRONTEND_BASE_URL, FAST_ACTION_TIMEOUT, newUnique, SLOW_ACTION_TIMEOUT } from '../utils/common';
import { assertRecordIsValid, getFieldLabelFromLayout, getRecordData, getValidationStatus, getWindowLayout } from '../utils/WebAPIValidation';
import { Backend } from '../utils/Backend';
import { recordRejectedSaveReasons } from '../utils/ContractWindowHelpers';
import { LoginPage } from '../utils/pages/LoginPage';
import { loginWithMasterdataUser } from '../utils/LoginHelper';
import { columnTextsByFieldName, exportRecordsToExcel, fetchViewGridFieldNames, readXlsx } from '../utils/ExcelParser';
import {
  commitWindowField,
  expectStoredColumnValue,
  openNewWindowDocument,
  savedWindowRecordId,
  typeIntoWindowField,
} from '../utils/WindowFieldEntry';
import * as path from 'node:path';
import * as fs from 'node:fs';

/**
 * ExternalSystem_Endpoint — Transport Type E2E test suite.
 *
 * Tests the TransportType field display/mandatory logic on the
 * ExternalSystem_Endpoint window (AD_Window_ID=541967), across the HTTP, SFTP
 * and LOCAL_FILE transports:
 *
 * 1. TransportType=HTTP -> SFTP fields hidden, HTTP fields visible; and vice versa
 * 2. SftpAuthType=PASSWORD -> Password field visible; SftpAuthType=SSH_KEY -> SshPrivateKey field visible
 * 3. Create and save a full SFTP endpoint configuration
 * 4. AuthType=OAuth2 -> OAuth2 token URL + scope + credential fields visible
 * 5. Create and save a full OAuth2 HTTP endpoint configuration
 * 6. AuthType=OAuth (v1) -> the Password field is shown, and the endpoint saves without one
 * 7. TransportType=LOCAL_FILE -> root location, polling interval and filename pattern visible; hidden for HTTP/SFTP
 * 8. LOCAL_FILE root location is mandatory -> the endpoint stays invalid/unsaved until it is filled
 * 9. Switching transport away and back (LOCAL_FILE <-> SFTP) leaves no foreign transport values behind
 * 10. Switching HTTP + Basic -> SFTP + PASSWORD keeps the password, because both configurations show it
 * 11. The LOCAL_FILE field labels render in German and in English
 * 12. AuthType=FormToken -> response timeout and upload settings (file name pattern, charset) shown; file upload and array
 *     fan-out hidden; the content type stays offered but starts empty; the token is mandatory; switching the saved endpoint
 *     back shows the flags again, clears the timeout and the upload settings and keeps a chosen content type; an unknown upload charset is
 *     refused on save with the translated message (German and English)
 */

const EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID = 541967;

/**
 * The AuthType AD_Ref_List value for OAuth version 1 — "OAuth" and "OAuth2" are two distinct values
 * of that list, so naming this one keeps the scenario from being read as the OAuth2 one.
 */
const OAUTH_V1 = 'OAuth';


/**
 * Run `commit` — the action that makes the WebUI send `fieldName`'s value — and return once the
 * server has answered it.
 *
 * No field is entered until the one before it has been answered, so every field's PATCH is asserted
 * on its own.
 *
 * It deliberately stops at the response and does NOT also wait for the answer to be merged into the
 * form. The save bar's colour cannot express that — `indicator` reads `error` for as long as a
 * persisted document is invalid, which a half-filled form is — and the only DOM signal that could
 * was a `data-save-state` attribute on the indicator, i.e. a test affordance in production frontend
 * code. That area carries too much regression risk to take a change for a test's convenience, so the
 * affordance was dropped. The residual gap is narrow: Playwright auto-waits for actionability before
 * the next field's interaction, and every caller's next act is such an interaction. The one way a
 * response still being applied was observed to lose a typed value — a List dropdown pulling the caret
 * back — is closed by clicking into each field before typing (see {@link fillFieldLocator}).
 */
async function commitField(page, fieldName, commit) {
  await commitWindowField(page, EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, fieldName, commit);
}

/** Open the window on a brand-new record and wait until its draft document exists. */
async function openNewEndpoint(page) {
  await openNewWindowDocument(page, EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID);
}

/** What the WebUI shows for a stored password instead of its value. */
const MASKED_PASSWORD = '********';

/** server-side stored-value expectation: the stored Password column holds the typed value (pass/fail only, the value is never read back). */
async function expectStoredPassword(title, recordId, expectedValue) {
  await expectStoredColumnValue(title, { tableName: 'ExternalSystem_Endpoint', recordId, columnName: 'Password', expectedValue });
}

/**
 * The record id the WebUI put in the URL once the draft was given one. A NEW record is given one
 * even while it is invalid, so the id alone does not prove the row persisted — assert that via the
 * WebAPI.
 */
async function savedRecordId(page) {
  return savedWindowRecordId(page, EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID);
}

/**
 * Select a value from a List dropdown by its AD_Ref_List **Value**: the input is readonly, so click
 * the container to open the list, then the option carrying that Value as its test id. The rendered
 * caption is unusable — it is localized, and a server in developer mode prefixes it with `<Value>_`.
 */
async function selectListValue(page, fieldName, optionValue) {
  const container = page.locator(`.form-field-${fieldName}`);
  await container.locator('input').click();

  const option = page.getByTestId(`option-${optionValue}`);
  await option.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
  await commitField(page, fieldName, () => option.click());
}

/**
 * Directory the per-transport stills are written to, on top of being attached to the Allure
 * report. Left unset (the default, and always so in CI) only the Allure attachment is produced;
 * point it at a directory to also collect the stills as files for a review.
 */
const STILLS_DIR = process.env.WINDOW_EVIDENCE_DIR || '';

/**
 * Capture the rendered window as a still: always attached to the Allure report, and additionally
 * written to STILLS_DIR when that is configured.
 */
async function saveStill(page, filename) {
  const buffer = await page.screenshot({ fullPage: false });
  allure.attachment(filename, buffer, 'image/png');

  if (STILLS_DIR) {
    fs.mkdirSync(STILLS_DIR, { recursive: true });
    fs.writeFileSync(path.join(STILLS_DIR, filename), buffer);
  }
}

/**
 * True when a WebAPI field value means "not set", i.e. null, absent, an empty string or a lookup with
 * no `key`; anything else does not count as cleared.
 *
 * Ask it only about a column with no `AD_Column.DefaultValue`. Hiding such a column is what clears it
 * to SQL NULL; hiding one that HAS a default puts that default back instead, which is an equality
 * check against the value, not this.
 */
function emptyish(value) {
  if (value === null || value === undefined || value === '') {
    return true;
  }
  if (typeof value === 'object') {
    return value.key === null || value.key === undefined || value.key === '';
  }
  return false;
}

/**
 * Type `value` into `field` and hand it to the server.
 *
 * `fill()` only dispatches `input`, which these widgets answer with a local state update; the PATCH
 * comes from the blur. {@link commitField} wraps both so the response wait is armed before either
 * can fire.
 *
 * The field is clicked into first, the way a user does, because that click is what tells a
 * previously used dropdown that it lost the focus: a List widget learns that only from a click
 * outside it (or Tab), and until then it re-focuses itself whenever it re-renders — which every
 * PATCH response makes it do. `fill()` alone moves the caret without any such event, so a response
 * landing between its focus step and its typing pulled the caret back into the dropdown, the text
 * went nowhere, and this field's PATCH never came.
 */
async function fillFieldLocator(page, fieldName, field, value) {
  await field.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
  await commitField(page, fieldName, async () => {
    await field.click();
    await field.fill(value);
    await field.blur();
  });
}

/**
 * Fill a text input field by column name using the form-field CSS class pattern.
 */
async function fillTextField(page, fieldName, value) {
  return fillFieldLocator(page, fieldName, page.locator(`.form-field-${fieldName} input[type="text"]`), value);
}

/**
 * Fill a numeric input field by column name.
 */
async function fillNumericField(page, fieldName, value) {
  return fillFieldLocator(page, fieldName, page.locator(`.form-field-${fieldName} input`), value);
}

/**
 * Fill the Password field. It renders as a text or a password input depending on the widget's
 * reveal state, so both are accepted.
 */
async function fillPasswordField(page, value) {
  const field = page.locator('.form-field-Password input[type="text"], .form-field-Password input[type="password"]');
  return fillFieldLocator(page, 'Password', field, value);
}

/**
 * Fill the SSH private key. It renders as a textarea or an input depending on the widget type.
 */
async function fillSshPrivateKeyField(page, value) {
  const field = page.locator('.form-field-SshPrivateKey textarea, .form-field-SshPrivateKey input');
  return fillFieldLocator(page, 'SshPrivateKey', field, value);
}

test.describe('ExternalSystem Endpoint — SFTP Transport', () => {
  test.beforeEach(async ({ page }) => {
    // Of the roles this login offers, only "WebUI" has read-write access to the
    // ExternalSystem_Endpoint window (541967) — pick it explicitly rather than relying on the
    // dropdown's default ordering.
    await page.goto(`${FRONTEND_BASE_URL}/login`);
    await page.locator('.login-container').waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
    await page.locator('input[name="username"]').fill('metasfresh');
    await page.locator('input[name="password"]').fill('metasfresh');
    await page.locator('.btn-meta-success').click();

    // Either the login is through, or the server came back asking which role to use. Wait for
    // whichever of the two actually happens instead of guessing how long the round-trip takes.
    await page.waitForFunction(
      () =>
        !window.location.href.includes('/login') ||
        !!document.querySelector('.input-dropdown-container .input-field'),
      null,
      { timeout: SLOW_ACTION_TIMEOUT }
    );

    if (page.url().includes('/login')) {
      const roleDropdown = page.locator('.input-dropdown-container .input-field').first();
      if (await roleDropdown.isVisible().catch(() => false)) {
        await roleDropdown.click();
        const roleOption = page
          .locator('.input-dropdown-list-option')
          .filter({ hasText: /^WebUI, metasfresh, metasfresh AG$/ })
          .first();
        await roleOption.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
        await roleOption.dispatchEvent('mousedown');
        await page.keyboard.press('Escape');
        // The option list is gone once the pick has been taken and the dropdown closed.
        await page.locator('.input-dropdown-list-option').first().waitFor({ state: 'hidden', timeout: SLOW_ACTION_TIMEOUT });
      }
      await page.locator('.btn-meta-success').click();
    }
    await page.waitForURL((url) => !url.toString().includes('/login'), { timeout: SLOW_ACTION_TIMEOUT });
  });

  test('TransportType field visibility toggles SFTP/HTTP fields', async ({ page }) => {
    allure.epic('E0292: EDI');
    allure.tag('F00380: ExternalSystem Scripted-Import-Processor');
    allure.tag('F00380');
    allure.story('TransportType field display logic');
    allure.severity('critical');

    allure.description(`
## ExternalSystem_Endpoint — TransportType Display Logic

Tests that selecting TransportType=SFTP shows SFTP-specific fields
and hides HTTP fields, and vice versa.

1. Navigate to ExternalSystem_Endpoint window
2. Create a new record
3. Set TransportType=SFTP -> verify SFTP fields visible, HTTP fields hidden
4. Set TransportType=HTTP -> verify HTTP fields visible, SFTP fields hidden
    `);

    test.setTimeout(120000);

    // Navigate to the ExternalSystem_Endpoint window and create a new record
    await openNewEndpoint(page);

    // --- Test 1: Set TransportType = SFTP ---
    await selectListValue(page, 'TransportType', 'SFTP');

    // Verify SFTP fields are now visible
    await expect(page.locator('.form-field-SftpHost input[type="text"]')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    await expect(page.locator('.form-field-SftpPort input')).toBeVisible({ timeout: 5000 });
    await expect(page.locator('.form-field-SftpUsername input[type="text"]')).toBeVisible({ timeout: 5000 });
    await expect(page.locator('.form-field-SftpAuthType')).toBeVisible({ timeout: 5000 });
    await expect(page.locator('.form-field-SftpRemotePath input[type="text"]')).toBeVisible({ timeout: 5000 });
    await expect(page.locator('.form-field-SftpFilenamePattern input[type="text"]')).toBeVisible({ timeout: 5000 });

    // HTTP-only fields should be hidden when TransportType=SFTP
    await expect(page.locator('.form-field-ContentType')).toBeHidden({ timeout: 3000 });
    await expect(page.locator('.form-field-HttpEndPoint')).toBeHidden({ timeout: 3000 });
    await expect(page.locator('.form-field-OutboundHttpMethod')).toBeHidden({ timeout: 3000 });

    // --- Test 2: Set TransportType = HTTP ---
    await selectListValue(page, 'TransportType', 'HTTP');

    // HTTP fields should be visible
    await expect(page.locator('.form-field-ContentType')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    await expect(page.locator('.form-field-HttpEndPoint')).toBeVisible({ timeout: 5000 });
    await expect(page.locator('.form-field-OutboundHttpMethod')).toBeVisible({ timeout: 5000 });

    // SFTP fields should be hidden
    await expect(page.locator('.form-field-SftpHost')).toBeHidden({ timeout: 3000 });
    await expect(page.locator('.form-field-SftpPort')).toBeHidden({ timeout: 3000 });
    await expect(page.locator('.form-field-SftpUsername')).toBeHidden({ timeout: 3000 });
  });

  test('SftpAuthType toggles Password vs SSH key fields', async ({ page }) => {
    allure.epic('E0292: EDI');
    allure.tag('F00380: ExternalSystem Scripted-Import-Processor');
    allure.tag('F00380');
    allure.story('SftpAuthType field display logic');
    allure.severity('critical');

    allure.description(`
## ExternalSystem_Endpoint — SftpAuthType Display Logic

Tests that SftpAuthType=PASSWORD shows the Password field,
and SftpAuthType=SSH_KEY shows the SshPrivateKey field.
    `);

    test.setTimeout(120000);

    // Navigate and create new record
    await openNewEndpoint(page);

    // Set TransportType = SFTP first
    await selectListValue(page, 'TransportType', 'SFTP');

    // --- Test: Set SftpAuthType = PASSWORD ---
    await selectListValue(page, 'SftpAuthType', 'PASSWORD');

    // Password field should be visible
    const passwordField = page.locator('.form-field-Password input[type="text"], .form-field-Password input[type="password"]');
    await expect(passwordField).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });

    // SshPrivateKey should NOT be visible
    await expect(page.locator('.form-field-SshPrivateKey')).toBeHidden({ timeout: 3000 });

    // --- Test: Switch to SftpAuthType = SSH_KEY ---
    await selectListValue(page, 'SftpAuthType', 'SSH_KEY');

    // SshPrivateKey should now be visible
    await expect(page.locator('.form-field-SshPrivateKey textarea, .form-field-SshPrivateKey input')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });

    // Password should be hidden
    await expect(page.locator('.form-field-Password')).toBeHidden({ timeout: 3000 });
  });

  test('Create and save full SFTP endpoint configuration', async ({ page }) => {
    allure.epic('E0292: EDI');
    allure.tag('F00380: ExternalSystem Scripted-Import-Processor');
    allure.tag('F00380');
    allure.story('Full SFTP Configuration Flow');
    allure.severity('critical');

    allure.description(`
## ExternalSystem_Endpoint — Full SFTP Configuration

Creates a complete SFTP endpoint with all mandatory fields filled:
1. Navigate to window, create new record
2. Set Value, Type, TransportType=SFTP
3. Fill all SFTP fields (host, port, username, auth, password, remote path, filename)
4. Verify record saves successfully (URL changes from /NEW to record ID)
5. Verify saved field values persist
    `);

    test.setTimeout(120000);

    // Navigate and create new record
    await openNewEndpoint(page);

    // Value field is auto-generated by document sequence (IsUseDocSequence=Y) — skip it

    // Set TransportType = SFTP
    await selectListValue(page, 'TransportType', 'SFTP');

    // Fill mandatory SFTP fields
    await fillTextField(page, 'SftpHost', 'sftp.example.com');
    await fillNumericField(page, 'SftpPort', '22');
    await fillTextField(page, 'SftpUsername', 'testuser');

    // Set SftpAuthType = PASSWORD (mandatory when SFTP)
    await selectListValue(page, 'SftpAuthType', 'PASSWORD');

    // Fill password (mandatory when SFTP + SftpAuthType=PASSWORD)
    await fillPasswordField(page, 'secret123');

    // Fill remote path (mandatory when SFTP)
    await fillTextField(page, 'SftpRemotePath', '/outbound/edi');

    // Fill optional filename pattern
    await fillTextField(page, 'SftpFilenamePattern', 'export_{timestamp}.json');

    // The SFTP polling interval, plus the transport-agnostic archive directories.
    await fillNumericField(page, 'SftpPollingIntervalMs', '30000');
    await fillTextField(page, 'ProcessedDirectory', '/inbound/processed');
    await fillTextField(page, 'ErrorDirectory', '/inbound/error');

    const sftpRecordId = await savedRecordId(page);
    await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, sftpRecordId, 'after saving the SFTP endpoint');

    // Verify the saved field values are still present
    const sftpHostField = page.locator('.form-field-SftpHost input[type="text"]');
    const sftpUsernameField = page.locator('.form-field-SftpUsername input[type="text"]');
    const remotePathField = page.locator('.form-field-SftpRemotePath input[type="text"]');
    const filenamePatternField = page.locator('.form-field-SftpFilenamePattern input[type="text"]');

    await expect(sftpHostField).toHaveValue('sftp.example.com');
    await expect(sftpUsernameField).toHaveValue('testuser');
    await expect(remotePathField).toHaveValue('/outbound/edi');
    await expect(filenamePatternField).toHaveValue('export_{timestamp}.json');

    // The polling interval and the transport-agnostic archive directories persist too.
    // (integer field — tolerate any locale grouping separator between "30" and "000")
    await expect(page.locator('.form-field-SftpPollingIntervalMs input')).toHaveValue(/^30[.,\s ]?000$/);
    await expect(page.locator('.form-field-ProcessedDirectory input[type="text"]')).toHaveValue('/inbound/processed');
    await expect(page.locator('.form-field-ErrorDirectory input[type="text"]')).toHaveValue('/inbound/error');
  });

  test('AuthType=OAuth2 reveals OAuth2 token URL + scope + credential fields', async ({ page }) => {
    allure.epic('E0292: EDI');
    allure.tag('F00380: ExternalSystem Scripted-Import-Processor');
    allure.tag('F00380');
    allure.story('AuthType OAuth2 display logic');
    allure.severity('critical');

    allure.description(`
## ExternalSystem_Endpoint — AuthType=OAuth2 Display Logic

Tests that for an HTTP endpoint, selecting AuthType=OAuth2 reveals the OAuth2
token-endpoint URL + optional scope and the reused credential fields, and that
switching to a non-OAuth2 auth type (Token) hides the OAuth2-specific fields.

1. New record, TransportType=HTTP
2. AuthType=OAuth2 -> OAuthTokenUrl, OAuthScope, ClientId, LoginUsername, Password, IsFileUpload visible
3. AuthType=Token -> OAuthTokenUrl + OAuthScope hidden (AuthType-gated)
    `);

    test.setTimeout(120000);

    await openNewEndpoint(page);

    // HTTP transport, then OAuth2 auth
    await selectListValue(page, 'TransportType', 'HTTP');
    await selectListValue(page, 'AuthType', 'OAuth2');

    // OAuth2-specific fields appear
    await expect(page.locator('.form-field-OAuthTokenUrl input[type="text"]')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    await expect(page.locator('.form-field-OAuthScope input[type="text"]')).toBeVisible({ timeout: 5000 });

    // Reused credential fields show for OAuth2 (password grant needs client id + user + password)
    await expect(page.locator('.form-field-ClientId input[type="text"]')).toBeVisible({ timeout: 5000 });
    await expect(page.locator('.form-field-LoginUsername input[type="text"]')).toBeVisible({ timeout: 5000 });
    await expect(page.locator('.form-field-Password input')).toBeVisible({ timeout: 5000 });

    // IsFileUpload is HTTP-gated, so visible here
    await expect(page.locator('.form-field-IsFileUpload')).toBeVisible({ timeout: 5000 });

    // Switch to a non-OAuth2 HTTP auth type -> OAuth2 fields hide (proves AuthType-gating, not just HTTP-gating)
    await selectListValue(page, 'AuthType', 'Token');
    await expect(page.locator('.form-field-OAuthTokenUrl')).toBeHidden({ timeout: 3000 });
    await expect(page.locator('.form-field-OAuthScope')).toBeHidden({ timeout: 3000 });
  });

  test('Create and save full OAuth2 HTTP endpoint configuration', async ({ page }) => {
    allure.epic('E0292: EDI');
    allure.tag('F00380: ExternalSystem Scripted-Import-Processor');
    allure.tag('F00380');
    allure.story('Full OAuth2 Configuration Flow');
    allure.severity('critical');

    allure.description(`
## ExternalSystem_Endpoint — Full OAuth2 Configuration

Creates a complete HTTP + OAuth2 endpoint and verifies it saves (the mandatory
OAuthTokenUrl is accepted and the record persists).
    `);

    test.setTimeout(120000);

    await openNewEndpoint(page);

    // Value is auto-generated (IsUseDocSequence=Y) — skip it.
    // Type's AD_Field and AD_UI_Element are both inactive on this window; TransportType is the
    // single transport selector, so don't touch Type.
    await selectListValue(page, 'TransportType', 'HTTP');
    await selectListValue(page, 'AuthType', 'OAuth2');
    // OutboundHttpMethod is mandatory under HTTP and has NO default — must be set or the record stays invalid (never persists)
    await selectListValue(page, 'OutboundHttpMethod', 'POST');

    // HttpEndPoint is mandatory for HTTP.
    await fillTextField(page, 'HttpEndPoint', 'https://dw.example.com/DocuWare/Platform/FileCabinets/abc/Documents');

    // OAuth2 mandatory: token URL; plus the password-grant credentials
    await fillTextField(page, 'OAuthTokenUrl', 'https://dw.example.com/DocuWare/Platform/Identity/connect/token');
    await fillTextField(page, 'OAuthScope', 'docuware.platform');
    await fillTextField(page, 'ClientId', 'docuware.platform.net.client');
    await fillTextField(page, 'LoginUsername', 'svc-user');
    await fillPasswordField(page, 'svc-secret');

    const oauthRecordId = await savedRecordId(page);
    await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, oauthRecordId, 'after saving the OAuth2 HTTP endpoint');

    // Saved OAuth2 values persist
    await expect(page.locator('.form-field-OAuthTokenUrl input[type="text"]')).toHaveValue('https://dw.example.com/DocuWare/Platform/Identity/connect/token');
    await expect(page.locator('.form-field-OAuthScope input[type="text"]')).toHaveValue('docuware.platform');
  });

  test('AuthType=OAuth shows the password, and does not demand one', async ({ page }) => {
    allure.epic('E0292: EDI');
    allure.tag('F00380: ExternalSystem Scripted-Import-Processor');
    allure.tag('F00380');
    allure.tag('F9111: Reference Type Password');
    allure.tag('F9111');
    allure.story('AuthType OAuth display logic');
    allure.severity('critical');

    allure.description(`
## ExternalSystem_Endpoint — AuthType=OAuth (v1) shows the Password field

The route that prepares an OAuth request builds its token request from client id, client secret,
username AND password, so an HTTP + OAuth endpoint needs somewhere to put a password. The window
shows the field for that combination — and only shows it: Password's MandatoryLogic covers
HTTP + Basic, SFTP + PASSWORD and HTTP + OAuth2, not HTTP + OAuth, because the token request omits
a blank credential rather than failing.

1. New record, TransportType=HTTP, AuthType=OAuth -> the Password field is on screen
2. Fill only what HTTP demands, no password -> the endpoint is valid and saved
3. Type a password -> it reaches the record, so the field is not merely decorative
    `);

    test.setTimeout(180000);

    await openNewEndpoint(page);

    await selectListValue(page, 'TransportType', 'HTTP');
    // OAuth v1, NOT OAuth2 — see OAUTH_V1.
    await selectListValue(page, 'AuthType', OAUTH_V1);
    // Mandatory under HTTP and without a default — the record can never persist unless they are set.
    await selectListValue(page, 'OutboundHttpMethod', 'POST');
    await fillTextField(page, 'HttpEndPoint', 'https://example.com/api/packzettel');

    // The field the token request needs is on screen for this configuration ...
    await expect(page.locator('.form-field-Password input[type="text"], .form-field-Password input[type="password"]'))
      .toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });

    const oauthV1RecordId = await savedRecordId(page);

    // ... and nobody typed a password, yet the endpoint is complete: shown, not mandatory.
    await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, oauthV1RecordId, 'after configuring an HTTP + OAuth endpoint with no password');

    const oauthV1Record = await getRecordData(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), oauthV1RecordId);
    expect(oauthV1Record.fieldsByName.AuthType.value.key, 'the scenario must be running on OAuth v1, not OAuth2').toBe(OAUTH_V1);
    expect(emptyish(oauthV1Record.fieldsByName.Password.value), 'no password was typed, so the record must carry none').toBe(true);

    await saveStill(page, 'endpoint-window-HTTP-OAuth-password-shown.png');

    // A password typed into that field does reach the record — the field is editable, not just drawn.
    await fillPasswordField(page, 'oauth-secret');
    const withPassword = await getRecordData(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), oauthV1RecordId);
    // The WebUI never shows a stored password: it shows ********. What was stored is checked server-side.
    expect(withPassword.fieldsByName.Password.value, 'the WebUI must show a stored password as ********').toBe(MASKED_PASSWORD);
    await expectStoredPassword('the password an OAuth endpoint types must be stored', oauthV1RecordId, 'oauth-secret');
  });

  test('TransportType=LOCAL_FILE reveals root location, polling interval and filename pattern; HTTP and SFTP hide them', async ({ page }) => {
    allure.epic('E0292: EDI');
    allure.tag('F00380: ExternalSystem Scripted-Import-Processor');
    allure.tag('F00380');
    allure.story('TransportType LOCAL_FILE display logic');
    allure.severity('critical');

    allure.description(`
## ExternalSystem_Endpoint — TransportType=LOCAL_FILE Display Logic

The three local-file fields are gated by DisplayLogic on TransportType, so they must be
visible for LOCAL_FILE and hidden for every other transport.

1. New record, TransportType=LOCAL_FILE -> LocalRootLocation, Frequency, ImportFileNamePattern visible
2. Frequency carries its column default instead of coming up empty
3. TransportType=HTTP -> all three hidden, the HTTP fields visible
4. TransportType=SFTP -> all three hidden, the SFTP fields visible
5. Back to LOCAL_FILE -> all three visible again
    `);

    test.setTimeout(180000);

    await test.step('Open a new External System Endpoint', async () => {
      await openNewEndpoint(page);
    });

    await test.step('Select transport Local File — the three local-file fields appear', async () => {
      await selectListValue(page, 'TransportType', 'LOCAL_FILE');

      await expect(page.locator('.form-field-LocalRootLocation input[type="text"]')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
      await expect(page.locator('.form-field-Frequency input')).toBeVisible({ timeout: FAST_ACTION_TIMEOUT });
      await expect(page.locator('.form-field-ImportFileNamePattern input[type="text"]')).toBeVisible({ timeout: FAST_ACTION_TIMEOUT });
    });

    await test.step('The polling interval comes up pre-filled with its default, not empty', async () => {
      // Frequency defaults from AD_Column.DefaultValue rather than coming up empty
      // (integer widget — tolerate any locale grouping separator between "60" and "000").
      await expect(page.locator('.form-field-Frequency input')).toHaveValue(/^60[.,\s ]?000$/);
      await saveStill(page, 'endpoint-window-transport-LOCAL_FILE.png');
    });

    await test.step('Switch to transport HTTP — the local-file fields disappear', async () => {
      await selectListValue(page, 'TransportType', 'HTTP');

      await expect(page.locator('.form-field-LocalRootLocation')).toBeHidden({ timeout: FAST_ACTION_TIMEOUT });
      await expect(page.locator('.form-field-Frequency')).toBeHidden({ timeout: FAST_ACTION_TIMEOUT });
      await expect(page.locator('.form-field-ImportFileNamePattern')).toBeHidden({ timeout: FAST_ACTION_TIMEOUT });
      // ...and the HTTP fields are the ones on screen
      await expect(page.locator('.form-field-HttpEndPoint')).toBeVisible({ timeout: FAST_ACTION_TIMEOUT });

      await saveStill(page, 'endpoint-window-transport-HTTP.png');
    });

    await test.step('Switch to transport SFTP — the local-file fields stay hidden', async () => {
      await selectListValue(page, 'TransportType', 'SFTP');

      await expect(page.locator('.form-field-LocalRootLocation')).toBeHidden({ timeout: FAST_ACTION_TIMEOUT });
      await expect(page.locator('.form-field-Frequency')).toBeHidden({ timeout: FAST_ACTION_TIMEOUT });
      await expect(page.locator('.form-field-ImportFileNamePattern')).toBeHidden({ timeout: FAST_ACTION_TIMEOUT });
      await expect(page.locator('.form-field-SftpHost')).toBeVisible({ timeout: FAST_ACTION_TIMEOUT });

      await saveStill(page, 'endpoint-window-transport-SFTP.png');
    });

    await test.step('Back to Local File — the three fields are shown again', async () => {
      await selectListValue(page, 'TransportType', 'LOCAL_FILE');

      await expect(page.locator('.form-field-LocalRootLocation input[type="text"]')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
      await expect(page.locator('.form-field-Frequency input')).toBeVisible({ timeout: FAST_ACTION_TIMEOUT });
      await expect(page.locator('.form-field-ImportFileNamePattern input[type="text"]')).toBeVisible({ timeout: FAST_ACTION_TIMEOUT });
    });
  });

  test('LOCAL_FILE root location is mandatory — the endpoint stays unsaved until it is filled', async ({ page }) => {
    allure.epic('E0292: EDI');
    allure.tag('F00380: ExternalSystem Scripted-Import-Processor');
    allure.tag('F00380');
    allure.story('LOCAL_FILE mandatory logic');
    allure.severity('critical');

    allure.description(`
## ExternalSystem_Endpoint — LocalRootLocation MandatoryLogic

LocalRootLocation carries MandatoryLogic @TransportType/X@='LOCAL_FILE', so a local-file
endpoint with no directory to poll must not become a valid, saved record.

1. New record, TransportType=LOCAL_FILE, LocalRootLocation left empty -> the WebAPI reports
   the document invalid and names the missing field
2. Fill LocalRootLocation -> the record becomes valid and persists
    `);

    test.setTimeout(180000);

    await openNewEndpoint(page);

    await selectListValue(page, 'TransportType', 'LOCAL_FILE');

    // Nothing else is entered: the transport is set, the mandatory root location is not.
    const recordId = await savedRecordId(page);

    // The document must NOT be valid — the mandatory root location is missing.
    const invalidStatus = await getValidationStatus(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), recordId);
    expect(invalidStatus.valid, `expected the LOCAL_FILE endpoint to be invalid while LocalRootLocation is empty, got: ${JSON.stringify(invalidStatus)}`).toBe(false);
    expect(invalidStatus.missingFields.map((missing) => missing.field)).toContain('LocalRootLocation');

    await saveStill(page, 'endpoint-window-LOCAL_FILE-missing-root-location.png');

    // Filling it makes the record valid and saved.
    await fillTextField(page, 'LocalRootLocation', '/var/metasfresh/import/packzettel');

    await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, recordId, 'after filling the mandatory LocalRootLocation');
    await expect(page.locator('.form-field-LocalRootLocation input[type="text"]')).toHaveValue('/var/metasfresh/import/packzettel');

    await saveStill(page, 'endpoint-window-LOCAL_FILE-saved.png');
  });

  test('Switching transport away and back leaves no foreign transport values behind', async ({ page }) => {
    allure.epic('E0292: EDI');
    allure.tag('F00380: ExternalSystem Scripted-Import-Processor');
    allure.tag('F00380');
    allure.story('TransportType switch resets foreign transport fields');
    allure.severity('critical');

    allure.description(`
## ExternalSystem_Endpoint — switching TransportType resets the other transports' fields

A saved endpoint that is switched from one transport to another must not keep the previous
transport's configuration around: it is invisible in the window, so it would be a silent
stale configuration on the record.

1. Save a complete LOCAL_FILE endpoint: root location, filename pattern, and a 5-second polling
   interval the operator types over the column's default
2. Switch to SFTP and fill its mandatory fields -> the values the operator typed under LOCAL_FILE are
   gone from the record, the polling interval back at the column default nobody typed
3. Switch back to LOCAL_FILE and re-fill the root location -> the record is valid straight away: the
   polling interval is pre-filled with that same default, exactly as on a newly created endpoint
4. Override the pre-filled polling interval -> it takes; the SFTP settings are gone, its port back at
   the column default
    `);

    test.setTimeout(240000);

    await test.step('Save a complete Local File endpoint', async () => {
      await openNewEndpoint(page);

      await selectListValue(page, 'TransportType', 'LOCAL_FILE');
      await fillTextField(page, 'LocalRootLocation', '/var/metasfresh/import/packzettel');
      await fillTextField(page, 'ImportFileNamePattern', '{filename}_{timestamp}');
      // over the 60000 the column default pre-filled, so that what the transport switch leaves behind
      // below can only be the default and not this value left untouched
      await fillNumericField(page, 'Frequency', '5000');
    });

    const recordId = await savedRecordId(page);
    await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, recordId, 'after saving the LOCAL_FILE endpoint');

    const localFileRecord = await getRecordData(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), recordId);
    expect(localFileRecord.fieldsByName.LocalRootLocation.value).toBe('/var/metasfresh/import/packzettel');
    expect(localFileRecord.fieldsByName.ImportFileNamePattern.value).toBe('{filename}_{timestamp}');
    expect(localFileRecord.fieldsByName.Frequency.value).toBe(5000);

    await test.step('Switch the saved endpoint to SFTP and configure it', async () => {
      await selectListValue(page, 'TransportType', 'SFTP');
      await fillTextField(page, 'SftpHost', 'sftp.example.com');
      // deliberately not the column default of 22: the 22 asserted after the switch back can only be
      // the reset, where a typed 22 would read the same whether the reset ran or not
      await fillNumericField(page, 'SftpPort', '2222');
      await fillTextField(page, 'SftpUsername', 'testuser');
      // SSH-key auth on purpose: it needs no field that HTTP also uses, so this step exercises the
      // transport switch on its own. (Password auth works too — the record keeps a password entered in
      // the same save, because SFTP + PASSWORD shows that field — but then the scenario would be
      // testing two things at once.)
      await selectListValue(page, 'SftpAuthType', 'SSH_KEY');
      await fillSshPrivateKeyField(page, '-----BEGIN OPENSSH PRIVATE KEY-----');
      await fillTextField(page, 'SftpRemotePath', '/outbound/edi');
    });

    await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, recordId, 'after switching the endpoint to SFTP');

    const sftpRecord = await getRecordData(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), recordId);
    expect(sftpRecord.fieldsByName.TransportType.value.key).toBe('SFTP');
    expect(emptyish(sftpRecord.fieldsByName.LocalRootLocation.value), 'LocalRootLocation must be cleared when the endpoint leaves LOCAL_FILE').toBe(true);
    expect(emptyish(sftpRecord.fieldsByName.ImportFileNamePattern.value), 'ImportFileNamePattern must be cleared when the endpoint leaves LOCAL_FILE').toBe(true);
    // Frequency carries an AD_Column.DefaultValue, so leaving LOCAL_FILE resets it to that value rather
    // than clearing it: the 5-second interval typed above is gone, 60000 is what a new record would show.
    // 60000 here can only be the reset, never the typed value surviving.
    expect(sftpRecord.fieldsByName.Frequency.value, 'Frequency must be reset to its column default when the endpoint leaves LOCAL_FILE').toBe(60000);
    expect(sftpRecord.fieldsByName.SftpPort.value, 'the port the operator typed must be on the record before the switch back').toBe(2222);

    await saveStill(page, 'endpoint-window-switched-LOCAL_FILE-to-SFTP.png');

    await test.step('Switch back to Local File and re-enter only the root location', async () => {
      await selectListValue(page, 'TransportType', 'LOCAL_FILE');
      await fillTextField(page, 'LocalRootLocation', '/var/metasfresh/import/packzettel2');
    });

    // Nobody typed a polling interval in this step, and none is asked for: Frequency stands at the
    // AD_Column.DefaultValue the switch to SFTP put back, which is also what the window pre-fills on a
    // newly created LOCAL_FILE endpoint. Its MandatoryLogic is therefore already satisfied.
    await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, recordId, 'after switching the endpoint back to LOCAL_FILE');
    const backToLocalFileRecord = await getRecordData(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), recordId);
    expect(backToLocalFileRecord.fieldsByName.Frequency.value, 'Frequency must come back pre-filled with its column default').toBe(60000);
    await expect(page.locator('.form-field-Frequency input')).toHaveValue(/^60[.,\s ]?000$/);

    await saveStill(page, 'endpoint-window-switched-back-to-LOCAL_FILE.png');

    await test.step('Override the pre-filled polling interval', async () => {
      await fillNumericField(page, 'Frequency', '30000');
    });

    await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, recordId, 'after overriding the polling interval');

    const pollableAgainRecord = await getRecordData(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), recordId);
    expect(pollableAgainRecord.fieldsByName.TransportType.value.key).toBe('LOCAL_FILE');
    expect(pollableAgainRecord.fieldsByName.LocalRootLocation.value).toBe('/var/metasfresh/import/packzettel2');
    expect(pollableAgainRecord.fieldsByName.Frequency.value, 'a pre-filled default must still be overridable by the operator').toBe(30000);
    expect(emptyish(pollableAgainRecord.fieldsByName.SftpHost.value), 'SftpHost must be cleared when the endpoint leaves SFTP').toBe(true);
    expect(emptyish(pollableAgainRecord.fieldsByName.SftpUsername.value), 'SftpUsername must be cleared when the endpoint leaves SFTP').toBe(true);
    expect(emptyish(pollableAgainRecord.fieldsByName.SftpRemotePath.value), 'SftpRemotePath must be cleared when the endpoint leaves SFTP').toBe(true);
    expect(emptyish(pollableAgainRecord.fieldsByName.SftpAuthType.value), 'SftpAuthType must be cleared when the endpoint leaves SFTP').toBe(true);
    expect(emptyish(pollableAgainRecord.fieldsByName.SshPrivateKey.value), 'SshPrivateKey must be cleared when the endpoint leaves SFTP').toBe(true);
    // SftpPort carries an AD_Column.DefaultValue, so leaving SFTP resets it to that value rather than
    // clearing it: the 2222 typed above is gone, 22 is what a new record would show. Because 2222 is not
    // the default, 22 here can only be the reset.
    expect(pollableAgainRecord.fieldsByName.SftpPort.value, 'SftpPort must be reset to its column default when the endpoint leaves SFTP').toBe(22);

    await saveStill(page, 'endpoint-window-switched-back-to-LOCAL_FILE-interval-overridden.png');
  });

  test('Switching an HTTP endpoint to SFTP password authentication keeps the password', async ({ page }) => {
    allure.epic('E0292: EDI');
    allure.tag('F00380: ExternalSystem Scripted-Import-Processor');
    allure.tag('F00380');
    allure.tag('F9111: Reference Type Password');
    allure.tag('F9111');
    allure.story('A field the new configuration still shows keeps its value');
    allure.severity('critical');

    allure.description(`
## ExternalSystem_Endpoint — a still-visible field keeps its value across a transport switch

Password is the one field shown by more than one transport: HTTP + Basic, HTTP + OAuth,
HTTP + OAuth2 and SFTP + PASSWORD. Switching an endpoint between two of those configurations
must therefore NOT take the password away — the operator can still see the field, and a value
they cannot see is the only thing the clearing exists to prevent.

1. Save a complete HTTP + Basic endpoint, password included
2. Switch to SFTP and pick PASSWORD authentication, filling the SFTP settings
3. The password is still on the record and the field is still on screen — the endpoint is usable
4. Switch the SFTP authentication to SSH_KEY -> now the window hides the password, so it is cleared
    `);

    test.setTimeout(240000);

    await test.step('Save a complete HTTP + Basic endpoint with a password', async () => {
      await openNewEndpoint(page);

      await selectListValue(page, 'TransportType', 'HTTP');
      await selectListValue(page, 'AuthType', 'Basic');
      await selectListValue(page, 'OutboundHttpMethod', 'POST');
      await fillTextField(page, 'HttpEndPoint', 'https://example.com/api/orders');
      await fillTextField(page, 'LoginUsername', 'svc-user');
      await fillPasswordField(page, 'shared-secret');
    });

    const recordId = await savedRecordId(page);
    await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, recordId, 'after saving the HTTP + Basic endpoint');
    // The WebUI shows ********; the stored value is checked server-side.
    expect((await getRecordData(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), recordId)).fieldsByName.Password.value).toBe(MASKED_PASSWORD);
    await expectStoredPassword('the HTTP + Basic endpoint stores the typed password', recordId, 'shared-secret');

    await test.step('Switch the saved endpoint to SFTP with password authentication', async () => {
      await selectListValue(page, 'TransportType', 'SFTP');
      await selectListValue(page, 'SftpAuthType', 'PASSWORD');
      await fillTextField(page, 'SftpHost', 'sftp.example.com');
      await fillNumericField(page, 'SftpPort', '22');
      await fillTextField(page, 'SftpUsername', 'sftpuser');
      await fillTextField(page, 'SftpRemotePath', '/outbound/edi');
    });

    // The window still shows the password field under SFTP + PASSWORD ...
    await expect(page.locator('.form-field-Password input[type="text"], .form-field-Password input[type="password"]'))
      .toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    // ... so the value must still be there. Nobody re-typed it in this step.
    const sftpRecord = await getRecordData(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), recordId);
    expect(sftpRecord.fieldsByName.TransportType.value.key).toBe('SFTP');
    // The WebUI shows ********; the stored value must still be the typed one.
    expect(sftpRecord.fieldsByName.Password.value, 'the WebUI must show the kept password as ********').toBe(MASKED_PASSWORD);
    await expectStoredPassword('the password must survive a switch into a configuration that still shows it', recordId, 'shared-secret');
    // ... and with it the endpoint is complete, not left invalid pending a re-typed password
    await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, recordId, 'after switching the endpoint to SFTP + PASSWORD');
    // the HTTP-only settings are gone, though
    expect(emptyish(sftpRecord.fieldsByName.HttpEndPoint.value), 'HttpEndPoint must be cleared when the endpoint leaves HTTP').toBe(true);
    expect(emptyish(sftpRecord.fieldsByName.AuthType.value), 'AuthType must be cleared when the endpoint leaves HTTP').toBe(true);
    expect(emptyish(sftpRecord.fieldsByName.LoginUsername.value), 'LoginUsername must be cleared when the endpoint leaves HTTP').toBe(true);

    await saveStill(page, 'endpoint-window-switched-HTTP-to-SFTP-password-kept.png');

    // The SSH key has to be entered in this step: it is mandatory under SFTP + SSH_KEY, so without it
    // the record is invalid, the WebUI never saves it, and the interceptor never runs at all.
    await test.step('Switch the SFTP authentication to SSH key', async () => {
      await selectListValue(page, 'SftpAuthType', 'SSH_KEY');
      await fillSshPrivateKeyField(page, '-----BEGIN OPENSSH PRIVATE KEY-----');
    });

    await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, recordId, 'after switching the endpoint to SFTP + SSH_KEY');

    // SFTP + SSH_KEY hides the password, so now — and only now — it is taken away
    await expect(page.locator('.form-field-Password')).toBeHidden({ timeout: SLOW_ACTION_TIMEOUT });
    const sshKeyRecord = await getRecordData(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), recordId);
    expect(emptyish(sshKeyRecord.fieldsByName.Password.value), 'the password must be cleared once the window stops showing it').toBe(true);

    await saveStill(page, 'endpoint-window-switched-SFTP-to-ssh-key.png');
  });
});

/** Tick an unticked checkbox field the way a user does (click on its box); waits for the PATCH. */
async function tickCheckbox(page, fieldName) {
  const checkbox = page.locator(`.form-field-${fieldName} input[type="checkbox"]`);
  await commitField(page, fieldName, () => page.locator(`.form-field-${fieldName} label.input-checkbox`).click());
  await expect(checkbox, `${fieldName} is ticked`).toBeChecked();
}

/** The fields an HTTP endpoint offers for every authentication type but FormToken. */
const NOT_OFFERED_FOR_FORM_TOKEN = ['IsFileUpload', 'IsArrayFanOut'];

/** The fields an HTTP endpoint offers for FormToken only: the response timeout and the settings of the uploaded file. */
const OFFERED_FOR_FORM_TOKEN_ONLY = ['FormTokenReadTimeoutSec', 'HttpFilenamePattern', 'HttpCharset'];

async function expectAuthTypeFields(page, { formToken }) {
  for (const fieldName of OFFERED_FOR_FORM_TOKEN_ONLY) {
    const field = page.locator(`.form-field-${fieldName}`);
    if (formToken) {
      await expect(field, `${fieldName} is offered for FormToken`).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    } else {
      await expect(field, `${fieldName} is offered for FormToken only`).toBeHidden({ timeout: SLOW_ACTION_TIMEOUT });
    }
  }
  for (const fieldName of NOT_OFFERED_FOR_FORM_TOKEN) {
    const field = page.locator(`.form-field-${fieldName}`);
    if (formToken) {
      await expect(field, `${fieldName} is not offered for FormToken`).toBeHidden({ timeout: SLOW_ACTION_TIMEOUT });
    } else {
      await expect(field, `${fieldName} is offered`).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    }
  }
  // the token itself is sent by both authentication types this scenario switches between, and both have a content type
  // (of the request body, or under FormToken of the uploaded file)
  await expect(page.locator('.form-field-AuthToken')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
  await expect(page.locator('.form-field-ContentType')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
}

/** The input of the content type dropdown: it shows the caption of the chosen value, and nothing when none is chosen. */
function contentTypeInput(page) {
  return page.locator('.form-field-ContentType input');
}

/** The start of the refusal of the upload charset "no-such-charset" (AD_Message 546129), per login language */
const UNKNOWN_CHARSET_REFUSAL = {
  de_DE: 'Upload-Zeichensatz "no-such-charset" ist kein Zeichensatz, in dem dieses System schreiben kann',
  en_US: 'Upload charset "no-such-charset" is no charset this system can write in',
};

const FORM_TOKEN_CASES = [
  { language: 'de_DE', label: 'German' },
  { language: 'en_US', label: 'English' },
];

test.describe('ExternalSystem Endpoint — FormToken authentication', () => {
  // the caption check below is about a desktop screen: at the default 1280 px most captions of this column are cut off
  test.use({ viewport: { width: 1920, height: 1080 } });

  FORM_TOKEN_CASES.forEach(({ language, label }) => {
    test(`switching to FormToken and back shows and hides its fields, and saves (${label})`, async ({ page }) => {
      allure.epic('E0292: EDI');
      allure.tag('F00380: ExternalSystem Scripted-Import-Processor');
      allure.tag('F00380');
      allure.story('AuthType FormToken display and mandatory logic');
      allure.severity('critical');

      allure.description(`
## ExternalSystem_Endpoint — AuthType=FormToken (${label})

0. On a new endpoint (content type application/json) tick array fan-out and file upload, then choose FormToken -> the content
   type is empty at once, before the first save; saved with both flags unticked and no content type; choosing Basic fills in
   application/json, choosing FormToken again empties it and it is not saved
1. Save an HTTP + Basic endpoint with content type application/xml, choose FormToken (content type empty, not saved) and Basic
   again -> application/xml is shown and stays stored
   Save an HTTP + Token endpoint with file upload and array fan-out ticked -> no response timeout or upload settings
2. Switch to FormToken -> response timeout and upload settings shown; file upload and array fan-out hidden and reset; the content
   type emptied (empty = text/plain)
3. Remove the token -> the endpoint is invalid; type it again, a timeout and the upload settings (file name pattern, charset,
   content type text/csv) -> saved; the unknown charset "no-such-charset" is refused on save with the translated message;
   choosing SFTP and HTTP again before saving keeps text/csv
4. Switch back to Token -> the hidden flags are back, the timeout and the upload settings are gone and cleared, the content type
   text/csv is kept
      `);

      test.setTimeout(240000);

      const masterdata = await Backend.createMasterdata({
        request: { login: { user: { language } } },
      });
      await LoginPage.goto();
      await LoginPage.login(masterdata.login.user);
      await LoginPage.expectLoggedIn();

      await test.step('A flag ticked on a new endpoint before FormToken is chosen is not kept', async () => {
        await openNewEndpoint(page);
        await selectListValue(page, 'TransportType', 'HTTP');
        await tickCheckbox(page, 'IsArrayFanOut');
        await tickCheckbox(page, 'IsFileUpload');
        // the new record starts at the column default, the content type of a JSON request body
        await expect(contentTypeInput(page), 'a new HTTP endpoint shows the content type default').toHaveValue(/application\/json/);
        await selectListValue(page, 'AuthType', 'FormToken');
        // before the first save (endpoint URL, method and token are still missing): no content type was chosen for the file
        await expect(contentTypeInput(page), 'choosing FormToken empties the content type at once').toHaveValue('');
        await selectListValue(page, 'OutboundHttpMethod', 'POST');
        await fillTextField(page, 'HttpEndPoint', 'https://example.com/api/upload');
        await fillTextField(page, 'AuthToken', 'new-record-token');
        const newRecordId = await savedRecordId(page);
        await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, newRecordId, 'after saving the new FormToken endpoint');
        const fields = (await getRecordData(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), newRecordId)).fieldsByName;
        expect(fields.IsArrayFanOut.value, 'the hidden array fan-out flag must not be saved ticked').toBe(false);
        expect(fields.IsFileUpload.value, 'the hidden file-upload flag must not be saved ticked').toBe(false);
        expect(emptyish(fields.ContentType.value), 'a new FormToken endpoint has no content type (the upload sends text/plain)').toBe(true);

        // Basic (not saved: user name and password are missing) needs a content type, so the window fills in the default; choosing
        // FormToken again takes it away, and the endpoint is saved without one
        await selectListValue(page, 'AuthType', 'Basic');
        await expect(contentTypeInput(page), 'Basic gets the content type default').toHaveValue(/application\/json/);
        await selectListValue(page, 'AuthType', 'FormToken');
        await expect(contentTypeInput(page), 'choosing FormToken again empties the default filled in meanwhile').toHaveValue('');
        await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, newRecordId, 'after choosing Basic and FormToken again');
        await page.reload();
        const fieldsAfterBasic = (await getRecordData(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), newRecordId)).fieldsByName;
        expect(fieldsAfterBasic.AuthType.value.key).toBe('FormToken');
        expect(emptyish(fieldsAfterBasic.ContentType.value), 'the FormToken endpoint is saved without the default filled in meanwhile').toBe(true);
      });

      await test.step('A Basic endpoint taken to FormToken and back before saving keeps its content type', async () => {
        await openNewEndpoint(page);
        await selectListValue(page, 'TransportType', 'HTTP');
        await selectListValue(page, 'AuthType', 'Basic');
        await selectListValue(page, 'OutboundHttpMethod', 'POST');
        await fillTextField(page, 'HttpEndPoint', 'https://example.com/api/xml');
        await fillTextField(page, 'LoginUsername', 'basic-user');
        await fillPasswordField(page, 'basic-secret');
        await selectListValue(page, 'ContentType', 'application/xml');
        const basicRecordId = await savedRecordId(page);
        await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, basicRecordId, 'after saving the Basic endpoint');
        await expectStoredColumnValue('the Basic endpoint stores its content type', {
          tableName: 'ExternalSystem_Endpoint', recordId: basicRecordId, columnName: 'ContentType', expectedValue: 'application/xml',
        });

        // FormToken is not saved (the token is missing); going back to Basic gives the stored content type back, not the default
        await selectListValue(page, 'AuthType', 'FormToken');
        await expect(contentTypeInput(page), 'choosing FormToken empties the content type').toHaveValue('');
        await selectListValue(page, 'AuthType', 'Basic');
        await expect(contentTypeInput(page), 'back on Basic, the stored content type is shown again').toHaveValue(/application\/xml/);
        await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, basicRecordId, 'after choosing FormToken and Basic again');
        await expectStoredColumnValue('the Basic endpoint still stores its content type', {
          tableName: 'ExternalSystem_Endpoint', recordId: basicRecordId, columnName: 'ContentType', expectedValue: 'application/xml',
        });
      });

      let recordId;
      await test.step('Save an HTTP + Token endpoint with file upload and array fan-out', async () => {
        await openNewEndpoint(page);
        await selectListValue(page, 'TransportType', 'HTTP');
        await selectListValue(page, 'AuthType', 'Token');
        await selectListValue(page, 'OutboundHttpMethod', 'POST');
        await fillTextField(page, 'HttpEndPoint', 'https://example.com/api/upload?output=json');
        await fillTextField(page, 'AuthToken', 'first-token');
        await tickCheckbox(page, 'IsFileUpload');
        await tickCheckbox(page, 'IsArrayFanOut');
        recordId = await savedRecordId(page);
        await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, recordId, 'after saving the HTTP + Token endpoint');
        await expectAuthTypeFields(page, { formToken: false });
      });

      const getFields = async () => (await getRecordData(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), recordId)).fieldsByName;

      await test.step('Switch to FormToken', async () => {
        await selectListValue(page, 'AuthType', 'FormToken');
        await expectAuthTypeFields(page, { formToken: true });
        await expect(contentTypeInput(page), 'switching to FormToken empties the content type of the request body').toHaveValue('');
        await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, recordId, 'after switching to FormToken');

        await page.reload();
        await expectAuthTypeFields(page, { formToken: true });
        const fields = await getFields();
        expect(fields.IsFileUpload.value, 'the hidden file-upload flag is reset').toBe(false);
        expect(fields.IsArrayFanOut.value, 'the hidden array fan-out flag is reset').toBe(false);
        expect(emptyish(fields.ContentType.value), 'the content type of the request body is no content type of the file').toBe(true);
      });

      await test.step('The token is mandatory', async () => {
        const token = page.locator('.form-field-AuthToken input[type="text"]');
        await fillFieldLocator(page, 'AuthToken', token, '');
        const status = await getValidationStatus(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), recordId);
        expect(status.valid, `a FormToken endpoint without token must be invalid: ${JSON.stringify(status)}`).toBe(false);
        expect(status.missingFields.map((missing) => missing.field)).toContain('AuthToken');
      });

      await test.step('Type the token and a response timeout, save', async () => {
        await fillTextField(page, 'AuthToken', 'form-token');
        await fillNumericField(page, 'FormTokenReadTimeoutSec', '120');
        await fillTextField(page, 'HttpFilenamePattern', 'orders_{recordid}_{timestamp}.txt');

        // a charset this system cannot write in is refused when it is saved, with the translated message
        const rejectedSaves = recordRejectedSaveReasons(page, EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID);
        await fillTextField(page, 'HttpCharset', 'no-such-charset');
        await rejectedSaves.stop();
        expect(rejectedSaves.reasons, 'saving an unknown upload charset is refused, with the translated message').toContainEqual(
          expect.stringContaining(UNKNOWN_CHARSET_REFUSAL[language])
        );

        await fillTextField(page, 'HttpCharset', 'windows-1252');
        await selectListValue(page, 'ContentType', 'text/csv');
        await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, recordId, 'after saving the FormToken endpoint');
        for (const [columnName, expectedValue] of [
          ['HttpFilenamePattern', 'orders_{recordid}_{timestamp}.txt'],
          ['HttpCharset', 'windows-1252'],
          ['ContentType', 'text/csv'],
        ]) {
          await expectStoredColumnValue(`the FormToken endpoint stores ${columnName}`, {
            tableName: 'ExternalSystem_Endpoint', recordId, columnName, expectedValue,
          });
        }

        await page.reload();
        await expect(page.locator('.form-field-FormTokenReadTimeoutSec input')).toHaveValue('120', { timeout: SLOW_ACTION_TIMEOUT });
        await expectStoredColumnValue('the FormToken endpoint stores the token', {
          tableName: 'ExternalSystem_Endpoint', recordId, columnName: 'AuthToken', expectedValue: 'form-token',
        });

        const timeoutLabel = page.locator('.form-field-FormTokenReadTimeoutSec label.form-control-label');
        // the expected caption comes from the window layout in the login language, not from a literal
        const timeoutCaption = getFieldLabelFromLayout(await getWindowLayout(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), 'FormTokenReadTimeoutSec');
        expect(timeoutCaption, 'the timeout field must be part of the window layout').toBeTruthy();
        await expect(timeoutLabel).toHaveText(timeoutCaption);
        expect(
          await timeoutLabel.evaluate((element) => element.scrollWidth <= element.clientWidth),
          'the timeout caption must not be cut off'
        ).toBe(true);
        await saveStill(page, `endpoint-window-FormToken-${language}.png`);
      });

      await test.step('Choosing SFTP and HTTP again before saving keeps the content type of the file', async () => {
        // SFTP without host, user and path is not saved; choosing HTTP again is no switch to FormToken
        await selectListValue(page, 'TransportType', 'SFTP');
        await selectListValue(page, 'TransportType', 'HTTP');
        await expect(contentTypeInput(page), 'the content type chosen for the file is still shown').toHaveValue(/text\/csv/);
        await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, recordId, 'after choosing SFTP and HTTP again');
        await expectStoredColumnValue('the FormToken endpoint still stores its content type', {
          tableName: 'ExternalSystem_Endpoint', recordId, columnName: 'ContentType', expectedValue: 'text/csv',
        });
      });

      await test.step('Switch back to Token', async () => {
        await selectListValue(page, 'AuthType', 'Token');
        await expectAuthTypeFields(page, { formToken: false });
        await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, recordId, 'after switching back to Token');

        await page.reload();
        await expectAuthTypeFields(page, { formToken: false });
        const fields = await getFields();
        expect(fields.AuthType.value.key).toBe('Token');
        expect(emptyish(fields.FormTokenReadTimeoutSec.value), 'the hidden timeout is cleared').toBe(true);
        expect(emptyish(fields.HttpFilenamePattern.value), 'the hidden file name pattern is cleared').toBe(true);
        expect(emptyish(fields.HttpCharset.value), 'the hidden charset is cleared').toBe(true);
        expect(fields.ContentType.value.key, 'a content type chosen for the file is kept').toBe('text/csv');
        await saveStill(page, `endpoint-window-FormToken-switched-back-to-Token-${language}.png`);
      });
    });
  });
});

/**
 * The captions the three LOCAL_FILE fields must render with, per language. "Abfrageintervall (ms)" /
 * "Polling Interval (ms)": the value is a delay in milliseconds between two polls, so it is an
 * interval, not a frequency, and it matches the SFTP transport's sibling field one column over. That
 * caption comes from a dedicated AD_Element via AD_Field.AD_Name_ID, so a missed translation
 * propagation shows up here as the other language's text.
 */
const LOCAL_FILE_LABEL_CASES = [
  {
    language: 'de_DE',
    label: 'German',
    captions: {
      LocalRootLocation: 'Lokales Stammverzeichnis',
      Frequency: 'Abfrageintervall (ms)',
      ImportFileNamePattern: 'Import-Dateinamensmuster',
    },
  },
  {
    language: 'en_US',
    label: 'English',
    captions: {
      LocalRootLocation: 'Local Root Location',
      Frequency: 'Polling Interval (ms)',
      ImportFileNamePattern: 'Import Filename Pattern',
    },
  },
];

test.describe('ExternalSystem Endpoint — LOCAL_FILE field labels per language', () => {
  LOCAL_FILE_LABEL_CASES.forEach(({ language, label, captions }) => {
    test(`LOCAL_FILE fields render their ${label} labels`, async ({ page }) => {
      allure.epic('E0292: EDI');
      allure.tag('F00380: ExternalSystem Scripted-Import-Processor');
      allure.tag('F00380');
      allure.story('TransportType field display logic');
      allure.severity('normal');

      allure.description(`
## ExternalSystem_Endpoint — LOCAL_FILE field captions (${label})

Selecting TransportType=LOCAL_FILE reveals the root location, polling interval and filename
pattern. This asserts each one renders with its ${label} caption, so a missing or half-applied
translation is caught instead of being eyeballed on a screenshot.
      `);

      // A fresh single-role user carries the language on its own record, which is what the
      // WebUI session reads -- there is no live language switch.
      const masterdata = await Backend.createMasterdata({
        request: { login: { user: { language } } },
      });

      await LoginPage.goto();
      await LoginPage.login(masterdata.login.user);
      await LoginPage.expectLoggedIn();

      await openNewEndpoint(page);

      await selectListValue(page, 'TransportType', 'LOCAL_FILE');

      for (const [fieldName, caption] of Object.entries(captions)) {
        const fieldLabel = page.locator(`.form-field-${fieldName} label.form-control-label`);
        await fieldLabel.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
        await expect(fieldLabel, `${fieldName} caption in ${language}`).toHaveText(caption);
      }

      await saveStill(page, `endpoint-window-transport-LOCAL_FILE-${language}.png`);
    });
  });
});

test.describe('ExternalSystem Endpoint — password in the grid and the Excel export', () => {
  test('Password is not in the endpoint grid and nowhere in its Excel export', async ({ page }) => {
    allure.epic('E0182: System Configuration');
    allure.tag('F9111: Reference Type Password');
    allure.tag('F9111');
    allure.story('A password appears in no grid cell and no Excel cell');
    allure.severity('critical');

    allure.description(`
## ExternalSystem_Endpoint — the password stays out of the grid and the Excel export

The endpoint window's grid has no Password column, so its Excel export ("Download selected"),
which writes exactly the grid's columns, has none either. This guards that the typed password
appears in no grid cell and in no cell of the export, while it is stored as typed.

1. Create a SFTP endpoint with PASSWORD authentication, typing the password
2. Record view: the WebUI shows the password masked; the stored value is the typed one
3. List view of that endpoint: no Password column, no cell holds the typed password
4. Excel export of that endpoint: no Password column, no cell holds the typed password
    `);

    test.setTimeout(240000);

    const typedPassword = `pw-${newUnique()}`;

    const masterdata = await Backend.createMasterdata({
      request: { login: { user: { language: 'en_US' } } },
    });
    await loginWithMasterdataUser(page, masterdata.login.user);

    await test.step('Create a SFTP endpoint with a typed password', async () => {
      await openNewEndpoint(page);
      await selectListValue(page, 'TransportType', 'SFTP');
      await typeIntoWindowField(page, EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, 'SftpHost', page.locator('.form-field-SftpHost input[type="text"]'), 'sftp.example.com');
      await typeIntoWindowField(page, EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, 'SftpUsername', page.locator('.form-field-SftpUsername input[type="text"]'), 'gridexcel');
      await selectListValue(page, 'SftpAuthType', 'PASSWORD');
      await typeIntoWindowField(
        page,
        EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID,
        'Password',
        page.locator('.form-field-Password input[type="text"], .form-field-Password input[type="password"]'),
        typedPassword
      );
      await typeIntoWindowField(page, EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, 'SftpRemotePath', page.locator('.form-field-SftpRemotePath input[type="text"]'), '/outbound/edi');
    });

    const recordId = await savedRecordId(page);
    await assertRecordIsValid(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, recordId, 'after saving the SFTP endpoint');

    let endpointValue;
    await test.step('Record view shows the password masked; it is stored as typed', async () => {
      await page.reload();
      const passwordInput = page.locator('.form-field-Password input');
      await passwordInput.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
      await expect(passwordInput, 'the record view must not show the typed password').not.toHaveValue(typedPassword);
      const record = await getRecordData(String(EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID), recordId);
      expect(record.fieldsByName.Password.value, 'the WebUI must get the password as ********').toBe(MASKED_PASSWORD);
      endpointValue = record.fieldsByName.Value.value;
      expect(endpointValue, 'the endpoint must have a search key').toBeTruthy();
      await expectStoredPassword('the endpoint stores the typed password', recordId, typedPassword);
    });

    let filePath;
    await test.step('Grid: no Password column, no cell with the typed password; export it', async () => {
      filePath = await exportRecordsToExcel(page, EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID, [Number(recordId)]);
      const row = page.locator(`tr[data-testid="table-row-${recordId}"]`);
      // positive control: the grid rendered the endpoint's search key column
      await expect(row.locator('td[data-cy="cell-Value"]'), 'the grid shows the endpoint').toHaveText(endpointValue);
      await expect(page.locator('th[data-testid="column-Password"]'), 'the endpoint grid has no Password column').toHaveCount(0);
      const gridHtml = await page.locator('table').first().evaluate((table) => table.outerHTML);
      expect(gridHtml.includes(typedPassword), 'the grid (cell texts and titles) must not contain the typed password').toBe(false);
    });

    await test.step('Excel: no Password column, no cell with the typed password', async () => {
      const workbook = await readXlsx(filePath);
      const gridFieldNames = await fetchViewGridFieldNames(page, EXTERNAL_SYSTEM_ENDPOINT_WINDOW_ID);
      allure.attachment('Excel export', JSON.stringify({ gridFieldNames, sheets: workbook.sheets }), 'application/json');
      expect(gridFieldNames, 'the grid layout has no Password column').not.toContain('Password');
      // positive control: the export holds the endpoint, in the grid layout's columns
      expect(columnTextsByFieldName(workbook.sheets[0], gridFieldNames, 'Value'), 'Value column of the export').toEqual([endpointValue]);
      expect(workbook.allTexts.some((text) => text.includes(typedPassword)), 'no cell of the export may contain the typed password').toBe(false);
    });
  });
});
