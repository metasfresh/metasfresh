/**
 * TL;DR: the crates picked in "Einmal scannen, Menge eingeben" are the crates HU consolidation puts on the pallet, in one test with one set of data.
 *
 * The real-life flow: a customer orders twice for the same ship-to (8 pieces = 2 crates, 4 pieces = 1 crate). The picker works with the customer's own
 * quantity entry mode "Einmal scannen, Menge eingeben" (scan once, enter quantity) while the profile stays on "Manuell": each crate is opened by scanning
 * its crate code (GRAI), the product label is scanned once, the count is typed; the next crate of the order is opened by scanning its crate code in the
 * open quantity window. Every order has its own picking slot and the crates stay in it. Then the worker opens the ship-to in HU consolidation, chooses a new
 * pallet, scans the crate codes of all 3 crates onto it (the scan screen stays open until the last crate) and finishes: the pallet is shipped and its label is printed.
 * The crate codes are minted unique per run, so the crates found on the pallet are provably the crates that were picked.
 */
import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../../utils/screens/Backend';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { PickingJobsListScreen } from '../../utils/screens/picking/PickingJobsListScreen';
import { PickingJobScreen } from '../../utils/screens/picking/PickingJobScreen';
import { PickLineScanScreen } from '../../utils/screens/picking/PickLineScanScreen';
import { GetQuantityDialog } from '../../utils/screens/picking/GetQuantityDialog';
import { HUConsolidationJobsListScreen } from '../../utils/screens/huConsolidation/HUConsolidationJobsListScreen';
import { HUConsolidationJobScreen } from '../../utils/screens/huConsolidation/HUConsolidationJobScreen';
import { GRAIScanScreen } from '../../utils/screens/huConsolidation/GRAIScanScreen';
import { LU_LABEL_PROCESS_WITHOUT_HU_PROCESS_ID } from '../../utils/huConsolidationJobScanMasterdata';
import { cleanUpAfterPickToConsolidationTest, createPickToConsolidationMasterdata } from '../../utils/huConsolidation/pickToConsolidationMasterdata';
import { book, labelOf, openLine, qtyPickedRow, scanLabel, uniqueFormatName, uniqueLot } from '../../utils/cuQtyEntryCommon';
import { graiAs8003, graiWithSerial } from '../../utils/grai';

// the sysconfigs the test changed are written back and its picking slots emptied afterwards (also when it failed); the shared picking-profile fields stay as set, every spec sets the ones it depends on
test.afterEach(async () => {
    await cleanUpAfterPickToConsolidationTest();
});

