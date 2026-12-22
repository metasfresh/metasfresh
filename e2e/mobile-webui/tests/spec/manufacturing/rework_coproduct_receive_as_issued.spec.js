import { Backend } from '../../utils/screens/Backend';
import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { ManufacturingJobsListScreen } from '../../utils/screens/manufacturing/ManufacturingJobsListScreen';
import { ManufacturingJobScreen } from '../../utils/screens/manufacturing/ManufacturingJobScreen';
import { MaterialReceiptLineScreen } from '../../utils/screens/manufacturing/receipt/MaterialReceiptLineScreen';

// A rework co-product line with the issue method "Receive as issued" is received automatically, in proportion to the real weight
// of the raw cheese issued, and the mobile job shows that line read-only (the operator cannot receive it by hand).
// The raw cheese is stocked in pieces (cheese wheels) and weighed in kg, so the receipt follows the real kg of each wheel,
// not the nominal kg per piece.

// production costing method is MovingAverageInvoice
const COSTING_METHOD_MOVING_AVERAGE_INVOICE = 'M';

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

// the receive-target settings are set explicitly: the config is merged onto the global one, which differs between instances.
// Receiving without a packing item is not allowed, so a co-product line could not be received by hand in a virtual TU either.
const MOBILE_CONFIG = {
    manufacturing: {
        isScanResourceRequired: false,
        isAllowFinishedGoodsReceiveToLU: true,
        isAllowFinishedGoodsReceiveToTU: false,
        isSkipFinishedGoodsReceiveTargetStep: true,
        isCaptureCatchWeightAtReceipt: false,
        isAllowReceiveWithoutPackingItem: false,
    },
};

const startJob = async (masterdata) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();
    return await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
};

