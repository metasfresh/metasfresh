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
