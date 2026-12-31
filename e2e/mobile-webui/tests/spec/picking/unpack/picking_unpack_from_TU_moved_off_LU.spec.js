import { test } from "../../../../playwright.config";
import { allure } from 'allure-playwright';
import { ApplicationsListScreen } from "../../../utils/screens/ApplicationsListScreen";
import { PickingJobsListScreen } from "../../../utils/screens/picking/PickingJobsListScreen";
import { PickingJobScreen } from "../../../utils/screens/picking/PickingJobScreen";
import { PickingJobLineScreen } from "../../../utils/screens/picking/PickingJobLineScreen";
import { PickingJobStepScreen } from "../../../utils/screens/picking/PickingJobStepScreen";
import { Backend } from "../../../utils/screens/Backend";
import { LoginScreen } from "../../../utils/screens/LoginScreen";
import { HUManagerScreen } from "../../../utils/screens/huManager/HUManagerScreen";
import { generateEAN13 } from "../../../utils/ean13";

// Pieces are picked into a TU on a pallet. While the job is open, the TU is taken off the pallet in the HU manager.
// The first pick is booked on the TU, the second one on the piece, and that must still be respected when unpacking.

const startJobAndMoveTUOffLU = async () => {
    const masterdata = await Backend.createMasterdata({
        language: "en_US",
        request: {
            login: { user: { language: "en_US" } },
            mobileConfig: {
                picking: {
                    aggregationType: "sales_order",
                    allowPickingAnyCustomer: true,
                    createShipmentPolicy: 'CL',
                    allowPickingAnyHU: true,
                    shipOnCloseLU: false,
                    completeJobAutomatically: false,
                    pickTo: ['LU_TU'],
                    allowCompletingPartialPickingJob: true,
                    allowSkippingRejectedReason: true, // picks of less than the open qty
                }
            },
            bpartners: { "BP1": {} },
            warehouses: { "wh": {} },
            pickingSlots: { slot1: {} },
            products: { "P1": { gtin: `0${generateEAN13().ean13}`, prices: [{ price: 1 }] } },
            packingInstructions: {
                "PI": { lu: "LU", qtyTUsPerLU: 20, tu: "TU", product: "P1", qtyCUsPerTU: 10 },
            },
            handlingUnits: {
                "HU1": { product: 'P1', warehouse: 'wh', qty: 100 },
            },
            salesOrders: {
                "SO1": {
                    bpartner: 'BP1',
                    warehouse: 'wh',
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                    // no piItemProduct => pieces are picked, not TUs
                    lines: [{ product: 'P1', qty: 10 }]
                }
            },
        }
    });

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    const documentNo = masterdata.salesOrders.SO1.documentNo;
    await PickingJobsListScreen.filterByDocumentNo(documentNo);
    const { pickingJobId } = await PickingJobsListScreen.startJob({ documentNo });
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode });
    await PickingJobScreen.setTargetLU({ lu: masterdata.packingInstructions.PI.luName });
    await PickingJobScreen.setTargetTU({ tu: masterdata.packingInstructions.PI.tuName });

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, qtyEntered: '2' });
    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, qtyEntered: '3' });
    await expectBooked({ title: 'picked 2 + 3', pickingJobId, lu: 'lu1', rows: [{ qtyPicked: '2 PCE', vhu: '-' }, { qtyPicked: '3 PCE', vhu: 'cu2' }], qtyInTU: 5 });

    await test.step('Take the TU off the pallet in the HU manager', async () => {
        const qrCode = await Backend.getHUQRCodeByIdentifier({ identifier: 'tu1' });
        await PickingJobScreen.goBack();
        await PickingJobsListScreen.goBack();
        await ApplicationsListScreen.startApplication('huManager');
        await HUManagerScreen.waitForScreen();
        await HUManagerScreen.scanHUQRCode({ huQRCode: qrCode });
        await HUManagerScreen.move({ qrCode: masterdata.warehouses.wh.locatorQRCode });
        await HUManagerScreen.goBack();
    });
    await expectBooked({ title: 'TU without LU', pickingJobId, lu: '-', rows: [{ qtyPicked: '2 PCE', vhu: '-' }, { qtyPicked: '3 PCE', vhu: 'cu2' }], qtyInTU: 5 });

    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(documentNo);
    await PickingJobsListScreen.startJob({ documentNo });

    return { masterdata, pickingJobId };
};

