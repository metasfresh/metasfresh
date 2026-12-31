import { test } from "../../../playwright.config";
import { allure } from 'allure-playwright';
import { expect } from '@playwright/test';
import { ApplicationsListScreen } from "../../utils/screens/ApplicationsListScreen";
import { PickingJobsListScreen } from "../../utils/screens/picking/PickingJobsListScreen";
import { PickingJobScreen } from "../../utils/screens/picking/PickingJobScreen";
import { Backend } from "../../utils/screens/Backend";
import { LoginScreen } from "../../utils/screens/LoginScreen";
import { expectErrorToast } from "../../utils/common";

// A customer requires a GRAI on each TU, and loose pieces are picked into a new TU.
// The picking job stores the picked piece, but the GRAI belongs to the TU: completing the job must check the TU.

const PO_REFERENCE = '1234567';
// see de.metas.handlingunits.grai.DummyGRAITemplate
const FIRST_DUMMY_GRAI = `7613204.00307.${PO_REFERENCE.padStart(10, '0')}01`;

const pickLoosePieces = async ({ graiRequired, isOnLU }) => {
    const masterdata = await Backend.createMasterdata({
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
                    completeJobAutomatically: false,
                    pickTo: [isOnLU ? 'LU_TU' : 'TU'],
                    allowCompletingPartialPickingJob: true,
                    allowSkippingRejectedReason: true, // picks of less than the open qty
                }
            },
            bpartners: { "BP1": { graiRequired } },
            warehouses: { "wh": {} },
            pickingSlots: { slot1: {} },
            products: { "P1": { prices: [{ price: 1 }] } },
            packingInstructions: {
                "PI": { lu: "LU", qtyTUsPerLU: 20, tu: "TU", product: "P1", qtyCUsPerTU: 10 },
            },
            handlingUnits: {
                "HU1": { product: 'P1', warehouse: 'wh', qty: 100 },
            },
            salesOrders: {
                "SO1": {
                    bpartner: 'BP1',
                    warehouse: 'wh',
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                    poReference: PO_REFERENCE,
                    // no piItemProduct => pieces are picked, not TUs
                    lines: [{ product: 'P1', qty: 10 }]
                }
            },
        }
    });

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(masterdata.salesOrders.SO1.documentNo);
    const { pickingJobId } = await PickingJobsListScreen.startJob({ documentNo: masterdata.salesOrders.SO1.documentNo });
    if (isOnLU) {
        await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode });
        await PickingJobScreen.setTargetLU({ lu: masterdata.packingInstructions.PI.luName });
    } else {
        await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode, expectNextScreen: 'PickLineScanScreen', gotoPickingJobScreen: true });
    }
    await PickingJobScreen.setTargetTU({ tu: masterdata.packingInstructions.PI.tuName });

    // two picks: the first one creates the TU
    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, qtyEntered: '2' });
    await PickingJobScreen.pickHU({ qrCode: masterdata.handlingUnits.HU1.qrCode, qtyEntered: '3' });

    return { masterdata, pickingJobId };
};

const expectedRows = ({ isOnLU, processed, shipmentLineId }) => [
    { qtyPicked: '2 PCE', vhu: '-', tu: 'tu1', lu: isOnLU ? 'lu1' : '-', processed, shipmentLineId },
    { qtyPicked: '3 PCE', vhu: isOnLU ? 'cu2' : '-', tu: 'tu1', lu: isOnLU ? 'lu1' : '-', processed, shipmentLineId },
];

for (const isOnLU of [true, false]) {
    const where = isOnLU ? 'TU on a LU' : 'TU without LU';

    // noinspection JSUnusedLocalSymbols
    test(`GRAI required, none scanned, loose pieces in a ${where} - completing is refused, nothing is shipped`, async ({ page }) => {
        allure.epic('E0105: Picking');
        allure.feature('F5230: GRAI on Returnable Assets');
        allure.story('GRAI check for loose pieces');
        allure.severity('critical');

        const { pickingJobId } = await pickLoosePieces({ graiRequired: 'Y', isOnLU });

        await expectErrorToast('0 of 1 TUs have a GRAI', async () => {
            await PickingJobScreen.complete();
        }, async ({ textContent }) => {
            expect(textContent).toContain('GRAI');
        });

        await Backend.expect({
            title: 'the job is still open, nothing is shipped',
            pickings: {
                [pickingJobId]: {
                    docStatus: 'Drafted',
                    shipmentSchedules: { P1: { qtyPicked: expectedRows({ isOnLU, processed: false, shipmentLineId: '-' }) } }
                }
            },
            hus: { tu1: { huStatus: 'S', storages: { P1: '5 PCE' } } },
            salesOrders: { SO1: { shipments: [] } },
        });
    });

    // noinspection JSUnusedLocalSymbols
    test(`Dummy GRAIs, loose pieces in a ${where} - the TU gets a GRAI on completion`, async ({ page }) => {
        allure.epic('E0105: Picking');
        allure.feature('F5230: GRAI on Returnable Assets');
        allure.story('GRAI check for loose pieces');
        allure.severity('critical');

        const { pickingJobId } = await pickLoosePieces({ graiRequired: 'D', isOnLU });
        await Backend.expect({
            title: 'picked',
            pickings: {
                [pickingJobId]: {
                    shipmentSchedules: { P1: { qtyPicked: expectedRows({ isOnLU, processed: false, shipmentLineId: '-' }) } }
                }
            },
        });

        await PickingJobScreen.complete();

        await Backend.expect({
            title: 'completed: the one TU has the first dummy GRAI',
            salesOrders: { SO1: { shipments: [{ lines: [{ product: 'P1', movementQty: 5 }] }] } },
            hus: { tu1: { attributes: { GRAI: FIRST_DUMMY_GRAI } } },
        });
    });
}
