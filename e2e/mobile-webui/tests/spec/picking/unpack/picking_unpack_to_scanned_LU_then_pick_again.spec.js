import { test } from "../../../../playwright.config";
import { allure } from 'allure-playwright';
import { expect } from "@playwright/test";
import { expectErrorToast } from "../../../utils/common";
import { ApplicationsListScreen } from "../../../utils/screens/ApplicationsListScreen";
import { PickingJobsListScreen } from "../../../utils/screens/picking/PickingJobsListScreen";
import { PickingJobLineScreen } from "../../../utils/screens/picking/PickingJobLineScreen";
import { PickingJobStepScreen } from "../../../utils/screens/picking/PickingJobStepScreen";
import { PickingJobScreen } from "../../../utils/screens/picking/PickingJobScreen";
import { Backend } from "../../../utils/screens/Backend";
import { LoginScreen } from "../../../utils/screens/LoginScreen";

// A valid 14-digit GTIN, unique per run (same technique as picking_partial_unpack.spec.js)
const uniqueGtin14 = () => `900${`${Date.now()}`.slice(-11)}`;

/** HU1: a pallet with 4 TUs x 10 PCE. The order wants 2 TUs. */
const pickTwoTUsFromPallet = async () => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Unpack to a scanned pallet, then pick again');
    allure.severity('critical');

    const masterdata = await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US' } },
            mobileConfig: {
                picking: {
                    aggregationType: "sales_order",
                    allowPickingAnyCustomer: true,
                    createShipmentPolicy: 'CL',
                    allowPickingAnyHU: true,
                    shipOnCloseLU: false,
                    pickTo: ['LU_TU'],
                }
            },
            bpartners: { "BP1": {} },
            warehouses: { "wh": {} },
            pickingSlots: { slot1: {} },
            products: { "P1": { gtin: uniqueGtin14(), prices: [{ price: 1 }] } },
            packingInstructions: {
                "PI": { lu: "LU", qtyTUsPerLU: 20, tu: "TU", product: "P1", qtyCUsPerTU: 10 },
            },
            handlingUnits: {
                "HU1": { product: 'P1', warehouse: 'wh', packingInstructions: 'PI', qty: 40 },
            },
            salesOrders: {
                "SO1": {
                    bpartner: 'BP1',
                    warehouse: 'wh',
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                    lines: [{ product: 'P1', qty: 20, piItemProduct: 'TU' }]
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

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, expectQtyEntered: '2' });
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '2 TU', qtyPicked: '2 TU' });

    return { masterdata, pickingJobId, palletQRCode: masterdata.handlingUnits.HU1.qrCode };
};

const pickAgainAndExpect20Shipped = async ({ palletQRCode, qtyTUs }) => {
    await PickingJobScreen.pickHU({ qrCode: palletQRCode, expectQtyEntered: qtyTUs });
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '2 TU', qtyPicked: '2 TU' });
    await PickingJobScreen.complete();

    await Backend.expect({
        title: 'only the 2 TUs that are really picked are shipped',
        salesOrders: { SO1: { shipments: [{ lines: [{ product: 'P1', movementQty: 20 }] }] } },
        hus: { [palletQRCode]: { storages: { P1: '20 PCE' } } },
    });
};

// noinspection JSUnusedLocalSymbols
test('Unpack the whole step onto the scanned pallet and pick again: 20 PCE are shipped, not 40', async ({ page }) => {
    const { palletQRCode } = await pickTwoTUsFromPallet();

    await PickingJobScreen.clickLineButton({ index: 1 });
    await PickingJobLineScreen.waitForScreen();
    await PickingJobLineScreen.clickStepButton({ index: 0 });
    await PickingJobStepScreen.unpick({ targetHUQRCode: palletQRCode });
    await PickingJobLineScreen.goBack();
    await PickingJobScreen.waitForScreen();
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '2 TU', qtyPicked: '0 TU' });
    await Backend.expect({ hus: { [palletQRCode]: { huStatus: 'A', storages: { P1: '40 PCE' } } } });

    await pickAgainAndExpect20Shipped({ palletQRCode, qtyTUs: '2' });
});

// noinspection JSUnusedLocalSymbols
test('Unpack one of the 2 TUs onto the scanned pallet and pick again: 20 PCE are shipped', async ({ page }) => {
    const { masterdata, palletQRCode } = await pickTwoTUsFromPallet();

    await PickingJobScreen.unpickItem({
        scannedCode: `01${masterdata.products.P1.gtin}`,
        expectDefaultQty: '20',
        qty: '10',
        targetHUQRCode: palletQRCode,
    });
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '2 TU', qtyPicked: '1 TU' });
    await Backend.expect({ hus: { [palletQRCode]: { huStatus: 'A', storages: { P1: '30 PCE' } } } });

    await pickAgainAndExpect20Shipped({ palletQRCode, qtyTUs: '1' });
});

// noinspection JSUnusedLocalSymbols
test('Unpack onto the pallet that was just packed: refused, nothing is moved, scanning the source pallet works', async ({ page }) => {
    const { masterdata, pickingJobId, palletQRCode } = await pickTwoTUsFromPallet();

    const expect2TUsPickedOnLU1 = async ({ title }) => await Backend.expect({
        title,
        pickings: {
            [pickingJobId]: {
                shipmentSchedules: {
                    P1: { qtyPicked: [{ qtyPicked: '20 PCE', qtyTUs: 2, qtyLUs: 1, vhu: 'vhu1', tu: 'tu1', lu: 'lu1', processed: false, shipmentLineId: '-' }] }
                }
            }
        },
        hus: {
            lu1: { huStatus: 'S', storages: { P1: '20 PCE' } },
            [palletQRCode]: { huStatus: 'A', storages: { P1: '20 PCE' } },
        },
    });
    const { context } = await expect2TUsPickedOnLU1({ title: 'baseline: 2 TUs are packed on lu1' });

    await PickingJobScreen.unpickAdvanceToTargetStage({
        scannedCode: `01${masterdata.products.P1.gtin}`,
        expectDefaultQty: '20',
        qty: '10',
    });
    await expectErrorToast('Unpack target is already picked', async () => {
        // The plain HU value of the packed pallet, as printed on its label (M_HU.Value = M_HU_ID)
        await PickingJobScreen.scanCodeAtTargetStageNoCommit({ scannedCode: `${context.lu1}` });
    }, ({ textContent }) => {
        expect(textContent).toContain('Cannot unpack onto this HU, it is already picked or shipped. Please scan another HU.');
    });
    await PickingJobScreen.expectOnTargetScanStage();
    await expect2TUsPickedOnLU1({ title: 'after the refused scan: still 2 TUs picked, nothing moved' });

    await PickingJobScreen.scanTargetHUAndCommit({ qrCode: palletQRCode });
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '2 TU', qtyPicked: '1 TU' });
    await Backend.expect({
        title: 'after scanning the source pallet: 1 TU went back',
        hus: {
            lu1: { huStatus: 'S', storages: { P1: '10 PCE' } },
            [palletQRCode]: { huStatus: 'A', storages: { P1: '30 PCE' } },
        },
    });

    await pickAgainAndExpect20Shipped({ palletQRCode, qtyTUs: '1' });
});