// noinspection JSUnusedLocalSymbols
test('reworkReceiveAsIssued_packingAndVariantLinesInOtherUoms_wheelsIssued_reworkReceivedAutomatically', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F1500: Costing');
    allure.tag('F1500');
    allure.feature('F8044: MobileUI Manufacturing - Automatic Receipt of Packaging Items');
    allure.tag('F8044');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('Rework co-product with issue method "Receive as issued" is received automatically at each raw issue');
    allure.severity('critical');

    const masterdata = await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US' } },
            mobileConfig: MOBILE_CONFIG,
            // the jobs list is capped by the launchers limit and sorted by DocumentNo; the orders of the sibling specs that
            // share the one E2E DB would crowd this spec's order out of the list
            sysconfigs: { [SYSCONFIG_LaunchersLimit]: '10000' },
            productCategories: { foilCat: {} },
            warehouses: { wh: { receiveAsSourceHU: true, sourceHUProductCategories: ['foilCat'] } },
            products: {
                // a cheese wheel: stocked in pieces, weighed in kg; nominal 6 kg per piece, CHF 5 per kg.
                // With a product weight, like a real cheese product: the issue then lowers the used-up HU's WeightNet by the nominal weight
                RAW: { weightNet: 6, uomConversions: [{ from: 'PCE', to: 'KGM', multiplyRate: 6, isCatchUOMForProduct: true }], currentCostPrice: 30 },
                // LFM does not exist on the test DB; the foil is stocked per centimetre
                FOIL: { uom: 'CM', currentCostPrice: 0.5, productCategory: 'foilCat' },
                TRAY: { currentCostPrice: 0.3 },
                CP: { uom: 'KGM', currentCostPrice: 6, coProductCostDistributionPercent: 20 },
                FG: {
                    currentCostPrice: 0,
                    uomConversions: [{ from: 'PCE', to: 'KGM', multiplyRate: 4 }],
                    bom: {
                        lines: [
                            { product: 'RAW', qty: 117, percentage: true, componentType: 'Component', issueMethod: 'Backflush', uom: 'KGM' },
                            { product: 'FOIL', qty: 0.4, componentType: 'Packing', issueMethod: 'IssueOnlyForReceived', uom: 'CM' },
                            { product: 'TRAY', qty: 1, componentType: 'Packing', issueMethod: 'IssueOnlyForReceived' },
                            { product: 'CP', qty: -17, percentage: true, componentType: 'CoProduct', issueMethod: 'ReceiveAsIssued', uom: 'KGM' },
                        ],
                    },
                },
            },
            // needed with isAllowReceiveWithoutPackingItem false: the finished good is received into a TU of a pallet
            packingInstructions: {
                PI: { lu: 'LU', qtyTUsPerLU: 10, tu: 'TU', product: 'FG', qtyCUsPerTU: 3 },
            },
            handlingUnits: {
                WHEEL_A: { product: 'RAW', warehouse: 'wh', qty: 1, weightNet: 6.12 },
                WHEEL_B: { product: 'RAW', warehouse: 'wh', qty: 1, weightNet: 5.85 },
                // the job start needs enough raw material on stock for the whole order
                RAW_STOCK: { product: 'RAW', warehouse: 'wh', qty: 10, weightNet: 60 },
                HU_FOIL: { product: 'FOIL', warehouse: 'wh', qty: 1000, sourceHU: true },
                HU_TRAY: { product: 'TRAY', warehouse: 'wh', qty: 1000, sourceHU: true },
            },
            manufacturingOrders: {
                PP1: { warehouse: 'wh', product: 'FG', qty: 3, datePromised: todayAtNoonIso() },
            },
        },
    });
    const { jobId } = await startJob(masterdata);

    await test.step('Issue the first wheel: the rework is received automatically and the line is read-only', async () => {
        await ManufacturingJobScreen.issueRawProduct({ index: 1, qrCode: masterdata.handlingUnits.WHEEL_A.qrCode });
        // 6.12 kg x 17 / 117 = 0.889 kg (shown in g): the real weight of the wheel, not the nominal 6 kg
        await ManufacturingJobScreen.expectReceiveButton({ index: 2, qtyReceived: '889 g', isDisabled: true });
    });
    await test.step('Issue the second wheel: the rework is topped up to the total', async () => {
        await ManufacturingJobScreen.issueRawProduct({ index: 1, qrCode: masterdata.handlingUnits.WHEEL_B.qrCode });
        // (6.12 + 5.85) kg x 17 / 117 = 1.739 kg in total, this receipt 0.850 kg
        await ManufacturingJobScreen.expectReceiveButton({ index: 2, qtyReceived: '1.739 kg', isDisabled: true });
    });
    await test.step('Receive 2 pieces of the finished good by hand', async () => {
        // 11.97 kg / 1.17 = 10.23 kg = 2.56 trays: 2 whole pieces
        await ManufacturingJobScreen.clickReceiveButton({ index: 1 });
        await MaterialReceiptLineScreen.clickReceiveTargetButtonExpectingTargetSelected({ luName: masterdata.packingInstructions.PI.luName });
        await MaterialReceiptLineScreen.receiveQty({ qtyEntered: 2 });
        await ManufacturingJobScreen.waitForScreen();
    });
    await test.step('Finish the job', async () => {
        await ManufacturingJobScreen.complete();
    });
    await test.step('Check the cost collectors and the WIP account', async () => {
        await Backend.expect({
            title: 'Finished: both automatic receipts are booked as mix variances, the cost difference is distributed',
            manufacturings: {
                [jobId]: {
                    waitUntilPostedSeconds: 60,
                    docStatus: 'CL',
                    costCollectors: [
                        // the expectation sums the collectors of a type and product: 0.889 kg + 0.850 kg
                        { type: 'MixVariance', product: 'CP', qty: -1.739, present: true },
                        { type: 'CostDifferenceDistribution', product: 'FG', present: true },
                    ],
                    // the CostDifferenceDistribution cost collector distributes the cost difference of the main product (amount in CHF), and also the cost difference of the co-product (amount in CHF, not a quantity)
                    wipAcctBalance: 0,
                    receivedCoProductHUs: [{}, {}],
                },
            },
        });
    });
});

