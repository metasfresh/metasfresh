import { test } from "../../../playwright.config";
import { allure } from 'allure-playwright';
import { ApplicationsListScreen } from "../../utils/screens/ApplicationsListScreen";
import { PickingJobsListScreen } from "../../utils/screens/picking/PickingJobsListScreen";
import { PickingJobScreen } from "../../utils/screens/picking/PickingJobScreen";
import { Backend } from "../../utils/screens/Backend";
import { LoginScreen } from "../../utils/screens/LoginScreen";

/**
 * The pallet HU1 holds 3 full TUs of 10 (one aggregated TU) and one part-filled TU of 5 (its own HU, with its own label): 35 PCE in 4 TUs.
 */
const createMasterdata = async ({ salesOrdersQty, picking = {}, product = { prices: [{ price: 1 }] }, weightNet }) => {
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
                    allowSkippingRejectedReason: true,
                    ...picking,
                }
            },
            bpartners: { "BP1": {} },
            warehouses: { "wh": {} },
            pickingSlots: { slot1: {} },
            products: { "P1": product },
            packingInstructions: {
                "PI": { lu: "LU", qtyTUsPerLU: 20, tu: "TU", product: "P1", qtyCUsPerTU: 10 },
            },
            handlingUnits: {
                "HU1": { product: 'P1', warehouse: 'wh', packingInstructions: 'PI', qty: 35, weightNet }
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

const startPicking = async ({ salesOrdersQty, ...masterdataOptions }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Pick from LUs - LU with a part-filled TU');
    allure.severity('critical');

    const masterdata = await createMasterdata({ salesOrdersQty, ...masterdataOptions });

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(masterdata.salesOrders.SO1.documentNo);
    const { pickingJobId } = await PickingJobsListScreen.startJob({ documentNo: masterdata.salesOrders.SO1.documentNo });
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode });
    await PickingJobScreen.setTargetLU({ lu: masterdata.packingInstructions.PI.luName });

    return { masterdata, pickingJobId };
}

// noinspection JSUnusedLocalSymbols
test('Scan the pallet, pick 2 TUs: 2 full TUs = 20 PCE are booked', async ({ page }) => {
    const { masterdata, pickingJobId } = await startPicking({ salesOrdersQty: 20 });

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, expectQtyEntered: '2' });
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '2 TU', qtyPicked: '2 TU', qtyPickedCatchWeight: '' });

    await Backend.expect({
        pickings: {
            [pickingJobId]: {
                shipmentSchedules: {
                    P1: { qtyPicked: [{ qtyPicked: "20 PCE", qtyTUs: 2, qtyLUs: 1, tu: 'tu1', lu: 'lu1', processed: false, shipmentLineId: '-' }] }
                }
            }
        },
        hus: {
            HU1: { huStatus: 'A', storages: { P1: '15 PCE' } },
            lu1: { huStatus: 'S', storages: { P1: '20 PCE' } },
        }
    });
});

// noinspection JSUnusedLocalSymbols
test('Scan the pallet, pick 1 TU: the picked TU holds the 10 PCE that are booked', async ({ page }) => {
    const { masterdata, pickingJobId } = await startPicking({ salesOrdersQty: 10 });

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, expectQtyEntered: '1' });
    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '1 TU', qtyPicked: '1 TU', qtyPickedCatchWeight: '' });

    await Backend.expect({
        pickings: {
            [pickingJobId]: {
                shipmentSchedules: {
                    P1: { qtyPicked: [{ qtyPicked: "10 PCE", qtyTUs: 1, qtyLUs: 1, tu: 'tu1', lu: 'lu1', processed: false, shipmentLineId: '-' }] }
                }
            }
        },
        hus: {
            HU1: { huStatus: 'A', storages: { P1: '25 PCE' } },
            lu1: { huStatus: 'S', storages: { P1: '10 PCE' } },
        }
    });
});

// noinspection JSUnusedLocalSymbols
test('Scan the label of the part-filled TU: its 5 PCE are booked', async ({ page }) => {
    const { masterdata, pickingJobId } = await startPicking({ salesOrdersQty: 10 });

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.tus[0].qrCode, expectQtyEntered: '1' });
    // 5 of 10 PCE round up to 1 TU; the color shows that the line is still open
    await PickingJobScreen.expectLineButton({ index: 1, color: 'yellow', qtyToPick: '1 TU', qtyPicked: '1 TU', qtyPickedCatchWeight: '' });

    await Backend.expect({
        pickings: {
            [pickingJobId]: {
                shipmentSchedules: {
                    P1: { qtyPicked: [{ qtyPicked: "5 PCE", qtyTUs: 1, qtyLUs: 1, tu: 'tu1', lu: 'lu1', processed: false, shipmentLineId: '-' }] }
                }
            }
        },
        hus: {
            HU1: { huStatus: 'A', storages: { P1: '30 PCE' } },
            lu1: { huStatus: 'S', storages: { P1: '5 PCE' } },
        }
    });
});

// noinspection JSUnusedLocalSymbols
test('Scan the pallet, pick all 4 TUs: the pallet is taken as it is with its 35 PCE', async ({ page }) => {
    const { masterdata, pickingJobId } = await startPicking({ salesOrdersQty: 40 });

    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, expectQtyEntered: '4' });

    await PickingJobScreen.expectLineButton({ index: 1, qtyToPick: '4 TU', qtyPicked: '4 TU', qtyPickedCatchWeight: '' });

    await Backend.expect({
        pickings: {
            [pickingJobId]: {
                shipmentSchedules: {
                    P1: {
                        qtyPicked: [
                            { qtyPicked: "5 PCE", qtyTUs: 1, tu: 'tuPartial', lu: 'HU1' },
                            { qtyPicked: "30 PCE", qtyTUs: 3, tu: 'tuFull', lu: 'HU1' },
                        ]
                    }
                }
            }
        },
        hus: {
            HU1: { huStatus: 'S', storages: { P1: '35 PCE' } },
        }
    });
});

[
    { name: 'the pallet, 2 TUs', scanPartFilledTU: false, qtyTUs: '2', qtyPCE: 20, catchWeight: 2 },
    { name: 'the label of the part-filled TU', scanPartFilledTU: true, qtyTUs: '1', qtyPCE: 5, catchWeight: 0.5 },
].forEach(({ name, scanPartFilledTU, qtyTUs, qtyPCE, catchWeight }) => {
    // noinspection JSUnusedLocalSymbols
    test(`Catch weight product, scan ${name}: ${qtyPCE} PCE with ${catchWeight} kg are shipped`, async ({ page }) => {
        const { masterdata } = await startPicking({
            salesOrdersQty: 20,
            picking: { catchWeightTUPickingEnabled: true },
            product: {
                uom: 'PCE',
                uomConversions: [{ from: 'PCE', to: 'KGM', multiplyRate: 0.10, isCatchUOMForProduct: true }],
                prices: [{ price: 5, uom: 'KGM', invoicableQtyBasedOn: 'CatchWeight' }],
            },
            weightNet: 3.5,
        });
        const { HU1 } = masterdata.handlingUnits;

        await PickingJobScreen.pickHU({
            qrCode: scanPartFilledTU ? HU1.tus[0].qrCode : HU1.qrCode,
            qtyEntered: qtyTUs,
            switchToManualInput: true,
            catchWeight: String(catchWeight),
        });
        await PickingJobScreen.complete();

        await Backend.expect({
            salesOrders: {
                SO1: { shipments: [{ lines: [{ product: 'P1', movementQty: qtyPCE, qtyDeliveredCatch: catchWeight }] }] }
            }
        });
    });
});
