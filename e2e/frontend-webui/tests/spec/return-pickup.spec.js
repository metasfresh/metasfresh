import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../utils/Backend';
import { LoginPage } from '../utils/pages/LoginPage';
import { DashboardPage } from '../utils/pages/DashboardPage';
import { FRONTEND_BASE_URL, getPage, selectRows, SLOW_ACTION_TIMEOUT, VERY_SLOW_ACTION_TIMEOUT } from '../utils/common';
import { getFieldData, getSaveStatus } from '../utils/WebAPIValidation';
import { LookupWidget } from '../utils/widgets/LookupWidget';
import { NumericWidget } from '../utils/widgets/NumericWidget';
import { AdvancedEdit } from '../utils/AdvancedEdit';
import { EvidenceCapture } from '../utils/EvidenceCapture';

/**
 * Window "Return pickup" (table M_ReturnPickup): the back office enters goods to be picked up at the customer
 * with the next delivery, one record per product.
 */
const WINDOW_ID = 542207;
const ENTRY_COLUMNS = ['C_BPartner_ID', 'C_BPartner_Location_ID', 'M_InOutLine_ID', 'M_Product_ID', 'Qty', 'Description'];
const GRID_COLUMNS = ['C_BPartner_ID', 'C_BPartner_Location_ID', 'M_Product_ID', 'Qty', 'C_UOM_ID', 'ReturnPickupStatus', 'AD_Org_ID'];
const CANCEL_ACTION = 'action-M_ReturnPickup_Cancel';
const GOODS_RECEIVED_ACTION = 'action-M_ReturnPickup_GoodsReceived';

const field = (column) => getPage().locator(`.form-field-${column}`).first();
const gridRow = (id) => getPage().locator(`tr[data-testid="table-row-${id}"]`);
const gridRows = () => getPage().locator('tr[data-testid^="table-row-"]');
const key = (value) => String(value?.key ?? value);

async function fieldKey(recordId, column) {
  return key((await getFieldData(WINDOW_ID, recordId, column)).value);
}

async function openList() {
  const page = getPage();
  await page.goto(`${FRONTEND_BASE_URL}/window/${WINDOW_ID}`);
  await page.locator('.document-list-wrapper, .document-list').waitFor({ state: 'visible', timeout: VERY_SLOW_ACTION_TIMEOUT });
  await gridRows().first().waitFor({ state: 'visible', timeout: VERY_SLOW_ACTION_TIMEOUT });
}

async function openRecord(recordId) {
  const page = getPage();
  await page.goto(`${FRONTEND_BASE_URL}/window/${WINDOW_ID}/${recordId}`);
  await field('C_BPartner_ID').locator('input').first().waitFor({ state: 'visible', timeout: VERY_SLOW_ACTION_TIMEOUT });
}

/** Enters a new pickup up to the product; the quantity is left to the caller. */
async function enterPartnerAndProduct(masterdata) {
  const page = getPage();
  await page.goto(`${FRONTEND_BASE_URL}/window/${WINDOW_ID}/NEW`);
  await page.waitForURL(new RegExp(`/window/${WINDOW_ID}/\\d+`), { timeout: VERY_SLOW_ACTION_TIMEOUT });
  const recordId = page.url().match(new RegExp(`/window/${WINDOW_ID}/(\\d+)`))[1];

  await LookupWidget.setValue('C_BPartner_ID', masterdata.bpartners.CUSTOMER.bpartnerCode);
  // the partner's ship-to default is proposed
  const shipToDefaultId = String(masterdata.bpartners.CUSTOMER.locations.SHIPTO.id);
  await expect.poll(() => fieldKey(recordId, 'C_BPartner_Location_ID'), { timeout: SLOW_ACTION_TIMEOUT }).toBe(shipToDefaultId);
  await expect(field('C_BPartner_Location_ID').locator('input').first()).not.toHaveValue('');

  await LookupWidget.setValue('M_Product_ID', masterdata.products.PRODUCT.productCode);
  await expect.poll(() => fieldKey(recordId, 'M_Product_ID'), { timeout: SLOW_ACTION_TIMEOUT }).toBe(String(masterdata.products.PRODUCT.id));
  return recordId;
}

async function enterQtyAndExpectSaved(recordId, qty) {
  await NumericWidget.setValue('Qty', qty);
  // a save before the quantity was typed may have failed, so wait for the saved state instead of failing on a stale error
  await expect
    .poll(async () => {
      const { saved, error } = await getSaveStatus(WINDOW_ID, recordId);
      return { saved: !!saved, error: !!error };
    }, { timeout: SLOW_ACTION_TIMEOUT })
    .toEqual({ saved: true, error: false });
  expect(Number((await getFieldData(WINDOW_ID, recordId, 'Qty')).value)).toBe(qty);
}

