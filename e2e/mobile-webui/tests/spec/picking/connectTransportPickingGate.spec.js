import { test } from "../../../playwright.config";
import { allure } from 'allure-playwright';
import { Backend } from "../../utils/screens/Backend";
import { LoginScreen } from "../../utils/screens/LoginScreen";
import { ApplicationsListScreen } from "../../utils/screens/ApplicationsListScreen";
import { PickingJobsListScreen } from "../../utils/screens/picking/PickingJobsListScreen";
import { PickingJobScreen } from "../../utils/screens/picking/PickingJobScreen";

/**
 * Connect-Transport picking gate: an order of the Connect-Transport shipper is offered for picking only when Connect-Transport assigned
 * its stop to a tour after the run's final send, or when the back office released it for picking by hand.
 *
 * Here the order is not sent yet, so only the back office can release it:
 *  1. the picker does not see the order in the job list,
 *  2. the back office runs "release for picking without Connect-Transport" on the sales order, with a note,
 *  3. the picker sees the order and starts its picking job.
 *
 * The tour-assignment path (final send, upload answer, the carrier's tour_assigned file) runs only in the backend - the scheduler, the
 * integration service and the carrier's feedback files - so it is covered by the cucumber feature connectTransportPickingGate.feature.
 */

const createMasterdata = async () => await Backend.createMasterdata({
    language: 'en_US',
    request: {
        login: { user: { language: 'en_US' } },
        mobileConfig: {
            picking: {
                aggregationType: "sales_order",
                allowPickingAnyCustomer: true,
                createShipmentPolicy: 'NO',
                allowPickingAnyHU: true,
                pickTo: ['LU_TU'],
            }
        },
        bpartners: { "BP1": {} },
        warehouses: { "wh": {} },
        pickingSlots: { slot1: {} },
        products: { "P1": { prices: [{ price: 1 }] } },
        packingInstructions: {
            "PI1": { lu: "LU", qtyTUsPerLU: 20, tu: "TU1", product: "P1", qtyCUsPerTU: 4 },
        },
        handlingUnits: {
            "HU1": { product: 'P1', warehouse: 'wh', packingInstructions: 'PI1' },
        },
        shippers: { "CT": { name: 'ConnectTransport', shipperGateway: 'connecttransport' } },
        salesOrders: {
            "SO1": {
                bpartner: 'BP1',
                warehouse: 'wh',
                shipper: 'CT',
                datePromised: '2025-03-01T00:00:00.000+02:00',
                lines: [{ product: 'P1', qty: 12, piItemProduct: 'TU1' }],
            }
        },
    }
});

const openPickingLauncherFor = async (documentNo) => {
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(documentNo);
};

// noinspection JSUnusedLocalSymbols
test('S34380_TC55: a Connect-Transport order is offered for picking only after the back office released it', async ({ page }) => {
    allure.epic('E0360: Transport (Extralogistik)');
    allure.feature('F29093: Tour');
    allure.tag('F29093');
    allure.tag('S34380_TC55');
    allure.story('Connect-Transport picking gate - release for picking without Connect-Transport');
    allure.severity('critical');

    const masterdata = await createMasterdata();
    const salesOrder = masterdata.salesOrders.SO1;

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();

    await test.step('Connect-Transport has not assigned the order to a tour: the picker does not see it', async () => {
        await openPickingLauncherFor(salesOrder.documentNo);
        await PickingJobsListScreen.expectNoJobButtons();
        await PickingJobsListScreen.goBack();
    });

    await Backend.runProcess({
        processValue: 'C_Order_CT_ReleaseForPicking',
        tableName: 'C_Order',
        recordId: salesOrder.id,
        params: { CT_PickingReleaseNote: 'Connect-Transport is not reachable' },
    });

    await test.step('Released by the back office: the picker sees the order and starts its picking job', async () => {
        await openPickingLauncherFor(salesOrder.documentNo);
        await PickingJobsListScreen.expectJobButtons([{ salesOrderId: salesOrder.id }]);
        await PickingJobsListScreen.startJob({ documentNo: salesOrder.documentNo });
        await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode });
    });
});
