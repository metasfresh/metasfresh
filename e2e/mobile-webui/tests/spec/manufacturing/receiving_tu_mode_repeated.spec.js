import { Backend } from '../../utils/screens/Backend';
import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { ManufacturingJobsListScreen } from '../../utils/screens/manufacturing/ManufacturingJobsListScreen';
import { ManufacturingJobScreen } from '../../utils/screens/manufacturing/ManufacturingJobScreen';
import { MaterialReceiptLineScreen } from '../../utils/screens/manufacturing/receipt/MaterialReceiptLineScreen';

// Receiving in TU mode several times in a row, without leaving the order: each entered count is a count of TUs,
// on the first receipt and on every following one.
//
// The order carries its own packing (15 pieces per TU) and orders fewer pieces (10) than one TU holds.
// The automatically issued component matters: it is issued on receipt, which makes the job reload.

/** AD_WF_Node of the production workflow: the activity after the receipt, caption "QR Label drucken" */
const LABEL_NODE_ID = 540275;
const LABEL_CAPTION = 'QR Label drucken';

const RECEIPTS = 4;

let wfNodeStateToRestore;

const createMasterdata = async () => {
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
                    isSkipFinishedGoodsReceiveTargetStep: true,
                },
            },
            warehouses: {
                wh: {},
            },
            products: {
                COMP1: {},
                COMP2: {},
                BOM: {
                    bom: {
                        lines: [
                            { product: 'COMP1', qty: 1 },
                            { product: 'COMP2', qty: 1, issueMethod: 'IssueOnlyForReceived' },
                        ],
                    },
                },
            },
            packingInstructions: {
                PI: { lu: 'LU', qtyTUsPerLU: 1, tu: 'TU', product: 'BOM', qtyCUsPerTU: 15 },
            },
            handlingUnits: {
                HU_COMP1: { product: 'COMP1', warehouse: 'wh', qty: 1000 },
                HU_COMP2: { product: 'COMP2', warehouse: 'wh', qty: 1000, sourceHU: true },
            },
            manufacturingOrders: {
                PP1: {
                    warehouse: 'wh',
                    product: 'BOM',
                    qty: 10,
                    piItemProduct: 'TU',
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                },
            },
        },
    });
};

const receiveOneTUFourTimes = async ({ labelAfterEachReceipt }) => {
    const masterdata = await createMasterdata();
    const documentNo = masterdata.manufacturingOrders.PP1.documentNo;

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();
    const { jobId } = await ManufacturingJobsListScreen.startJob({ documentNo });

    for (let receiptNo = 1; receiptNo <= RECEIPTS; receiptNo++) {
        await test.step(`Receipt ${receiptNo}: 1 TU onto a new pallet`, async () => {
            await ManufacturingJobScreen.clickReceiveButton({ index: 1 });
            await MaterialReceiptLineScreen.clickReceiveTargetButtonExpectingTargetSelected({
                luName: masterdata.packingInstructions.PI.luName,
            });
            await MaterialReceiptLineScreen.receiveQty({ qtyEntered: '1' });
            await ManufacturingJobScreen.expectReceiveButton({
                index: 1,
                qtyToReceive: '1 TU',
                qtyReceived: `${receiptNo} TU`,
            });
            if (labelAfterEachReceipt) {
                await ManufacturingJobScreen.confirmPrintLabels({ caption: LABEL_CAPTION });
            }
        });
    }

    await test.step('Open the order again', async () => {
        await ManufacturingJobScreen.goBack();
        await ManufacturingJobsListScreen.startJob({ documentNo });
        await ManufacturingJobScreen.expectReceiveButton({
            index: 1,
            qtyToReceive: '1 TU',
            qtyReceived: `${RECEIPTS} TU`,
        });
    });

    await Backend.expect({
        title: 'Four pallets of 15 pieces each, 60 pieces received',
        manufacturings: {
            [jobId]: {
                receivedHUs: [
                    { lu: 'lu1', qty: '15 PCE', assignedQty: '15 PCE' },
                    { lu: 'lu2', qty: '15 PCE', assignedQty: '15 PCE' },
                    { lu: 'lu3', qty: '15 PCE', assignedQty: '15 PCE' },
                    { lu: 'lu4', qty: '15 PCE', assignedQty: '15 PCE' },
                ],
                costCollectors: [{ type: 'MaterialReceipt', product: 'BOM', qty: 60 }],
            },
        },
        // four separate pallets: were two of them the same one, it would hold more than 15 pieces
        hus: {
            lu1: { storages: { BOM: '15 PCE' } },
            lu2: { storages: { BOM: '15 PCE' } },
            lu3: { storages: { BOM: '15 PCE' } },
            lu4: { storages: { BOM: '15 PCE' } },
        },
    });
};

