import { test } from "../../../playwright.config";
import { allure } from 'allure-playwright';
import { Backend } from '../../utils/screens/Backend';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { PickingJobsListScreen } from '../../utils/screens/picking/PickingJobsListScreen';
import { PickingJobScreen } from '../../utils/screens/picking/PickingJobScreen';

// German operator: the new-LU / new-TU target buttons on the picking job screen use the feminine form
// ("Neue LU", "Neue TU"). The captions come from the backend messages
// mobileui.frontend.activities.picking.pickingTarget.New / tuPickingTarget.New (AD_Message), so this spec
// covers the migration that sets them, not only translations_de.js.

// noinspection JSUnusedLocalSymbols
test('German picking job screen: new-target buttons read "Neue LU" / "Neue TU"', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('German captions of the new-LU / new-TU target buttons');
    allure.severity('normal');

    const masterdata = await Backend.createMasterdata({
        language: 'de_DE',
        request: {
            login: { user: { language: 'de_DE' } },
            mobileConfig: {
                picking: {
                    aggregationType: 'sales_order',
                    allowPickingAnyCustomer: true,
                    createShipmentPolicy: 'CL',
                    allowPickingAnyHU: true,
                    pickTo: ['LU_TU', 'TU'],
                    allowCompletingPartialPickingJob: true,
                }
            },
            bpartners: { BP1: {} },
            warehouses: { wh: {} },
            pickingSlots: { slot1: {} },
            products: { P1: { price: 1 } },
            packingInstructions: {
                PI1: { tu: 'TU', product: 'P1', qtyCUsPerTU: 10, lu: 'LU', qtyTUsPerLU: 20 },
            },
            handlingUnits: { HU1: { product: 'P1', warehouse: 'wh', qty: 100 } },
            salesOrders: { SO1: { bpartner: 'BP1', warehouse: 'wh', datePromised: '2025-03-01T00:00:00.000+02:00', lines: [{ product: 'P1', qty: 20 }] } },
        }
    });

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(masterdata.salesOrders.SO1.documentNo);
    await PickingJobsListScreen.startJob({ documentNo: masterdata.salesOrders.SO1.documentNo });
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode, expectNextScreen: 'PickLineScanScreen', gotoPickingJobScreen: true });
    await PickingJobScreen.waitForScreen();

    await PickingJobScreen.expectNewTargetButtonCaptions({ lu: 'Neue LU', tu: 'Neue TU' });
});
