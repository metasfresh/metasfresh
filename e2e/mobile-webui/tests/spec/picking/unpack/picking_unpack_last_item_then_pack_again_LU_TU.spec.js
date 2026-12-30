import { test } from "../../../../playwright.config";
import { allure } from 'allure-playwright';
import { ApplicationsListScreen } from "../../../utils/screens/ApplicationsListScreen";
import { PickingJobsListScreen } from "../../../utils/screens/picking/PickingJobsListScreen";
import { PickingJobScreen } from "../../../utils/screens/picking/PickingJobScreen";
import { GetQuantityDialog } from "../../../utils/screens/picking/GetQuantityDialog";
import { Backend } from "../../../utils/screens/Backend";
import { LoginScreen } from "../../../utils/screens/LoginScreen";

// A valid, unique 14-digit GS1 GTIN per run (strict GTIN->product resolve, AD_Client_ID=METASFRESH).
let _gtinSeq = 0;
const uniqueGtin14 = () => {
    const seq = `${(_gtinSeq++) % 100}`.padStart(2, '0');
    const ts = `${Date.now()}`.slice(-11).padStart(11, '0');
    return `9${seq}${ts}`;
};
const gs1GtinScan = (gtin14) => `01${gtin14}`;

// Line-level pick target (PRODUCT aggregation), pick-to a bare TU: the line is a CU pick (no piItemProduct), the
// operator sets a TU target on the line and each pick packs CUs INTO that TU. Afterwards the TU is palletized
// out-of-band (HU-editor Transform) onto an LU that holds another TU, so the TU sits under a LIVE LU.
//
const createMasterdata = async ({ packedGtin }) => {
    return await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US' } },
            mobileConfig: {
                picking: {
                    aggregationType: "product",
                    allowPickingAnyCustomer: true,
                    createShipmentPolicy: 'CL',
                    allowPickingAnyHU: true,
                    pickTo: ['TU'],
                    allowCompletingPartialPickingJob: true,
                }
            },
            bpartners: { "BP1": {} },
            warehouses: { "wh": {} },
            pickingSlots: { slot1: {} },
            products: {
                "P1": { gtin: packedGtin, prices: [{ price: 1 }] },
                // Content of the LU's other TU: keeps the LU alive when the pack-to TU is destroyed.
                "P2": { prices: [{ price: 1 }] },
            },
            packingInstructions: {
                // The bare-TU pick target the CU is packed into (IFCO-like), capacity 100 CUs/TU, no LU.
                "TU_PI": { tu: "IFCO", product: "P1", qtyCUsPerTU: 100 },
                // A pallet (LU) whose TU is of the SAME TU packing instruction (same "IFCO" identifier => same M_HU_PI),
                // so the picked TU can be put onto it by the Transform (an LU -> TU packing-instruction item exists).
                "LU_PI": { lu: "LU", qtyTUsPerLU: 20, tu: "IFCO", product: "P2", qtyCUsPerTU: 100 },
                // A loose source HU holding the product to pick from.
                "SRC": { cu: true, lu: "LU", qtyTUsPerLU: 1 },
            },
            handlingUnits: {
                "HU1": { product: 'P1', warehouse: 'wh', qty: 1000, packingInstructions: 'SRC' },
                // The pallet (4 PCE of P2 in its one TU) that the pick-to TU will be put onto.
                "PALLET": { product: 'P2', warehouse: 'wh', qty: 4, packingInstructions: 'LU_PI' },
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

// PRODUCT (line-level) has no header "Scan HU" button: the pick-from HU is scanned at job level, then the line
// button opens the qty dialog (same as closeLU_stampsConsignee.spec.js).
const pickQty = async ({ qty, expectQtyEntered }) => {
    await PickingJobScreen.clickLineButton({ index: 1 });
    await GetQuantityDialog.waitForDialog();
    await GetQuantityDialog.fillAndPressDone({ qtyEntered: qty, expectQtyEntered });
    await PickingJobScreen.waitForScreen();
};

// noinspection JSUnusedLocalSymbols
test('Unpack the last item so the pack-to TU is destroyed while its LU stays live, then pack again (line-level) - succeeds (no Destroyed -> Picked, no Oops)', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Unpack the last item, then pack again');
    allure.severity('critical');

    const masterdata = await createMasterdata({ packedGtin: uniqueGtin14() });
    const packedScan = gs1GtinScan(masterdata.products.P1.gtin);

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    // The launcher list holds the open jobs of the whole shared DB (allowPickingAnyCustomer), capped to 20 entries
    // (WorkflowRestAPIService.LaunchersLimit), and other specs leave open jobs behind: narrow it to this run's order,
    // else this run's job may not be listed at all. The product-level launcher caption shows no documentNo, so the
    // launcher is still addressed by this run's own product.
    await PickingJobsListScreen.filterByDocumentNo(masterdata.salesOrders.SO1.documentNo);
    const { pickingJobId } = await PickingJobsListScreen.startJob({ index: 1, productId: masterdata.products.P1.id, qtyToDeliver: 8 });
    await PickingJobScreen.scanPickFromHU({ qrCode: masterdata.handlingUnits.HU1.qrCode });
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode });
    // line-level (PRODUCT): the TU pick target lives on the line
    await PickingJobScreen.setTargetTU({ tu: masterdata.packingInstructions.TU_PI.tuName });

    await test.step('A. Pack all 8 PCE of P1 into the new pick-to TU (tu1) - the TU target binds to tu1', async () => {
        await pickQty({ qty: 8, expectQtyEntered: '8' });
        await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '8 Stk' });
        await Backend.expect({
            title: 'after first pack: 8 PCE in the pick-to TU (tu1), no LU',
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

    await test.step('B. Out-of-band HU-editor Transform: put tu1 onto the existing pallet - the pallet now holds its own TU (4 PCE P2) and tu1', async () => {
        await Backend.tuToExistingLU({ tu: 'tu1', lu: 'PALLET' });
        await Backend.expect({
            title: 'after the Transform: tu1 (8 PCE P1) sits under the pallet next to its other TU (4 PCE P2)',
            hus: {
                PALLET: { storages: { P1: '8 PCE', P2: '4 PCE' } },
                tu1: { huStatus: 'S', storages: { P1: '8 PCE' } },
            },
        });
    });

    await test.step('C1. Unpack 5 PCE to the floor - 3 PCE stay in tu1 (partial unpack)', async () => {
        await PickingJobScreen.unpickItemToFloor({ scannedCode: packedScan, expectDefaultQty: '8', qty: '5' });
        await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '3 Stk' });
        await Backend.expect({
            title: 'after partial unpack: 3 PCE still in tu1 and booked',
            pickings: {
                [pickingJobId]: {
                    shipmentSchedules: { P1: { qtyPicked: [{ qtyPicked: '3 PCE', vhu: '-', tu: 'tu1', lu: 'PALLET', processed: false, shipmentLineId: '-' }] } }
                }
            },
            hus: { tu1: { huStatus: 'S', storages: { P1: '3 PCE' } } },
        });
    });

    await test.step('C2. Unpack the LAST 3 PCE to the floor - tu1 is left empty and destroyed, the pallet stays live (its other TU keeps it)', async () => {
        await PickingJobScreen.unpickItemToFloor({ scannedCode: packedScan, expectDefaultQty: '3', qty: '3' });
        await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '0 Stk' });
        await Backend.expect({
            title: 'after unpacking the last items: nothing booked, tu1 destroyed, pallet still holds 4 PCE P2',
            pickings: { [pickingJobId]: { shipmentSchedules: { P1: { qtyPicked: [] } } } },
            hus: {
                tu1: { huStatus: 'D' },
                PALLET: { storages: { P1: '0 PCE', P2: '4 PCE' } },
            },
        });
    });

    await test.step('D. Pack again - must succeed (no Oops) landing in a fresh TU, not the destroyed tu1', async () => {
        // Before the fix this threw "Destroyed -> Picked" (the pack-to TU target still pointed at the destroyed
        // tu1) and the UI showed "Oops". The line is empty again, so the pick-from HU is scanned once more and the
        // line button opens the qty dialog directly. The test's error watcher (see tests/utils/common.js) fails on
        // an unexpected error toast, and the line must show the full 8 Stk packed again.
        await PickingJobScreen.scanPickFromHU({ qrCode: masterdata.handlingUnits.HU1.qrCode });
        await pickQty({ qty: 8, expectQtyEntered: '8' });
        await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '8 Stk' });
        // The pack-to TU target was reset to a fresh TU: the line shows 8 Stk packed again with no Oops (above),
        // the destroyed tu1 stays destroyed (not reused) and the pallet's P1 stays 0 (the repack did not land on
        // the pallet), so the 8 PCE went into a NEW bare TU. The only booked
        // row must be the one of that new TU (tu2).
        await Backend.expect({
            title: 'after packing again: tu1 stays destroyed, the pallet is untouched',
            pickings: {
                [pickingJobId]: {
                    shipmentSchedules: { P1: { qtyPicked: [{ qtyPicked: '8 PCE', vhu: '-', tu: 'tu2', lu: '-', processed: false, shipmentLineId: '-' }] } }
                }
            },
            hus: {
                tu1: { huStatus: 'D' },
                PALLET: { storages: { P1: '0 PCE', P2: '4 PCE' } },
            },
        });
    });
});
