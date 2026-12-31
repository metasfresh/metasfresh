import { test } from "../../../../playwright.config";
import { allure } from 'allure-playwright';
import { ApplicationsListScreen } from "../../../utils/screens/ApplicationsListScreen";
import { PickingJobsListScreen } from "../../../utils/screens/picking/PickingJobsListScreen";
import { PickingJobScreen } from "../../../utils/screens/picking/PickingJobScreen";
import { Backend } from "../../../utils/screens/Backend";
import { LoginScreen } from "../../../utils/screens/LoginScreen";
import { generateEAN13 } from "../../../utils/ean13";

// HU1 is a pallet with 4 TUs x 10 PCE. 2 whole TUs are picked without a pallet, then one of them is put back onto HU1.
// Such a TU is top-level already, so nothing is extracted, but it still has to be moved onto the scanned pallet.
const createMasterdata = async () => await Backend.createMasterdata({
    language: "en_US",
    request: {
        login: { user: { language: "en_US" } },
        mobileConfig: {
            picking: {
                aggregationType: "sales_order",
                allowPickingAnyCustomer: true,
                createShipmentPolicy: 'CL',
                allowPickingAnyHU: true,
                completeJobAutomatically: false,
                pickTo: ['TU'],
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

// noinspection JSUnusedLocalSymbols
test('Unpack a TU that was picked without a pallet onto the scanned source pallet - it is moved there and not shipped', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Unpack a TU without pallet to a scanned pallet');
    allure.severity('critical');

    const masterdata = await createMasterdata();
    const documentNo = masterdata.salesOrders.SO1.documentNo;
    const palletQRCode = masterdata.handlingUnits.HU1.qrCode;

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(documentNo);
    const { pickingJobId } = await PickingJobsListScreen.startJob({ documentNo });
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode, expectNextScreen: 'PickLineScanScreen', gotoPickingJobScreen: true });

    await PickingJobScreen.pickHU({ qrCode: palletQRCode, qtyEntered: '1' });
    await PickingJobScreen.pickHU({ qrCode: palletQRCode, qtyEntered: '1' });
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '2 TU', qtyPicked: '2 TU' });
    const bookedRow = (tu) => ({ qtyPicked: '10 PCE', tu, lu: '-', processed: false, shipmentLineId: '-' });
    await Backend.expect({
        title: '2 TUs are picked, both without a pallet',
        pickings: { [pickingJobId]: { shipmentSchedules: { P1: { qtyPicked: [bookedRow('tu1'), bookedRow('tu2')] } } } },
        hus: { [palletQRCode]: { huStatus: 'A', storages: { P1: '20 PCE' } } },
    });

    await PickingJobScreen.unpickItem({ scannedCode: `01${masterdata.products.P1.gtin}`, expectDefaultQty: '20', qty: '10', targetHUQRCode: palletQRCode });
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '2 TU', qtyPicked: '1 TU' });
    await Backend.expect({
        title: 'the last picked TU is back on the pallet, the other one is still picked',
        pickings: { [pickingJobId]: { shipmentSchedules: { P1: { qtyPicked: [bookedRow('tu1')] } } } },
        hus: {
            [palletQRCode]: { huStatus: 'A', storages: { P1: '30 PCE' } },
            tu1: { huStatus: 'S', storages: { P1: '10 PCE' } },
        },
    });

    await PickingJobScreen.complete();
    await Backend.expect({
        title: 'only the TU that is still picked is shipped',
        salesOrders: { SO1: { shipments: [{ lines: [{ product: 'P1', movementQty: 10 }] }] } },
        hus: {
            [palletQRCode]: { huStatus: 'A', storages: { P1: '30 PCE' } },
            tu1: { huStatus: 'E', storages: { P1: '10 PCE' } },
        },
    });
});
