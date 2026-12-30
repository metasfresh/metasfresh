import { expect } from '@playwright/test';
import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { FAST_ACTION_TIMEOUT, SLOW_ACTION_TIMEOUT } from '../../utils/common';
import { Backend } from '../../utils/screens/Backend';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { PickingJobsListScreen } from '../../utils/screens/picking/PickingJobsListScreen';
import { PickingJobScreen } from '../../utils/screens/picking/PickingJobScreen';
import { GetQuantityDialog } from '../../utils/screens/picking/GetQuantityDialog';
import { YesNoDialog } from '../../utils/dialogs/YesNoDialog';
import { BarcodeScannerComponent } from '../../utils/components/BarcodeScannerComponent';

/**
 * The shelf-life question must not outlive the page it was asked on.
 *
 * The question belongs to one running pick, and only that pick can process the answer. When the page is reloaded
 * or closed before the operator answers, the pick is gone: nothing was booked, and the operator scans again.
 * A question that is still shown after the reload can never be answered and blocks every mobile application.
 *
 * Data shape: loose goods on an LU, a new LU as target, best-before date below the guaranteed shelf life,
 * one piece picked from a bigger stock.
 */

const QTY_ON_HU = 10;
const QTY_ORDERED = 1;

const createMasterdata = async () => await Backend.createMasterdata({
    language: 'en_US',
    request: {
        login: { user: { language: 'en_US', workplace: 'WP1' } },
        mobileConfig: {
            picking: {
                aggregationType: 'sales_order',
                allowPickingAnyCustomer: true,
                createShipmentPolicy: 'CL',
                allowPickingAnyHU: true,
                pickTo: ['LU_TU', 'TU', 'LU_CU', 'CU'],
                shipOnCloseLU: false,
                allowCompletingPartialPickingJob: true,
                warnShelfLifeUndercut: true,
            },
        },
        bpartners: { BP1: {} },
        warehouses: { wh: {} },
        workplaces: { WP1: { warehouse: 'wh' } },
        pickingSlots: { slot1: {} },
        // delivery date + 30 guaranteed days = 2030-01-31, so a best-before date of 2030-01-15 is too short
        products: { P1: { prices: [{ price: 1 }], guaranteeDaysMin: 30 } },
        packingInstructions: {
            PI1: { tu: 'TU', product: 'P1', qtyCUsPerTU: 100, lu: 'LU', qtyTUsPerLU: 20 },
            LU_CU: { cu: true, lu: 'LU', qtyTUsPerLU: 1 },
        },
        handlingUnits: {
            HU1: { product: 'P1', warehouse: 'wh', qty: QTY_ON_HU, packingInstructions: 'LU_CU', bestBeforeDate: '2030-01-15' },
        },
        salesOrders: {
            SO1: {
                bpartner: 'BP1',
                warehouse: 'wh',
                datePromised: '2030-01-01T00:00:00.000+01:00',
                lines: [{ product: 'P1', qty: QTY_ORDERED }],
            },
        },
    },
});

const openPickingJobFromList = async (page, masterdata) => {
    const documentNo = masterdata.salesOrders.SO1.documentNo;
    await PickingJobsListScreen.waitForScreen();
    await expectNoQuestion(page);
    await PickingJobsListScreen.filterByDocumentNo(documentNo);
    return await PickingJobsListScreen.startJob({ documentNo });
};

const scanAndConfirmQtyUntilQuestion = async (masterdata) => {
    await BarcodeScannerComponent.type(masterdata.handlingUnits.HU1.huId);
    await GetQuantityDialog.waitForDialog();
    await GetQuantityDialog.expectQtyEntered(QTY_ORDERED);
    await GetQuantityDialog.clickDoneExpectingFollowupDialog();
    await YesNoDialog.waitForDialog();
};

const reloadAndWaitForApp = async (page) => await test.step('Reload the page', async () => {
    await page.reload({ waitUntil: 'load' });
    // without this wait, "no question is shown" would also hold on a page that is still blank
    await page.locator('.app-container').first().waitFor({ timeout: SLOW_ACTION_TIMEOUT });
});

const expectNoQuestion = async (page) => await test.step('Expect no question to be shown', async () => {
    await expect(page.locator('.yes-no-dialog')).toHaveCount(0);
});

// "Home" leads from a job to the job list, and from there to the applications
const tapHome = async (page) => await test.step('Tap Home', async () => {
    await page.locator('#Home-button').tap({ timeout: FAST_ACTION_TIMEOUT });
});