async function openActionsMenu() {
  const page = getPage();
  await page.keyboard.press('Alt+1');
  await page.getByTestId(CANCEL_ACTION).or(page.getByTestId(GOODS_RECEIVED_ACTION)).first()
    .waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
}

/** Sets the standard filter of the list and applies it; the callbacks take evidence stills. */
async function filterList({ partner, status }, onPanel = async () => {}, onStatusDropdown = async () => {}) {
  const page = getPage();
  await page.locator('button.toggle-filters').click();
  const apply = page.getByTestId('filter-apply-button');
  const filterMenuEntry = page.locator('li.filter-option-default');
  await apply.or(filterMenuEntry).first().waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
  if (await filterMenuEntry.isVisible()) {
    await filterMenuEntry.click();
  }
  await apply.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
  if (partner) {
    await LookupWidget.setValue('C_BPartner_ID', partner, { triggerSave: false });
  }
  await field('ReturnPickupStatus').locator('input').first().click();
  const option = page.getByTestId(`option-${status}`);
  await expect(option).toBeVisible();
  await onStatusDropdown();
  await option.click();
  await onPanel();
  await apply.click();
  await expect(apply).toHaveCount(0);
}

const TEST_CASES = [
  { language: 'de_DE', label: 'German' },
  { language: 'en_US', label: 'English' },
];

