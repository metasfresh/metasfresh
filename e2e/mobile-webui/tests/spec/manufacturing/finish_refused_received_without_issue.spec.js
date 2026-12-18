import { Backend } from '../../utils/screens/Backend';
import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { ManufacturingJobsListScreen } from '../../utils/screens/manufacturing/ManufacturingJobsListScreen';
import { ManufacturingJobScreen } from '../../utils/screens/manufacturing/ManufacturingJobScreen';
import { MaterialReceiptLineScreen } from '../../utils/screens/manufacturing/receipt/MaterialReceiptLineScreen';

// Switch «Rohmaterial zuteilen erzwingen» (on by default): finishing production is refused while the finished good was
// received but no raw material that has to be issued by hand was issued. The bare refusal of the label-only shape is
// asserted in close_without_issue.spec.js; this spec covers
// - the way out: the operator issues the raw material by hand and finishes again, and the order is settled and closed;
// - a BOM without raw material to issue by hand (only packaging issued with the receipt): not refused, and the finish
//   closes the order when no WIP difference is left.
//
// Data shape of close_without_issue.spec.js: the finished good is priced per piece, the raw material is a kg line issued
// by hand (Backflush), the foil (per centimetre, the E2E seed has no active metre) and the label are Packing lines issued
// only for what was received, the foil's category is the source-HU category of the warehouse.

/** AD_WF_Node of the production workflow: the "issue raw material" activity (type MI) */
const NODE_540277 = 540277;

// production costing method is MovingAverageInvoice
const COSTING_METHOD_MOVING_AVERAGE_INVOICE = 'M';

const FOIL_UOM = 'CM';
const FOIL_COST_PER_UOM = 2.5;
const FOIL_QTY_PER_PIECE = 0.3;
const LABEL_COST = 0.05;
const RAW_QTY_PER_PIECE = 1.2;
const QTY_ORDERED = 10;
const QTY_RECEIVED = 2;
/** the full required quantity: 1.2 kg x 10 pieces */
const RAW_REQUIRED_KG = RAW_QTY_PER_PIECE * QTY_ORDERED;
const MSG_FINISH_REFUSED_RECEIVED_WITHOUT_ISSUE = 'no raw material was issued by hand';

let costingMethodState;
let wfNodeStatesToRestore = [];

// the hooks must declare the page fixture: Backend uses the page of the current test
test.beforeEach(async ({ page }) => {
    wfNodeStatesToRestore = [];
    // before createMasterdata: the current-cost fixture writes under the costing method that is current at that time
    costingMethodState = await Backend.setAcctSchemaCostingMethod(COSTING_METHOD_MOVING_AVERAGE_INVOICE);
    // production shape of the workflow: the issue activity is available to the operator without being mandatory
    const previous = await Backend.setWFNodeFlags({ adWfNodeId: NODE_540277, isActive: true, alwaysAvailableToUser: '' });
    wfNodeStatesToRestore.push(previous);
});

test.afterEach(async ({ page }) => {
    for (const state of wfNodeStatesToRestore.reverse()) {
        await Backend.setWFNodeFlags(state);
    }
    wfNodeStatesToRestore = [];
    await Backend.restoreAcctSchemaCostingMethod(costingMethodState);
    costingMethodState = undefined;
});

const createMasterdata = async ({ withRaw = true, fgCost = 16.93 }) => {
    const bomLines = [
        ...(withRaw ? [{ product: 'RAW', qty: RAW_QTY_PER_PIECE, componentType: 'Component', issueMethod: 'Backflush', uom: 'KGM' }] : []),
        { product: 'FOIL', qty: FOIL_QTY_PER_PIECE, componentType: 'Packing', issueMethod: 'IssueOnlyForReceived', uom: FOIL_UOM },
        { product: 'LABEL', qty: 1, componentType: 'Packing', issueMethod: 'IssueOnlyForReceived' },
    ];

    return await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US' } },
            // the default, set explicitly so the spec does not depend on what another spec left behind
            mobileConfig: { manufacturing: { isEnforceRawMaterialIssue: true } },
            productCategories: { foilCat: {} },
            warehouses: {
                wh: { receiveAsSourceHU: true, sourceHUProductCategories: ['foilCat'] },
            },
            products: {
                RAW: { uom: 'KGM', currentCostPrice: 5 },
                FOIL: { uom: FOIL_UOM, currentCostPrice: FOIL_COST_PER_UOM, productCategory: 'foilCat' },
                LABEL: { currentCostPrice: LABEL_COST },
                FG: {
                    currentCostPrice: fgCost,
                    bom: { lines: bomLines },
                },
            },
            packingInstructions: {
                PI: { lu: 'LU', qtyTUsPerLU: 10, tu: 'TU', product: 'FG', qtyCUsPerTU: QTY_RECEIVED },
            },
            handlingUnits: {
                // exactly the required quantity, issued whole by the operator
                HU_RAW: { product: 'RAW', warehouse: 'wh', qty: RAW_REQUIRED_KG },
                HU_FOIL: { product: 'FOIL', warehouse: 'wh', qty: 100, sourceHU: true },
                HU_LABEL: { product: 'LABEL', warehouse: 'wh', qty: 1000, sourceHU: true },
            },
            manufacturingOrders: {
                PP1: {
                    warehouse: 'wh',
                    product: 'FG',
                    qty: QTY_ORDERED,
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                },
            },
        },
    });
};

