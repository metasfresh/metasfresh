import * as fs from 'node:fs';
import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../utils/Backend';
import { LoginPage } from '../utils/pages/LoginPage';
import { DashboardPage } from '../utils/pages/DashboardPage';
import { SalesOrderPage } from '../utils/pages/SalesOrderPage';
import { ShipmentSchedulePage } from '../utils/pages/ShipmentSchedulePage';
import { InvoiceCandidatePage } from '../utils/pages/InvoiceCandidatePage';
import { InvoicePage } from '../utils/pages/InvoicePage';
import { AdvancedEdit } from '../utils/AdvancedEdit';
import { FRONTEND_BASE_URL, SLOW_ACTION_TIMEOUT } from '../utils/common';
import { WEBAPI_BASE_URL, getFieldData, getRecordData } from '../utils/WebAPIValidation';
import { BUSINESS_PARTNER_WINDOW_ID, SALES_ORDER_WINDOW_ID, SALES_INVOICE_WINDOW_ID } from '../utils/WindowIds';

/**
 * Sales invoice window (167): the read-only "buyer VAT ID" field.
 *
 * Features tested (from Google Sheets):
 * - F66040: Business Partner VAT-ID Validation
 *
 * A completed sales invoice whose lines are tax-free intra-Community (EN 16931 category K) and shipped to a
 * location with a VAT ID of its own carries that VAT ID (C_Invoice.BuyerVATaxID, stored at completion).
 * The field is a snapshot of the master data at completion, so it sits in Advanced Edit (Alt+E), not in the standard
 * header view; it is read-only and shows only when it has a value (DisplayLogic).
 *
 * Two real flows (order -> shipment -> invoice candidates -> invoice, as in zugferd-invoice.spec.js):
 *  1. Dutch buyer whose delivery location carries its own Dutch VAT ID: the 0 % tax-free intra-Community tax of the
 *     core master data applies; the field is not in the standard view, and Advanced Edit shows it with that VAT ID, read-only.
 *  2. German buyer (domestic, 19 %): no buyer VAT ID stored, the field is absent (standard view and Advanced Edit).
 *
 * Assertions use only language-invariant identifiers (.form-field-<ColumnName>, fieldsByName.<ColumnName>),
 * and the spec runs in en_US and de_DE. Names and VAT IDs are synthetic.
 */

const BUSINESS_PARTNER_LOCATION_TAB_ID = 222; // AD_Tab "Adresse" of window 123
const BUSINESS_PARTNER_CUSTOMER_TAB_ID = 223; // AD_Tab "Kunde" of window 123
const PRICING_SYSTEM_WINDOW_ID = 146;
const PRICE_LIST_TAB_ID = 191;
const BUYER_VAT_FIELD = '.form-field-BuyerVATaxID';

const NL_LOCATION_VAT_ID = 'NL100000010B01'; // the VAT ID of the Dutch delivery location: what the invoice must show
const NL_HEADER_VAT_ID = 'NL100000034B01'; // the partner header VAT ID: tax determination needs one for the tax-free tax

const testCases = [
  { language: 'en_US', label: 'English' },
  { language: 'de_DE', label: 'German' },
];

/** Writes a screenshot into the test's output folder (kept next to the recording) and returns its path. */
async function saveScreenshot(buffer, fileName) {
  const filePath = test.info().outputPath(fileName);
  await fs.promises.writeFile(filePath, buffer);
  return filePath;
}

/**
 * Sets the VAT ID of a business partner location through the WebAPI, as a user does in the partner window's
 * "Address" tab. (The testing masterdata API has no location VAT ID.)
 */
async function setLocationVATaxID(page, bpartnerId, locationId, vatTaxId) {
  const url = `${WEBAPI_BASE_URL}/window/${BUSINESS_PARTNER_WINDOW_ID}/${bpartnerId}/AD_Tab-${BUSINESS_PARTNER_LOCATION_TAB_ID}/${locationId}`;
  const response = await page.request.patch(url, {
    data: [{ op: 'replace', path: 'VATaxID', value: vatTaxId }],
    headers: { 'Content-Type': 'application/json' },
  });
  expect(response.ok(), `PATCH VATaxID on ${url}: HTTP ${response.status()} ${await response.text()}`).toBeTruthy();
  const body = await response.json();
  const documents = Array.isArray(body) ? body : body.documents;
  const field = documents?.find((doc) => String(doc.rowId) === String(locationId))?.fieldsByName?.VATaxID;
  expect(field?.value, `VATaxID of location ${locationId} after the PATCH`).toBe(vatTaxId);
}

