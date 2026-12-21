import { Backend } from '../../utils/screens/Backend';
import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { ManufacturingJobsListScreen } from '../../utils/screens/manufacturing/ManufacturingJobsListScreen';
import { ManufacturingJobScreen } from '../../utils/screens/manufacturing/ManufacturingJobScreen';
import { MaterialReceiptLineScreen } from '../../utils/screens/manufacturing/receipt/MaterialReceiptLineScreen';

// Finishing production in the mobile app when the operator never hand-issued any raw material:
// - with the finished good received and the switch «Komponenten zuteilen erzwingen» on (default), the finish is refused:
//   the raw material line is a component issued by hand (Backflush) and was never issued; nothing is written;
// - with the switch off (or a routing without issue step) the order is not closed: it stays completed (docStatus CO)
//   with planning status complete, nothing is settled (no cost difference distribution), and the order is no longer
//   offered in the job list - until a responsible person releases it for production again («Wieder für Produktion freigeben»);
// - with nothing issued and nothing received the order is closed plainly (docStatus CL).
//
// Test data mirrors a real production order: the finished good is priced per piece, the foil is priced per
// metre and only sits on a Packing BOM line (IssueOnlyForReceived), its product category is the source-HU
// category of the warehouse, the label is a Packing line without such a category, the raw material is a
// kg line that is issued by hand (Backflush) and is never issued here.

/** AD_WF_Node of the production workflow: the "issue raw material" activity (type MI) */
const NODE_540277 = 540277;

// production costing method is MovingAverageInvoice
const COSTING_METHOD_MOVING_AVERAGE_INVOICE = 'M';

// the real foil is stocked and priced per metre; metre (MTR) is inactive in the E2E seed, so the foil is stocked per centimetre
const FOIL_UOM = 'CM';
const FG_COST = 16.93;
const FOIL_COST_PER_UOM = 2.5;
const FOIL_QTY_PER_PIECE = 0.3;
const LABEL_COST = 0.05;
const QTY_RECEIVED = 2;
const MSG_FINISH_REFUSED_RECEIVED_WITHOUT_ISSUE = 'no component was issued by hand';

let costingMethodState;
let wfNodeStatesToRestore = [];

// Restore in afterEach so it runs even when the test body fails or times out; otherwise the costing method
// or the workflow node flags leak into the sibling specs.
// the hooks must declare the page fixture: Backend uses the page of the current test
test.beforeEach(async ({ page }) => {
    wfNodeStatesToRestore = [];
    costingMethodState = undefined;
    // before createMasterdata: the current-cost fixture writes under the costing method that is current at that time
    costingMethodState = await Backend.setAcctSchemaCostingMethod(COSTING_METHOD_MOVING_AVERAGE_INVOICE);
});

test.afterEach(async ({ page }) => {
    for (const state of wfNodeStatesToRestore.reverse()) {
        await Backend.setWFNodeFlags(state);
    }
    wfNodeStatesToRestore = [];
    await Backend.restoreAcctSchemaCostingMethod(costingMethodState);
    costingMethodState = undefined;
});

/** sets the flags of NODE_540277 and remembers how to put it back */
const setNode540277 = async ({ isActive, alwaysAvailableToUser }) => {
    const previous = await Backend.setWFNodeFlags({ adWfNodeId: NODE_540277, isActive, alwaysAvailableToUser });
    wfNodeStatesToRestore.push(previous);
};

