import { Backend } from '../screens/Backend';
import { buildCULabelFormat } from '../cuLabel';
import { LAUNCHERS_LIMIT_SYSCONFIGS } from '../cuQtyEntryCommon';
import { LIVE_DEFAULT_SYSCONFIGS, LU_LABEL_PROCESS_WITHOUT_HU_PROCESS_ID, jobScanSalesOrder } from '../huConsolidationJobScanMasterdata';

/**
 * The settings of the customer who picks crates with a crate code (GRAI) in "Einmal scannen, Menge eingeben" (scan once, enter quantity) and then
 * puts them on a pallet in HU consolidation: its scanner timing and legacy picking label setting, the GS1 company code the pallet's SSCC18 is built from,
 * and a high launcher limit so every job of the test is listed. The test writes them; the page fixture writes the previous values back after the test.
 */
export const CHAIN_SYSCONFIGS = {
    ...LIVE_DEFAULT_SYSCONFIGS,
    'de.metas.handlingunit.GS1ManufacturerCode': '1234567',
    'de.metas.handlingunit.GS1ExtensionDigit': '0',
    ...LAUNCHERS_LIMIT_SYSCONFIGS,
};

/** The picking slots the running test created */
let pickingSlotIdsToEmpty = [];

/**
 * Creates, in ONE masterdata call, the data of the whole chain: one customer (graiRequired) with one ship-to and its own "Einmal scannen, Menge eingeben"
 * mode while the picking profile stays on "Manuell"; a product with a 7-character value (as on the real CU label) and the CU label format of the profile;
 * crates of 4 pieces that carry a crate code (GRAI) and sit in a pallet type with SSCC18; a source pallet of 80 pieces; two sales orders of that customer
 * (8 pieces = 2 crates, 4 pieces = 1 crate), one picking slot per order; the customer's pallet label setting (pallet label process without HU process, auto print).
 * Picking leaves the crates in their slots (`createShipmentPolicy: 'NO'`), so HU consolidation finds them there.
 * Call {@link cleanUpAfterPickToConsolidationTest} after the test.
 *
 * @param {{formatName: string}} params name of the CU label format (unique per run)
 */
export const createPickToConsolidationMasterdata = async ({ formatName }) => {
    const masterdata = await Backend.createMasterdata({
        language: 'de_DE',
        request: {
            sysconfigs: CHAIN_SYSCONFIGS,
            login: { user: { language: 'de_DE' } },
            mobileConfig: {
                picking: {
                    aggregationType: 'product',
                    allowPickingAnyCustomer: true,
                    createShipmentPolicy: 'NO',
                    allowPickingAnyHU: true,
                    anonymousPickHUsOnTheFly: false,
                    showPromptWhenOverPicking: false,
                    allowCompletingPartialPickingJob: false,
                    pickTo: ['TU'],
                    cuQtyEntryMode: 'MANUAL',
                    cuLabelFormatName: formatName,
                    customers: [{ customer: 'BP1', cuQtyEntryMode: 'SCAN_ONCE_ENTER_QTY' }],
                },
            },
            customQRCodeFormats: [buildCULabelFormat({ name: formatName, withPackId: false })],
            bpartners: { BP1: { graiRequired: 'Y' } },
            warehouses: { wh: {} },
            pickingSlots: { slot1: {}, slot2: {} },
            products: { P1: { price: 1, randomValue: { size: 7, isIncludeDigits: true } } },
            packingInstructions: {
                P1_20x4: { lu: 'LU', qtyTUsPerLU: 20, tu: 'P1_4CU', product: 'P1', qtyCUsPerTU: 4 },
                G1: { lu: 'LU', luSSCC18: true, qtyTUsPerLU: 20, tu: 'TU_G1', product: 'P1', qtyCUsPerTU: 4, graiMapping: true },
            },
            huLabelConfigs: {
                lc1: { bpartner: 'BP1', huUnitType: 'LU', sourceDocType: 'PI', process: LU_LABEL_PROCESS_WITHOUT_HU_PROCESS_ID, autoPrint: true },
            },
            handlingUnits: {
                P1_HU: { product: 'P1', warehouse: 'wh', packingInstructions: 'P1_20x4' },
            },
            salesOrders: {
                SO1: jobScanSalesOrder({ bpartner: 'BP1', product: 'P1', qty: 8, tu: 'P1_4CU' }),
                SO2: jobScanSalesOrder({ bpartner: 'BP1', product: 'P1', qty: 4, tu: 'P1_4CU' }),
            },
        },
    });

    pickingSlotIdsToEmpty = [...new Set([...pickingSlotIdsToEmpty, ...Object.values(masterdata.pickingSlots ?? {}).map((slot) => slot.id)])];
    return masterdata;
};

/**
 * Empties the test's picking slots (a non-empty picking slot is offered as an HU consolidation job to every later test); runs also when the test failed.
 * The sysconfigs the test changed are written back by the page fixture after every test. The picking profile's quantity entry mode is not written back:
 * every masterdata call that sends a picking profile sets it again (empty = default). The other shared picking-profile fields the masterdata writes
 * (e.g. `createShipmentPolicy`, `allowPickingAnyCustomer`, `aggregationType`, `allowPickingAnyHU`, `pickTo`) and the profile's customers list are not
 * written back either: they stay as set, and every spec sets the ones it depends on.
 */
export const cleanUpAfterPickToConsolidationTest = async () => {
    const pickingSlotIds = [...pickingSlotIdsToEmpty];
    pickingSlotIdsToEmpty = [];
    if (pickingSlotIds.length > 0) {
        await Backend.emptyPickingSlots({ pickingSlotIds });
    }
};