// noinspection JSUnusedLocalSymbols
test('Crates picked by scan once, enter quantity: the same crates are scanned onto one pallet in HU consolidation, which ships', async ({ page: _page }) => {
    // 2 picking jobs and a consolidation job with 3 crate scans (scanner debounce 1 s each): over the default timeout under load
    test.slow();

    // === ALLURE METADATA ===
    await allure.epic('E0105: Picking');
    await allure.tag('F00230');
    await allure.tag('F00248');
    await allure.story('Scan once picking chained into HU consolidation (same crates)');
    await allure.severity('critical');

    const masterdata = await createPickToConsolidationMasterdata({ formatName: uniqueFormatName() });
    const { BP1 } = masterdata.bpartners;
    const { SO1, SO2 } = masterdata.salesOrders;
    const { slot1, slot2 } = masterdata.pickingSlots;
    const { P1_HU } = masterdata.handlingUnits;
    const { G1 } = masterdata.packingInstructions;

    // 3 distinct crate codes of the crate's packing instruction (serial from the clock), all picked with the same label
    const serialBase = String(Date.now());
    const g1 = graiWithSerial(G1.grai, serialBase + '1');
    const g2 = graiWithSerial(G1.grai, serialBase + '2');
    const g3 = graiWithSerial(G1.grai, serialBase + '3');
    const lot = uniqueLot();
    const label = labelOf({ masterdata, lot });

    await test.step('Log in', async () => {
        await LoginScreen.login(masterdata.login.user);
        await ApplicationsListScreen.expectVisible();
    });

    /** Opens the single-line picking job of the order, scans the source pallet and the order's picking slot; returns the job id */
    const startOrderJob = async ({ order, qtyToDeliver, slot }) => {
        await ApplicationsListScreen.startApplication('picking');
        await PickingJobsListScreen.waitForScreen();
        await PickingJobsListScreen.filterByDocumentNo(order.documentNo);
        const { pickingJobId } = await PickingJobsListScreen.startJob({ index: 1, qtyToDeliver });
        await PickingJobScreen.scanPickFromHU({ qrCode: P1_HU.qrCode });
        await PickingJobScreen.scanPickingSlot({ qrCode: slot.qrCode });
        return pickingJobId;
    };

    /** Completes the picking job and returns to the applications list */
    const completeJob = async () => {
        await PickingJobScreen.waitForScreen();
        await PickingJobScreen.complete();
        await PickingJobsListScreen.goBack();
        await ApplicationsListScreen.expectVisible();
    };

    let job1;
    await test.step('Order 1 (8 pieces): 2 crates, each opened by its crate code, the second one inside the quantity window', async () => {
        job1 = await startOrderJob({ order: SO1, qtyToDeliver: 8, slot: slot1 });
        await openLine({ index: 1 });
        await PickLineScanScreen.scanGrai(graiAs8003(g1));
        await PickLineScanScreen.expectOpenTUCaption(G1.tuName);
        await scanLabel(label);
        await GetQuantityDialog.expectQtyEntered('');
        await book({ qty: 4, expectedQtyTarget: 4 });
        await PickLineScanScreen.rescanGrai(graiAs8003(g2));
        await GetQuantityDialog.expectQtyEntered(4);
        await GetQuantityDialog.clickDoneStayOpen();
        await completeJob();
    });

    await Backend.expect({
        title: 'order 1: 2 crates of 4 pieces, each opened by its crate code, the pieces carry the label lot',
        pickings: {
            [job1]: {
                shipmentSchedules: {
                    P1: { qtyPicked: [qtyPickedRow({ qty: 4, vhu: 'vhu1', tu: 'tu1' }), qtyPickedRow({ qty: 4, vhu: 'vhu2', tu: 'tu2' })] },
                },
            },
        },
        hus: {
            tu1: { storages: { P1: '4 PCE' }, attributes: { GRAI: g1 } },
            tu2: { storages: { P1: '4 PCE' }, attributes: { GRAI: g2 } },
            vhu1: { storages: { P1: '4 PCE' }, attributes: { 'Lot-Nummer': lot } },
            vhu2: { storages: { P1: '4 PCE' }, attributes: { 'Lot-Nummer': lot } },
        },
    });

    let job2;
    await test.step('Order 2 (4 pieces): 1 crate opened by its crate code', async () => {
        job2 = await startOrderJob({ order: SO2, qtyToDeliver: 4, slot: slot2 });
        await openLine({ index: 1 });
        await PickLineScanScreen.scanGrai(graiAs8003(g3));
        await PickLineScanScreen.expectOpenTUCaption(G1.tuName);
        await scanLabel(label);
        await GetQuantityDialog.expectQtyEntered('');
        await GetQuantityDialog.typeQtyEntered(4);
        await GetQuantityDialog.clickDoneStayOpen();
        await completeJob();
    });

    await Backend.expect({
        title: 'order 2: 1 crate of 4 pieces; the 3 crates wait in the slots of their orders',
        pickings: {
            [job2]: { shipmentSchedules: { P1: { qtyPicked: [qtyPickedRow({ qty: 4, vhu: 'vhu3', tu: 'tu3' })] } } },
        },
        hus: {
            tu3: { storages: { P1: '4 PCE' }, attributes: { GRAI: g3 } },
            vhu3: { storages: { P1: '4 PCE' }, attributes: { 'Lot-Nummer': lot } },
        },
        pickingSlots: {
            [slot1.qrCode]: { queue: [{ hu: 'tu1' }, { hu: 'tu2' }] },
            [slot2.qrCode]: { queue: [{ hu: 'tu3' }] },
        },
    });

    await test.step('HU consolidation: open the ship-to, choose a new pallet, scan the crates of order 1', async () => {
        await ApplicationsListScreen.startApplication('huConsolidation');
        await HUConsolidationJobsListScreen.waitForScreen();
        await HUConsolidationJobsListScreen.startJob({ customerLocationId: BP1.bpartnerLocationId });
        await HUConsolidationJobScreen.expectPickingSlotHUCount({ pickingSlotId: slot1.id, countHUs: 2 });
        await HUConsolidationJobScreen.expectPickingSlotHUCount({ pickingSlotId: slot2.id, countHUs: 1 });
        await HUConsolidationJobScreen.expectScanGRAIButton({ visible: true, disabled: true });
        await HUConsolidationJobScreen.setTargetLU({ lu: G1.luName });
        await HUConsolidationJobScreen.expectScanGRAIButton({ visible: true, disabled: false });
        await HUConsolidationJobScreen.clickScanGRAIButton();
        await GRAIScanScreen.expectVisible();
        await GRAIScanScreen.scanGRAI({ grai: graiAs8003(g1) });
        await GRAIScanScreen.expectVisible();
        await GRAIScanScreen.scanGRAI({ grai: graiAs8003(g2) });
        await GRAIScanScreen.expectVisible();
        // the scan screen stays open: the crate of order 2 still waits in its slot
        await GRAIScanScreen.goBack();
        await HUConsolidationJobScreen.expectPickingSlotHUCount({ pickingSlotId: slot1.id, countHUs: 0 });
        await HUConsolidationJobScreen.expectPickingSlotHUCount({ pickingSlotId: slot2.id, countHUs: 1 });
    });

    let pallet;
    await test.step('Same pallet: the crate of order 2, then Fertigstellen', async () => {
        await HUConsolidationJobScreen.expectScanGRAIButton({ visible: true, disabled: false });
        await HUConsolidationJobScreen.clickScanGRAIButton();
        await GRAIScanScreen.scanGRAI({ grai: graiAs8003(g3) });
        await GRAIScanScreen.expectClosedByItself();
        await HUConsolidationJobScreen.expectPickingSlotHUCount({ pickingSlotId: slot2.id, countHUs: 0 });
        await HUConsolidationJobScreen.expectScanGRAIButton({ visible: false });
        pallet = await HUConsolidationJobScreen.getCurrentTargetLUQRCode();
        await HUConsolidationJobsListScreen.expectJobNotListedAfter({
            customerLocationId: BP1.bpartnerLocationId,
            trigger: () => HUConsolidationJobScreen.complete(),
        });
    });

    await Backend.expect({
        title: 'the pallet holds exactly the 3 crates that were picked, has its SSCC18, is shipped with one label and no crate label; both slots are empty',
        hus: {
            [pallet]: {
                bpartner: 'BP1',
                // creation order (the picking order g1, g2, g3)
                tus: [
                    { storages: { P1: '4 PCE' }, attributes: { GRAI: g1 }, archiveCount: 0 },
                    { storages: { P1: '4 PCE' }, attributes: { GRAI: g2 }, archiveCount: 0 },
                    { storages: { P1: '4 PCE' }, attributes: { GRAI: g3 }, archiveCount: 0 },
                ],
                attributesNotEmpty: ['SSCC18'],
                isShipmentCompleted: true,
                shippedTUCount: 3,
                archiveCount: 1,
                archiveProcessId: LU_LABEL_PROCESS_WITHOUT_HU_PROCESS_ID,
                printingQueueCount: 1,
            },
        },
        pickingSlots: {
            [slot1.qrCode]: { queue: [] },
            [slot2.qrCode]: { queue: [] },
        },
    });
    await Backend.expect({
        title: 'the shipped pallet has HUStatus E (shipped)',
        hus: { [pallet]: { huStatus: 'E' } },
    });
});
