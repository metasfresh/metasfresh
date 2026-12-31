import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { Backend } from '../../utils/screens/Backend';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { GetQuantityDialog } from '../../utils/screens/picking/GetQuantityDialog';
import { PickingJobScreen } from '../../utils/screens/picking/PickingJobScreen';
import { PickingJobsListScreen } from '../../utils/screens/picking/PickingJobsListScreen';

/**
 * Over-picking is blocked, 10 PCE are planned per TU, and the picker takes several TUs from a pallet at once, or a single one.
 * What counts is the real content of the TUs, not the planned quantity.
 */
const createMasterdata = async ({ salesOrderQty }) => {
    return await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US' } },
            mobileConfig: {
                picking: {
                    aggregationType: 'sales_order',
                    allowPickingAnyCustomer: true,
                    createShipmentPolicy: 'CL',
                    allowPickingAnyHU: true,
                    pickTo: ['LU_TU'],
                    shipOnCloseLU: false,
                    allowCompletingPartialPickingJob: true,
                    allowSkippingRejectedReason: true,
                    showPromptWhenOverPicking: false,
                },
            },
            bpartners: { BP1: {} },
            warehouses: { wh: {} },
            pickingSlots: { slot1: {} },
            products: { P1: { prices: [{ price: 1 }] } },
            packingInstructions: {
                PI: { lu: 'LU', qtyTUsPerLU: 20, tu: 'TU', product: 'P1', qtyCUsPerTU: 10 },
                PI_13: { lu: 'LU', qtyTUsPerLU: 20, tu: 'TU_13', product: 'P1', qtyCUsPerTU: 13 },
            },
            handlingUnits: {
                HU_FULL: { product: 'P1', warehouse: 'wh', packingInstructions: 'PI', qty: 100 },
                HU_13_AND_10: { product: 'P1', warehouse: 'wh', packingInstructions: 'PI_13', qty: 23 },
                HU_10_AND_5: { product: 'P1', warehouse: 'wh', packingInstructions: 'PI', qty: 15 },
            },
            salesOrders: {
                SO1: {
                    bpartner: 'BP1',
                    warehouse: 'wh',
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                    lines: [{ product: 'P1', qty: salesOrderQty, piItemProduct: 'TU' }],
                },
            },
        },
    });
};

const startJobAndPickFullTUs = async ({ salesOrderQty, qtyTUs, expectQtyToPick, story }) => {
    allure.epic('E0105: Picking');
    allure.feature('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story(story);
    allure.severity('critical');

    const masterdata = await createMasterdata({ salesOrderQty });

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(masterdata.salesOrders.SO1.documentNo);
    const { pickingJobId } = await PickingJobsListScreen.startJob({ documentNo: masterdata.salesOrders.SO1.documentNo });
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode });
    await PickingJobScreen.setTargetLU({ lu: masterdata.packingInstructions.PI.luName });

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU_FULL.qrCode, qtyEntered: `${qtyTUs}` });
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: expectQtyToPick, qtyPicked: `${qtyTUs} TU`, qtyPickedCatchWeight: '' });

    return { masterdata, pickingJobId };
};

// noinspection JSUnusedLocalSymbols
test('2 TUs hold more than what is still open: refused, nothing is moved', async ({ page }) => {
    const { masterdata, pickingJobId } = await startJobAndPickFullTUs({
        salesOrderQty: 30,
        qtyTUs: 1,
        expectQtyToPick: '3 TU',
        story: 'Over-pick blocked - several TUs holding more than planned',
    });

    await PickingJobScreen.pickHU({
        qrCode: masterdata.handlingUnits.HU_13_AND_10.qrCode,
        expectQtyEntered: '2',
        expectedError: 'Cannot pick more than the ordered quantity for this line.',
    });
    await GetQuantityDialog.clickCancel();
    await PickingJobScreen.waitForScreen();
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '3 TU', qtyPicked: '1 TU', qtyPickedCatchWeight: '' });

    await Backend.expect({
        pickings: {
            [pickingJobId]: {
                shipmentSchedules: {
                    P1: { qtyPicked: [{ qtyPicked: '10 PCE', qtyTUs: 1, qtyLUs: 1, tu: 'tu1', lu: 'lu1', processed: false, shipmentLineId: '-' }] },
                },
            },
        },
        hus: {
            HU_13_AND_10: { huStatus: 'A', storages: { P1: '23 PCE' } },
            lu1: { huStatus: 'S', storages: { P1: '10 PCE' } },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('2 TUs hold less than planned and fit into what is still open: picked and shipped', async ({ page }) => {
    const { masterdata } = await startJobAndPickFullTUs({
        salesOrderQty: 25,
        qtyTUs: 1,
        expectQtyToPick: '3 TU',
        story: 'Over-pick blocked - several TUs holding less than planned',
    });

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU_10_AND_5.qrCode, expectQtyEntered: '2' });
    await PickingJobScreen.expectLineButton({ index: 1, color: 'green', qtyToPick: '3 TU', qtyPicked: '3 TU', qtyPickedCatchWeight: '' });
    await PickingJobScreen.complete();

    await Backend.expect({
        salesOrders: {
            SO1: { shipments: [{ lines: [{ product: 'P1', movementQty: 25 }] }] },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('1 TU holds more than what is still open: refused, nothing is moved', async ({ page }) => {
    const { masterdata, pickingJobId } = await startJobAndPickFullTUs({
        salesOrderQty: 20,
        qtyTUs: 1,
        expectQtyToPick: '2 TU',
        story: 'Over-pick blocked - single TU holding more than planned',
    });

    // the full TU of the pallet is taken first, it holds 13 PCE
    await PickingJobScreen.pickHU({
        qrCode: masterdata.handlingUnits.HU_13_AND_10.qrCode,
        expectQtyEntered: '1',
        expectedError: 'Cannot pick more than the ordered quantity for this line.',
    });
    await GetQuantityDialog.clickCancel();
    await PickingJobScreen.waitForScreen();
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '2 TU', qtyPicked: '1 TU', qtyPickedCatchWeight: '' });

    await Backend.expect({
        pickings: {
            [pickingJobId]: {
                shipmentSchedules: {
                    P1: { qtyPicked: [{ qtyPicked: '10 PCE', qtyTUs: 1, qtyLUs: 1, tu: 'tu1', lu: 'lu1', processed: false, shipmentLineId: '-' }] },
                },
            },
        },
        hus: {
            HU_13_AND_10: { huStatus: 'A', storages: { P1: '23 PCE' } },
            lu1: { huStatus: 'S', storages: { P1: '10 PCE' } },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('1 TU scanned by its label holds less than planned and fits into what is still open: picked and shipped', async ({ page }) => {
    const { masterdata } = await startJobAndPickFullTUs({
        salesOrderQty: 25,
        qtyTUs: 2,
        expectQtyToPick: '3 TU',
        story: 'Over-pick blocked - single TU holding less than planned',
    });

    // the part-filled TU of the pallet, it holds 5 PCE
    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU_10_AND_5.tus[0].qrCode, expectQtyEntered: '1' });
    await PickingJobScreen.expectLineButton({ index: 1, color: 'green', qtyToPick: '3 TU', qtyPicked: '3 TU', qtyPickedCatchWeight: '' });
    await PickingJobScreen.complete();

    await Backend.expect({
        salesOrders: {
            SO1: { shipments: [{ lines: [{ product: 'P1', movementQty: 25 }] }] },
        },
    });
});