// noinspection JSUnusedLocalSymbols
test('reworkReceiveAsIssued_reworkOnlyNoFinishedGood_finishDistributesCostDifferenceAndCloses', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F1500: Costing');
    allure.tag('F1500');
    allure.feature('F8044: MobileUI Manufacturing - Automatic Receipt of Packaging Items');
    allure.tag('F8044');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('Rework with issue method "Receive as issued": finishing without a finished good receipt distributes the cost difference (an amount in CHF) and closes');
    allure.severity('normal');

    const masterdata = await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US' } },
            mobileConfig: MOBILE_CONFIG,
            sysconfigs: { [SYSCONFIG_LaunchersLimit]: '10000' },
            warehouses: { wh: {} },
            products: {
                // a cheese wheel: nominal 35 kg per piece, CHF 5 per kg
                RAW2: { uomConversions: [{ from: 'PCE', to: 'KGM', multiplyRate: 35, isCatchUOMForProduct: true }], currentCostPrice: 175 },
                CP2: { uom: 'KGM', currentCostPrice: 6, coProductCostDistributionPercent: 20 },
                FG2: {
                    uomConversions: [{ from: 'PCE', to: 'KGM', multiplyRate: 0.2 }],
                    bom: {
                        lines: [
                            { product: 'RAW2', qty: 120, percentage: true, componentType: 'Component', issueMethod: 'Backflush', uom: 'KGM' },
                            { product: 'CP2', qty: -20, percentage: true, componentType: 'CoProduct', issueMethod: 'ReceiveAsIssued', uom: 'KGM' },
                        ],
                    },
                },
            },
            handlingUnits: {
                WHEEL_C: { product: 'RAW2', warehouse: 'wh', qty: 1, weightNet: 35.4 },
                // the job start needs enough raw material on stock for the whole order
                RAW2_STOCK: { product: 'RAW2', warehouse: 'wh', qty: 100, weightNet: 3500 },
            },
            manufacturingOrders: {
                PP1: { warehouse: 'wh', product: 'FG2', qty: 500, datePromised: todayAtNoonIso() },
            },
        },
    });
    const { jobId } = await startJob(masterdata);

    await test.step('Issue the wheel: the rework is received automatically and the line is read-only', async () => {
        await ManufacturingJobScreen.issueRawProduct({ index: 1, qrCode: masterdata.handlingUnits.WHEEL_C.qrCode });
        // 35.4 kg x 20 / 120 = 5.9 kg
        await ManufacturingJobScreen.expectReceiveButton({ index: 2, qtyReceived: '5.9 kg', isDisabled: true });
    });
    await test.step('Finish without receiving any finished good', async () => {
        await ManufacturingJobScreen.complete();
    });
    await test.step('Check the closed order and its accounts', async () => {
        // issue cost (amount): 1 PCE x CHF 175 = CHF 175; carve-out of 20 % = CHF 35;
        // rework received (quantity 5.9 kg) x CHF 6 per kg = CHF 35.40, so its cost difference (amount, not a quantity) is CHF -0.40 and the CostDifferenceDistribution cost collector books it to the rework;
        // main share (amount) CHF 175 - CHF 35 = CHF 140 with no finished good made: all of it to the cost of goods sold, cogsAcctBalance = CHF 140
        await Backend.expect({
            title: 'Finished without a finished good: closed, the main share goes to the cost of goods sold',
            manufacturings: {
                [jobId]: {
                    waitUntilPostedSeconds: 60,
                    docStatus: 'CL',
                    costCollectors: [{ type: 'CostDifferenceDistribution', product: 'FG2', present: true }],
                    cogsAcctBalance: 140,
                    wipAcctBalance: 0,
                },
            },
        });
    });
});
