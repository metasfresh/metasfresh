import { Backend } from '../../utils/screens/Backend';
import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { ManufacturingJobsListScreen } from '../../utils/screens/manufacturing/ManufacturingJobsListScreen';
import { ManufacturingJobScreen } from '../../utils/screens/manufacturing/ManufacturingJobScreen';
import { MaterialReceiptLineScreen } from '../../utils/screens/manufacturing/receipt/MaterialReceiptLineScreen';
import { VIRTUAL_TU_TARGET_TESTID } from '../../utils/screens/manufacturing/receipt/ReceiptNewHUScreen';

// Receiving in TU mode with different packings and receive targets (new pallet, scanned pallet, new TU,
// scanned TU, "No Packing Item"), several times in a row.
//
// An order with a packing counts TUs of the packing that applies to the receipt; an order without a packing of its own
// keeps counting pieces.

const createMasterdataFor = async ({ orderQty = 10, piItemProduct, packingInstructions, handlingUnits = {}, mobileManufacturing = {} }) => {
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
                    ...mobileManufacturing,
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

const loginAndStartManufacturingJob = async (masterdata) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();
    return await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
};

/** Leaves the job, opens it again and checks what the receipt line shows. */
const reopenManufacturingJobAndExpect = async ({ masterdata, qtyToReceive, qtyReceived }) => {
    await test.step('Open the order again', async () => {
        await ManufacturingJobScreen.goBack();
        await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive, qtyReceived });
    });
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
    const { jobId } = await loginAndStartManufacturingJob(masterdata);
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
        // three separate pallets
        hus: {
            lu1: { storages: { BOM: '45 PCE' } },
            lu2: { storages: { BOM: '30 PCE' } },
            lu3: { storages: { BOM: '30 PCE' } },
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
    const { jobId } = await loginAndStartManufacturingJob(masterdata);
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
    await reopenManufacturingJobAndExpect({ masterdata, qtyReceived: '3 TU', qtyToReceive: '1 TU' });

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
        // two separate pallets
        hus: {
            lu1: { storages: { BOM: '15 PCE' } },
            lu2: { storages: { BOM: '10 PCE' } },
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
    const { jobId } = await loginAndStartManufacturingJob(masterdata);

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
                    { tu: 'tu3', lu: '-', qty: '10 PCE', assignedQty: '10 PCE' },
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
    const { jobId } = await loginAndStartManufacturingJob(masterdata);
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
    await reopenManufacturingJobAndExpect({ masterdata, qtyReceived: '3 Stk', qtyToReceive: '10 Stk' });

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
        // two separate new pallets; the scanned one holds its 15 pieces plus one
        hus: {
            lu1: { storages: { BOM: '1 PCE' } },
            lu2: { storages: { BOM: '1 PCE' } },
            HU_PALLET: { storages: { BOM: '16 PCE' } },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('A receipt without a packing item converts with the packing of the order and keeps it', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('Receipts in TU mode count TUs of the chosen packing');
    allure.severity('critical');

    const masterdata = await createMasterdataFor({
        piItemProduct: 'TU',
        packingInstructions: {
            PI: { lu: 'LU', qtyTUsPerLU: 20, tu: 'TU', product: 'BOM', qtyCUsPerTU: 15 },
        },
        mobileManufacturing: { isAllowReceiveWithoutPackingItem: true },
    });
    const { jobId } = await loginAndStartManufacturingJob(masterdata);

    await test.step('Receipt 1: 1 without a packing item', async () => {
        await receive({
            selectTarget: async () => await MaterialReceiptLineScreen.selectNewTUTarget({ tuPIItemProductTestId: VIRTUAL_TU_TARGET_TESTID }),
            qtyEntered: '1',
            qtyReceived: '1 TU',
            qtyToReceive: '1 TU',
        });
    });
    await test.step('Receipt 2: 1 TU onto a new pallet', async () => {
        await receive({
            selectTarget: async () => await MaterialReceiptLineScreen.selectNewLUTarget({ luPIItemTestId: masterdata.packingInstructions.PI.luPIItemTestId }),
            qtyEntered: '1',
            qtyReceived: '2 TU',
            qtyToReceive: '1 TU',
        });
    });
    await reopenManufacturingJobAndExpect({ masterdata, qtyReceived: '2 TU', qtyToReceive: '1 TU' });

    await Backend.expect({
        title: '15 pieces without a packing and 15 pieces on a pallet received',
        manufacturings: {
            [jobId]: {
                receivedHUs: [
                    { hu: 'vhu1', lu: '-', qty: '15 PCE', assignedQty: '15 PCE' },
                    { lu: 'lu1', qty: '15 PCE', assignedQty: '15 PCE' },
                ],
            },
        },
        hus: {
            vhu1: { huType: 'V', storages: { BOM: '15 PCE' } },
            lu1: { storages: { BOM: '15 PCE' } },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test("A scanned TU gets the quantity of the order's packing", async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('Receipts in TU mode count TUs of the chosen packing');
    allure.severity('critical');

    // The default packing (15) is the first pallet target, so the app sends it along with a scanned code;
    // the order is on the packing of 10. The scanned TU has a third packing, one without a pallet.
    const masterdata = await createMasterdataFor({
        orderQty: 25,
        piItemProduct: 'TU_10',
        packingInstructions: {
            PI_15: { lu: 'LU', qtyTUsPerLU: 20, tu: 'TU_15', product: 'BOM', qtyCUsPerTU: 15, isDefaultForProduct: true },
            PI_10: { lu: 'LU', qtyTUsPerLU: 20, tu: 'TU_10', product: 'BOM', qtyCUsPerTU: 10 },
            PI_TU: { tu: 'TU_30', product: 'BOM', qtyCUsPerTU: 30 },
        },
        handlingUnits: {
            HU_TU: { product: 'BOM', warehouse: 'wh', packingInstructions: 'PI_TU', qty: 5 },
        },
    });
    const { jobId } = await loginAndStartManufacturingJob(masterdata);

    await test.step('Receipt 1: 1 TU into the scanned TU', async () => {
        await receive({
            selectTarget: async () => await MaterialReceiptLineScreen.selectExistingHUTarget({ huQRCode: masterdata.handlingUnits.HU_TU.qrCode }),
            qtyEntered: '1',
            qtyReceived: '1 TU',
            qtyToReceive: '3 TU',
        });
    });
    await reopenManufacturingJobAndExpect({ masterdata, qtyReceived: '1 TU', qtyToReceive: '3 TU' });

    await Backend.expect({
        title: '1 TU of 10 pieces received into the scanned TU',
        manufacturings: {
            [jobId]: {
                receivedHUs: [
                    { qty: '10 PCE', assignedQty: '10 PCE' },
                ],
            },
        },
        // 5 pieces before plus 10
        hus: {
            HU_TU: { storages: { BOM: '15 PCE' } },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('A new TU of another packing is counted in that packing from then on', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('Receipts in TU mode count TUs of the chosen packing');
    allure.severity('critical');

    const masterdata = await createMasterdataFor({
        orderQty: 25,
        piItemProduct: 'TU_15',
        packingInstructions: {
            PI_15: { lu: 'LU_15', qtyTUsPerLU: 20, tu: 'TU_15', product: 'BOM', qtyCUsPerTU: 15 },
            PI_10: { lu: 'LU_10', qtyTUsPerLU: 20, tu: 'TU_10', product: 'BOM', qtyCUsPerTU: 10 },
        },
    });
    const { jobId } = await loginAndStartManufacturingJob(masterdata);
    // 25 pieces are 2 TUs of 15
    await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '2 TU', qtyReceived: '0 TU' });

    await test.step('Receipt 1: 1 new TU of 10 pieces', async () => {
        // 25 pieces are 3 TUs of 10
        await receive({
            selectTarget: async () => await MaterialReceiptLineScreen.selectNewTUTarget({ tuPIItemProductTestId: masterdata.packingInstructions.PI_10.tuPIItemProductTestId }),
            qtyEntered: '1',
            qtyReceived: '1 TU',
            qtyToReceive: '3 TU',
        });
    });
    await reopenManufacturingJobAndExpect({ masterdata, qtyReceived: '1 TU', qtyToReceive: '3 TU' });

    await Backend.expect({
        title: '1 TU of 10 pieces received',
        manufacturings: {
            [jobId]: {
                receivedHUs: [
                    { tu: 'tu1', lu: '-', qty: '10 PCE', assignedQty: '10 PCE' },
                ],
            },
        },
        hus: {
            tu1: { storages: { BOM: '10 PCE' } },
        },
    });
});
