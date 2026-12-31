import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../../utils/screens/Backend';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { PickingJobsListScreen } from '../../utils/screens/picking/PickingJobsListScreen';
import { PickingJobScreen } from '../../utils/screens/picking/PickingJobScreen';

/**
 * A job must not stay locked when the page was left while the job was being completed.
 *
 * The app locks the whole job until the server answers the "Complete" confirmation. When the page is reloaded
 * before that, nobody waits for the answer anymore. If the server did not complete the job, e.g. because the request
 * never reached it, the operator has to be able to continue and complete it again.
 */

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
                anonymousPickHUsOnTheFly: false,
                pickTo: ['LU_TU'],
                shipOnCloseLU: false,
                allowCompletingPartialPickingJob: false,
            },
        },
        bpartners: { BP1: {} },
        warehouses: { wh: {} },
        pickingSlots: { slot1: {} },
        products: { P1: { prices: [{ price: 1 }] } },
        packingInstructions: { PI: { lu: 'LU', qtyTUsPerLU: 20, tu: 'TU', product: 'P1', qtyCUsPerTU: 4 } },
        handlingUnits: { HU1: { product: 'P1', warehouse: 'wh', packingInstructions: 'PI' } },
        salesOrders: {
            SO1: {
                bpartner: 'BP1',
                warehouse: 'wh',
                datePromised: '2025-03-01T00:00:00.000+02:00',
                lines: [{ product: 'P1', qty: 12, piItemProduct: 'TU' }],
            },
        },
    },
});

const openPickingJobFromList = async (documentNo) => {
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(documentNo);
    return await PickingJobsListScreen.startJob({ documentNo });
};

const expectPicked = async ({ pickingJobId, processed, shipmentLineId }) => await Backend.expect({
    pickings: {
        [pickingJobId]: {
            shipmentSchedules: {
                P1: { qtyPicked: [{ qtyPicked: '12 PCE', qtyTUs: 3, qtyLUs: 1, vhu: 'vhu1', tu: 'tu1', lu: 'lu1', processed, shipmentLineId }] },
            },
        },
    },
});

test('Reload while the picking job is being completed: the job is not locked and can be completed', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.feature('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('A reload during Complete does not lock the picking job');
    allure.severity('critical');

    const masterdata = await createMasterdata();
    const documentNo = masterdata.salesOrders.SO1.documentNo;
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.startApplication('picking');
    const { pickingJobId } = await openPickingJobFromList(documentNo);
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode });
    await PickingJobScreen.setTargetLU({ lu: masterdata.packingInstructions.PI.luName });
    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, isScanDirectly: true, expectQtyEntered: '3' });

    await test.step('Complete, but the request never reaches the server; then reload', async () => {
        const CONFIRMATION_URL = '**/userConfirmation';
        await page.route(CONFIRMATION_URL, () => {}); // neither continued nor answered
        await PickingJobScreen.completeWithoutAnswer();
        await page.reload({ waitUntil: 'load' });
        await page.unroute(CONFIRMATION_URL);
    });

    await PickingJobScreen.waitForScreen();
    await PickingJobScreen.expectCompleteButtonEnabled();
    await PickingJobScreen.goBack();
    await openPickingJobFromList(documentNo);
    await PickingJobScreen.expectCompleteButtonEnabled();
    await expectPicked({ pickingJobId, processed: false, shipmentLineId: '-' });

    await PickingJobScreen.complete();
    await expectPicked({ pickingJobId, processed: true, shipmentLineId: 'shipmentLineId1' });
});