/**
 * Makes the price lists of the partner's pricing system valid for any country, as the pricing-system window
 * ("Price List" tab) allows. The testing masterdata API creates a German price list only, so an order to the
 * Dutch location finds no sales price list otherwise.
 */
async function makePriceListsCountryIndependent(page, bpartnerId) {
  const customerTabResponse = await page.request.get(`${WEBAPI_BASE_URL}/window/${BUSINESS_PARTNER_WINDOW_ID}/${bpartnerId}/AD_Tab-${BUSINESS_PARTNER_CUSTOMER_TAB_ID}`);
  expect(customerTabResponse.ok(), `GET customer tab of partner ${bpartnerId}: HTTP ${customerTabResponse.status()}`).toBeTruthy();
  const pricingSystemId = (await customerTabResponse.json()).result[0].fieldsByName.M_PricingSystem_ID.value.key;

  const listResponse = await page.request.get(`${WEBAPI_BASE_URL}/window/${PRICING_SYSTEM_WINDOW_ID}/${pricingSystemId}/AD_Tab-${PRICE_LIST_TAB_ID}`);
  expect(listResponse.ok(), `GET price lists of pricing system ${pricingSystemId}: HTTP ${listResponse.status()}`).toBeTruthy();
  const priceLists = (await listResponse.json()).result;
  expect(priceLists.length, `price lists of pricing system ${pricingSystemId}`).toBeGreaterThan(0);

  for (const priceList of priceLists) {
    const response = await page.request.patch(
      `${WEBAPI_BASE_URL}/window/${PRICING_SYSTEM_WINDOW_ID}/${pricingSystemId}/AD_Tab-${PRICE_LIST_TAB_ID}/${priceList.rowId}`,
      { data: [{ op: 'replace', path: 'C_Country_ID', value: null }], headers: { 'Content-Type': 'application/json' } }
    );
    expect(response.ok(), `PATCH C_Country_ID on price list ${priceList.rowId}: HTTP ${response.status()} ${await response.text()}`).toBeTruthy();
  }
}

/**
 * Sales order -> shipment -> invoice (completed) for the given customer; returns the invoice record id.
 */
async function createInvoiceFor({ page, customerCode, productCode, label }) {
  await SalesOrderPage.goto();
  await SalesOrderPage.clickNew();
  const orderId = await SalesOrderPage.selectCustomer(customerCode);
  await SalesOrderPage.addOrderLine({ product: productCode, quantity: '1', recordId: orderId });
  await SalesOrderPage.complete();
  await SalesOrderPage.closePrintModal().catch(() => {});
  console.log(`[${label}] Sales order ${orderId} completed`);

  await SalesOrderPage.openRelatedShipmentCandidate();
  await ShipmentSchedulePage.expectVisible();
  await ShipmentSchedulePage.createShipment();

  const gotoOrder = async () => {
    await page.goto(`${FRONTEND_BASE_URL}/window/${SALES_ORDER_WINDOW_ID}/${orderId}`);
    await page.waitForLoadState('networkidle', { timeout: SLOW_ACTION_TIMEOUT }).catch(() => {});
    await page.locator('.rotating, .panel-spaced-lg').waitFor({ state: 'detached', timeout: SLOW_ACTION_TIMEOUT }).catch(() => {});
  };

  await gotoOrder();
  await SalesOrderPage.openRelatedInvoiceCandidate({ retryDelay: 5000 });
  await InvoiceCandidatePage.expectVisibleForSalesOrder();
  await InvoiceCandidatePage.createInvoiceForSalesOrder();

  await gotoOrder();
  await SalesOrderPage.openRelatedInvoice({ refreshOnRetry: true, maxRetries: 10, retryDelay: 3000 });
  await InvoicePage.expectVisible();
  await InvoicePage.openDetailView();
  const invoiceId = page.url().split('/').pop();
  expect(invoiceId).toMatch(/^\d+$/);
  console.log(`[${label}] Invoice record ${invoiceId} opened`);
  return invoiceId;
}

/**
 * Opens Advanced Edit of the invoice HEADER. Alt+E acts on the focused part of the window: after loading, the
 * invoice line grid holds the focus (Alt+E would open the selected line), so focus the header first.
 */
async function openHeaderAdvancedEdit(page) {
  await page.locator('.form-field-DocumentNo').first().click({ position: { x: 5, y: 5 } });
  await AdvancedEdit.open();
  await expect(page.locator('.panel-modal-content .form-field-DocumentNo'), 'Advanced Edit of the invoice header').toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
}

