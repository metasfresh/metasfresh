import { test } from "../../../playwright.config";
import { allure } from 'allure-playwright';
import { ApplicationsListScreen } from "../../utils/screens/ApplicationsListScreen";
import { PickingJobsListScreen } from "../../utils/screens/picking/PickingJobsListScreen";
import { PickingJobScreen } from "../../utils/screens/picking/PickingJobScreen";
import { PickingJobLineScreen } from "../../utils/screens/picking/PickingJobLineScreen";
import { Backend } from "../../utils/screens/Backend";
import { LoginScreen } from "../../utils/screens/LoginScreen";

/**
 * A line picked in TUs can show "all TUs picked" while pieces are still missing, because a part-filled TU counts as a TU.
 * The profile forbids completing partial jobs, so the worker has to close the line to complete the job.
 * <p>
 * TUs take 10 PCE. The pallet HU1 holds full TUs of 10 and, for the rest of its qty, one part-filled TU with its own label.
 */
const createMasterdata = async ({ salesOrdersQty, huQty }) => {
    return await Backend.createMasterdata({
        language: "en_US",
        request: {
            login: { user: { language: "en_US" } },
            mobileConfig: {
                picking: {
                    aggregationType: "sales_order",
                    allowPickingAnyCustomer: true,
                    createShipmentPolicy: 'CL',
                    allowPickingAnyHU: true,
                    shipOnCloseLU: false,
                    pickTo: ['LU_TU'],
                    allowCompletingPartialPickingJob: false,
                    allowSkippingRejectedReason: true,
                }
            },
            bpartners: { "BP1": {} },
            warehouses: { "wh": {} },
            pickingSlots: { slot1: {} },
            products: { "P1": { prices: [{ price: 1 }] } },
            packingInstructions: {
                "PI": { lu: "LU", qtyTUsPerLU: 20, tu: "TU", product: "P1", qtyCUsPerTU: 10 },
            },
            handlingUnits: {
                "HU1": { product: 'P1', warehouse: 'wh', packingInstructions: 'PI', qty: huQty }
            },
            salesOrders: {
                "SO1": {
                    bpartner: 'BP1',
                    warehouse: 'wh',
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                    lines: [{ product: 'P1', qty: salesOrdersQty, piItemProduct: 'TU' }]
                }
            },
        }
    });
}

const startPicking = async ({ salesOrdersQty, huQty }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Close a picking line with missing pieces');
    allure.severity('critical');

    const masterdata = await createMasterdata({ salesOrdersQty, huQty });

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(masterdata.salesOrders.SO1.documentNo);
    await PickingJobsListScreen.startJob({ documentNo: masterdata.salesOrders.SO1.documentNo });
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode });
    await PickingJobScreen.setTargetLU({ lu: masterdata.packingInstructions.PI.luName });

    return { masterdata };
}

const closeLineAndCompleteJob = async () => {
    await PickingJobScreen.clickLineButton({ index: 1 });
    await PickingJobLineScreen.waitForScreen();
    await PickingJobLineScreen.clickCloseButton();
    await PickingJobScreen.expectLineButton({ index: 1, color: 'green' });
    await PickingJobScreen.complete();
}

// noinspection JSUnusedLocalSymbols
test('2 of 2 TU with 15 of 20 PCE: the line can be closed and the job completed', async ({ page }) => {
    // 1 full TU + 1 part-filled TU: picking 2 TUs takes all 15 PCE of the pallet
    const { masterdata } = await startPicking({ salesOrdersQty: 20, huQty: 15 });

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, expectQtyEntered: '2' });
    await PickingJobScreen.expectLineButton({ index: 1, color: 'yellow', qtyToPick: '2 TU', qtyPicked: '2 TU', qtyPickedCatchWeight: '' });

    await closeLineAndCompleteJob();

    await Backend.expect({ salesOrders: { SO1: { shipments: [{ lines: [{ product: 'P1', movementQty: 15 }] }] } } });
});

// noinspection JSUnusedLocalSymbols
test('Scan the label of the part-filled TU for 10 PCE: the line can be closed and 5 PCE are shipped', async ({ page }) => {
    const { masterdata } = await startPicking({ salesOrdersQty: 10, huQty: 35 });

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.tus[0].qrCode, expectQtyEntered: '1' });
    await PickingJobScreen.expectLineButton({ index: 1, color: 'yellow', qtyToPick: '1 TU', qtyPicked: '1 TU', qtyPickedCatchWeight: '' });

    await closeLineAndCompleteJob();

    await Backend.expect({ salesOrders: { SO1: { shipments: [{ lines: [{ product: 'P1', movementQty: 5 }] }] } } });
});
