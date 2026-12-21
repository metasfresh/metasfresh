import { test } from "../../../../playwright.config";
import { allure } from 'allure-playwright';
import { ApplicationsListScreen } from "../../../utils/screens/ApplicationsListScreen";
import { PickingJobsListScreen } from "../../../utils/screens/picking/PickingJobsListScreen";
import { PickingJobScreen } from "../../../utils/screens/picking/PickingJobScreen";
import { Backend } from "../../../utils/screens/Backend";
import { LoginScreen } from "../../../utils/screens/LoginScreen";

// A valid, unique 14-digit GS1 GTIN per run (strict GTIN->product resolve, AD_Client_ID=METASFRESH).
// (Same rationale as picking_partial_unpack.spec.js: high-order per-call counter so back-to-back GTINs
// differ by 2 high-order digits, never a single trailing digit.)
let _gtinSeq = 0;
const uniqueGtin14 = () => {
    const seq = `${(_gtinSeq++) % 100}`.padStart(2, '0');
    const ts = `${Date.now()}`.slice(-11).padStart(11, '0');
    return `9${seq}${ts}`;
};
const gs1GtinScan = (gtin14) => `01${gtin14}`;

// Pick-to-CU INTO a bare TU (no LU), header-level aggregation (sales_order): the line is a CU pick (no
// piItemProduct), the operator sets a bare-TU pick target and each pick packs a CU INTO that TU.
const createMasterdata = async ({ packedGtin }) => {
    return await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US' } },
            mobileConfig: {
                picking: {
                    aggregationType: "sales_order",
                    allowPickingAnyCustomer: true,
                    createShipmentPolicy: 'CL',
                    allowPickingAnyHU: true,
                    // Bare TU target (no LU): the CU is packed directly into a top-level TU.
                    pickTo: ['TU'],
                    allowCompletingPartialPickingJob: true,
                }
            },
            bpartners: { "BP1": {} },
            warehouses: { "wh": {} },
            pickingSlots: { slot1: {} },
            products: {
                "P1": { gtin: packedGtin, prices: [{ price: 1 }] },
            },
            packingInstructions: {
                // The bare-TU pick target the CU is packed into (IFCO-like), capacity 100 CUs/TU, no LU.
                "TU_PI": { tu: "IFCO", product: "P1", qtyCUsPerTU: 100 },
                // A loose source HU holding the product to pick from.
                "SRC": { cu: true, lu: "LU", qtyTUsPerLU: 1 },
            },
            handlingUnits: {
                "HU1": { product: 'P1', warehouse: 'wh', qty: 1000, packingInstructions: 'SRC' },
            },
            salesOrders: {
                "SO1": {
                    bpartner: 'BP1',
                    warehouse: 'wh',
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                    // No piItemProduct => the line is a CU (product) pick; the CU is packed into the TU target.
                    lines: [{ product: 'P1', qty: 8 }]
                }
            },
        }
    });
};

const loginAndStartJob = async ({ masterdata }) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(masterdata.salesOrders.SO1.documentNo);
    const { pickingJobId } = await PickingJobsListScreen.startJob({ documentNo: masterdata.salesOrders.SO1.documentNo });
    // A CU line (no piItemProduct) auto-navigates into the single line's PickLineScanScreen after the
    // slot scan; step back up to the job screen (same as pick_by_EAN13.spec.js's "LU/CU -> top level TU").
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode, expectNextScreen: 'PickLineScanScreen', gotoPickingJobScreen: true });
    // Set a bare TU pick target (no LU) — the CU picks are packed into THIS TU.
    await PickingJobScreen.setTargetTU({ tu: masterdata.packingInstructions.TU_PI.tuName });
    return { pickingJobId };
};

// noinspection JSUnusedLocalSymbols
test('Unpack the last item(s) so the pack-to TU is destroyed, then pack again - succeeds into a live TU (no Destroyed -> Picked, no Oops)', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Unpack the last item, then pack again');
    allure.severity('critical');

    const masterdata = await createMasterdata({ packedGtin: uniqueGtin14() });
    const packedScan = gs1GtinScan(masterdata.products.P1.gtin);

    const { pickingJobId } = await loginAndStartJob({ masterdata });

    await test.step('Pack all 8 PCE of P1 into the new pick-to TU', async () => {
        await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, qtyEntered: 8, expectQtyEntered: '8' });
        await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '8 Stk' });
        await Backend.expect({
            title: 'after first pack: 8 PCE of P1 in the pick-to TU (tu1)',
            pickings: {
                [pickingJobId]: {
                    shipmentSchedules: {
                        P1: { qtyPicked: [{ qtyPicked: '8 PCE', qtyTUs: 1, qtyLUs: 0, vhu: '-', tu: 'tu1', lu: '-', processed: false, shipmentLineId: '-' }] }
                    }
                }
            },
            hus: { tu1: { huStatus: 'S', storages: { P1: '8 PCE' } } },
        });
    });

    await test.step('Unpack 5 PCE to the floor - 3 PCE stay in the pack-to TU (partial unpack)', async () => {
        await PickingJobScreen.unpickItemToFloor({ scannedCode: packedScan, expectDefaultQty: '8', qty: '5' });
        await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '3 Stk' });
        await Backend.expect({
            title: 'after partial unpack: 3 PCE still in tu1',
            hus: { tu1: { huStatus: 'S', storages: { P1: '3 PCE' } } },
        });
    });

    await test.step('Unpack the LAST 3 PCE to the floor - the pack-to TU is left empty and destroyed', async () => {
        await PickingJobScreen.unpickItemToFloor({ scannedCode: packedScan, expectDefaultQty: '3', qty: '3' });
        await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '0 Stk' });
        await Backend.expect({
            title: 'after unpacking the last items: nothing picked, tu1 destroyed',
            hus: { tu1: { huStatus: 'D' } },
        });
    });

    await test.step('Pack again (customer path) - must succeed and land in a live TU, not the destroyed tu1', async () => {
        // Before the fix this threw "Destroyed -> Picked" (the pack-to target still pointed at the
        // destroyed tu1) and the UI showed "Oops". The pick goes through the SOURCE HU QR (not the GTIN);
        // the test's error watcher (see tests/utils/common.js) fails on an unexpected error toast, and the
        // assertions below then verify the picked qty landed in a live TU (tu2).
        await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, qtyEntered: 8, expectQtyEntered: '8' });
        await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '8 Stk' });
        await Backend.expect({
            title: 'after packing again: 8 PCE in a NEW live TU (tu2); tu1 stays destroyed',
            pickings: {
                [pickingJobId]: {
                    shipmentSchedules: {
                        P1: { qtyPicked: [{ qtyPicked: '8 PCE', qtyTUs: 1, qtyLUs: 0, vhu: '-', tu: 'tu2', lu: '-', processed: false, shipmentLineId: '-' }] }
                    }
                }
            },
            hus: {
                tu2: { huStatus: 'S', storages: { P1: '8 PCE' } },
                tu1: { huStatus: 'D' },
            },
        });
    });
});