test.describe('Return pickup window', () => {
  TEST_CASES.forEach(({ language, label }) => {
    test(`enter, list, cancel a return pickup (${label})`, async ({ page }) => {
      allure.epic('E0360: Transport (Extralogistik)');
      allure.story('Return pickup: entry, list, actions');
      allure.severity('critical');
      test.setTimeout(240000);
      // evidence stills are taken for the customer's language only
      const still = (name, elements, options) =>
        language === 'de_DE' ? EvidenceCapture.still(page, name, elements, options) : Promise.resolve();

      const masterdata = await Backend.createMasterdata({
        request: {
          login: { user: { language } },
          bpartners: {
            CUSTOMER: {
              isVendor: false,
              isCustomer: true,
              locations: {
                SHIPTO: { city: 'Hauptstadt', postal: '10115', address1: 'Lieferstrasse 1', countryCode: 'DE' },
                SECOND: { city: 'Nebenstadt', postal: '20095', address1: 'Zweitweg 2', countryCode: 'DE' },
              },
            },
          },
          products: { PRODUCT: { type: 'Item', uom: 'PCE' } },
        },
      });
      await LoginPage.goto();
      await LoginPage.login(masterdata.login.user);
      await DashboardPage.expectVisible();

      let olderId;
      let newerId;

      await test.step('Enter a return pickup: the ship-to default is proposed, saved as open with the product UOM', async () => {
        olderId = await enterPartnerAndProduct(masterdata);
        // observation only, nothing is asserted: what the window shows before a quantity was typed
        const { saved, error, reason } = await getSaveStatus(WINDOW_ID, olderId);
        const beforeQty = JSON.stringify({ saved, error, reason });
        console.log(`[OBSERVE ${language}] before quantity: ${beforeQty}`);
        allure.attachment('Save status before a quantity is typed', beforeQty, 'application/json');
        await still('00-before-quantity.png');
        await enterQtyAndExpectSaved(olderId, 3);
        expect(await fieldKey(olderId, 'ReturnPickupStatus')).toBe('O');
        expect(await fieldKey(olderId, 'C_UOM_ID')).toBeTruthy();
        await expect(field('C_UOM_ID').locator('input').first()).not.toHaveValue('');
        await still('01-single-view.png', [field('C_BPartner_Location_ID'), field('C_UOM_ID'), field('ReturnPickupStatus')]);
      });

      await test.step('The address dropdown offers the addresses of the partner', async () => {
        await field('C_BPartner_Location_ID').locator('input').first().click();
        const { SHIPTO, SECOND } = masterdata.bpartners.CUSTOMER.locations;
        await expect(page.getByTestId(`option-${SHIPTO.id}`)).toBeVisible();
        await expect(page.getByTestId(`option-${SECOND.id}`)).toBeVisible();
        await still('02-address-dropdown.png', [page.locator('.input-dropdown-list')], { inset: true });
        await page.keyboard.press('Escape');
      });

      await test.step('Advanced edit (Alt+E) shows the pickup', async () => {
        await AdvancedEdit.open();
        const modal = page.locator('.panel-modal');
        await expect(modal.locator('.form-field-Qty')).toBeVisible();
        await still('03-advanced-edit.png', [modal.locator('.panel-modal-content')], { inset: true });
        await AdvancedEdit.close();
        await expect(modal).toHaveCount(0);
      });

      await test.step('Enter a second, newer pickup', async () => {
        newerId = await enterPartnerAndProduct(masterdata);
        await enterQtyAndExpectSaved(newerId, 2);
      });

      await test.step('List: columns, newest first', async () => {
        await openList();
        for (const column of GRID_COLUMNS) {
          await expect(page.locator(`th[data-testid="column-${column}"]`)).toBeVisible();
        }
        await expect(gridRows().nth(0)).toHaveAttribute('data-testid', `table-row-${newerId}`);
        await expect(gridRows().nth(1)).toHaveAttribute('data-testid', `table-row-${olderId}`);
        for (const column of ['C_BPartner_ID', 'C_BPartner_Location_ID', 'M_Product_ID', 'Qty', 'C_UOM_ID', 'ReturnPickupStatus']) {
          await expect(gridRow(newerId).locator(`[data-cy="cell-${column}"]`)).not.toHaveText('');
        }
        await still('05-grid.png', [gridRow(newerId), gridRow(olderId)]);
      });

      await test.step('Actions menu: cancel is offered, "Goods received" is refused for an open pickup with its reason', async () => {
        await selectRows([gridRow(newerId)]);
        const actionsResponse = page.waitForResponse((r) => r.url().includes(`/documentView/${WINDOW_ID}/`) && r.url().endsWith('/actions'));
        await openActionsMenu();
        const { actions } = await (await actionsResponse).json();
        const goodsReceived = actions.find((action) => action.internalName === 'M_ReturnPickup_GoodsReceived');
        expect(goodsReceived.disabled).toBe(true);

        await expect(page.getByTestId(CANCEL_ACTION)).not.toHaveClass(/subheader-item-disabled/);
        const refusedItem = page.getByTestId(GOODS_RECEIVED_ACTION);
        await expect(refusedItem).toHaveClass(/subheader-item-disabled/);
        await expect(refusedItem.locator('small')).toHaveText(`(${goodsReceived.disabledReason})`);
        await still('06-actions-menu.png', [page.getByTestId(CANCEL_ACTION), refusedItem]);

        await refusedItem.click();
        await expect(page.locator('.panel-modal')).toHaveCount(0);
        expect(await fieldKey(newerId, 'ReturnPickupStatus')).toBe('O');
      });

      await test.step('Cancel the newer pickup: cancelled, entry fields read-only', async () => {
        await page.getByTestId(CANCEL_ACTION).click();
        const startButton = page.getByTestId('process-modal-start-button');
        await expect(startButton).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
        await still('07-process-dialog.png', [page.locator('.panel-modal')], { inset: true });
        await startButton.click();
        await expect.poll(() => fieldKey(newerId, 'ReturnPickupStatus'), { timeout: VERY_SLOW_ACTION_TIMEOUT }).toBe('X');
        await openRecord(newerId);
        for (const column of ENTRY_COLUMNS) {
          expect((await getFieldData(WINDOW_ID, newerId, column)).readonly, `${column} is read-only`).toBe(true);
        }
        await expect(field('Qty').locator('input').first()).toBeDisabled();
        await still('08-cancelled-read-only.png', [field('ReturnPickupStatus'), field('Qty')]);
      });

      await test.step('Standard filter: the status narrows the list of the partner', async () => {
        await openList();
        await filterList({ partner: masterdata.bpartners.CUSTOMER.bpartnerCode, status: 'O' }, async () => {
          await still('09-filter-panel.png', [page.getByTestId('filter-apply-button'), field('ReturnPickupStatus')]);
        }, async () => {
          await still('10-status-dropdown.png', [page.locator('.input-dropdown-list')], { inset: true });
        });
        await expect(gridRows()).toHaveCount(1);
        await expect(gridRow(olderId)).toBeVisible();
        await still('11-filtered-open.png', [gridRow(olderId), page.locator('button.toggle-filters')]);

        await filterList({ status: 'X' });
        await expect(gridRows()).toHaveCount(1);
        await expect(gridRow(newerId)).toBeVisible();
      });
    });
  });
});
