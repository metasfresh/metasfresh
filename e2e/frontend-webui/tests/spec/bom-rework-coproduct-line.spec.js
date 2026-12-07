import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../utils/Backend';
import { LoginPage } from '../utils/pages/LoginPage';
import { DashboardPage } from '../utils/pages/DashboardPage';
import { BomVersionPage } from '../utils/pages/BomVersionPage';

/**
 * "Bill of Material Version" window (53006): a rework co-product line with a negative quantity in kg.
 *
 * 1. A BOM version that is already Completed and whose rework line carries a placeholder quantity (the masterdata
 *    API cannot create a line without a quantity): Re-activate it, reload the page (the grid does not refresh after
 *    Re-activate, and the quantity cell stays read-only until it does), type the rework quantity, Complete it and
 *    Clone it. The clone must carry both lines.
 * 2. A draft copy of a BOM version: add a rework co-product line by hand (kg, negative quantity), then Complete.
 */

const REWORK_QTY = '-0.375';

const createMasterdata = async (bomLines) =>
  await Backend.createMasterdata({
    request: {
      login: { user: { language: 'en_US', firstname: 'first', lastname: 'last' } },
      products: {
        RAW: { uom: 'KGM' },
        REWORK: { uom: 'KGM' },
        FG: { uom: 'KGM', bom: { lines: bomLines } },
      },
    },
  });

const login = async (masterdata) => {
  await LoginPage.goto();
  await LoginPage.login(masterdata.login.user);
  await DashboardPage.expectVisible();
};

test.describe('BOM version: rework co-product line', () => {
  test('realBomPath_reactivateTypeQtyCompleteClone', async ({ page }) => {
    allure.epic('E0380: Masterdata Products');
    allure.tag('F00500');
    allure.story('Type the rework quantity on a re-activated BOM version, complete it and clone it');
    allure.severity('normal');
    test.setTimeout(240_000);

    const masterdata = await createMasterdata([
      { product: 'RAW', qty: 115, percentage: true, uom: 'KGM' },
      { product: 'REWORK', qty: -1, componentType: 'CoProduct', uom: 'KGM' },
    ]);
    const rework = masterdata.products.REWORK.productCode;
    await login(masterdata);

    await BomVersionPage.openByProduct(masterdata.products.FG.productCode);
    await BomVersionPage.expectStatus('Completed');

    await test.step('Re-activate, reload, type the rework quantity', async () => {
      await BomVersionPage.reactivate();
      await BomVersionPage.reload();
      await BomVersionPage.typeQty(rework, REWORK_QTY);
    });

    await test.step('Complete: status Completed, quantity kept', async () => {
      await BomVersionPage.complete();
      await BomVersionPage.expectStatus('Completed');
      await BomVersionPage.reload();
      const lines = await BomVersionPage.lines();
      const reworkLine = lines.find((line) => line.product.includes(rework));
      expect(reworkLine.qty).toBe(REWORK_QTY);
    });

    await test.step('Clone: the draft carries both lines', async () => {
      await BomVersionPage.clone();
      await BomVersionPage.expectStatus('Drafted');
      const lines = await BomVersionPage.lines();
      expect(lines).toHaveLength(2);
      const reworkLine = lines.find((line) => line.product.includes(rework));
      expect(reworkLine.type).toBe('Co-Product');
      expect(reworkLine.qty).toBe(REWORK_QTY);
      expect(lines.some((line) => line.product.includes(masterdata.products.RAW.productCode))).toBe(true);
    });
  });

  test('draftCopy_addReworkCoProductLine_complete', async ({ page }) => {
    allure.epic('E0380: Masterdata Products');
    allure.tag('F00500');
    allure.story('Add a rework co-product line with a negative kg quantity on a draft copy of a BOM version');
    allure.severity('normal');
    test.setTimeout(240_000);

    const masterdata = await createMasterdata([{ product: 'RAW', qty: 1.15, uom: 'KGM' }]);
    const rework = masterdata.products.REWORK.productCode;
    await login(masterdata);

    await BomVersionPage.openByProduct(masterdata.products.FG.productCode);
    await BomVersionPage.expectStatus('Completed');

    await BomVersionPage.clone();
    await BomVersionPage.expectStatus('Drafted');

    await BomVersionPage.addLine({ productCode: rework, componentType: 'Co-Product', qty: REWORK_QTY });
    const lines = await BomVersionPage.lines();
    const reworkLine = lines.find((line) => line.product.includes(rework));
    expect(reworkLine.type).toBe('Co-Product');
    expect(reworkLine.qty).toBe(REWORK_QTY);

    await BomVersionPage.complete();
    await BomVersionPage.expectStatus('Completed');
  });
});
