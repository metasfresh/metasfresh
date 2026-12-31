import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../utils/Backend';
import { LoginPage } from '../utils/pages/LoginPage';
import { DashboardPage } from '../utils/pages/DashboardPage';
import { LookupWidget } from '../utils/widgets/LookupWidget';
import { FRONTEND_BASE_URL, SLOW_ACTION_TIMEOUT } from '../utils/common';
import { getRecordData } from '../utils/WebAPIValidation';
import { SALES_INVOICE_WINDOW_ID, VENDOR_INVOICE_WINDOW_ID } from '../utils/WindowIds';

// The composed partner widget (partner + address + contact); its clear icon is a sibling of the three sub-fields.
const BPARTNER_WIDGET = '.form-field-C_BPartner_ID.form-field-C_BPartner_Location_ID';
const BPARTNER_FIELDS = ['C_BPartner_ID', 'C_BPartner_Location_ID', 'AD_User_ID'];

const testCases = [
  {
    label: 'sales invoice',
    windowId: SALES_INVOICE_WINDOW_ID,
    isSales: true,
    epic: 'E0340: Invoicing',
    featureTags: ['F00200: Sales Invoice', 'F00200'],
  },
  {
    label: 'purchase invoice',
    windowId: VENDOR_INVOICE_WINDOW_ID,
    isSales: false,
    epic: 'E0140: Purchasing',
    featureTags: ['F00710: Vendor Invoice', 'F00710'],
  },
];

test.describe('Clear the business partner of a manual invoice', () => {
  testCases.forEach(({ label, windowId, isSales, epic, featureTags }) => {
    test(`the clear icon empties partner, address and contact (${label})`, async ({ page }) => {
      allure.epic(epic);
      featureTags.forEach((tag) => allure.tag(tag));
      allure.story('The business partner of a drafted invoice can be cleared and picked again');
      allure.severity('normal');
      allure.description(`
Creates a new invoice in the ${label} window, picks a business partner that has an address and a contact, and clicks the
clear icon of the partner field. The server has to accept the change, and partner, address and contact have to be empty.
Picking the partner again has to set all three again.
      `);
      test.setTimeout(180000);

      const masterdata = await Backend.createMasterdata({
        request: {
          login: { user: { language: 'de_DE' } },
          bpartners: {
            BP1: {
              isCustomer: isSales,
              isVendor: !isSales,
              isSoPriceList: isSales,
              name: 'ClearPartnerInvoice',
              contacts: { C1: { firstName: 'Clara', lastName: 'Contact', isDefaultContact: true } },
            },
          },
        },
      });
      const partnerCode = masterdata.bpartners.BP1.bpartnerCode;

      await LoginPage.goto();
      await LoginPage.login(masterdata.login.user);
      await DashboardPage.waitForPage();

      let recordId;
      await test.step('Create a new invoice and pick the partner', async () => {
        await page.goto(`${FRONTEND_BASE_URL}/window/${windowId}/NEW`);
        await page.waitForURL(new RegExp(`/window/${windowId}/\\d+`), { timeout: SLOW_ACTION_TIMEOUT });
        recordId = new URL(page.url()).pathname.split('/').pop();

        await LookupWidget.setValue('C_BPartner_ID', partnerCode);
        await expectBPartnerFieldsSet({ page, windowId, recordId, partnerCode });
      });

      await test.step('Click the clear icon', async () => {
        const clearResponsePromise = page.waitForResponse(
          (response) =>
            response.request().method() === 'PATCH' &&
            response.url().includes(`/window/${windowId}/${recordId}`) &&
            isClearBPartnerRequest(response.request())
        );
        await page.locator(`${BPARTNER_WIDGET} .lookup-wrapper > .input-icon .meta-icon-close-alt`).click();

        expect((await clearResponsePromise).status()).toBe(200);
      });

      await test.step('Partner, address and contact are empty, also after a reload', async () => {
        await expectBPartnerFieldsEmpty({ page, windowId, recordId });

        const recordLoadedPromise = page.waitForResponse(
          (response) =>
            response.request().method() === 'GET' &&
            new URL(response.url()).pathname.replace(/\/$/, '').endsWith(`/window/${windowId}/${recordId}`) &&
            response.request().resourceType() !== 'document'
        );
        await page.reload();
        await recordLoadedPromise;
        await expectBPartnerFieldsEmpty({ page, windowId, recordId });
      });

      await test.step('The partner can be picked again', async () => {
        await LookupWidget.setValue('C_BPartner_ID', partnerCode);
        await expectBPartnerFieldsSet({ page, windowId, recordId, partnerCode });
      });
    });
  });
});

const partnerInput = (page) => page.locator('#lookup_C_BPartner_ID input').first();

const isClearBPartnerRequest = (request) =>
  (request.postDataJSON() || []).some(({ path, value }) => path === 'C_BPartner_ID' && value === null);

/** @returns {Promise<string[]>} names of the partner fields that have a value on the server */
const getBPartnerFieldsWithValue = async (windowId, recordId) => {
  const { fieldsByName } = await getRecordData(windowId, recordId);
  return BPARTNER_FIELDS.filter((field) => fieldsByName[field].value != null);
};

const expectBPartnerFieldsSet = async ({ page, windowId, recordId, partnerCode }) => {
  await expect(partnerInput(page)).toHaveValue(new RegExp(partnerCode));
  await expect.poll(() => getBPartnerFieldsWithValue(windowId, recordId)).toEqual(BPARTNER_FIELDS);
};

const expectBPartnerFieldsEmpty = async ({ page, windowId, recordId }) => {
  await expect(partnerInput(page)).toHaveValue('');
  expect(await getBPartnerFieldsWithValue(windowId, recordId)).toEqual([]);
};
