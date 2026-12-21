import { expect } from '@playwright/test';
import { test } from '../../../playwright.config';
import { FRONTEND_BASE_URL, getPage, SLOW_ACTION_TIMEOUT, VERY_SLOW_ACTION_TIMEOUT } from '../common';
import { MasterWindowPage } from './MasterWindowPage';
import { openDocumentStatusMenu, reactivateDocument } from '../DocumentStatus';

/** AD_Window_ID of the "Bill of Material Version" window (table PP_Product_BOM). */
export const BOM_VERSION_WINDOW_ID = 53006;

const FILTER_APPLY = '.filter-btn-wrapper button.applyBtn';
const GRID_ROWS = '.table-flex-wrapper table tbody tr';

/**
 * Page object of the "Bill of Material Version" window: open the BOM version of a product,
 * change its status, clone it and edit / add lines of the component grid.
 */
export class BomVersionPage {
  /** The record id of the BOM version currently shown, taken from the URL. */
  static currentDocumentId() {
    const match = getPage().url().match(/\/window\/\d+\/(\d+)/);
    expect(match, `not on a BOM version record: ${getPage().url()}`).toBeTruthy();
    return match[1];
  }

  /**
   * Open the (only) BOM version of a product: filter the window by the product and open the first row.
   * The masterdata response carries no BOM id, so the product filter is the way in.
   */
  static async openByProduct(productCode) {
    return await test.step(`BomVersionPage - open the BOM version of ${productCode}`, async () => {
      const page = getPage();
      await MasterWindowPage.goto(BOM_VERSION_WINDOW_ID);
      await page.locator('button.btn-filter').last().click();
      const productInput = page.locator('.filter-default #lookup_M_Product_ID input.input-field');
      await productInput.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
      await productInput.fill(productCode);
      const option = page.locator('.input-dropdown-list [data-testid^="option-"]').filter({ hasText: productCode }).first();
      await option.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
      await option.click();
      const viewCreated = page.waitForResponse(
        (r) => r.request().method() === 'POST' && r.url().includes(`/documentView/${BOM_VERSION_WINDOW_ID}`),
        { timeout: SLOW_ACTION_TIMEOUT }
      );
      await page.locator(FILTER_APPLY).click();
      await viewCreated;
      await expect(page.locator('table.js-table tbody tr')).toHaveCount(1, { timeout: SLOW_ACTION_TIMEOUT });
      await MasterWindowPage.clickRow(0);
      await this.waitForDocument();
    });
  }

  static async waitForDocument() {
    const page = getPage();
    await page.getByTestId('status-button').waitFor({ state: 'visible', timeout: VERY_SLOW_ACTION_TIMEOUT });
    await page.locator('.form-field-DocumentNo').first().waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
  }

  /** The status shown in the header (Completed, In Progress, Drafted); the button text also lists the offered actions after it. */
  static async expectStatus(caption) {
    await expect(getPage().getByTestId('status-button')).toHaveText(new RegExp(`^${caption}`), { timeout: SLOW_ACTION_TIMEOUT });
  }

  /** Re-activate the completed BOM version through the status dropdown. */
  static async reactivate() {
    return await test.step('BomVersionPage - Re-activate', async () => {
      await reactivateDocument({ windowId: BOM_VERSION_WINDOW_ID, documentId: this.currentDocumentId() });
    });
  }

  /** Complete the BOM version through the status dropdown. */
  static async complete() {
    return await test.step('BomVersionPage - Complete', async () => {
      const page = getPage();
      const documentId = this.currentDocumentId();
      const offered = await openDocumentStatusMenu({ windowId: BOM_VERSION_WINDOW_ID, documentId });
      expect(offered, `Complete not offered: [${offered.join(', ')}]`).toContain('CO');
      const completePatch = page.waitForResponse(
        (r) =>
          r.request().method() === 'PATCH' &&
          r.url().endsWith(`/window/${BOM_VERSION_WINDOW_ID}/${documentId}`) &&
          (r.request().postData() || '').includes('DocAction'),
        { timeout: VERY_SLOW_ACTION_TIMEOUT }
      );
      await page.getByTestId('status-CO').click();
      expect((await completePatch).ok()).toBe(true);
    });
  }

  /** Reload the record page; the grid does not refresh by itself after Re-activate. */
  static async reload() {
    return await test.step('BomVersionPage - reload the page', async () => {
      const page = getPage();
      await page.goto(`${FRONTEND_BASE_URL}/window/${BOM_VERSION_WINDOW_ID}/${this.currentDocumentId()}`);
      await this.waitForDocument();
      await page.locator(GRID_ROWS).first().waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
    });
  }

