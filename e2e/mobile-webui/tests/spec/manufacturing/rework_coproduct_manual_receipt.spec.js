import { Backend } from '../../utils/screens/Backend';
import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { ManufacturingJobsListScreen } from '../../utils/screens/manufacturing/ManufacturingJobsListScreen';
import { ManufacturingJobScreen } from '../../utils/screens/manufacturing/ManufacturingJobScreen';
import { MaterialReceiptLineScreen } from '../../utils/screens/manufacturing/receipt/MaterialReceiptLineScreen';

// A rework co-product line (negative quantity, kg) is received by hand in the mobile manufacturing job, and the job is finished.
// What the finish books depends on the received rework quantity and on whether the finished good already has a current cost:
// the cost difference distribution (cost collector type CostDifferenceDistribution) is created when the finished good or the rework has a cost remainder
// (an amount in CHF, no quantity) that is not 0.

// production costing method is MovingAverageInvoice
const COSTING_METHOD_MOVING_AVERAGE_INVOICE = 'M';

const RAW_COST_PER_KG = 5;
const REWORK_COST_PER_KG = 8;
const REWORK_PERCENT = 30;
const QTY_ORDERED = 3;
const RAW_KG_PER_PIECE = 30;
const RAW_HU_KG = 90;
const REWORK_KG_PER_PIECE = 5.625;
// 16.875 kg = 30 % x (90 kg x CHF 5) / CHF 8
const REWORK_KG_PLANNED = QTY_ORDERED * REWORK_KG_PER_PIECE;

const SYSCONFIG_LaunchersLimit = 'WorkflowRestAPIService.LaunchersLimit';

let costingMethodState;

// the hooks must declare the page fixture: Backend uses the page of the current test
test.beforeEach(async ({ page }) => {
    costingMethodState = undefined;
    // before createMasterdata: the current-cost fixture writes under the costing method that is current at that time
    costingMethodState = await Backend.setAcctSchemaCostingMethod(COSTING_METHOD_MOVING_AVERAGE_INVOICE);
});

test.afterEach(async ({ page }) => {
    try {
        await Backend.restoreAcctSchemaCostingMethod(costingMethodState);
    } finally {
        costingMethodState = undefined;
    }
});

