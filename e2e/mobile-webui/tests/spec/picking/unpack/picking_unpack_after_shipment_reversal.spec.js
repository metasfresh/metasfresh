import { test } from "../../../../playwright.config";
import { expect } from '@playwright/test';
import { allure } from 'allure-playwright';
import { ApplicationsListScreen } from "../../../utils/screens/ApplicationsListScreen";
import { PickingJobsListScreen } from "../../../utils/screens/picking/PickingJobsListScreen";
import { PickingJobScreen } from "../../../utils/screens/picking/PickingJobScreen";
import { Backend } from "../../../utils/screens/Backend";
import { LoginScreen } from "../../../utils/screens/LoginScreen";
import { generateEAN13 } from "../../../utils/ean13";

// Loose pieces are picked without TU and LU. With PackCUsToTU=Y they are packed into a TU when they are shipped.
// After the shipment was reversed, each piece is still in that TU (without LU) and has its own booking.

const PIECE_QR_CODE = 'LMQ#1#1.460#08.11.2025#500'; // 1 piece, 1.460 kg
const PACK_CUS_TO_TU = 'de.metas.handlingunits.shipmentschedule.api.ShipmentScheduleWithHUService.PackCUsToTU';

const createMasterdata = async () => await Backend.createMasterdata({
    language: "en_US",
    request: {
        login: { user: { language: "en_US" } },
        mobileConfig: {
            picking: {
                aggregationType: "sales_order",
                allowPickingAnyCustomer: true,
                createShipmentPolicy: 'NO', // the shipments are generated below, so that their IDs are known
                allowPickingAnyHU: true,
                completeJobAutomatically: false,
                pickTo: ['CU'],
                allowCompletingPartialPickingJob: true,
            }
        },
        bpartners: { "BP1": {} },
        warehouses: { "wh": {} },
        pickingSlots: { slot1: {} },
        products: {
            "P1": {
                gtin: `0${generateEAN13().ean13}`,
                uom: 'PCE',
                uomConversions: [{ from: 'PCE', to: 'KGM', multiplyRate: 0.10, isCatchUOMForProduct: true }],
                prices: [{ price: 5, uom: 'KGM', invoicableQtyBasedOn: 'CatchWeight' }],
            }
        },
        packingInstructions: {
            "PI": { tu: "TU", product: "P1", qtyCUsPerTU: 10 },
        },
        handlingUnits: {
            "HU1": { product: 'P1', warehouse: 'wh', qty: 100, weightNet: 10 },
        },
        salesOrders: {
            "SO1": {
                bpartner: 'BP1',
                warehouse: 'wh',
                datePromised: '2025-03-01T00:00:00.000+02:00',
                lines: [{ product: 'P1', qty: 3, piItemProduct: 'TU' }]
            }
        },
    }
});

const generateShipment = async ({ masterdata }) => {
    const { newShipmentIds } = await Backend.generateShipments({ salesOrderId: masterdata.salesOrders.SO1.id, quantityType: 'P', complete: true });
    expect(newShipmentIds, 'exactly one shipment is created').toHaveLength(1);
    return newShipmentIds[0];
};

// Backend.expect also returns the rows of the reversed shipment.
const reversedRow = { qtyPicked: '1 PCE', tu: 'tu1' };
const openRow = { qtyPicked: '1 PCE', catchWeight: '1.460 KGM', tu: 'tu1', lu: '-', processed: false, shipmentLineId: '-' };

// noinspection JSUnusedLocalSymbols
test('Shipment reversed, unpack one piece, pick one again - 3 are shipped', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Unpack after a shipment was reversed');
    allure.severity('critical');

    const masterdata = await createMasterdata();
    await Backend.setSysconfigs({ [PACK_CUS_TO_TU]: 'Y' });
    const documentNo = masterdata.salesOrders.SO1.documentNo;

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(documentNo);
    const { pickingJobId } = await PickingJobsListScreen.startJob({ documentNo });
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode, expectNextScreen: 'PickLineScanScreen', gotoPickingJobScreen: true });
    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, catchWeightQRCode: Array(3).fill(PIECE_QR_CODE) });
    await PickingJobScreen.complete();

    const shipmentId = await generateShipment({ masterdata });
    const reversed = await Backend.reverseShipment({ shipmentId });
    expect(reversed.docStatus).toBe('RE');

    await PickingJobsListScreen.goBack();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(documentNo);
    await PickingJobsListScreen.startJob({ documentNo });

    await PickingJobScreen.unpickItemToFloor({ scannedCode: `01${masterdata.products.P1.gtin}`, expectDefaultQty: '3', qty: '1' });
    await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '2 Stk', qtyPickedCatchWeight: '2.92 kg' });
    await Backend.expect({
        title: 'the booking of the unpacked piece is gone',
        pickings: {
            [pickingJobId]: {
                shipmentSchedules: { P1: { qtyPicked: [reversedRow, reversedRow, reversedRow, openRow, openRow] } }
            }
        },
        hus: { tu1: { storages: { P1: '2 PCE' } } },
    });

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, catchWeightQRCode: [PIECE_QR_CODE] });
    await PickingJobScreen.complete();
    await generateShipment({ masterdata });
    await Backend.expect({
        title: 'the 3 picked pieces are shipped',
        salesOrders: { SO1: { shippedQty: 3 } },
    });
});