  /**
   * Clone the current BOM version (keyboard shortcut Alt+W) and wait for the new draft record.
   * @returns {Promise<string>} the new record id
   */
  static async clone() {
    return await test.step('BomVersionPage - Clone', async () => {
      const page = getPage();
      const originalId = this.currentDocumentId();
      await page.locator('body').click({ position: { x: 5, y: 300 } });
      await page.keyboard.press('Alt+W');
      await page.waitForURL(
        (url) => /\/window\/\d+\/\d+/.test(url.toString()) && !url.toString().endsWith(`/${originalId}`),
        { timeout: SLOW_ACTION_TIMEOUT }
      );
      await this.waitForDocument();
      await page.locator(GRID_ROWS).first().waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
      return this.currentDocumentId();
    });
  }

  /** The grid row of the component line of a product. */
  static lineRow(productCode) {
    return getPage().locator(GRID_ROWS).filter({ hasText: productCode });
  }

  /** The grid lines as {product, type, qty} (cell texts). */
  static async lines() {
    const rows = getPage().locator(GRID_ROWS);
    const count = await rows.count();
    const lines = [];
    for (let i = 0; i < count; i++) {
      const row = rows.nth(i);
      lines.push({
        product: (await row.locator('[data-cy="cell-M_Product_ID"]').innerText()).trim(),
        type: (await row.locator('[data-cy="cell-ComponentType"]').innerText()).trim(),
        qty: (await row.locator('[data-cy="cell-QtyBOM"]').innerText()).trim(),
      });
    }
    return lines;
  }

  /** Type a quantity into the Qty cell of the line of a product and leave the cell with Tab (this saves it). */
  static async typeQty(productCode, qty) {
    return await test.step(`BomVersionPage - type Qty ${qty} on the line of ${productCode}`, async () => {
      const page = getPage();
      const cell = this.lineRow(productCode).locator('[data-cy="cell-QtyBOM"]');
      await cell.click();
      await cell.dblclick();
      const input = page.locator(`${GRID_ROWS} input.input-field`).first();
      await input.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
      const saved = page.waitForResponse(
        (r) =>
          r.request().method() === 'PATCH' &&
          r.url().includes(`/window/${BOM_VERSION_WINDOW_ID}/${this.currentDocumentId()}/`),
        { timeout: SLOW_ACTION_TIMEOUT }
      );
      await input.fill(String(qty));
      await page.keyboard.press('Tab');
      expect((await saved).ok()).toBe(true);
    });
  }

  /**
   * Add a line on the draft BOM version through the "Add new" dialog: product, component type (shown caption,
   * e.g. "Co-Product") and quantity; then close the dialog with Done.
   */
  static async addLine({ productCode, componentType, qty }) {
    return await test.step(`BomVersionPage - add line ${productCode} (${componentType}, Qty ${qty})`, async () => {
      const page = getPage();
      await page.getByRole('button', { name: 'Add new' }).click();
      const dialog = page.locator('.modal-content-wrapper, .overlay-field').last();
      await dialog.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });

      const productInput = dialog.locator('.form-field-M_Product_ID input.input-field').first();
      await productInput.fill(productCode);
      const productOption = page
        .locator('.input-dropdown-list [data-testid^="option-"]')
        .filter({ hasText: productCode })
        .first();
      await productOption.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
      await productOption.click();

      await dialog.locator('.form-field-ComponentType .input-dropdown').first().click();
      const typeOption = page.locator('.input-dropdown-list [data-testid^="option-"]').filter({ hasText: componentType });
      await typeOption.first().waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
      await typeOption.first().click();

      const qtyInput = dialog.locator('.form-field-QtyBOM input').first();
      const saved = page.waitForResponse(
        (r) =>
          r.request().method() === 'PATCH' &&
          (r.request().postData() || '').includes('QtyBOM'),
        { timeout: SLOW_ACTION_TIMEOUT }
      );
      await qtyInput.fill(String(qty));
      await page.keyboard.press('Tab');
      expect((await saved).ok()).toBe(true);

      await page.getByRole('button', { name: 'Done' }).click();
      await dialog.waitFor({ state: 'detached', timeout: SLOW_ACTION_TIMEOUT });
      await this.lineRow(productCode).first().waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
    });
  }
}