/** Fields of the invoice header including the Advanced Edit ones (the plain GET leaves out advanced fields). */
async function getAdvancedFieldsByName(page, invoiceId) {
  const response = await page.request.get(`${WEBAPI_BASE_URL}/window/${SALES_INVOICE_WINDOW_ID}/${invoiceId}?advanced=true`);
  expect(response.ok(), `GET invoice ${invoiceId} (advanced): HTTP ${response.status()}`).toBeTruthy();
  return (await response.json())[0].fieldsByName;
}

async function waitForInvoiceDetail(page) {
  await page.locator('.form-field-DocumentNo, .form-field-C_BPartner_ID').first().waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
  await page.locator('.rotating, .indicator-pending').waitFor({ state: 'detached', timeout: SLOW_ACTION_TIMEOUT }).catch(() => {});
}

testCases.forEach(({ language, label }) => {
  test.describe(`Sales invoice: buyer VAT ID field (${label})`, () => {
    test(`Field shows the Dutch VAT ID of a tax-free intra-EU invoice and is absent on a domestic one (${label})`, async ({ page }) => {
      allure.epic('E2200: Automatic Tax Determination');
      allure.tag('F66040: Business Partner VAT-ID Validation');
      allure.tag('F66040');
      allure.story('Read-only buyer VAT ID on the sales invoice');
      allure.severity('critical');
      allure.parameter('Language', language);
      allure.tag(language);
      allure.description(`
## E2200: Automatic Tax Determination / F66040: Business Partner VAT-ID Validation

### Test Scenario
The completed tax-free intra-Community sales invoice carries the buyer's VAT ID of the delivery location.
The read-only field must show it in Advanced Edit (Alt+E) of the invoice window (167), not in the standard view;
on a domestic invoice it must not be shown at all.

### Flow
1. createMasterdata: German seller (org bpartner), Dutch buyer + German buyer, product + prices
2. Set the Dutch VAT ID on the Dutch delivery location (partner window, "Address" tab)
3. Order -> shipment -> invoice for the Dutch buyer; assert the field is not in the standard view, and Advanced Edit shows the VAT ID read-only
4. Same flow for the German buyer; assert the field is absent (standard view and Advanced Edit) and the stored buyer VAT ID is empty
      `);

      test.setTimeout(420000);

      const masterdata = await Backend.createMasterdata({
        request: {
          bpartners: {
            seller: {
              name: 'BVT Seller GmbH',
              vatTaxId: 'DE136695976',
              isCustomer: false,
              isSoPriceList: true,
              locations: { sellerLoc: { city: 'Berlin', postal: '10115', address1: 'Musterstrasse 1', countryCode: 'DE' } },
              // orgSeller makes this partner the org's partner; later specs (payment window) need its bank account
              bankAccounts: { sellerBank: { iban: 'DE89370400440532013000', currencyCode: 'EUR' } },
            },
            buyerNl: {
              name: 'BVT Buyer NL B.V.',
              isCustomer: true,
              isSoPriceList: true,
              vatTaxId: NL_HEADER_VAT_ID,
              locations: { buyerNlLoc: { city: 'Rotterdam', postal: '3011AA', address1: 'Havenstraat 1', countryCode: 'NL' } },
            },
            buyerDe: {
              name: 'BVT Buyer DE GmbH',
              isCustomer: true,
              isSoPriceList: true,
              vatTaxId: 'DE811569869',
              locations: { buyerDeLoc: { city: 'Hamburg', postal: '20095', address1: 'Kaeuferweg 5', countryCode: 'DE' } },
            },
          },
          orgSeller: { bpartnerIdentifier: 'seller', bpartnerLocationIdentifier: 'sellerLoc' },
          products: { product: { name: 'BVT Testprodukt', type: 'Item', prices: [{ price: 100.0, currencyCode: 'EUR' }] } },
          login: { user: { language } },
        },
      });
      allure.attachment('Masterdata', JSON.stringify(masterdata, null, 2), 'application/json');
      const productCode = masterdata.products.product.productCode;

      await LoginPage.goto();
      await LoginPage.login(masterdata.login.user);
      await DashboardPage.expectVisible();

      await makePriceListsCountryIndependent(page, masterdata.bpartners.buyerNl.id);

      await test.step('Set VAT ID on the Dutch delivery location', async () => {
        await setLocationVATaxID(page, masterdata.bpartners.buyerNl.id, masterdata.bpartners.buyerNl.locations.buyerNlLoc.id, NL_LOCATION_VAT_ID);
      });

      // === In scope: tax-free intra-EU invoice to the Dutch buyer ===
      const inScopeInvoiceId = await test.step('Dutch buyer: order, shipment and invoice', () =>
        createInvoiceFor({
          page,
          customerCode: masterdata.bpartners.buyerNl.bpartnerCode,
          productCode,
          label: `${label} NL`,
        })
      );

      await test.step('Invoice: the buyer VAT ID is not in the standard view', async () => {
        const docStatus = await getFieldData(SALES_INVOICE_WINDOW_ID, inScopeInvoiceId, 'DocStatus');
        expect(docStatus.value.key).toBe('CO');

        await page.goto(`${FRONTEND_BASE_URL}/window/${SALES_INVOICE_WINDOW_ID}/${inScopeInvoiceId}`);
        await waitForInvoiceDetail(page);
        await expect(page.locator(BUYER_VAT_FIELD), 'the buyer VAT ID field is in Advanced Edit only').toHaveCount(0);

        const screenshot = await page.screenshot();
        await test.info().attach(`in-scope-standard-view-${language}.png`, { path: await saveScreenshot(screenshot, `in-scope-standard-view-${language}.png`), contentType: 'image/png' });
        allure.attachment('In scope: standard view without the buyer VAT ID field', screenshot, 'image/png');
      });

      await test.step('Invoice: Advanced Edit shows the read-only buyer VAT ID', async () => {
        await openHeaderAdvancedEdit(page);

        const field = page.locator(`.panel-modal-content ${BUYER_VAT_FIELD}`);
        await expect(field).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
        const input = field.locator('input, textarea').first();
        await expect(input).toHaveValue(NL_LOCATION_VAT_ID);
        await expect(input, 'the buyer VAT ID field is read-only').toBeDisabled();

        const apiField = (await getAdvancedFieldsByName(page, inScopeInvoiceId)).BuyerVATaxID;
        expect(apiField?.value).toBe(NL_LOCATION_VAT_ID);
        expect(apiField?.readonly).toBe(true);
        const standardRecord = await getRecordData(SALES_INVOICE_WINDOW_ID, inScopeInvoiceId);
        expect(standardRecord.fieldsByName.BuyerVATaxID, 'the standard (non-advanced) layout has no buyer VAT ID field').toBeUndefined();

        await field.scrollIntoViewIfNeeded();
        const screenshot = await page.screenshot();
        await test.info().attach(`in-scope-field-visible-${language}.png`, { path: await saveScreenshot(screenshot, `in-scope-field-visible-${language}.png`), contentType: 'image/png' });
        allure.attachment('In scope: buyer VAT ID field in Advanced Edit', screenshot, 'image/png');

        await AdvancedEdit.close();
      });

      // === Domestic: no buyer VAT ID, no field ===
      const domesticInvoiceId = await test.step('German buyer: order, shipment and invoice', () =>
        createInvoiceFor({
          page,
          customerCode: masterdata.bpartners.buyerDe.bpartnerCode,
          productCode,
          label: `${label} DE`,
        })
      );

      await test.step('Domestic invoice has no buyer VAT ID field', async () => {
        const docStatus = await getFieldData(SALES_INVOICE_WINDOW_ID, domesticInvoiceId, 'DocStatus');
        expect(docStatus.value.key).toBe('CO');

        await page.goto(`${FRONTEND_BASE_URL}/window/${SALES_INVOICE_WINDOW_ID}/${domesticInvoiceId}`);
        await waitForInvoiceDetail(page);
        await expect(page.locator(BUYER_VAT_FIELD)).toHaveCount(0);
        await openHeaderAdvancedEdit(page);
        await expect(page.locator(`.panel-modal-content ${BUYER_VAT_FIELD}`), 'no buyer VAT ID field in Advanced Edit either').toHaveCount(0);
        await AdvancedEdit.close();

        const buyerVatId = (await getAdvancedFieldsByName(page, domesticInvoiceId)).BuyerVATaxID;
        expect(buyerVatId === undefined || buyerVatId.value === null || buyerVatId.value === undefined || buyerVatId.value === '').toBeTruthy();

        const screenshot = await page.screenshot();
        await test.info().attach(`domestic-field-absent-${language}.png`, { path: await saveScreenshot(screenshot, `domestic-field-absent-${language}.png`), contentType: 'image/png' });
        allure.attachment('Domestic: buyer VAT ID field absent', screenshot, 'image/png');
      });
    });
  });
});
