import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../utils/Backend';
import { LoginPage } from '../utils/pages/LoginPage';
import { DashboardPage } from '../utils/pages/DashboardPage';
import { LookupWidget } from '../utils/widgets/LookupWidget';
import { FRONTEND_BASE_URL, SLOW_ACTION_TIMEOUT } from '../utils/common';
import { WEBAPI_BASE_URL } from '../utils/WebAPIValidation';
import { SALES_INVOICE_WINDOW_ID, VENDOR_INVOICE_WINDOW_ID } from '../utils/WindowIds';

// The composed partner widget (partner + address + contact); its clear icon is a sibling of the three sub-fields.
const BPARTNER_WIDGET = '.form-field-C_BPartner_ID.form-field-C_BPartner_Location_ID';

const testCases = [
  { label: 'sales invoice', windowId: SALES_INVOICE_WINDOW_ID, isSales: true },
  { label: 'purchase invoice', windowId: VENDOR_INVOICE_WINDOW_ID, isSales: false },
];

test.describe('Clear the business partner of a manual invoice', () => {
  testCases.forEach(({ label, windowId, isSales }) => {
    test(`the clear icon empties partner, address and contact (${label})`, async ({ page }) => {
      allure.epic('E0340: Invoicing');
      allure.tag('F00200: Sales Invoice');
      allure.story('The business partner of a drafted invoice can be cleared and picked again');
      allure.severity('normal');
      allure.description(`
Creates a new invoice in the ${label} window, picks a business partner and clicks the clear icon of the partner field.
The server has to accept the change, and partner, address and contact have to be empty. Picking the partner again has to work.
      `);
      test.setTimeout(180000);

      const masterdata = await Backend.createMasterdata({
        request: {
          login: { user: { language: 'de_DE' } },
          bpartners: {
            BP1: { isCustomer: isSales, isVendor: !isSales, isSoPriceList: isSales, name: 'ClearPartnerInvoice' },
          },
        },
      });
      const partnerCode = masterdata.bpartners.BP1.bpartnerCode;

      await LoginPage.goto();
      await LoginPage.login(masterdata.login.user);
      await DashboardPage.waitForPage();

      await test.step('Create a new invoice and pick the partner', async () => {
        await page.goto(`${FRONTEND_BASE_URL}/window/${windowId}/NEW`);
        await page.waitForURL(new RegExp(`/window/${windowId}/\\d+`), { timeout: SLOW_ACTION_TIMEOUT });
        await LookupWidget.setValue('C_BPartner_ID', partnerCode);
        await expect(partnerInput(page)).toHaveValue(new RegExp(partnerCode));
      });

      await test.step('Click the clear icon', async () => {
        const patchResponsePromise = page.waitForResponse(
          (response) =>
            response.request().method() === 'PATCH' &&
            response.url().includes(`/window/${windowId}/`) &&
            (response.request().postData() || '').includes('"C_BPartner_ID"')
        );
        await page.locator(`${BPARTNER_WIDGET} .lookup-wrapper > .input-icon .meta-icon-close-alt`).click();

        expect((await patchResponsePromise).status()).toBe(200);
      });

      await test.step('Partner, address and contact are empty, also after a reload', async () => {
        await expectPartnerFieldsEmpty(page, windowId);
        await page.reload();
        await expectPartnerFieldsEmpty(page, windowId);
      });

      await test.step('The partner can be picked again', async () => {
        await LookupWidget.setValue('C_BPartner_ID', partnerCode);
        await expect(partnerInput(page)).toHaveValue(new RegExp(partnerCode));
      });
    });
  });
});

const partnerInput = (page) => page.locator('#lookup_C_BPartner_ID input').first();

const expectPartnerFieldsEmpty = async (page, windowId) => {
  await expect(partnerInput(page)).toHaveValue('');

  const documentId = new URL(page.url()).pathname.split('/').pop();
  const response = await page.request.get(
    `${WEBAPI_BASE_URL}/window/${windowId}/${documentId}`
  );
  const body = await response.json();
  const { fieldsByName } = (body.documents || body)[0];
  ['C_BPartner_ID', 'C_BPartner_Location_ID', 'AD_User_ID'].forEach((field) =>
    expect(fieldsByName[field].value ?? null, field).toBeNull()
  );
};
