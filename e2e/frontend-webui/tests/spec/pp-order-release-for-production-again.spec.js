import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../utils/Backend';
import { LoginPage } from '../utils/pages/LoginPage';
import { DashboardPage } from '../utils/pages/DashboardPage';
import { MasterWindowPage } from '../utils/pages/MasterWindowPage';
import { ManufacturingOrderReceiptPage } from '../utils/pages/ManufacturingOrderReceiptPage';
import { FRONTEND_BASE_URL, selectRows, SLOW_ACTION_TIMEOUT, VERY_SLOW_ACTION_TIMEOUT } from '../utils/common';
import { getRecordData } from '../utils/WebAPIValidation';

// «Wieder für Produktion freigeben» / "Release for production again": its own process (PP_Order_ReleaseForProductionAgain),
// offered on the Produktionsauftrag window and on the cost monitor - only for ONE completed order whose planning is complete.
// The «Produzieren» dialog does not set a complete planning back to planning.
const PRODUCTION_ORDER_WINDOW_ID = 53009;
const COST_MONITOR_WINDOW_ID = 542175;
const RELEASE_ACTION = 'action-PP_Order_ReleaseForProductionAgain';
// «Status: Planung» / «Status: Review» of the «Produzieren» dialog (PP_Order lines view)
const DIALOG_STATUS_PLANNING_ACTION = 'quick-action-WEBUI_PP_Order_ChangePlanningStatus_Planning';
const DIALOG_STATUS_REVIEW_ACTION = 'quick-action-WEBUI_PP_Order_ChangePlanningStatus_Review';
// Control: «Exportstatus ändern» is offered for any selected PP_Order (any state, one or more rows), so seeing it proves the
// action menu is loaded before the release action's absence is asserted.
const CONTROL_ACTION = 'action-PP_Order_ChangeExportStatus';

/**
 * Seeds completed manufacturing orders through the real paths: the completed document, then the planning status moved as the
 * «Produzieren» dialog does (R = «Status: Review», C = «Verarbeiten»), and optionally closed with the document action Close.
 * @param {Object<string, {planningStatus?: string, close?: boolean}>} args.orders - by identifier; unset planningStatus keeps 'P'
 */
const seedManufacturingOrders = async ({ orders, language = 'en_US' }) => {
  const manufacturingOrders = {};
  for (const [identifier, { planningStatus, close = false }] of Object.entries(orders)) {
    manufacturingOrders[identifier] = {
      warehouse: 'wh',
      product: 'FinishedGood',
      qty: 5,
      datePromised: new Date().toISOString(),
      planningStatus,
      close,
    };
  }

  const masterdata = await Backend.createMasterdata({
    request: {
      login: { user: { language } },
      warehouses: { wh: {} },
      products: {
        Component1: {},
        FinishedGood: { bom: { lines: [{ product: 'Component1', qty: 1 }] } },
      },
      manufacturingOrders,
    },
  });

  await LoginPage.goto();
  await LoginPage.login(masterdata.login.user);
  await DashboardPage.expectVisible();

  return masterdata.manufacturingOrders;
};

/** DocStatus and PlanningStatus codes of the order, read back from the server (WebAPI document of the given window). */
const readStatuses = async ({ windowId = PRODUCTION_ORDER_WINDOW_ID, ppOrderId }) => {
  const record = await getRecordData(windowId, ppOrderId);
  const code = (fieldName) => {
    const value = record.fieldsByName[fieldName]?.value;
    return value && typeof value === 'object' ? value.key : value;
  };
  return { docStatus: code('DocStatus'), planningStatus: code('PlanningStatus') };
};

const openOrder = async ({ page, windowId = PRODUCTION_ORDER_WINDOW_ID, ppOrderId }) =>
  await test.step(`Open manufacturing order ${ppOrderId} in window ${windowId}`, async () => {
    await page.goto(`${FRONTEND_BASE_URL}/window/${windowId}/${ppOrderId}`);
    await page.getByTestId('status-button').waitFor({ state: 'visible', timeout: VERY_SLOW_ACTION_TIMEOUT });
  });

