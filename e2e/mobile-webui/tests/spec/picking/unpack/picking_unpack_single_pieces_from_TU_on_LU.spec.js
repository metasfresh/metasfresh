import { test } from "../../../../playwright.config";
import { allure } from 'allure-playwright';
import { ApplicationsListScreen } from "../../../utils/screens/ApplicationsListScreen";
import { PickingJobsListScreen } from "../../../utils/screens/picking/PickingJobsListScreen";
import { PickingJobScreen } from "../../../utils/screens/picking/PickingJobScreen";
import { PickingJobLineScreen } from "../../../utils/screens/picking/PickingJobLineScreen";
import { PickingJobStepScreen } from "../../../utils/screens/picking/PickingJobStepScreen";
import { Backend } from "../../../utils/screens/Backend";
import { LoginScreen } from "../../../utils/screens/LoginScreen";
import { generateEAN13 } from "../../../utils/ean13";

// Single pieces are picked one by one into the same new TU on a pallet, then some are unpacked to the floor.
// Checked is what is booked (M_ShipmentSchedule_QtyPicked) and shipped, not only the line on the screen.

const PIECE_QR_CODE = 'LMQ#1#1.460#08.11.2025#500'; // 1 piece, 1.460 kg

const WEIGHT_PRODUCT = {
    uom: 'PCE',
    uomConversions: [{ from: 'PCE', to: 'KGM', multiplyRate: 0.10, isCatchUOMForProduct: true }],
    prices: [{ price: 5, uom: 'KGM', invoicableQtyBasedOn: 'CatchWeight' }],
};

const startJob = async ({ product, orderLine }) => {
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
            products: { "P1": product },
            packingInstructions: {
                "PI": { lu: "LU", qtyTUsPerLU: 20, tu: "TU", product: "P1", qtyCUsPerTU: 10 },
            },
            handlingUnits: {
                "HU1": { product: 'P1', warehouse: 'wh', qty: 100, weightNet: 10 },
            },
            salesOrders: {
                "SO1": {
                    bpartner: 'BP1',
                    warehouse: 'wh',
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                    lines: [{ product: 'P1', qty: 10, ...orderLine }]
                }
            },
        }
    });

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(masterdata.salesOrders.SO1.documentNo);
    const { pickingJobId } = await PickingJobsListScreen.startJob({ documentNo: masterdata.salesOrders.SO1.documentNo });
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode });
    await PickingJobScreen.setTargetLU({ lu: masterdata.packingInstructions.PI.luName });
    await PickingJobScreen.setTargetTU({ tu: masterdata.packingInstructions.PI.tuName });

    return { masterdata, pickingJobId };
};

const startJobForWeightProduct = async () => await startJob({ product: WEIGHT_PRODUCT, orderLine: { piItemProduct: 'TU' } });
// no piItemProduct => pieces are picked, not TUs
const startJobForProductWithoutWeight = async () => await startJob({
    product: { gtin: `0${generateEAN13().ean13}`, prices: [{ price: 1 }] },
    orderLine: {},
});

const unpackStepToFloor = async ({ index }) => {
    await PickingJobScreen.clickLineButton({ index: 1 });
    await PickingJobLineScreen.waitForScreen();
    await PickingJobLineScreen.clickStepButton({ index });
    await PickingJobStepScreen.unpick();
    await PickingJobLineScreen.goBack();
    await PickingJobScreen.waitForScreen();
};

// The row of the pick that created the TU has no VHU, the later ones have the piece.
const row = ({ qty, catchWeight, vhu }) => ({ qtyPicked: `${qty} PCE`, catchWeight, vhu, tu: 'tu1', lu: 'lu1' });
const pieceRow = (vhu) => row({ qty: 1, catchWeight: '1.460 KGM', vhu });

const expectBooked = async ({ title, pickingJobId, rows, qtyInTU }) => await Backend.expect({
    title,
    pickings: {
        [pickingJobId]: {
            shipmentSchedules: { P1: { qtyPicked: rows.map(it => ({ ...it, processed: false, shipmentLineId: '-' })) } }
        }
    },
    hus: {
        tu1: { huStatus: 'S', storages: { P1: `${qtyInTU} PCE` } },
        lu1: { huStatus: 'S', storages: { P1: `${qtyInTU} PCE` } },
    },
});

// `lu1` is the pallet that was packed: it must be the shipped one.
const completeAndExpectShipped = async ({ pickingJobId, rows, qtyInTU, movementQty, qtyDeliveredCatch }) => {
    await PickingJobScreen.complete();
    await Backend.expect({
        title: `shipped: ${movementQty}`,
        pickings: {
            [pickingJobId]: {
                shipmentSchedules: { P1: { qtyPicked: rows.map(it => ({ ...it, processed: true, shipmentLineId: 'shipmentLine1' })) } }
            }
        },
        salesOrders: { SO1: { shipments: [{ lines: [{ product: 'P1', movementQty, qtyDeliveredCatch }] }] } },
        hus: { lu1: { huStatus: 'E', storages: { P1: `${qtyInTU} PCE` } } },
    });
};

const addAllureMetadata = () => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Unpack single pieces from a TU on a pallet');
    allure.severity('critical');
};

