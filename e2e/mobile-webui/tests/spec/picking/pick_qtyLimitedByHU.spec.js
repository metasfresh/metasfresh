import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../../utils/screens/Backend';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { PickingJobsListScreen } from '../../utils/screens/picking/PickingJobsListScreen';
import { PickingJobScreen } from '../../utils/screens/picking/PickingJobScreen';
import { GetQuantityDialog } from '../../utils/screens/picking/GetQuantityDialog';
import { BarcodeScannerComponent } from '../../utils/components/BarcodeScannerComponent';

/**
 * The scanned HU holds 16, the sales order line asks for 30.
 * - the quantity dialog must offer what the HU can give (16), not what the order line still needs (30);
 * - picking 30 from that HU must not be possible: the missing 14 must not be made up as new stock.
 */

const HU_QTY = 16;
const ORDER_QTY = 30;

const createMasterdata = async () => await Backend.createMasterdata({
    language: 'en_US',
    request: {
        login: { user: { language: 'en_US' } },
        mobileConfig: {
            picking: {
                aggregationType: 'sales_order',
                allowPickingAnyCustomer: true,
                createShipmentPolicy: 'CL',
                allowPickingAnyHU: true,
                pickTo: ['LU_TU', 'TU', 'LU_CU', 'CU'],
                shipOnCloseLU: false,
                allowCompletingPartialPickingJob: true,
            },
        },
        bpartners: { BP1: {} },
        warehouses: { wh: {} },
        pickingSlots: { slot1: {} },
        products: { P1: { price: 1 } },
        packingInstructions: {
            PI1: { tu: 'TU', product: 'P1', qtyCUsPerTU: 100, lu: 'LU', qtyTUsPerLU: 20 },
            LU_CU: { cu: true, lu: 'LU', qtyTUsPerLU: 1 },
        },
        handlingUnits: {
            HU1: { product: 'P1', warehouse: 'wh', qty: HU_QTY, packingInstructions: 'LU_CU' },
        },
        salesOrders: {
            SO1: {
                bpartner: 'BP1',
                warehouse: 'wh',
                datePromised: '2025-03-01T00:00:00.000+02:00',
                lines: [{ product: 'P1', qty: ORDER_QTY }],
            },
        },
    },
});

const startJobAndScanHU = async (masterdata) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(masterdata.salesOrders.SO1.documentNo);
    const { pickingJobId } = await PickingJobsListScreen.startJob({ documentNo: masterdata.salesOrders.SO1.documentNo });
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode, expectNextScreen: 'PickLineScanScreen', gotoPickingJobScreen: true });
    await PickingJobScreen.setTargetLU({ lu: masterdata.packingInstructions.PI1.luName });

    await BarcodeScannerComponent.type(masterdata.handlingUnits.HU1.qrCode);
    await GetQuantityDialog.waitForDialog();
    return { pickingJobId };
};

// noinspection JSUnusedLocalSymbols
test('HU holds less than the order line needs - qty is pre-filled with the HU qty', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Pick by HU - qty is limited by the HU content (HU 16, order line 30)');
    allure.severity('critical');

    const masterdata = await createMasterdata();
    const { pickingJobId } = await startJobAndScanHU(masterdata);

    await GetQuantityDialog.expectQtyEntered(HU_QTY);
    await GetQuantityDialog.clickDone();
    await PickingJobScreen.waitForScreen();

    await Backend.expect({
        pickings: {
            [pickingJobId]: {
                shipmentSchedules: {
                    P1: { qtyPicked: [{ qtyPicked: `${HU_QTY} PCE`, qtyTUs: 1, qtyLUs: 1, vhu: 'vhu1', tu: 'vhu1', lu: 'lu1', processed: false, shipmentLineId: '-' }] },
                },
            },
        },
        hus: {
            [masterdata.handlingUnits.HU1.qrCode]: { storages: { P1: '0 PCE' } },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('HU holds less than the order line needs - picking more than the HU holds does not make up stock', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Pick by HU - picking more than the HU holds is refused (HU 16, order line 30, typed 30)');
    allure.severity('critical');

    const masterdata = await createMasterdata();
    const { pickingJobId } = await startJobAndScanHU(masterdata);

    await GetQuantityDialog.typeQtyEntered(ORDER_QTY);
    await GetQuantityDialog.pressDoneExpectingNothingBooked();

    await Backend.expect({
        pickings: {
            [pickingJobId]: {
                shipmentSchedules: {
                    P1: { qtyPicked: [] },
                },
            },
        },
        hus: {
            [masterdata.handlingUnits.HU1.qrCode]: { huStatus: 'A', storages: { P1: `${HU_QTY} PCE` } },
        },
    });
});
