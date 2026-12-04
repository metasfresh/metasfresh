import { test } from "../../../../playwright.config";
import { allure } from 'allure-playwright';
import { ApplicationsListScreen } from "../../../utils/screens/ApplicationsListScreen";
import { PickingJobsListScreen } from "../../../utils/screens/picking/PickingJobsListScreen";
import { PickingJobScreen } from "../../../utils/screens/picking/PickingJobScreen";
import { PickingJobLineScreen } from "../../../utils/screens/picking/PickingJobLineScreen";
import { PickingJobStepScreen } from "../../../utils/screens/picking/PickingJobStepScreen";
import { Backend } from "../../../utils/screens/Backend";
import { LoginScreen } from "../../../utils/screens/LoginScreen";

// The picking action `unpickItem` controls the job-screen entry "Unpack item" (not the per-step unpick).
// The role under test has a picking access row with isAllowAllActions=false and NO included role, so no
// allow-all role can bring the button back: it is shown if and only if `unpickItem` is granted.

// A valid 14-digit GS1 GTIN, unique per run and per call (the strict GTIN -> product resolve of the
// unpick product scan throws if two products share a GTIN); same construction as picking_partial_unpack.spec.js.
let _gtinSeq = 0;
const uniqueGtin14 = () => {
    const seq = `${(_gtinSeq++) % 100}`.padStart(2, '0');
    const ts = `${Date.now()}`.slice(-11).padStart(11, '0');
    return `9${seq}${ts}`;
};
const gs1GtinScan = (gtin14) => `01${gtin14}`;

// Masterdata as picking_partial_unpack.spec.js (piece product P1, PI = 20 TU x 4 PCE per LU, SO1 with 3 TU of P1,
// HU2 = target LU sharing PI), plus the restricted role.
const createMasterdata = async ({ granted }) => {
    return await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US', role: 'restricted' } },
            roles: {
                restricted: {
                    includedRoles: [],
                    mobileApplicationAccess: [{
                        application: 'picking',
                        isAllowAllActions: false,
                        ...(granted ? { grantedActions: ['unpickItem'] } : {}),
                    }],
                },
            },
            mobileConfig: {
                picking: {
                    aggregationType: "sales_order",
                    allowPickingAnyCustomer: true,
                    createShipmentPolicy: 'CL',
                    allowPickingAnyHU: true,
                    pickTo: ['LU_TU'],
                    allowCompletingPartialPickingJob: true,
                }
            },
            bpartners: { "BP1": {} },
            warehouses: { "wh": {} },
            pickingSlots: { slot1: {} },
            products: {
                "P1": { gtin: uniqueGtin14(), prices: [{ price: 1 }] },
            },
            packingInstructions: {
                "PI": { lu: "LU", qtyTUsPerLU: 20, tu: "TU", product: "P1", qtyCUsPerTU: 4 },
            },
            handlingUnits: {
                "HU1": { product: 'P1', warehouse: 'wh', packingInstructions: 'PI' },
                // Target LU of the unpick; starts at PI's full 80 PCE (see picking_partial_unpack.spec.js).
                "HU2": { product: 'P1', warehouse: 'wh', packingInstructions: 'PI' },
            },
            salesOrders: {
                "SO1": {
                    bpartner: 'BP1',
                    warehouse: 'wh',
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                    lines: [{ product: 'P1', qty: 12, piItemProduct: 'TU' }]
                }
            },
        }
    });
};

const loginStartJobAndPickAll = async ({ masterdata }) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(masterdata.salesOrders.SO1.documentNo);
    const { pickingJobId } = await PickingJobsListScreen.startJob({ documentNo: masterdata.salesOrders.SO1.documentNo });
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode });
    await PickingJobScreen.setTargetLU({ lu: masterdata.packingInstructions.PI.luName });

    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '3 TU', qtyPicked: '0 TU', qtyPickedCatchWeight: '' });
    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, expectQtyEntered: '3' });
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '3 TU', qtyPicked: '3 TU', qtyPickedCatchWeight: '' });
    // Also names the picked TU / LU (vhu1, tu1, lu1) for the later HU assertions.
    await Backend.expect({
        title: 'after full pick: 12 PCE packed on lu1',
        pickings: {
            [pickingJobId]: {
                shipmentSchedules: {
                    P1: { qtyPicked: [{ qtyPicked: "12 PCE", qtyTUs: 3, qtyLUs: 1, vhu: 'vhu1', tu: 'tu1', lu: 'lu1', processed: false, shipmentLineId: '-' }] }
                }
            }
        },
    });
};

// noinspection JSUnusedLocalSymbols
test('Role without allow-all, unpickItem granted - Unpack item shown, partial unpack works', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Unpack item - per-role action');
    allure.severity('critical');

    const masterdata = await createMasterdata({ granted: true });
    const packedScan = gs1GtinScan(masterdata.products.P1.gtin);
    const targetHUQRCode = masterdata.handlingUnits.HU2.qrCode;

    await loginStartJobAndPickAll({ masterdata });

    await test.step('Unpack item is shown', async () => {
        await PickingJobScreen.expectUnpickItemButtonVisible();
    });

    await test.step('Unpack 4 PCE into target HU2', async () => {
        await PickingJobScreen.unpickItem({ scannedCode: packedScan, expectDefaultQty: '12', qty: '4', targetHUQRCode });
        await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '3 TU', qtyPicked: '2 TU' });
        await Backend.expect({
            title: 'after unpack: 8 PCE stay packed, unpacked 4 PCE moved into target HU2 (80 start + 4 = 84)',
            hus: {
                lu1: { huStatus: 'S', storages: { P1: '8 PCE' } },
                [targetHUQRCode]: { storages: { P1: '84 PCE' } },
            }
        });
    });
});

// noinspection JSUnusedLocalSymbols
test('Role without allow-all, no grant - Unpack item not shown, per-step unpick still works', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Unpack item - per-role action');
    allure.severity('critical');

    const masterdata = await createMasterdata({ granted: false });
    const targetHUQRCode = masterdata.handlingUnits.HU2.qrCode;

    await loginStartJobAndPickAll({ masterdata });

    await test.step('Unpack item is not shown', async () => {
        await PickingJobScreen.expectUnpickItemButtonNotVisible();
    });

    await test.step('Per-step unpick of line 1, step 1 still works', async () => {
        await PickingJobScreen.clickLineButton({ index: 1 });
        await PickingJobLineScreen.waitForScreen();
        await PickingJobLineScreen.clickStepButton({ index: 0 });
        await PickingJobStepScreen.unpick({ targetHUQRCode });
        await PickingJobLineScreen.goBack();
        await PickingJobScreen.waitForScreen();
        await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '3 TU', qtyPicked: '0 TU', qtyPickedCatchWeight: '' });
    });
});
