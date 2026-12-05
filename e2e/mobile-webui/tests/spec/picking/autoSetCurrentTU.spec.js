import { test } from "../../../playwright.config";
import { allure } from 'allure-playwright';
import { Backend } from '../../utils/screens/Backend';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { PickingJobsListScreen } from '../../utils/screens/picking/PickingJobsListScreen';
import { PickingJobScreen } from '../../utils/screens/picking/PickingJobScreen';
import { SelectPickTargetTUScreen } from '../../utils/screens/picking/SelectPickTargetTUScreen';
import { QTY_NOT_FOUND_REASON_IGNORE } from '../../utils/screens/picking/GetQuantityDialog';

// Profile setting "auto-set current TU": when on, a picking job starts with a new TU of the default packing
// (M_HU_PI.IsDefaultForPicking) as its current target.
//
// PI1 "Karton" is both the default packing and a P1 packing, so the TU list shows its name twice
// (default entry + item entry, PickingJobService.getTUAvailableTargets); tests therefore never tap PI1.tuName in the list.

const PICKING_CONFIG = {
    aggregationType: 'sales_order',
    pickTo: ['TU', 'CU'],
    allowPickingAnyHU: true,
    allowPickingAnyCustomer: true,
    createShipmentPolicy: 'CL',
    allowCompletingPartialPickingJob: true,
    allowSkippingRejectedReason: true,
};
const DATE_PROMISED = '2025-03-01T00:00:00.000+02:00';

/**
 * @param autoSetCurrentTU the profile setting under test
 * @param withSecondProduct true: product P2 with its own stock HU2 and a second order line
 */
const createMasterdata = async ({ autoSetCurrentTU, withSecondProduct = false }) => {
    const lines = [{ product: 'P1', qty: 10 }];
    const products = { P1: { prices: [{ price: 1 }] } };
    const handlingUnits = { HU1: { product: 'P1', warehouse: 'wh', qty: 100 } };
    if (withSecondProduct) {
        lines.push({ product: 'P2', qty: 10 });
        products.P2 = { prices: [{ price: 1 }] };
        handlingUnits.HU2 = { product: 'P2', warehouse: 'wh', qty: 100 };
    }

    return await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US' } },
            mobileConfig: { picking: { ...PICKING_CONFIG, autoSetCurrentTU } },
            bpartners: { BP1: {} },
            warehouses: { wh: {} },
            pickingSlots: { slot1: {} },
            products,
            packingInstructions: {
                PI1: { tu: 'Karton', product: 'P1', qtyCUsPerTU: 10, isDefaultForPicking: true },
                PI2: { tu: 'Kiste', product: 'P1', qtyCUsPerTU: 10 },
            },
            handlingUnits,
            salesOrders: { SO1: { bpartner: 'BP1', warehouse: 'wh', datePromised: DATE_PROMISED, lines } },
        }
    });
};

const allureMeta = (story) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story(story);
    allure.severity('normal');
};

const startJob = async (masterdata) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    return await openJob({ documentNo: masterdata.salesOrders.SO1.documentNo, slotQrCode: masterdata.pickingSlots.slot1.qrCode });
};

/** Filters the job list by the order, starts the job, scans the picking slot and goes to the job screen. */
const openJob = async ({ documentNo, slotQrCode }) => {
    await PickingJobsListScreen.filterByDocumentNo(documentNo);
    const { pickingJobId } = await PickingJobsListScreen.startJob({ documentNo });
    await PickingJobScreen.scanPickingSlot({ qrCode: slotQrCode, expectNextScreen: 'PickLineScanScreen', gotoPickingJobScreen: true });
    return pickingJobId;
};

const pick = async (masterdata, huId, qtyEntered) =>
    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits[huId].qrCode, qtyEntered, expectQtyNotFoundReason: QTY_NOT_FOUND_REASON_IGNORE });

// noinspection JSUnusedLocalSymbols
test('Reference case: job starts with the box current; picks land in one new box', async ({ page }) => {
    allureMeta('Auto-set current TU: picks land in the one auto-set box');

    const masterdata = await createMasterdata({ autoSetCurrentTU: true });
    const pickingJobId = await startJob(masterdata);
    await PickingJobScreen.expectCurrentTU({ tu: masterdata.packingInstructions.PI1.tuName });

    await pick(masterdata, 'HU1', 3);
    await pick(masterdata, 'HU1', 4);

    await Backend.expect({
        pickings: { [pickingJobId]: { shipmentSchedules: { P1: { qtyPicked: [
            { qtyTUs: 1, tu: 'tu1', lu: '-' },
            { qtyTUs: 1, tu: 'tu1', lu: '-' },
        ] } } } },
        hus: { tu1: { huType: 'TU', packingInstructions: 'Karton', storages: { P1: '7 PCE' } } },
    });
});

// noinspection JSUnusedLocalSymbols
test('Setting off: job starts without a current TU', async ({ page }) => {
    allureMeta('Setting off: no current TU at job start');

    const masterdata = await createMasterdata({ autoSetCurrentTU: false });
    await startJob(masterdata);
    await PickingJobScreen.expectNewTU();
});

