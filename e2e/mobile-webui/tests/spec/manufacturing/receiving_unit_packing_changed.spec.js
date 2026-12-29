import { Backend } from '../../utils/screens/Backend';
import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { ManufacturingJobsListScreen } from '../../utils/screens/manufacturing/ManufacturingJobsListScreen';
import { ManufacturingJobScreen } from '../../utils/screens/manufacturing/ManufacturingJobScreen';
import { MaterialReceiptLineScreen } from '../../utils/screens/manufacturing/receipt/MaterialReceiptLineScreen';
import { GetQuantityDialog } from '../../utils/screens/picking/GetQuantityDialog';

// The packing data of the product changes while a production order is being received in TU mode.
// The unit of the order must not change with it: what the screen showed when the order was opened stays.
//
// The labelling step between two receipts makes the job reload, so that the change takes effect on the screen.

/** AD_WF_Node of the production workflow: the activity after the receipt, caption "QR Label drucken" */
const LABEL_NODE_ID = 540275;
const LABEL_CAPTION = 'QR Label drucken';

/** A receipt of many TUs takes longer than the default wait of the screen objects. */
const RECEIPT_TIMEOUT = 60000;

let wfNodeStateToRestore;

// the hooks must declare the page fixture: Backend uses the page of the current test
test.beforeEach(async ({ page }) => {
    wfNodeStateToRestore = undefined;
    // Without a finished goods label configured, nothing is printed; the step only marks the received HUs and completes.
    // The previous value is restored automatically after the test.
    await Backend.setSystemSysconfigs({ 'de.metas.handlingunits.FinishedGoodsLabel.AD_Process_ID': '-1' });
    wfNodeStateToRestore = await Backend.setWFNodeFlags({ adWfNodeId: LABEL_NODE_ID, activityType: 'PrintReceivedHUQRCodes' });
});

// restore in afterEach so it runs even when the test body fails or times out
test.afterEach(async ({ page }) => {
    if (wfNodeStateToRestore) {
        await Backend.setWFNodeFlags(wfNodeStateToRestore);
        wfNodeStateToRestore = undefined;
    }
});

const createMasterdata = async ({ isDefaultForProduct }) => {
    return await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: {
                user: { language: 'en_US' },
            },
            mobileConfig: {
                manufacturing: {
                    receiveUnitType: 'TU',
                    isAllowFinishedGoodsReceiveToLU: true,
                    isAllowFinishedGoodsReceiveToTU: false,
                    isSkipFinishedGoodsReceiveTargetStep: false,
                },
            },
            warehouses: {
                wh: {},
            },
            products: {
                COMP1: {},
                BOM: { bom: { lines: [{ product: 'COMP1', qty: 1 }] } },
            },
            packingInstructions: {
                PI: { lu: 'LU', qtyTUsPerLU: 20, tu: 'TU', product: 'BOM', qtyCUsPerTU: 15, isDefaultForProduct },
            },
            handlingUnits: {
                HU_COMP1: { product: 'COMP1', warehouse: 'wh', qty: 1000 },
            },
            // the order itself names no packing
            manufacturingOrders: {
                PP1: {
                    warehouse: 'wh',
                    product: 'BOM',
                    qty: 100,
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                },
            },
        },
    });
};

/** Changes the default flag of the packing which createMasterdata created for the same TU and product. */
const setDefaultPacking = async (isDefaultForProduct) => {
    await Backend.createMasterdata({
        request: {
            packingInstructions: {
                PI: { tu: 'TU', product: 'BOM', isDefaultForProduct },
            },
        },
    });
};

const loginAndStartManufacturingJob = async (masterdata) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();
    return await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
};

const reopenManufacturingJob = async (masterdata) => {
    await ManufacturingJobScreen.goBack();
    await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
};

/** Opens the receive line, optionally chooses a new pallet, and receives the quantity. */
const receive = async ({ masterdata, onNewPallet, qtyEntered }) => {
    await ManufacturingJobScreen.clickReceiveButton({ index: 1 });
    if (onNewPallet) {
        await MaterialReceiptLineScreen.selectNewLUTarget({ luPIItemTestId: masterdata.packingInstructions.PI.luPIItemTestId });
    }
    await MaterialReceiptLineScreen.clickReceiveQtyButton();
    await GetQuantityDialog.fillAndPressDone({ qtyEntered });
    await ManufacturingJobScreen.waitForScreen({ timeout: RECEIPT_TIMEOUT });
};

