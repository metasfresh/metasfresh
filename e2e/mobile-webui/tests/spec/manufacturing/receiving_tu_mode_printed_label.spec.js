import { Backend } from '../../utils/screens/Backend';
import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { ManufacturingJobsListScreen } from '../../utils/screens/manufacturing/ManufacturingJobsListScreen';
import { ManufacturingJobScreen } from '../../utils/screens/manufacturing/ManufacturingJobScreen';
import { MaterialReceiptLineScreen } from '../../utils/screens/manufacturing/receipt/MaterialReceiptLineScreen';

// Receiving in TU mode onto a label printed in advance for a new box. Such a label names the box type, not the number
// of pieces: the receipt and the line count in the packing of that box type.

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
            // the order is on the box of 15; neither packing is the default of the product
            packingInstructions: {
                PI_15: { lu: 'LU', qtyTUsPerLU: 20, tu: 'TU_15', product: 'BOM', qtyCUsPerTU: 15 },
                PI_10: { tu: 'TU_10', product: 'BOM', qtyCUsPerTU: 10 },
            },
            generatedHUQRCodes: {
                label10: { packingInstructions: 'TU_10', product: 'BOM' },
                label15: { packingInstructions: 'TU_15', product: 'BOM' },
            },
            handlingUnits: {
                HU_COMP1: { product: 'COMP1', warehouse: 'wh', qty: 1000 },
            },
            manufacturingOrders: {
                PP1: {
                    warehouse: 'wh',
                    product: 'BOM',
                    qty: 100,
                    piItemProduct: 'TU_15',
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

/** Opens the receive line, chooses the target and receives. */
const receive = async ({ selectTarget, qtyEntered }) => {
    await ManufacturingJobScreen.clickReceiveButton({ index: 1 });
    await selectTarget();
    await MaterialReceiptLineScreen.receiveQty({ qtyEntered });
};

/** Leaves the job, opens it again and checks what the receipt line shows. */
const reopenManufacturingJobAndExpect = async ({ masterdata, qtyToReceive, qtyReceived }) => {
    await test.step('Open the order again', async () => {
        await ManufacturingJobScreen.goBack();
        await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive, qtyReceived });
    });
};

// noinspection JSUnusedLocalSymbols
test('An unused label of another box type counts in the packing of the label', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('Receipts in TU mode count TUs of the chosen packing');
    allure.severity('critical');

    const masterdata = await createMasterdata();
    const { jobId } = await loginAndStartManufacturingJob(masterdata);
    const labelQRCode = masterdata.generatedHUQRCodes.label10.qrCode;

    await test.step('Receipt 1: 1 TU onto the unused label of a box of 10', async () => {
        await receive({
            selectTarget: async () => await MaterialReceiptLineScreen.selectExistingHUTarget({ huQRCode: labelQRCode }),
            qtyEntered: '1',
        });

        await Backend.expect({
            title: '1 TU of 10 pieces received onto the label',
            manufacturings: {
                [jobId]: {
                    receivedHUs: [
                        { tu: 'tu1', lu: '-', qty: '10 PCE', assignedQty: '10 PCE' },
                    ],
                },
            },
            hus: {
                [labelQRCode]: { storages: { BOM: '10 PCE' } },
            },
        });

        // 100 pieces are 10 TUs of 10
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '10 TU', qtyReceived: '1 TU' });
    });
    await reopenManufacturingJobAndExpect({ masterdata, qtyToReceive: '10 TU', qtyReceived: '1 TU' });

    await test.step('Receipt 2: 1 TU of 15 pieces onto a new pallet', async () => {
        await receive({
            selectTarget: async () => await MaterialReceiptLineScreen.selectNewLUTarget({ luPIItemTestId: masterdata.packingInstructions.PI_15.luPIItemTestId }),
            qtyEntered: '1',
        });

        await Backend.expect({
            title: '1 TU of 10 pieces and 1 TU of 15 pieces received',
            manufacturings: {
                [jobId]: {
                    receivedHUs: [
                        { tu: 'tu1', lu: '-', qty: '10 PCE', assignedQty: '10 PCE' },
                        { lu: 'lu1', qty: '15 PCE', assignedQty: '15 PCE' },
                    ],
                },
            },
            hus: {
                [labelQRCode]: { storages: { BOM: '10 PCE' } },
                lu1: { storages: { BOM: '15 PCE' } },
            },
        });

        // 25 pieces received and 100 ordered, shown in TUs of 15
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '7 TU', qtyReceived: '2 TU' });
    });
});

// noinspection JSUnusedLocalSymbols
test("An unused label of the order's box type keeps the packing of the order", async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('Receipts in TU mode count TUs of the chosen packing');
    allure.severity('critical');

    const masterdata = await createMasterdata();
    const { jobId } = await loginAndStartManufacturingJob(masterdata);
    const labelQRCode = masterdata.generatedHUQRCodes.label15.qrCode;

    await receive({
        selectTarget: async () => await MaterialReceiptLineScreen.selectExistingHUTarget({ huQRCode: labelQRCode }),
        qtyEntered: '1',
    });

    await Backend.expect({
        title: '1 TU of 15 pieces received onto the label',
        manufacturings: {
            [jobId]: {
                receivedHUs: [
                    { tu: 'tu1', lu: '-', qty: '15 PCE', assignedQty: '15 PCE' },
                ],
            },
        },
        hus: {
            [labelQRCode]: { storages: { BOM: '15 PCE' } },
        },
    });

    // 100 pieces are 7 TUs of 15 (rounded up)
    await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '7 TU', qtyReceived: '1 TU' });
    await reopenManufacturingJobAndExpect({ masterdata, qtyToReceive: '7 TU', qtyReceived: '1 TU' });
});