const expectBooked = async ({ title, pickingJobId, lu, rows, qtyInTU }) => await Backend.expect({
    title,
    pickings: {
        [pickingJobId]: {
            shipmentSchedules: { P1: { qtyPicked: rows.map(it => ({ ...it, tu: 'tu1', lu, processed: false, shipmentLineId: '-' })) } }
        }
    },
    hus: { tu1: { huStatus: 'S', storages: { P1: `${qtyInTU} PCE` } } },
});

const completeAndExpectShipped = async ({ movementQty }) => {
    await PickingJobScreen.complete();
    await Backend.expect({
        title: `shipped: ${movementQty}`,
        salesOrders: { SO1: { shipments: [{ lines: [{ product: 'P1', movementQty }] }] } },
        hus: { tu1: { huStatus: 'E', storages: { P1: `${movementQty} PCE` } } },
    });
};

const addAllureMetadata = () => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Unpack from a TU that was taken off its pallet');
    allure.severity('critical');
};

const unpackStepToFloor = async ({ index }) => {
    await PickingJobScreen.clickLineButton({ index: 1 });
    await PickingJobLineScreen.waitForScreen();
    await PickingJobLineScreen.clickStepButton({ index });
    await PickingJobStepScreen.unpick();
    await PickingJobLineScreen.goBack();
    await PickingJobScreen.waitForScreen();
};

for (const { index, rowsAfter, qtyAfter } of [
    { index: 0, rowsAfter: [{ qtyPicked: '3 PCE', vhu: 'cu2' }], qtyAfter: 3 },
    { index: 1, rowsAfter: [{ qtyPicked: '2 PCE', vhu: '-' }], qtyAfter: 2 },
]) {
    // noinspection JSUnusedLocalSymbols
    test(`TU taken off the pallet: unpack the ${index === 0 ? 'FIRST' : 'LAST'} pick - ${qtyAfter} are shipped`, async ({ page }) => {
        addAllureMetadata();
        const { pickingJobId } = await startJobAndMoveTUOffLU();

        await unpackStepToFloor({ index });
        await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: `${qtyAfter} Stk` });
        await expectBooked({ title: 'unpacked', pickingJobId, lu: '-', rows: rowsAfter, qtyInTU: qtyAfter });

        await completeAndExpectShipped({ movementQty: qtyAfter });
    });
}

// noinspection JSUnusedLocalSymbols
test('TU taken off the pallet: unpack 4 by scanning the product - 1 is shipped', async ({ page }) => {
    addAllureMetadata();
    const { masterdata, pickingJobId } = await startJobAndMoveTUOffLU();

    await PickingJobScreen.unpickItemToFloor({ scannedCode: `01${masterdata.products.P1.gtin}`, expectDefaultQty: '5', qty: '4' });
    await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '1 Stk' });
    await expectBooked({ title: 'unpacked', pickingJobId, lu: '-', rows: [{ qtyPicked: '1 PCE', vhu: '-' }], qtyInTU: 1 });

    await completeAndExpectShipped({ movementQty: 1 });
});

// noinspection JSUnusedLocalSymbols
test('TU taken off the pallet: unpack 2 of the last pick by scanning the product - 3 are shipped', async ({ page }) => {
    addAllureMetadata();
    const { masterdata } = await startJobAndMoveTUOffLU();

    await PickingJobScreen.unpickItemToFloor({ scannedCode: `01${masterdata.products.P1.gtin}`, expectDefaultQty: '5', qty: '2' });
    await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '3 Stk' });

    await completeAndExpectShipped({ movementQty: 3 });
});
