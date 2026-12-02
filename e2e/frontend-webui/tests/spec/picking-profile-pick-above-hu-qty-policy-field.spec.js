import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../utils/Backend';
import { LoginPage } from '../utils/pages/LoginPage';
import { MasterWindowPage } from '../utils/pages/MasterWindowPage';
import { getFieldData, getValidationStatus } from '../utils/WebAPIValidation';
import { ListWidget } from '../utils/widgets/ListWidget';
import { SLOW_ACTION_TIMEOUT, VERY_SLOW_ACTION_TIMEOUT } from '../utils/common';

/**
 * Mobile UI Kommissionierprofil (MobileUI_UserProfile_Picking) window, field "pick above HU qty policy".
 *
 * Verifies that the `PickAboveHUQtyPolicy` List field:
 * - is rendered in the picking-profile detail view
 * - can be changed from ALLOW to BLOCK and is saved via the standard PATCH flow
 * - persists after a page reload (end-state assertion on the stored reference list code)
 *
 * AD_Window_ID = 541743 (the picking profile is a per-client singleton record).
 * Column = MobileUI_UserProfile_Picking.PickAboveHUQtyPolicy, reference list codes AL (allow) / BL (block).
 */

const PICKING_PROFILE_WINDOW_ID = 541743;
const FIELD_NAME = 'PickAboveHUQtyPolicy';
const POLICY_ALLOW = 'AL';
const POLICY_BLOCK = 'BL';

// Language-invariant: the wrapper is selected by column name, not by caption text.
const FIELD_WRAPPER = `.form-field-${FIELD_NAME}`;

const testCases = [
  { language: 'en_US', label: 'English' },
  { language: 'de_DE', label: 'German' },
];

const getStoredPolicy = async (recordId) => {
  const field = await getFieldData(PICKING_PROFILE_WINDOW_ID, recordId, FIELD_NAME);
  return field.value && field.value.key;
};

test.describe('Mobile UI Kommissionierprofil window - pick above HU qty policy field', () => {
  testCases.forEach(({ language, label }) => {
    test(`PickAboveHUQtyPolicy renders, changes from ALLOW to BLOCK, and persists (${label})`, async ({ page }) => {
      allure.epic('E0105: Picking');
      allure.tag('F00230: MobileUI Picking');
      allure.tag('F00230');
      allure.story('Picking-profile pick above HU qty policy field renders and persists');
      allure.severity('normal');
      allure.description(`
## Picking-profile pick above HU qty policy field

Verifies that the \`${FIELD_NAME}\` (List) field on the Mobile UI Kommissionierprofil window
(AD_Window_ID = ${PICKING_PROFILE_WINDOW_ID}) renders, can be changed from ALLOW (${POLICY_ALLOW}) to BLOCK (${POLICY_BLOCK}),
saves via the standard PATCH, and keeps BLOCK after a page reload.

Language under test: ${language}.
      `);

      // 1. A login user of the given language; the profile (per-client singleton) is set to ALLOW, so the test starts from a known value.
      //    pickTo keeps at least one pick-to structure on the profile (MobileConfigPickingCommand rejects a profile with none).
      const masterdata = await Backend.createMasterdata({
        request: {
          login: { user: { language } },
          mobileConfig: {
            picking: {
              pickTo: ['LU_TU', 'TU', 'LU_CU', 'CU'],
              pickAboveHUQtyPolicy: POLICY_ALLOW,
            },
          },
        },
      });

      // 2. Login
      await LoginPage.goto();
      await LoginPage.login(masterdata.login.user);
      await LoginPage.expectLoggedIn();

      // 3. Open the picking-profile window and its single record.
      let profileRecordId;
      await test.step('Open the picking-profile record', async () => {
        await MasterWindowPage.goto(PICKING_PROFILE_WINDOW_ID);

        await page.locator('.table-row').first().waitFor({ state: 'visible', timeout: VERY_SLOW_ACTION_TIMEOUT });
        await page.locator('.table-row').first().dblclick();

        await page.waitForURL(new RegExp(`/window/${PICKING_PROFILE_WINDOW_ID}/\\d+`), { timeout: VERY_SLOW_ACTION_TIMEOUT });
        const match = page.url().match(new RegExp(`/window/${PICKING_PROFILE_WINDOW_ID}/(\\d+)`));
        profileRecordId = match && match[1];
        expect(profileRecordId, 'picking-profile record id must be resolvable from the detail URL').toBeTruthy();

        await page.locator('.panel-bordered, .header-breadcrumb-name').first().waitFor({ state: 'visible', timeout: VERY_SLOW_ACTION_TIMEOUT });
      });

      // Mandatory: the record must be valid, else field changes are silently discarded.
      const validationStatus = await getValidationStatus(PICKING_PROFILE_WINDOW_ID, profileRecordId);
      expect(
        validationStatus.valid,
        `Picking-profile record must be valid before changing it; missing: ${JSON.stringify(validationStatus.missingFields)}`
      ).toBe(true);

      // 4. The field renders and shows the stored ALLOW.
      const fieldWrapper = page.locator(FIELD_WRAPPER);
      await test.step('Assert PickAboveHUQtyPolicy renders with ALLOW', async () => {
        await fieldWrapper.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
        await fieldWrapper.scrollIntoViewIfNeeded();
        expect(await getStoredPolicy(profileRecordId)).toBe(POLICY_ALLOW);
        await expect(fieldWrapper.locator('input').first()).not.toHaveValue('');
      });

      // 5. Select BLOCK by its reference list code and await the PATCH save.
      await test.step('Select BLOCK and await PATCH save', async () => {
        const patchResponsePromise = page.waitForResponse(
          (resp) =>
            resp.url().includes(`/rest/api/window/${PICKING_PROFILE_WINDOW_ID}/${profileRecordId}`) &&
            resp.request().method() === 'PATCH',
          { timeout: SLOW_ACTION_TIMEOUT }
        );

        await ListWidget.setByValue(FIELD_NAME, POLICY_BLOCK);

        const patchResponse = await patchResponsePromise;
        expect(patchResponse.ok()).toBeTruthy();
      });

      // 6. Reload and assert the stored value is BLOCK (end-state assertion).
      await test.step('Reload and assert BLOCK persisted', async () => {
        await page.reload();
        await page.locator('.panel-bordered, .header-breadcrumb-name').first().waitFor({ state: 'visible', timeout: VERY_SLOW_ACTION_TIMEOUT });
        await fieldWrapper.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
        await fieldWrapper.scrollIntoViewIfNeeded();

        expect(await getStoredPolicy(profileRecordId)).toBe(POLICY_BLOCK);
        await expect(fieldWrapper.locator('input').first()).not.toHaveValue('');
      });
    });
  });
});