const expectPicked = async ({ pickingJobId, qtyPicked }) => await Backend.expect({
    pickings: { [pickingJobId]: { shipmentSchedules: { P1: { qtyPicked } } } },
});

const annotate = (story) => {
    allure.epic('E0105: Picking');
    allure.feature('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story(story);
    allure.severity('critical');
};

// Asks the question, reloads the page without answering, and asks again by scanning the same goods.
const askReloadAndAskAgain = async (page) => {
    const masterdata = await createMasterdata();
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    const { pickingJobId } = await openPickingJobFromList(page, masterdata);
    await PickingJobScreen.scanPickingSlot({
        qrCode: masterdata.pickingSlots.slot1.qrCode,
        expectNextScreen: 'PickLineScanScreen',
        gotoPickingJobScreen: true,
    });
    await PickingJobScreen.setTargetLU({ lu: masterdata.packingInstructions.PI1.luName });

    await scanAndConfirmQtyUntilQuestion(masterdata);
    await reloadAndWaitForApp(page);
    // the scanned HU is part of the page's address, so its quantity window opens again
    await GetQuantityDialog.waitForDialog();
    await expectNoQuestion(page);
    await expectPicked({ pickingJobId, qtyPicked: [] });

    await GetQuantityDialog.clickCancel();
    await PickingJobScreen.waitForScreen();
    await tapHome(page);
    await openPickingJobFromList(page, masterdata);
    await expectNoQuestion(page);

    await scanAndConfirmQtyUntilQuestion(masterdata);
    return { pickingJobId };
};

test('Shelf-life question, reload before the answer: scan again, confirm Yes → picked', async ({ page }) => {
    annotate('Shelf-life question does not survive a reload: scan again and confirm');

    const { pickingJobId } = await askReloadAndAskAgain(page);
    await YesNoDialog.clickYesButton();

    await GetQuantityDialog.waitToClose();
    await PickingJobScreen.waitForScreen();
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: `${QTY_ORDERED} Stk`, qtyPicked: `${QTY_ORDERED} Stk`, qtyPickedCatchWeight: '' });
    await expectPicked({
        pickingJobId,
        qtyPicked: [{ qtyPicked: `${QTY_ORDERED} PCE`, qtyTUs: 1, qtyLUs: 1, vhu: 'vhu1', tu: 'vhu1', lu: 'lu1', processed: false, shipmentLineId: '-' }],
    });
});

test('Shelf-life question, reload before the answer: scan again, decline No → nothing picked', async ({ page }) => {
    annotate('Shelf-life question does not survive a reload: scan again and decline');

    const { pickingJobId } = await askReloadAndAskAgain(page);
    await YesNoDialog.clickNoButton();

    await expect(page.locator('.Toastify__toast').filter({ hasText: 'Pick skipped' })).toBeVisible();
    await PickingJobScreen.waitForScreen();
    await expectNoQuestion(page);
    await expectPicked({ pickingJobId, qtyPicked: [] });

    // the job is still usable: its line opens
    await PickingJobScreen.clickLineButton({ index: 1 });
});

test('A device with a question saved by an older version recovers on start', async ({ page }) => {
    annotate('A device that is already blocked by a saved shelf-life question recovers on start');

    const masterdata = await createMasterdata();
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();

    // Written before any app script runs: the running app saves its own state over it on every action.
    // Only on the first load, so that the rest of the test sees what the app itself saves.
    await page.addInitScript(() => {
        if (window.sessionStorage.getItem('staleQuestionWritten')) return;
        window.sessionStorage.setItem('staleQuestionWritten', 'Y');
        const KEY = 'redux_localstorage_simple';
        const state = JSON.parse(window.localStorage.getItem(KEY) ?? '{}');
        state['applications/picking'] = { pendingShelfLifeConfirmation: { message: 'stale question' } };
        window.localStorage.setItem(KEY, JSON.stringify(state));
    });
    await page.reload({ waitUntil: 'load' });
    await ApplicationsListScreen.waitForScreen();

    await ApplicationsListScreen.startApplication('picking');
    await openPickingJobFromList(page, masterdata);
    await expectNoQuestion(page);

    await tapHome(page);
    await PickingJobsListScreen.waitForScreen();
    await tapHome(page);
    await ApplicationsListScreen.waitForScreen();
    await ApplicationsListScreen.startApplication('huManager');
    await page.locator('.app-container').first().waitFor({ timeout: SLOW_ACTION_TIMEOUT });
    await expectNoQuestion(page);
});