const todayAtNoonIso = () => {
    const now = new Date();
    const pad = (n) => String(n).padStart(2, '0');
    const offsetMinutes = -now.getTimezoneOffset();
    const sign = offsetMinutes >= 0 ? '+' : '-';
    const offset = `${sign}${pad(Math.floor(Math.abs(offsetMinutes) / 60))}:${pad(Math.abs(offsetMinutes) % 60)}`;
    return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}T12:00:00.000${offset}`;
};

const createMasterdata = async ({ fgCost }) =>
    await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US' } },
            // the receive-target settings are set explicitly: the config is merged onto the global one, which differs between instances
            // (finished good: the single pallet is selected right away; rework: the chooser is shown and a new TU is picked)
            mobileConfig: {
                manufacturing: {
                    isScanResourceRequired: false,
                    isAllowFinishedGoodsReceiveToLU: true,
                    isAllowFinishedGoodsReceiveToTU: false,
                    isSkipFinishedGoodsReceiveTargetStep: true,
                    isCaptureCatchWeightAtReceipt: false,
                },
            },
            // the jobs list is capped by the launchers limit and sorted by DocumentNo; the orders of the sibling specs that
            // share the one E2E DB would crowd this spec's order out of the list
            sysconfigs: { [SYSCONFIG_LaunchersLimit]: '10000' },
            warehouses: { wh: {} },
            products: {
                RAW: { uom: 'KGM', currentCostPrice: RAW_COST_PER_KG },
                CP: { uom: 'KGM', currentCostPrice: REWORK_COST_PER_KG, coProductCostDistributionPercent: REWORK_PERCENT },
                FG: {
                    currentCostPrice: fgCost,
                    bom: {
                        lines: [
                            { product: 'RAW', qty: RAW_KG_PER_PIECE, componentType: 'Component', issueMethod: 'Backflush', uom: 'KGM' },
                            { product: 'CP', qty: -REWORK_KG_PER_PIECE, componentType: 'CoProduct', uom: 'KGM' },
                        ],
                    },
                },
            },
            packingInstructions: {
                PI: { lu: 'LU', qtyTUsPerLU: 10, tu: 'TU', product: 'FG', qtyCUsPerTU: QTY_ORDERED },
                // the rework is received into a TU of the full planned quantity (a TU is needed while receiving without packing item is not allowed)
                PI_CP: { lu: 'LU', qtyTUsPerLU: 10, tu: 'TU_CP', product: 'CP', qtyCUsPerTU: REWORK_KG_PLANNED },
            },
            handlingUnits: {
                HU_RAW: { product: 'RAW', warehouse: 'wh', qty: RAW_HU_KG },
                // the job start needs enough raw material on stock for the whole order
                HU_RAW_STOCK: { product: 'RAW', warehouse: 'wh', qty: 1000 },
            },
            manufacturingOrders: {
                PP1: { warehouse: 'wh', product: 'FG', qty: QTY_ORDERED, datePromised: todayAtNoonIso() },
            },
        },
    });

const startJob = async (masterdata) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();
    return await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
};

// Receives the quantity into a new TU. When the line offers a single pallet, tapping the receive target selects it right away (autoSelectedLuName).
const receive = async ({ index, tuPIItemProductTestId, autoSelectedLuName, qtyEntered }) => {
    await ManufacturingJobScreen.clickReceiveButton({ index });
    if (autoSelectedLuName) {
        await MaterialReceiptLineScreen.clickReceiveTargetButtonExpectingTargetSelected({ luName: autoSelectedLuName });
    } else {
        await MaterialReceiptLineScreen.selectNewTUTarget({ tuPIItemProductTestId });
    }
    await MaterialReceiptLineScreen.receiveQty({ qtyEntered });
    await ManufacturingJobScreen.waitForScreen();
};

// Issues the raw material, receives the finished goods and the rework by hand, finishes the job and checks the expectations.
const runFlow = async ({ fgCost, reworkKg, expectation }) => {
    const masterdata = await createMasterdata({ fgCost });
    const { jobId } = await startJob(masterdata);

    await test.step('Issue the raw material', async () => {
        await ManufacturingJobScreen.issueRawProduct({ index: 1, qrCode: masterdata.handlingUnits.HU_RAW.qrCode, expectQtyEntered: `${RAW_HU_KG}` });
    });
    await test.step('Receive the finished goods', async () => {
        await receive({ index: 1, autoSelectedLuName: masterdata.packingInstructions.PI.luName, qtyEntered: QTY_ORDERED });
    });
    await test.step(`Receive ${reworkKg} kg of the rework by hand`, async () => {
        await receive({ index: 2, tuPIItemProductTestId: masterdata.packingInstructions.PI_CP.tuPIItemProductTestId, qtyEntered: reworkKg });
    });
    await test.step('Finish the job', async () => {
        await ManufacturingJobScreen.complete();
    });
    await test.step('Check the cost collectors, the WIP account and the current costs', async () => {
        await Backend.expect({
            title: 'Finished: the rework is booked as a mix variance, the cost difference is distributed when the finished good or the rework has a cost remainder',
            manufacturings: {
                [jobId]: {
                    waitUntilPostedSeconds: 60,
                    docStatus: 'CL',
                    ...expectation,
                    costCollectors: [{ type: 'MixVariance', product: 'CP', qty: -reworkKg, present: true }, ...expectation.costCollectors],
                },
            },
        });
    });
};

// noinspection JSUnusedLocalSymbols
test('reworkCoProduct_receivedByHand_newFinishedGood_distributes', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F1500: Costing');
    allure.tag('F1500');
    allure.story('Rework received by hand is valued by the cost difference distribution');
    allure.severity('critical');

    await runFlow({
        fgCost: 0,
        reworkKg: REWORK_KG_PLANNED,
        expectation: {
            costCollectors: [{ type: 'CostDifferenceDistribution', product: 'FG', present: true }],
            wipAcctBalance: 0,
            currentCostPrices: { CP: 8, FG: 105 },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('reworkCoProduct_receivedLessThanPlanned_newFinishedGood_truesUpRework', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F1500: Costing');
    allure.tag('F1500');
    allure.story('Rework received by hand is valued by the cost difference distribution');
    allure.severity('critical');

    await runFlow({
        fgCost: 0,
        reworkKg: 15,
        expectation: {
            costCollectors: [{ type: 'CostDifferenceDistribution', product: 'FG', present: true }],
            wipAcctBalance: 0,
            // the cost difference distribution trues the rework up from CHF 120 (15 kg x CHF 8) to CHF 135, i.e. CHF 9 per kg
            currentCostPrices: { CP: 9 },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('reworkCoProduct_finishedGoodWithCurrentCost_noDistribution', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F1500: Costing');
    allure.tag('F1500');
    allure.story('Rework received by hand is valued by the cost difference distribution');
    allure.severity('normal');

    // the finished good has a cost remainder of CHF 0 (315 - 105 x 3) and the rework (received at the planned 16.875 kg) has none either, so no cost difference is distributed and the WIP account is CHF 0
    await runFlow({
        fgCost: 105,
        reworkKg: REWORK_KG_PLANNED,
        expectation: {
            costCollectors: [{ type: 'CostDifferenceDistribution', product: 'FG', present: false }],
            wipAcctBalance: 0,
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('reworkCoProduct_receivedLessThanPlanned_finishedGoodWithCurrentCost_coProductCostRemainderDistributed', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F1500: Costing');
    allure.tag('F1500');
    allure.story('Rework received by hand is valued by the cost difference distribution');
    allure.severity('normal');

    // the finished good has a cost remainder of CHF 0 (315 - 105 x 3), but the rework (15 kg received at CHF 8 per kg = CHF 120)
    // has one of CHF 15 against its share of CHF 135: the cost difference distribution is created for it, the WIP account ends at CHF 0
    await runFlow({
        fgCost: 105,
        reworkKg: 15,
        expectation: {
            costCollectors: [
                { type: 'CostDifferenceDistribution', product: 'FG', present: true },
                { type: 'UsageVariance', product: 'CP', qty: -1.875, present: true },
            ],
            wipAcctBalance: 0,
            // (15 kg x CHF 8 + CHF 15) / 15 kg = CHF 9 per kg
            currentCostPrices: { CP: 9 },
        },
    });
});