// noinspection JSUnusedLocalSymbols
test('Two products: one job-level box', async ({ page }) => {
    allureMeta('Two products share the one auto-set box');

    const masterdata = await createMasterdata({ autoSetCurrentTU: true, withSecondProduct: true });
    const pickingJobId = await startJob(masterdata);
    await PickingJobScreen.expectCurrentTU({ tu: masterdata.packingInstructions.PI1.tuName });

    await pick(masterdata, 'HU1', 2);
    await pick(masterdata, 'HU2', 2);

    await Backend.expect({
        pickings: { [pickingJobId]: { shipmentSchedules: {
            P1: { qtyPicked: [{ tu: 'tu1' }] },
            P2: { qtyPicked: [{ tu: 'tu1' }] },
        } } },
    });
});

// noinspection JSUnusedLocalSymbols
test('Reopening keeps the saved TU, never sets it again', async ({ page }) => {
    allureMeta('Reopened job keeps its saved current TU');

    const masterdata = await createMasterdata({ autoSetCurrentTU: true });
    const { PI1, PI2 } = masterdata.packingInstructions;
    const documentNo = masterdata.salesOrders.SO1.documentNo;
    await startJob(masterdata);
    await PickingJobScreen.expectCurrentTU({ tu: PI1.tuName });

    await PickingJobScreen.goBack();
    await PickingJobsListScreen.startJob({ documentNo });
    await PickingJobScreen.expectCurrentTU({ tu: PI1.tuName });

    await PickingJobScreen.closeTargetTU();
    await PickingJobScreen.setTargetTU({ tu: PI2.tuName });
    await PickingJobScreen.goBack();
    await PickingJobsListScreen.startJob({ documentNo });
    await PickingJobScreen.expectCurrentTU({ tu: PI2.tuName });
});

// noinspection JSUnusedLocalSymbols
test('Closing the auto-set box: picks are packed as without a target', async ({ page }) => {
    allureMeta('Closing the auto-set box behaves like no target');

    const masterdata = await createMasterdata({ autoSetCurrentTU: true });
    const { PI1 } = masterdata.packingInstructions;
    const pickingJobId = await startJob(masterdata);
    await PickingJobScreen.expectCurrentTU({ tu: PI1.tuName });

    await PickingJobScreen.clickTUTargetButton();
    await SelectPickTargetTUScreen.waitForScreen();
    await SelectPickTargetTUScreen.expectOnlyCloseOffered();
    await SelectPickTargetTUScreen.clickCloseTargetButton();
    await PickingJobScreen.waitForScreen();
    await PickingJobScreen.expectNewTU();

    // no TU: CU pick of a line without packing (PickingJobPickCommand CU branch, PackToSpec.VIRTUAL)
    await pick(masterdata, 'HU1', 3);
    await Backend.expect({
        pickings: { [pickingJobId]: { shipmentSchedules: { P1: { qtyPicked: [{ qtyTUs: 0, tu: '-', lu: '-' }] } } } },
    });

    // the TU list is offered as without auto-set
    await PickingJobScreen.clickTUTargetButton();
    await SelectPickTargetTUScreen.waitForScreen();
    await SelectPickTargetTUScreen.expectTargetOffered({ tu: PI1.tuName });
    await SelectPickTargetTUScreen.goBack();

    // control: the same pick with the setting off must give the same outcome
    const control = await Backend.createMasterdata({
        language: 'en_US',
        request: {
            mobileConfig: { picking: { ...PICKING_CONFIG, autoSetCurrentTU: false } },
            handlingUnits: { HU3: { product: 'P1', warehouse: 'wh', qty: 100 } },
            salesOrders: { SO2: { bpartner: 'BP1', warehouse: 'wh', datePromised: DATE_PROMISED, lines: [{ product: 'P1', qty: 10 }] } },
        }
    });
    await PickingJobScreen.goBack();
    const controlJobId = await openJob({ documentNo: control.salesOrders.SO2.documentNo, slotQrCode: masterdata.pickingSlots.slot1.qrCode });
    await PickingJobScreen.expectNewTU();
    await pick(control, 'HU3', 3);
    await Backend.expect({
        pickings: { [controlJobId]: { shipmentSchedules: { P1: { qtyPicked: [{ qtyTUs: 0, tu: '-', lu: '-' }] } } } },
    });
});

// noinspection JSUnusedLocalSymbols
test('Closing a box with picks opens the next box automatically', async ({ page }) => {
    allureMeta('Closing a filled box opens a new box of the default packing');

    const masterdata = await createMasterdata({ autoSetCurrentTU: true });
    const { PI1 } = masterdata.packingInstructions;
    const pickingJobId = await startJob(masterdata);
    await PickingJobScreen.expectCurrentTU({ tu: PI1.tuName });

    // below the open qty, so the job stays open and a next box is needed
    await pick(masterdata, 'HU1', 3);

    // the operator closes the box that holds the pick; no further tap: the next box is current at once
    await PickingJobScreen.clickTUTargetButton();
    await SelectPickTargetTUScreen.waitForScreen();
    await SelectPickTargetTUScreen.clickCloseTargetButton();
    await PickingJobScreen.waitForScreen();
    await PickingJobScreen.expectCurrentTU({ tu: PI1.tuName });

    await pick(masterdata, 'HU1', 4);

    // two different boxes of the default packing, one pick each
    await Backend.expect({
        pickings: { [pickingJobId]: { shipmentSchedules: { P1: { qtyPicked: [
            { qtyTUs: 1, tu: 'tu1', lu: '-' },
            { qtyTUs: 1, tu: 'tu2', lu: '-' },
        ] } } } },
        hus: {
            tu1: { huType: 'TU', packingInstructions: 'Karton', storages: { P1: '3 PCE' } },
            tu2: { huType: 'TU', packingInstructions: 'Karton', storages: { P1: '4 PCE' } },
        },
    });
});