// only these two tests run the label step
test.describe(() => {
    // the hooks must declare the page fixture: Backend uses the page of the current test
    test.beforeEach(async ({ page }) => {
        wfNodeStateToRestore = undefined;
        // Without a finished goods label configured, nothing is printed; the step only marks the received HUs and completes.
        // The seed configures one by sysconfig, and printing it needs the print directory of a deployed server.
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

    // noinspection JSUnusedLocalSymbols
    test('Four receipts of 1 TU, labelling after each', async ({ page }) => {
        // === ALLURE METADATA ===
        allure.epic('E0160: Manufacturing Execution');
        allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
        allure.tag('F8034');
        allure.story('Repeated receipts in TU mode keep counting TUs');
        allure.severity('critical');

        await receiveOneTUFourTimes({ labelAfterEachReceipt: true });
    });

    // noinspection JSUnusedLocalSymbols
    test('Four receipts of 1 TU without labelling', async ({ page }) => {
        // === ALLURE METADATA ===
        allure.epic('E0160: Manufacturing Execution');
        allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
        allure.tag('F8034');
        allure.story('Repeated receipts in TU mode keep counting TUs');
        allure.severity('critical');

        await receiveOneTUFourTimes({ labelAfterEachReceipt: false });
    });
});

//
// Other packings and targets. No label step and no automatically issued component here.
//

const createMasterdataFor = async ({ orderQty = 10, piItemProduct, packingInstructions, handlingUnits = {} }) => {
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
                    isAllowFinishedGoodsReceiveToTU: true,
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
            packingInstructions,
            handlingUnits: {
                HU_COMP1: { product: 'COMP1', warehouse: 'wh', qty: 1000 },
                ...handlingUnits,
            },
            manufacturingOrders: {
                PP1: {
                    warehouse: 'wh',
                    product: 'BOM',
                    qty: orderQty,
                    piItemProduct,
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                },
            },
        },
    });
};

const startManufacturingJob = async (masterdata) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();
    return await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
};

/** Opens the receive line, optionally chooses the target, receives and checks what the order line shows. */
const receive = async ({ selectTarget, qtyEntered, qtyReceived, qtyToReceive }) => {
    await ManufacturingJobScreen.clickReceiveButton({ index: 1 });
    if (selectTarget) {
        await selectTarget();
    }
    await MaterialReceiptLineScreen.receiveQty({ qtyEntered });
    await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive, qtyReceived });
};

const reopenJobAndExpect = async ({ masterdata, qtyReceived, qtyToReceive }) => {
    await test.step('Open the order again', async () => {
        await ManufacturingJobScreen.goBack();
        await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive, qtyReceived });
    });
};