// noinspection JSUnusedLocalSymbols
test('Weight product: unpack the FIRST of 3 pieces, pick one again - only that piece leaves the TU, 3 are shipped', async ({ page }) => {
    addAllureMetadata();
    const { masterdata, pickingJobId } = await startJobForWeightProduct();

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, catchWeightQRCode: Array(3).fill(PIECE_QR_CODE) });
    await expectBooked({ title: 'picked 3', pickingJobId, rows: [pieceRow('-'), pieceRow('cu2'), pieceRow('cu3')], qtyInTU: 3 });

    await unpackStepToFloor({ index: 0 });
    await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '2 Stk', qtyPickedCatchWeight: '2.92 kg' });
    await expectBooked({ title: 'first piece unpacked', pickingJobId, rows: [pieceRow('cu2'), pieceRow('cu3')], qtyInTU: 2 });

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, catchWeightQRCode: [PIECE_QR_CODE] });
    const rows = [pieceRow('cu2'), pieceRow('cu3'), pieceRow('cu4')];
    await expectBooked({ title: 'one piece picked again', pickingJobId, rows, qtyInTU: 3 });

    await completeAndExpectShipped({ pickingJobId, rows, qtyInTU: 3, movementQty: 3, qtyDeliveredCatch: 4.38 });
});

// noinspection JSUnusedLocalSymbols
test('Weight product: unpack the LAST of 3 pieces, pick that piece again - its old booking is gone, 3 are shipped', async ({ page }) => {
    addAllureMetadata();
    const { masterdata, pickingJobId } = await startJobForWeightProduct();

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, catchWeightQRCode: Array(3).fill(PIECE_QR_CODE) });
    await expectBooked({ title: 'picked 3', pickingJobId, rows: [pieceRow('-'), pieceRow('cu2'), pieceRow('cu3')], qtyInTU: 3 });

    await unpackStepToFloor({ index: 2 });
    await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '2 Stk', qtyPickedCatchWeight: '2.92 kg' });
    await expectBooked({ title: 'last piece unpacked', pickingJobId, rows: [pieceRow('-'), pieceRow('cu2')], qtyInTU: 2 });

    const qrCode = await Backend.getHUQRCodeByIdentifier({ identifier: 'cu3' });
    await PickingJobScreen.pickHU({ qrCode, catchWeightQRCode: [PIECE_QR_CODE] });
    const rows = [pieceRow('-'), pieceRow('cu2'), pieceRow('cu3')];
    await expectBooked({ title: 'the same piece picked again', pickingJobId, rows, qtyInTU: 3 });

    await completeAndExpectShipped({ pickingJobId, rows, qtyInTU: 3, movementQty: 3, qtyDeliveredCatch: 4.38 });
});

// noinspection JSUnusedLocalSymbols
test('Product without weight: picks of 2 and 3 pieces, unpack the FIRST pick - 3 are shipped', async ({ page }) => {
    addAllureMetadata();
    const { masterdata, pickingJobId } = await startJobForProductWithoutWeight();

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, qtyEntered: '2' });
    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, qtyEntered: '3' });
    await expectBooked({ title: 'picked 2 + 3', pickingJobId, rows: [row({ qty: 2, vhu: '-' }), row({ qty: 3, vhu: 'cu2' })], qtyInTU: 5 });

    await unpackStepToFloor({ index: 0 });
    await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '3 Stk' });
    const rows = [row({ qty: 3, vhu: 'cu2' })];
    await expectBooked({ title: 'first pick unpacked', pickingJobId, rows, qtyInTU: 3 });

    await completeAndExpectShipped({ pickingJobId, rows, qtyInTU: 3, movementQty: 3 });
});

// noinspection JSUnusedLocalSymbols
test('Product without weight: picks of 2 and 3 pieces, unpack the LAST pick - 2 are shipped, on the pallet that was packed', async ({ page }) => {
    addAllureMetadata();
    const { masterdata, pickingJobId } = await startJobForProductWithoutWeight();

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, qtyEntered: '2' });
    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, qtyEntered: '3' });
    await expectBooked({ title: 'picked 2 + 3', pickingJobId, rows: [row({ qty: 2, vhu: '-' }), row({ qty: 3, vhu: 'cu2' })], qtyInTU: 5 });

    await unpackStepToFloor({ index: 1 });
    await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '2 Stk' });
    const rows = [row({ qty: 2, vhu: '-' })];
    await expectBooked({ title: 'last pick unpacked', pickingJobId, rows, qtyInTU: 2 });

    await completeAndExpectShipped({ pickingJobId, rows, qtyInTU: 2, movementQty: 2 });
});

// noinspection JSUnusedLocalSymbols
test('Product without weight: picks of 2 and 3 pieces, unpack 4 by scanning the product - 1 is shipped', async ({ page }) => {
    addAllureMetadata();
    const { masterdata, pickingJobId } = await startJobForProductWithoutWeight();

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, qtyEntered: '2' });
    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, qtyEntered: '3' });
    await expectBooked({ title: 'picked 2 + 3', pickingJobId, rows: [row({ qty: 2, vhu: '-' }), row({ qty: 3, vhu: 'cu2' })], qtyInTU: 5 });

    await PickingJobScreen.unpickItemToFloor({ scannedCode: `01${masterdata.products.P1.gtin}`, expectDefaultQty: '5', qty: '4' });
    await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '1 Stk' });
    const rows = [row({ qty: 1, vhu: '-' })];
    await expectBooked({ title: 'the last pick and 1 of the first pick unpacked', pickingJobId, rows, qtyInTU: 1 });

    await completeAndExpectShipped({ pickingJobId, rows, qtyInTU: 1, movementQty: 1 });
});