const startJob = async (masterdata) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();
    return await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
};

const receiveFinishedGood = async ({ masterdata }) => {
    await ManufacturingJobScreen.clickReceiveButton({ index: 1 });
    await MaterialReceiptLineScreen.selectNewTUTarget({ tuPIItemProductTestId: masterdata.packingInstructions.PI.tuPIItemProductTestId });
    await MaterialReceiptLineScreen.receiveQty({ qtyEntered: QTY_RECEIVED });
    await ManufacturingJobScreen.waitForScreen();
};

// noinspection JSUnusedLocalSymbols
test('receivedWithoutIssue_refused_rawIssuedByHand_finishSettlesAndCloses', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F1500: Costing');
    allure.tag('F1500');
    allure.tag('F8032');
    allure.tag('F8034');
    allure.story('Finish refused while the raw material is not issued; issued by hand, the finish settles and closes');
    allure.severity('critical');

    const masterdata = await createMasterdata({});
    const documentNo = masterdata.manufacturingOrders.PP1.documentNo;
    const { jobId } = await startJob(masterdata);

    await test.step('Receive 2 Stk without issuing the raw material, finish production: refused', async () => {
        await receiveFinishedGood({ masterdata });
        await ManufacturingJobScreen.completeExpectingRefusal({ messageContains: MSG_FINISH_REFUSED_RECEIVED_WITHOUT_ISSUE });

        await Backend.expect({
            title: 'Refused: still completed, planning status unchanged, nothing settled',
            manufacturings: {
                [jobId]: {
                    docStatus: 'CO',
                    planningStatus: 'P',
                    costCollectors: [
                        { type: 'ComponentIssue', product: 'RAW', present: false },
                        { type: 'CostDifferenceDistribution', product: 'FG', present: false },
                    ],
                },
            },
        });
    });

    await test.step('The job is still listed and a further receipt is possible', async () => {
        await ManufacturingJobScreen.goBack();
        await ManufacturingJobsListScreen.expectJobListed({ documentNo });
        await ManufacturingJobsListScreen.startJob({ documentNo });
        await receiveFinishedGood({ masterdata });
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '10 Stk', qtyReceived: `${2 * QTY_RECEIVED} Stk` });
    });

    await test.step('Issue the raw material by hand and finish again: settled and closed', async () => {
        await ManufacturingJobScreen.issueRawProduct({ index: 1, qrCode: masterdata.handlingUnits.HU_RAW.qrCode, expectQtyEntered: `${RAW_REQUIRED_KG}` });
        await ManufacturingJobScreen.complete();

        await Backend.expect({
            title: 'Raw material issued by hand + main product received: the settlement books the difference and closes',
            manufacturings: {
                [jobId]: {
                    waitUntilPostedSeconds: 60,
                    docStatus: 'CL',
                    costCollectors: [
                        { type: 'ComponentIssue', product: 'RAW', present: true },
                        { type: 'CostDifferenceDistribution', product: 'FG', present: true },
                    ],
                    wipAcctBalance: 0,
                },
            },
        });
    });
});

// noinspection JSUnusedLocalSymbols
test('noRawMaterialToIssueByHand_receiptValuedAtAutoIssue_notRefused_closes', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F1500: Costing');
    allure.tag('F1500');
    allure.tag('F8032');
    allure.tag('F8034');
    allure.story('BOM without raw material to issue by hand: the finish is not refused and closes when no WIP difference is left');
    allure.severity('normal');

    // finished good valued at exactly the auto-issued packaging: 0.3 x 2.5 + 0.05 = 0.80 per piece
    const fgCost = FOIL_QTY_PER_PIECE * FOIL_COST_PER_UOM + LABEL_COST;
    const masterdata = await createMasterdata({ withRaw: false, fgCost });
    const { jobId } = await startJob(masterdata);

    await receiveFinishedGood({ masterdata });
    await ManufacturingJobScreen.complete();

    await Backend.expect({
        title: 'Not refused, closed: receipt 1.60 = auto-issued packaging 1.60, nothing to settle',
        manufacturings: {
            [jobId]: {
                waitUntilPostedSeconds: 60,
                docStatus: 'CL',
                costCollectors: [{ type: 'CostDifferenceDistribution', product: 'FG', present: false }],
                wipAcctBalance: 0,
            },
        },
    });
});
