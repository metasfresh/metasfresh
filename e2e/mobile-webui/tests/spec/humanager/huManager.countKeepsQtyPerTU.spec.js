import { test } from "../../../playwright.config";
import { allure } from 'allure-playwright';
import { Backend } from "../../utils/screens/Backend";
import { LoginScreen } from "../../utils/screens/LoginScreen";
import { ApplicationsListScreen } from "../../utils/screens/ApplicationsListScreen";
import { HUManagerScreen } from '../../utils/screens/huManager/HUManagerScreen';
import { PickingJobsListScreen } from '../../utils/screens/picking/PickingJobsListScreen';
import { PickingJobScreen } from '../../utils/screens/picking/PickingJobScreen';
import { ID_BACK_BUTTON } from '../../utils/common';

const createMasterdata = async () => {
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
                    allowCompletingPartialPickingJob: true,
                }
            },
            bpartners: { "BP1": {} },
            warehouses: { "wh": {} },
            pickingSlots: { slot1: {} },
            products: { "P1": { prices: [{ price: 1 }] } },
            packingInstructions: {
                "PI": { lu: "LU", qtyTUsPerLU: 68, tu: "TU", product: "P1", qtyCUsPerTU: 10 },
            },
            handlingUnits: {
                // a full pallet: 68 TUs x 10 = 680
                "HU1": { product: 'P1', warehouse: 'wh', packingInstructions: 'PI' },
            },
            salesOrders: {
                "SO1": {
                    bpartner: 'BP1',
                    warehouse: 'wh',
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                    lines: [{ product: 'P1', qty: 50, piItemProduct: 'TU' }]
                }
            },
        }
    });
}

// noinspection JSUnusedLocalSymbols
test('Change Qty on a pallet keeps the qty per TU and changes the number of TUs', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0370: Intralogistic (HUs)');
    allure.tag('F5122');
    allure.story('HU Manager - Change Quantity');
    allure.severity('critical');

    const masterdata = await createMasterdata();
    const huQRCode = masterdata.handlingUnits.HU1.qrCode;

    await Backend.expect({
        hus: { [huQRCode]: { storages: { P1: '680 PCE' }, tus: [{ isAggregatedTU: true, qtyTUs: 68, storages: { P1: '680 PCE' } }] } },
    });

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('huManager');
    await HUManagerScreen.waitForScreen();
    await HUManagerScreen.scanHUQRCode({ huQRCode });
    await HUManagerScreen.expectValue({ name: 'qty-value', expectedValue: '680 PCE' });

    await HUManagerScreen.changeQty({ expectQtyEntered: '680', qtyEntered: '250', description: 'count' });
    await HUManagerScreen.waitForScreen();
    await HUManagerScreen.scanHUQRCode({ huQRCode });
    await HUManagerScreen.expectValue({ name: 'qty-value', expectedValue: '250 PCE' });

    await Backend.expect({
        hus: { [huQRCode]: { huStatus: 'A', storages: { P1: '250 PCE' }, tus: [{ isAggregatedTU: true, qtyTUs: 25, storages: { P1: '250 PCE' } }] } },
    });

    await test.step("Pick 5 TUs from the counted pallet", async () => {
        await page.locator(ID_BACK_BUTTON).tap();
        await ApplicationsListScreen.waitForScreen();
        await ApplicationsListScreen.startApplication('picking');
        await PickingJobsListScreen.waitForScreen();
        await PickingJobsListScreen.filterByDocumentNo(masterdata.salesOrders.SO1.documentNo);
        const { pickingJobId } = await PickingJobsListScreen.startJob({ documentNo: masterdata.salesOrders.SO1.documentNo });
        await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode });
        await PickingJobScreen.setTargetLU({ lu: masterdata.packingInstructions.PI.luName });

        await PickingJobScreen.pickHU({ qrCode: huQRCode, expectQtyEntered: '5' });
        await PickingJobScreen.expectLineButton({ index: 1, color: 'green', qtyToPick: '5 TU', qtyPicked: '5 TU', qtyPickedCatchWeight: '' });

        await Backend.expect({
            pickings: {
                [pickingJobId]: {
                    shipmentSchedules: {
                        P1: {
                            qtyPicked: [{ qtyPicked: "50 PCE", qtyTUs: 5, qtyLUs: 1, vhu: 'vhu1', tu: 'tu1', lu: 'lu1', processed: false, shipmentLineId: '-' }]
                        }
                    }
                }
            },
            hus: {
                [huQRCode]: { huStatus: 'A', storages: { P1: '200 PCE' }, tus: [{ isAggregatedTU: true, qtyTUs: 20, storages: { P1: '200 PCE' } }] },
                lu1: { huStatus: 'S', storages: { P1: '50 PCE' } },
            }
        });
    });
});