// noinspection JSUnusedLocalSymbols
test('Several TUs per receipt onto new pallets keep counting TUs', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('Repeated receipts in TU mode keep counting TUs');
    allure.severity('critical');

    const masterdata = await createMasterdataFor({
        piItemProduct: 'TU',
        packingInstructions: {
            PI: { lu: 'LU', qtyTUsPerLU: 20, tu: 'TU', product: 'BOM', qtyCUsPerTU: 15 },
        },
    });
    const { jobId } = await startManufacturingJob(masterdata);
    const selectNewPallet = async () => await MaterialReceiptLineScreen.selectNewLUTarget({ luPIItemTestId: masterdata.packingInstructions.PI.luPIItemTestId });

    await test.step('Receipt 1: 3 TU', async () => {
        await receive({ selectTarget: selectNewPallet, qtyEntered: '3', qtyReceived: '3 TU', qtyToReceive: '1 TU' });
    });
    await test.step('Receipt 2: 2 TU', async () => {
        await receive({ selectTarget: selectNewPallet, qtyEntered: '2', qtyReceived: '5 TU', qtyToReceive: '1 TU' });
    });
    await test.step('Receipt 3: 2 TU', async () => {
        await receive({ selectTarget: selectNewPallet, qtyEntered: '2', qtyReceived: '7 TU', qtyToReceive: '1 TU' });
    });

    await Backend.expect({
        title: '3, 2 and 2 TUs of 15 pieces received',
        manufacturings: {
            [jobId]: {
                receivedHUs: [
                    { lu: 'lu1', qty: '45 PCE', assignedQty: '45 PCE' },
                    { lu: 'lu2', qty: '30 PCE', assignedQty: '30 PCE' },
                    { lu: 'lu3', qty: '30 PCE', assignedQty: '30 PCE' },
                ],
            },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('The chosen packing counts, also when it differs from the one of the order', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('Receipts in TU mode count TUs of the chosen packing');
    allure.severity('critical');

    const masterdata = await createMasterdataFor({
        piItemProduct: 'TU_15',
        packingInstructions: {
            PI_15: { lu: 'LU_15', qtyTUsPerLU: 20, tu: 'TU_15', product: 'BOM', qtyCUsPerTU: 15 },
            PI_10: { lu: 'LU_10', qtyTUsPerLU: 20, tu: 'TU_10', product: 'BOM', qtyCUsPerTU: 10 },
        },
    });
    const { jobId } = await startManufacturingJob(masterdata);
    const { PI_15, PI_10 } = masterdata.packingInstructions;

    await test.step('Receipt 1: 1 TU of 15 pieces', async () => {
        await receive({
            selectTarget: async () => await MaterialReceiptLineScreen.selectNewLUTarget({ luPIItemTestId: PI_15.luPIItemTestId }),
            qtyEntered: '1',
            qtyReceived: '1 TU',
            qtyToReceive: '1 TU',
        });
    });
    await test.step('Receipt 2: 1 TU of 10 pieces', async () => {
        // 25 pieces received, shown in TUs of 10
        await receive({
            selectTarget: async () => await MaterialReceiptLineScreen.selectNewLUTarget({ luPIItemTestId: PI_10.luPIItemTestId }),
            qtyEntered: '1',
            qtyReceived: '3 TU',
            qtyToReceive: '1 TU',
        });
    });
    await reopenJobAndExpect({ masterdata, qtyReceived: '3 TU', qtyToReceive: '1 TU' });

    await Backend.expect({
        title: '1 TU of 15 pieces and 1 TU of 10 pieces received',
        manufacturings: {
            [jobId]: {
                receivedHUs: [
                    { lu: 'lu1', qty: '15 PCE' },
                    { lu: 'lu2', qty: '10 PCE' },
                ],
            },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test("A scanned pallet gets the order's packing, and a new TU chosen afterwards is used", async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('Receipts in TU mode count TUs of the chosen packing');
    allure.severity('critical');

    // Both packings are on the same pallet type. The default one (15) is offered first, the order is on the other (10).
    const masterdata = await createMasterdataFor({
        orderQty: 20,
        piItemProduct: 'TU_10',
        packingInstructions: {
            PI_15: { lu: 'LU', qtyTUsPerLU: 20, tu: 'TU_15', product: 'BOM', qtyCUsPerTU: 15, isDefaultForProduct: true },
            PI_10: { lu: 'LU', qtyTUsPerLU: 20, tu: 'TU_10', product: 'BOM', qtyCUsPerTU: 10 },
        },
        handlingUnits: {
            HU_PALLET: { product: 'BOM', warehouse: 'wh', packingInstructions: 'PI_15', qty: 15 },
        },
    });
    const { jobId } = await startManufacturingJob(masterdata);

    await test.step('Receipt 1: 1 TU onto the scanned pallet', async () => {
        await receive({
            selectTarget: async () => await MaterialReceiptLineScreen.selectExistingHUTarget({ huQRCode: masterdata.handlingUnits.HU_PALLET.qrCode }),
            qtyEntered: '1',
            qtyReceived: '1 TU',
            qtyToReceive: '2 TU',
        });
    });
    await test.step('Receipt 2: 1 TU onto the same pallet, without choosing a target', async () => {
        await receive({ qtyEntered: '1', qtyReceived: '2 TU', qtyToReceive: '2 TU' });
    });
    await test.step('Receipt 3: 1 new TU', async () => {
        await receive({
            selectTarget: async () => await MaterialReceiptLineScreen.selectNewTUTarget({ tuPIItemProductTestId: masterdata.packingInstructions.PI_10.tuPIItemProductTestId }),
            qtyEntered: '1',
            qtyReceived: '3 TU',
            qtyToReceive: '2 TU',
        });
    });

    await Backend.expect({
        title: 'Three TUs of 10 pieces: two onto the scanned pallet, one on its own',
        manufacturings: {
            [jobId]: {
                receivedHUs: [
                    { tu: 'tu1', lu: 'HU_PALLET', qty: '10 PCE', assignedQty: '10 PCE' },
                    { tu: 'tu2', lu: 'HU_PALLET', qty: '10 PCE', assignedQty: '10 PCE' },
                    { tu: 'tu3', qty: '10 PCE', assignedQty: '10 PCE' },
                ],
            },
        },
        // 15 pieces before plus two TUs; the third TU is not on it
        hus: {
            HU_PALLET: { storages: { BOM: '35 PCE' } },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('An order without a packing of its own keeps counting pieces', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('Receipts of an order without packing count pieces');
    allure.severity('critical');

    // a packing exists, but it is neither the default of the product nor set on the order
    const masterdata = await createMasterdataFor({
        packingInstructions: {
            PI: { lu: 'LU', qtyTUsPerLU: 20, tu: 'TU', product: 'BOM', qtyCUsPerTU: 15 },
        },
        handlingUnits: {
            HU_PALLET: { product: 'BOM', warehouse: 'wh', packingInstructions: 'PI', qty: 15 },
        },
    });
    const { jobId } = await startManufacturingJob(masterdata);
    await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '10 Stk', qtyReceived: '0 Stk' });
    const selectNewPallet = async () => await MaterialReceiptLineScreen.selectNewLUTarget({ luPIItemTestId: masterdata.packingInstructions.PI.luPIItemTestId });

    await test.step('Receipt 1: 1 piece onto a new pallet', async () => {
        await receive({ selectTarget: selectNewPallet, qtyEntered: '1', qtyReceived: '1 Stk', qtyToReceive: '10 Stk' });
    });
    await test.step('Receipt 2: 1 piece onto a new pallet', async () => {
        await receive({ selectTarget: selectNewPallet, qtyEntered: '1', qtyReceived: '2 Stk', qtyToReceive: '10 Stk' });
    });
    await test.step('Receipt 3: 1 piece onto a scanned pallet', async () => {
        await receive({
            selectTarget: async () => await MaterialReceiptLineScreen.selectExistingHUTarget({ huQRCode: masterdata.handlingUnits.HU_PALLET.qrCode }),
            qtyEntered: '1',
            qtyReceived: '3 Stk',
            qtyToReceive: '10 Stk',
        });
    });
    await reopenJobAndExpect({ masterdata, qtyReceived: '3 Stk', qtyToReceive: '10 Stk' });

    await Backend.expect({
        title: 'Three single pieces received',
        manufacturings: {
            [jobId]: {
                receivedHUs: [
                    { lu: 'lu1', qty: '1 PCE' },
                    { lu: 'lu2', qty: '1 PCE' },
                    { lu: 'HU_PALLET', qty: '1 PCE' },
                ],
            },
        },
    });
});
