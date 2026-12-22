import { test } from "../../../playwright.config";
import { allure } from 'allure-playwright';
import { ApplicationsListScreen } from "../../utils/screens/ApplicationsListScreen";
import { PickingJobsListScreen } from "../../utils/screens/picking/PickingJobsListScreen";
import { PickingJobScreen } from "../../utils/screens/picking/PickingJobScreen";
import { Backend } from "../../utils/screens/Backend";
import { LoginScreen } from "../../utils/screens/LoginScreen";
import { PickingJobLineScreen } from '../../utils/screens/picking/PickingJobLineScreen';
import { ManufacturingJobScreen } from '../../utils/screens/manufacturing/ManufacturingJobScreen';
import { ManufacturingJobsListScreen } from '../../utils/screens/manufacturing/ManufacturingJobsListScreen';
import { MaterialReceiptLineScreen } from '../../utils/screens/manufacturing/receipt/MaterialReceiptLineScreen';

// Completing a picking job closes the picking order (manufacturing order) it manufactured the finished good in.
// The close first posts the order and then distributes the cost remainders (amounts in CHF, no quantity): the cost collector of type
// CostDifferenceDistribution is created when the finished good or a co-product has a cost remainder that is not 0 CHF.
// A posting error must not undo the picking: the picking order is closed without that cost collector.

// production costing method is MovingAverageInvoice
const COSTING_METHOD_MOVING_AVERAGE_INVOICE = 'M';
const RAW_COST_PER_PIECE = 10;
const RAW_PIECES_PER_FINISHED_GOOD = 1;
const FINISHED_GOOD_QTY = 5;
// the finished good is received at CHF 0, the raw material of 5 pieces costs 5 x CHF 10 = CHF 50
const COST_REMAINDER_OF_FINISHED_GOOD_CHF = FINISHED_GOOD_QTY * RAW_PIECES_PER_FINISHED_GOOD * RAW_COST_PER_PIECE;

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

// coProducts: two co-products whose distribution percents add up to 110 %, which makes the posting of the order's cost collectors fail
const createMasterdata = async ({ withCoProducts }) => {
    const coProductBomLines = withCoProducts
        ? [
            { product: 'CPA', qty: -1, componentType: 'CoProduct', uom: 'KGM' },
            { product: 'CPB', qty: -1, componentType: 'CoProduct', uom: 'KGM' },
        ]
        : [];
    const coProducts = withCoProducts
        ? {
            CPA: { uom: 'KGM', currentCostPrice: 1, coProductCostDistributionPercent: 60 },
            CPB: { uom: 'KGM', currentCostPrice: 1, coProductCostDistributionPercent: 50 },
        }
        : {};

    return await Backend.createMasterdata({
        language: "en_US",
        request: {
            login: {
                user: { language: "en_US" },
            },
            mobileConfig: {
                picking: {
                    aggregationType: "sales_order",
                    allowPickingAnyCustomer: true,
                    createShipmentPolicy: 'CL',
                    allowPickingAnyHU: true,
                    pickWithNewLU: true,
                    allowNewTU: false,
                    anonymousPickHUsOnTheFly: false,
                }
            },
            bpartners: { "BP1": {} },
            warehouses: {
                "wh": {},
            },
            pickingSlots: {
                slot1: {},
            },
            products: {
                "P1": { currentCostPrice: RAW_COST_PER_PIECE },
                ...coProducts,
                "P2": {
                    prices: [{ price: 1 }],
                    currentCostPrice: 0,
                    bom: {
                        lines: [
                            { product: 'P1', qty: RAW_PIECES_PER_FINISHED_GOOD },
                            ...coProductBomLines,
                        ],
                    },
                },
            },
            productPlannings: {
                "pp1": { product: "P2", warehouse: "wh", pickingOrder: true }
            },
            packingInstructions: {
                "P1x20x4": { lu: "LU", qtyTUsPerLU: 20, tu: "P1_4CU", product: "P1", qtyCUsPerTU: 4 },
                "P2x25x5": { lu: "LU", qtyTUsPerLU: 25, tu: "P2_5CU", product: "P2", qtyCUsPerTU: 5 },
            },
            handlingUnits: {
                "HU1": { product: 'P1', warehouse: 'wh', packingInstructions: 'P2x25x5' },
            },
            salesOrders: {
                "SO1": {
                    bpartner: 'BP1',
                    warehouse: 'wh',
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                    lines: [{ product: 'P2', qty: FINISHED_GOOD_QTY, piItemProduct: 'P2_5CU' }]
                }
            },
        }
    });
};