// noinspection JSUnusedLocalSymbols
test('TUs stay TUs when the default packing is removed meanwhile', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('The unit of a receipt does not change while the order is running');
    allure.severity('critical');

    const masterdata = await createMasterdata({ isDefaultForProduct: true });
    const { jobId } = await loginAndStartManufacturingJob(masterdata);
    const expectReceivedPallets = async (...qtys) => await Backend.expect({
        title: `Pallets received: ${qtys.join(', ')}`,
        manufacturings: {
            [jobId]: {
                receivedHUs: qtys.map((qty, i) => ({ lu: `lu${i + 1}`, qty })),
            },
        },
        // separate pallets: were two of them the same one, it would hold the sum of both receipts
        hus: Object.fromEntries(qtys.map((qty, i) => [`lu${i + 1}`, { storages: { BOM: qty } }])),
    });

    await test.step('Receipt 1: 1 TU onto a new pallet', async () => {
        await receive({ masterdata, onNewPallet: true, qtyEntered: '1' });
        await expectReceivedPallets('15 PCE');
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '7 TU', qtyReceived: '1 TU' });
    });

    await setDefaultPacking(false);
    await ManufacturingJobScreen.confirmPrintLabels({ caption: LABEL_CAPTION });
    await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '7 TU', qtyReceived: '1 TU' });

    await test.step('Receipt 2: 1 TU onto a new pallet', async () => {
        await receive({ masterdata, onNewPallet: true, qtyEntered: '1' });
        await expectReceivedPallets('15 PCE', '15 PCE');
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '7 TU', qtyReceived: '2 TU' });
    });

    await test.step('Receipt 3, after opening the order again: 1 TU onto a new pallet', async () => {
        await reopenManufacturingJob(masterdata);
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '7 TU', qtyReceived: '2 TU' });
        await receive({ masterdata, onNewPallet: true, qtyEntered: '1' });
        await expectReceivedPallets('15 PCE', '15 PCE', '15 PCE');
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '7 TU', qtyReceived: '3 TU' });
    });
});

// noinspection JSUnusedLocalSymbols
test('Pieces stay pieces when the product gets a default packing meanwhile', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('The unit of a receipt does not change while the order is running');
    allure.severity('critical');

    const masterdata = await createMasterdata({ isDefaultForProduct: false });
    const { jobId } = await loginAndStartManufacturingJob(masterdata);

    // exactly 1 piece: only then the pallet stays as the target of the next receipt
    await test.step('Receipt 1: 1 piece onto a new pallet', async () => {
        await receive({ masterdata, onNewPallet: true, qtyEntered: '1' });
        await Backend.expect({
            manufacturings: { [jobId]: { receivedHUs: [{ lu: 'lu1', qty: '1 PCE' }] } },
        });
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '100 Stk', qtyReceived: '1 Stk' });
    });

    await setDefaultPacking(true);
    await ManufacturingJobScreen.confirmPrintLabels({ caption: LABEL_CAPTION });
    await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '100 Stk', qtyReceived: '1 Stk' });

    await test.step('Receipt 2: 40 pieces onto the same pallet', async () => {
        await receive({ masterdata, onNewPallet: false, qtyEntered: '40' });
        // the pallet first: its content says directly how many pieces were booked
        await Backend.expect({
            title: 'The pallet holds 1 + 40 pieces',
            hus: { lu1: { storages: { BOM: '41 PCE' } } },
        });
        await Backend.expect({
            title: 'The 40 pieces are received in TUs of 15, 15 and 10',
            manufacturings: {
                [jobId]: {
                    receivedHUs: [
                        { lu: 'lu1', qty: '1 PCE' },
                        { tu: 'tu1', lu: 'lu1', qty: '15 PCE' },
                        { tu: 'tu2', lu: 'lu1', qty: '15 PCE' },
                        { tu: 'tu3', lu: 'lu1', qty: '10 PCE' },
                    ],
                },
            },
        });
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '100 Stk', qtyReceived: '41 Stk' });
    });

    await test.step('Open the order again', async () => {
        await reopenManufacturingJob(masterdata);
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '100 Stk', qtyReceived: '41 Stk' });
    });
});