/** Opens the action menu (Alt+1); the actions are re-evaluated by the server for the current document / selection. */
const openActionMenu = async ({ page }) =>
  await test.step('Open the action menu (Alt+1)', async () => {
    await page.keyboard.press('Alt+1');
    await page.getByTestId(CONTROL_ACTION).waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
  });

const closeActionMenu = async ({ page }) => {
  await page.keyboard.press('Escape');
  await expect(page.locator('.subheader-container')).toBeHidden({ timeout: SLOW_ACTION_TIMEOUT });
};

/** The release action as a runnable menu item; a selection that is not exactly one order renders it disabled. */
const runnableReleaseAction = (page) => page.locator(`[data-testid="${RELEASE_ACTION}"]:not(.subheader-item-disabled)`);
/** The release action in any form: an order in the wrong state hides it entirely. */
const anyReleaseAction = (page) => page.getByTestId(RELEASE_ACTION);

/** Opens the order (navigating away from any open dialog), then its «Produzieren» dialog and the dialog's quick-action list. */
const openProduceDialogQuickActions = async ({ page, ppOrderId }) =>
  await test.step(`Open the «Produzieren» dialog of order ${ppOrderId} and its quick actions`, async () => {
    await ManufacturingOrderReceiptPage.openLinesView({ ppOrderId });
    await page.getByTestId('quick-action-dropdown-toggle').click();
    await expect(page.locator('.quick-actions-dropdown .quick-actions-item').first()).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
  });

const setAllureLabels = (story) => {
  allure.epic('E0226: Costing');
  allure.tag('F1500: Costing');
  allure.tag('F1500');
  allure.story(story);
  allure.severity('critical');
};