const createMasterdata = async ({ withPackaging, withSecondOrder = false, isEnforceComponentIssue }) => {
    const bomLines = [{ product: 'RAW', qty: 1.2, componentType: 'Component', issueMethod: 'Backflush', uom: 'KGM' }];
    if (withPackaging) {
        bomLines.push(
            { product: 'FOIL', qty: FOIL_QTY_PER_PIECE, componentType: 'Packing', issueMethod: 'IssueOnlyForReceived', uom: FOIL_UOM },
            { product: 'LABEL', qty: 1, componentType: 'Packing', issueMethod: 'IssueOnlyForReceived' },
        );
    }

    return await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US' } },
            // per-user setting of this test's own new login user: nothing to put back
            mobileConfig: isEnforceComponentIssue !== undefined ? { manufacturing: { isEnforceComponentIssue } } : {},
            productCategories: { foilCat: {} },
            warehouses: {
                wh: withPackaging ? { receiveAsSourceHU: true, sourceHUProductCategories: ['foilCat'] } : {},
            },
            products: {
                RAW: { uom: 'KGM', currentCostPrice: 5 },
                FOIL: { uom: FOIL_UOM, currentCostPrice: FOIL_COST_PER_UOM, productCategory: 'foilCat' },
                LABEL: { currentCostPrice: LABEL_COST },
                FG: {
                    currentCostPrice: FG_COST,
                    bom: { lines: bomLines },
                },
            },
            packingInstructions: {
                PI: { lu: 'LU', qtyTUsPerLU: 10, tu: 'TU', product: 'FG', qtyCUsPerTU: QTY_RECEIVED },
            },
            handlingUnits: {
                // in stock (the job start needs it) but never issued by the operator
                HU_RAW: { product: 'RAW', warehouse: 'wh', qty: 100 },
                ...(withPackaging
                    ? {
                        HU_FOIL: { product: 'FOIL', warehouse: 'wh', qty: 100, sourceHU: true },
                        HU_LABEL: { product: 'LABEL', warehouse: 'wh', qty: 1000, sourceHU: true },
                    }
                    : {}),
            },
            manufacturingOrders: {
                PP1: {
                    warehouse: 'wh',
                    product: 'FG',
                    qty: 10,
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                },
                // another order of the same plant, still to be produced: it stays in the job list
                ...(withSecondOrder
                    ? { PP2: { warehouse: 'wh', product: 'FG', qty: 10, datePromised: '2025-03-01T00:00:00.000+02:00' } }
                    : {}),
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

const receiveFinishedGood = async ({ masterdata, qtyReceived }) => {
    const receiveButtonIndex = 1;
    await ManufacturingJobScreen.clickReceiveButton({ index: receiveButtonIndex });
    await MaterialReceiptLineScreen.selectNewTUTarget({ tuPIItemProductTestId: masterdata.packingInstructions.PI.tuPIItemProductTestId });
    await MaterialReceiptLineScreen.receiveQty({ qtyEntered: qtyReceived });
    await ManufacturingJobScreen.waitForScreen();
};

// noinspection JSUnusedLocalSymbols
test('labelOnly_rawNeverIssued_finishRefused', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F1500');
    allure.tag('F8032');
    allure.tag('F8034');
    allure.story('Finish refused: finished good received, packaging auto-issued, raw material to issue by hand never issued');
    allure.severity('critical');

    // Production shape of the workflow: the issue activity is available to the operator without being mandatory.
    await setNode540277({ isActive: true, alwaysAvailableToUser: '' });
    // NOTE: the production workflow also carries the PrintReceivedHUQRCodes label-print activity. The E2E database
    // has no such node (workflow 540118 has none), so the label print is not exercised here.
    const masterdata = await createMasterdata({ withPackaging: true, isEnforceComponentIssue: true });
    const { jobId } = await startJob(masterdata);

    await test.step('Receive 2 Stk without scanning any raw material', async () => {
        await receiveFinishedGood({ masterdata, qtyReceived: QTY_RECEIVED });
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '10 Stk', qtyReceived: `${QTY_RECEIVED} Stk` });

        await Backend.expect({
            title: 'The receipt works; the foil and the label are auto-issued',
            manufacturings: {
                [jobId]: {
                    receivedHUs: [{ tu: 'tu1', qty: `${QTY_RECEIVED} PCE` }],
                    costCollectors: [
                        { type: 'ComponentIssue', product: 'FOIL', present: true },
                        { type: 'ComponentIssue', product: 'LABEL', present: true },
                        { type: 'ComponentIssue', product: 'RAW', present: false },
                    ],
                },
            },
        });
    });

    await test.step('Finish production: refused, nothing written', async () => {
        await ManufacturingJobScreen.completeExpectingRefusal({ messageContains: MSG_FINISH_REFUSED_RECEIVED_WITHOUT_ISSUE });

        await Backend.expect({
            title: 'Refused: still completed, planning status unchanged, nothing settled',
            manufacturings: {
                [jobId]: {
                    docStatus: 'CO',
                    planningStatus: 'P',
                    costCollectors: [{ type: 'CostDifferenceDistribution', product: 'FG', present: false }],
                    currentCostPrices: { FG: FG_COST },
                },
            },
        });
    });

    await test.step('The job is still offered in the job list', async () => {
        await ManufacturingJobScreen.goBack();
        await ManufacturingJobsListScreen.expectJobListed({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
    });
});

// noinspection JSUnusedLocalSymbols
test('nothingIssuedNothingReceived_closesPlainly', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F1500: Costing');
    allure.tag('F1500');
    allure.tag('F8032');
    allure.tag('F8034');
    allure.story('Close an order on which nothing was issued and nothing was received');
    allure.severity('normal');

    await setNode540277({ isActive: true, alwaysAvailableToUser: '' });
    const masterdata = await createMasterdata({ withPackaging: false });
    const { jobId } = await startJob(masterdata);

    await ManufacturingJobScreen.complete();

    await Backend.expect({
        title: 'Closed plainly, nothing on the WIP account',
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

// noinspection JSUnusedLocalSymbols
test('orderCreatedWithoutIssueStep_receiveAndFinish_staysCompleted', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F1500');
    allure.tag('F8032');
    allure.tag('F8034');
    allure.story('Finish an order whose routing has no raw material issue step: the order stays completed');
    allure.severity('normal');

    // The order routing is copied from the workflow when the order is created: switch the issue activity off for
    // the creation only, then put it back (afterEach restores it as well should the test fail in between).
    const nodeBefore = await Backend.setWFNodeFlags({ adWfNodeId: NODE_540277, isActive: false });
    wfNodeStatesToRestore.push(nodeBefore);
    const masterdata = await createMasterdata({ withPackaging: false });
    await Backend.setWFNodeFlags({ adWfNodeId: NODE_540277, isActive: nodeBefore.isActive, alwaysAvailableToUser: nodeBefore.alwaysAvailableToUser });

    const { jobId } = await startJob(masterdata);
    await receiveFinishedGood({ masterdata, qtyReceived: QTY_RECEIVED });
    await ManufacturingJobScreen.complete();

    await Backend.expect({
        title: 'Not closed: output without raw material issued by hand, also when the order has no issue step',
        manufacturings: {
            [jobId]: {
                receivedHUs: [{ tu: 'tu1', qty: `${QTY_RECEIVED} PCE` }],
                waitUntilPostedSeconds: 60,
                docStatus: 'CO',
                costCollectors: [{ type: 'CostDifferenceDistribution', product: 'FG', present: false }],
            },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('outputWithoutIssue_finished_notOfferedUntilBackToPlanning', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F1500: Costing');
    allure.tag('F1500');
    allure.tag('F8032');
    allure.tag('F8034');
    allure.story('A finished order that is not closed leaves the job list and is offered again after «Wieder für Produktion freigeben»');
    allure.severity('critical');

    await setNode540277({ isActive: true, alwaysAvailableToUser: '' });
    // «Komponenten zuteilen erzwingen» off: with it on, the finish is refused (the raw material is never issued)
    const masterdata = await createMasterdata({ withPackaging: false, withSecondOrder: true, isEnforceComponentIssue: false });
    const documentNo = masterdata.manufacturingOrders.PP1.documentNo;
    const otherDocumentNo = masterdata.manufacturingOrders.PP2.documentNo;
    const { jobId } = await startJob(masterdata);

    await test.step('Receive 2 Stk without issuing raw material, then finish production', async () => {
        await receiveFinishedGood({ masterdata, qtyReceived: QTY_RECEIVED });
        await ManufacturingJobScreen.complete();

        await Backend.expect({
            title: 'Not closed: completed, planning status complete',
            manufacturings: {
                [jobId]: {
                    docStatus: 'CO',
                    planningStatus: 'C',
                    costCollectors: [{ type: 'CostDifferenceDistribution', product: 'FG', present: false }],
                },
            },
        });
        // the other order is listed, so the list is loaded: the finished one is really gone
        await ManufacturingJobsListScreen.expectJobListed({ documentNo: otherDocumentNo });
        await ManufacturingJobsListScreen.expectJobNotListed({ documentNo });
    });

    await test.step('A responsible person releases the order for production again («Wieder für Produktion freigeben»)', async () => {
        await Backend.releaseManufacturingOrderForProductionAgain({ jobId });
        await Backend.expect({
            title: 'Back to planning, still completed',
            manufacturings: { [jobId]: { docStatus: 'CO', planningStatus: 'P' } },
        });
    });

    await test.step('The operator opens Production again: the order is offered and can be continued', async () => {
        await ManufacturingJobsListScreen.goBack();
        await ApplicationsListScreen.startApplication('mfg');
        await ManufacturingJobsListScreen.waitForScreen();
        await ManufacturingJobsListScreen.expectJobListed({ documentNo });
        await ManufacturingJobsListScreen.startJob({ documentNo });
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '10 Stk', qtyReceived: `${QTY_RECEIVED} Stk` });
    });
});