// Picks the finished good by manufacturing it in the picking job (as pick_and_assemble.spec.js) and completes the picking job.
// @returns the id of the manufacturing job (= the picking order)
const manufactureAndComplete = async ({ masterdata }) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(masterdata.salesOrders.SO1.documentNo);
    await PickingJobsListScreen.startJob({ documentNo: masterdata.salesOrders.SO1.documentNo });
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode });
    await PickingJobScreen.setTargetLU({ lu: masterdata.packingInstructions.P2x25x5.luName });
    await PickingJobScreen.clickLineButton({ index: 1 });

    await PickingJobLineScreen.clickManufactureButton();

    await ManufacturingJobScreen.waitForScreen();
    const jobId = await ManufacturingJobsListScreen.getJobId();
    const generatedQRCode = await ManufacturingJobScreen.generateSingleHUQRCode({ piTestId: masterdata.packingInstructions.P2x25x5.tuPITestId });
    await ManufacturingJobScreen.issueRawProduct({
        index: 1,
        expectQtyEntered: FINISHED_GOOD_QTY,
        qrCode: masterdata.handlingUnits.HU1.qrCode,
    });
    await ManufacturingJobScreen.clickReceiveButton({ index: 1 });
    await MaterialReceiptLineScreen.selectExistingHUTarget({ huQRCode: generatedQRCode });
    await MaterialReceiptLineScreen.receiveQty({ expectQtyEntered: FINISHED_GOOD_QTY });
    await ManufacturingJobScreen.goBackToPickingJobLine();

    await PickingJobLineScreen.goBack();
    await PickingJobScreen.pickHU({ qrCode: generatedQRCode });
    await PickingJobScreen.complete();
    return jobId;
};

// noinspection JSUnusedLocalSymbols
test('pickingComplete_costRemainderOfFinishedGood_isDistributedBeforeThePickingOrderIsClosed', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0105: Picking');
    allure.feature('F1500: Costing');
    allure.tag('F1500');
    allure.story('Completing a picking job distributes the cost remainder of the picking order');
    allure.severity('critical');

    const masterdata = await createMasterdata({ withCoProducts: false });
    const jobId = await manufactureAndComplete({ masterdata });

    await test.step(`Check the cost collectors and the WIP account (cost remainder of the finished good: CHF ${COST_REMAINDER_OF_FINISHED_GOOD_CHF})`, async () => {
        await Backend.expect({
            title: 'Picking job completed: the cost difference is distributed and the WIP account ends at CHF 0',
            manufacturings: {
                [jobId]: {
                    waitUntilPostedSeconds: 60,
                    docStatus: 'CL',
                    costCollectors: [{ type: 'CostDifferenceDistribution', product: 'P2', present: true }],
                    wipAcctBalance: 0,
                },
            },
        });
    });
});

// noinspection JSUnusedLocalSymbols
test('pickingComplete_postingErrorBeforeTheClose_closesThePickingOrderWithoutDistribution', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0105: Picking');
    allure.feature('F1500: Costing');
    allure.tag('F1500');
    allure.story('Completing a picking job distributes the cost remainder of the picking order');
    allure.severity('normal');

    const masterdata = await createMasterdata({ withCoProducts: true });
    const jobId = await manufactureAndComplete({ masterdata });

    await test.step('Check that the picking order is closed without a cost difference distribution', async () => {
        await Backend.expect({
            title: 'Picking job completed although the posting fails: the picking order is closed, no cost difference distribution',
            manufacturings: {
                [jobId]: {
                    docStatus: 'CL',
                    costCollectors: [{ type: 'CostDifferenceDistribution', product: 'P2', present: false }],
                },
            },
        });
    });
});