test.describe('Release for production again («Wieder für Produktion freigeben»)', () => {
  [
    { language: 'en_US', label: 'English' },
    { language: 'de_DE', label: 'German' },
  ].forEach(({ language, label }) => {
    test(`Produktionsauftrag: a completed order with planning complete goes back to planning, still completed (${label})`, async ({ page }) => {
      test.setTimeout(180_000);
      setAllureLabels('A completed order whose production was finished is released for production again from the Produktionsauftrag window');
      allure.description(
        'The order is completed and its planning is complete (production finished, not closed). The action ' +
          '"Release for production again" is offered in the Produktionsauftrag window; running it sets the planning ' +
          'status back to Planning while the document stays Completed. Afterwards the action is no longer offered, ' +
          'since the planning is not complete anymore.'
      );

      const { PP1 } = await seedManufacturingOrders({ orders: { PP1: { planningStatus: 'C' } }, language });
      expect(await readStatuses({ ppOrderId: PP1.ppOrderId })).toEqual({ docStatus: 'CO', planningStatus: 'C' });

      await openOrder({ page, ppOrderId: PP1.ppOrderId });
      await openActionMenu({ page });
      const releaseAction = runnableReleaseAction(page);
      await expect(releaseAction).toBeVisible();

      await test.step('Run «Release for production again»', async () => {
        // the POST only creates the process instance; /start executes it
        const processExecuted = page.waitForResponse((response) => response.url().endsWith('/start'));
        await releaseAction.click();
        const response = await processExecuted;
        expect(response.ok()).toBe(true);
      });

      await test.step('Planning status is Planning, the order is still completed', async () => {
        await expect
          .poll(async () => readStatuses({ ppOrderId: PP1.ppOrderId }), { timeout: 30_000 })
          .toEqual({ docStatus: 'CO', planningStatus: 'P' });
      });

      await test.step('The action is no longer offered: the planning is not complete anymore', async () => {
        await closeActionMenu({ page });
        await openActionMenu({ page });
        await expect(anyReleaseAction(page)).toHaveCount(0);
        await closeActionMenu({ page });
      });

      console.log(`[PASS] Manufacturing order ${PP1.documentNo} released for production again: CO, planning status P (${label})`);
    });
  });

  test('Kostenüberwachung Fertigung: the action is offered for a completed order with planning complete', async ({ page }) => {
    test.setTimeout(180_000);
    setAllureLabels('Release for production again is offered on the cost monitor window');
    allure.description('The same action is linked to the cost monitor window (Kostenüberwachung Fertigung) as well.');

    const { PP1 } = await seedManufacturingOrders({ orders: { PP1: { planningStatus: 'C' } } });

    await openOrder({ page, windowId: COST_MONITOR_WINDOW_ID, ppOrderId: PP1.ppOrderId });
    await openActionMenu({ page });
    await expect(runnableReleaseAction(page)).toBeVisible();
    await closeActionMenu({ page });
  });

  test('Produktionsauftrag: not offered on a closed order, nor while the planning is Planning or Review', async ({ page }) => {
    test.setTimeout(240_000);
    setAllureLabels('Release for production again is offered only for a completed order whose planning is complete');
    allure.description(
      'Not offered on a closed order (planning complete), nor on a completed order that is still in production ' +
        '(planning status Planning or Review). None of the orders changes.'
    );

    const orders = await seedManufacturingOrders({
      orders: {
        closed: { planningStatus: 'C', close: true },
        inPlanning: {},
        inReview: { planningStatus: 'R' },
      },
    });

    for (const [identifier, expected] of [
      ['closed', { docStatus: 'CL', planningStatus: 'C' }],
      ['inPlanning', { docStatus: 'CO', planningStatus: 'P' }],
      ['inReview', { docStatus: 'CO', planningStatus: 'R' }],
    ]) {
      await test.step(`${identifier}: ${expected.docStatus}, planning status ${expected.planningStatus} - not offered`, async () => {
        const { ppOrderId } = orders[identifier];
        expect(await readStatuses({ ppOrderId })).toEqual(expected);

        await openOrder({ page, ppOrderId });
        await openActionMenu({ page });
        await expect(anyReleaseAction(page)).toHaveCount(0);
        await closeActionMenu({ page });

        expect(await readStatuses({ ppOrderId })).toEqual(expected);
      });
    }
  });

  test('Produktionsauftrag list: offered for exactly one selected order, not for two or none', async ({ page }) => {
    test.setTimeout(240_000);
    setAllureLabels('Release for production again works on one order at a time');
    allure.description(
      'In the list of the Produktionsauftrag window the action is offered when exactly one completed order with planning ' +
        'complete is selected; with two such orders selected, or none, it is not offered.'
    );

    const { PP1, PP2 } = await seedManufacturingOrders({
      orders: { PP1: { planningStatus: 'C' }, PP2: { planningStatus: 'C' } },
    });

    await MasterWindowPage.goto(PRODUCTION_ORDER_WINDOW_ID);
    await MasterWindowPage.expectWindowLoaded();
    await MasterWindowPage.waitForTableData();

    // the list is sorted by order date, newest first, so both new orders are on the first page
    const row1 = page.getByTestId(`table-row-${PP1.ppOrderId}`);
    const row2 = page.getByTestId(`table-row-${PP2.ppOrderId}`);
    await expect(row1).toBeVisible();
    await expect(row2).toBeVisible();

    await test.step('One order selected - offered', async () => {
      await selectRows([row1]);
      await openActionMenu({ page });
      await expect(runnableReleaseAction(page)).toBeVisible();
      await closeActionMenu({ page });
    });

    await test.step('Two orders selected - not offered', async () => {
      await selectRows([row1, row2]);
      await openActionMenu({ page });
      await expect(runnableReleaseAction(page)).toHaveCount(0);
      await closeActionMenu({ page });
    });

    await test.step('No order selected - not offered', async () => {
      await row1.click(); // a plain click selects this row only ...
      await expect(row2).not.toHaveClass(/row-selected/);
      await row1.click({ modifiers: ['ControlOrMeta'] }); // ... and a ctrl-click deselects it
      await expect(page.locator('tr.row-selected')).toHaveCount(0);
      // nothing in the menu is offered without a selection, so wait for the server's answer instead of a control action
      const actionsLoaded = page.waitForResponse((response) => /\/documentView\/.+\/actions(\?|$)/.test(response.url()));
      await page.keyboard.press('Alt+1');
      expect((await actionsLoaded).ok()).toBe(true);
      await expect(page.locator('.subheader-container')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
      // the items replace the loader once the answer is rendered (an empty answer renders an item, too)
      await expect(page.locator('.subheader-items li')).not.toHaveCount(0, { timeout: SLOW_ACTION_TIMEOUT });
      await expect(runnableReleaseAction(page)).toHaveCount(0);
      await closeActionMenu({ page });
    });

    expect(await readStatuses({ ppOrderId: PP1.ppOrderId })).toEqual({ docStatus: 'CO', planningStatus: 'C' });
    expect(await readStatuses({ ppOrderId: PP2.ppOrderId })).toEqual({ docStatus: 'CO', planningStatus: 'C' });

    await test.step('Run it on one selected order: its row shows the new planning status without reloading the list', async () => {
      const planningStatusCell = row1.locator('[data-cy="cell-PlanningStatus"]');
      const planningStatusBefore = (await planningStatusCell.innerText()).trim();

      await selectRows([row1]);
      await openActionMenu({ page });
      const processExecuted = page.waitForResponse((response) => response.url().endsWith('/start'));
      await runnableReleaseAction(page).click();
      expect((await processExecuted).ok()).toBe(true);

      await expect.poll(async () => readStatuses({ ppOrderId: PP1.ppOrderId }), { timeout: 30_000 }).toEqual({ docStatus: 'CO', planningStatus: 'P' });
      // the cell caption is localized, so only its change is asserted (the value itself is read back above)
      await expect(planningStatusCell).not.toHaveText(planningStatusBefore, { timeout: 30_000 });
      expect(await readStatuses({ ppOrderId: PP2.ppOrderId })).toEqual({ docStatus: 'CO', planningStatus: 'C' });
    });
  });

  test('«Produzieren» dialog: no «Status: Planung» / «Status: Review» once the planning is complete', async ({ page }) => {
    test.setTimeout(300_000);
    setAllureLabels('The «Produzieren» dialog does not set a complete planning back to planning');
    allure.description(
      'Complete back to planning is the separate action only. In the «Produzieren» dialog of a completed order with ' +
        'planning complete, neither «Status: Planung» nor «Status: Review» is offered. Controls: «Status: Planung» is ' +
        'offered for an order in review, «Status: Review» for an order in planning (proves both actions are addressed correctly).'
    );

    const orders = await seedManufacturingOrders({
      orders: { inPlanning: {}, inReview: { planningStatus: 'R' }, complete: { planningStatus: 'C' } },
    });

    await test.step('Control: planning status Review - «Status: Planung» is offered', async () => {
      await openProduceDialogQuickActions({ page, ppOrderId: orders.inReview.ppOrderId });
      await expect(page.getByTestId(DIALOG_STATUS_PLANNING_ACTION)).toHaveCount(1);
    });

    await test.step('Control: planning status Planning - «Status: Review» is offered', async () => {
      await openProduceDialogQuickActions({ page, ppOrderId: orders.inPlanning.ppOrderId });
      await expect(page.getByTestId(DIALOG_STATUS_REVIEW_ACTION)).toHaveCount(1);
    });

    await test.step('Planning status Complete - neither «Status: Planung» nor «Status: Review» is offered', async () => {
      await openProduceDialogQuickActions({ page, ppOrderId: orders.complete.ppOrderId });
      await expect(page.getByTestId(DIALOG_STATUS_PLANNING_ACTION)).toHaveCount(0);
      await expect(page.getByTestId(DIALOG_STATUS_REVIEW_ACTION)).toHaveCount(0);
    });

    expect(await readStatuses({ ppOrderId: orders.complete.ppOrderId })).toEqual({ docStatus: 'CO', planningStatus: 'C' });
  });
});
