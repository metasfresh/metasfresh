import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../../utils/screens/Backend';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { PickingJobsListScreen } from '../../utils/screens/picking/PickingJobsListScreen';
import { PickingJobScreen } from '../../utils/screens/picking/PickingJobScreen';
import { PickingJobLineScreen } from '../../utils/screens/picking/PickingJobLineScreen';
import { GetQuantityDialog } from '../../utils/screens/picking/GetQuantityDialog';
import { HUManagerScreen } from '../../utils/screens/huManager/HUManagerScreen';
import { ErrorToast } from '../../utils/dialogs/ErrorToast';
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
                anonymousPickHUsOnTheFly: false, // otherwise a tap on the line opens the quantity window right away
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

const openPickingJobFromList = async (masterdata) => {
    const documentNo = masterdata.salesOrders.SO1.documentNo;
    await PickingJobsListScreen.waitForScreen();
    await YesNoDialog.expectNotVisible();
    await PickingJobsListScreen.filterByDocumentNo(documentNo);
    return await PickingJobsListScreen.startJob({ documentNo });
};

const confirmQtyUntilQuestion = async () => {
    await GetQuantityDialog.waitForDialog();
    await GetQuantityDialog.expectQtyEntered(QTY_ORDERED);
    await GetQuantityDialog.clickDoneExpectingFollowupDialog();
    await YesNoDialog.waitForDialog();
};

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

// Asks the question and reloads the page without answering it.
// The scanned HU is part of the page's address, so its quantity window opens again after the reload.
const askAndReload = async (page) => {
    const masterdata = await createMasterdata();
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    const { pickingJobId } = await openPickingJobFromList(masterdata);
    await PickingJobScreen.scanPickingSlot({
        qrCode: masterdata.pickingSlots.slot1.qrCode,
        expectNextScreen: 'PickLineScanScreen',
        gotoPickingJobScreen: true,
    });
    await PickingJobScreen.setTargetLU({ lu: masterdata.packingInstructions.PI1.luName });
    await BarcodeScannerComponent.type(masterdata.handlingUnits.HU1.huId);
    await confirmQtyUntilQuestion();

    await page.reload({ waitUntil: 'load' });
    await GetQuantityDialog.waitForDialog();
    await YesNoDialog.expectNotVisible();
    await expectPicked({ pickingJobId, qtyPicked: [] });
    return { masterdata, pickingJobId };
};

const reopenJobAndScanAgainUntilQuestion = async (masterdata) => {
    await GetQuantityDialog.clickCancel();
    await PickingJobScreen.waitForScreen();
    await PickingJobScreen.goBack();
    await openPickingJobFromList(masterdata);
    await YesNoDialog.expectNotVisible();

    await BarcodeScannerComponent.type(masterdata.handlingUnits.HU1.huId);
    await confirmQtyUntilQuestion();
};

const declineAndExpectNothingPicked = async ({ pickingJobId }) => {
    await YesNoDialog.clickNoButton();

    await ErrorToast.expectOneSuccessToast({ text: 'Pick skipped' });
    await PickingJobScreen.waitForScreen();
    await YesNoDialog.expectNotVisible();
    await expectPicked({ pickingJobId, qtyPicked: [] });

    // the job is still usable: its line opens
    await PickingJobScreen.clickLineButton({ index: 1 });
    await PickingJobLineScreen.waitForScreen();
};

test('Shelf-life question, reload before the answer: reopen the job, scan again, confirm Yes → picked', async ({ page }) => {
    annotate('Shelf-life question does not survive a reload: scan again and confirm');

    const { masterdata, pickingJobId } = await askAndReload(page);
    await reopenJobAndScanAgainUntilQuestion(masterdata);
    await YesNoDialog.clickYesButton();

    await GetQuantityDialog.waitToClose();
    await PickingJobScreen.waitForScreen();
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: `${QTY_ORDERED} Stk`, qtyPicked: `${QTY_ORDERED} Stk`, qtyPickedCatchWeight: '' });
    await expectPicked({
        pickingJobId,
        qtyPicked: [{ qtyPicked: `${QTY_ORDERED} PCE`, qtyTUs: 1, qtyLUs: 1, vhu: 'vhu1', tu: 'vhu1', lu: 'lu1', processed: false, shipmentLineId: '-' }],
    });
});

test('Shelf-life question, reload before the answer: reopen the job, scan again, decline No → nothing picked', async ({ page }) => {
    annotate('Shelf-life question does not survive a reload: scan again and decline');

    const { masterdata, pickingJobId } = await askAndReload(page);
    await reopenJobAndScanAgainUntilQuestion(masterdata);
    await declineAndExpectNothingPicked({ pickingJobId });
});

test('Shelf-life question, reload before the answer: confirm the reopened quantity, decline No → nothing picked', async ({ page }) => {
    annotate('Shelf-life question does not survive a reload: confirm the quantity again and decline');

    const { pickingJobId } = await askAndReload(page);
    await confirmQtyUntilQuestion();
    await declineAndExpectNothingPicked({ pickingJobId });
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
    await openPickingJobFromList(masterdata);
    await YesNoDialog.expectNotVisible();

    await PickingJobScreen.goBack();
    await PickingJobsListScreen.goBack();
    await ApplicationsListScreen.startApplication('huManager');
    await HUManagerScreen.waitForScreen();
    await YesNoDialog.expectNotVisible();
});
