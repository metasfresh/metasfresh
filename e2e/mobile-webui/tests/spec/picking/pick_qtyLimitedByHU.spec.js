import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../../utils/screens/Backend';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { PickingJobsListScreen } from '../../utils/screens/picking/PickingJobsListScreen';
import { PickingJobScreen } from '../../utils/screens/picking/PickingJobScreen';
import { PickingJobLineScreen } from '../../utils/screens/picking/PickingJobLineScreen';
import { PickingJobStepScreen } from '../../utils/screens/picking/PickingJobStepScreen';
import { GetQuantityDialog, QTY_NOT_FOUND_REASON_IGNORE, QTY_NOT_FOUND_REASON_NOT_FOUND } from '../../utils/screens/picking/GetQuantityDialog';
import { BarcodeScannerComponent } from '../../utils/components/BarcodeScannerComponent';

/**
 * Picking by scanning an HU that holds less than the sales order line needs.
 * With the picking profile's pick above HU qty policy = BLOCK:
 * - the quantity dialog offers what the HU can give, not what the order line still needs;
 * - more than the HU holds cannot be confirmed, so no missing qty is made up as new stock.
 * With ALLOW, the dialog offers the line's open qty and the pick is not limited (the missing qty is made up by a virtual inventory).
 * A short pick whose reject reason is skipped (picking profile flag on) leaves the rest open: the next HU's dialog offers that remaining qty, not 0 and not what that HU holds.
 * Picking all of an HU's content destroys that HU; unpacking the step onto that same HU puts the goods back on it.
 */

// MobileUI_UserProfile_Picking.PickAboveHUQtyPolicy codes
const PICK_ABOVE_HU_QTY_POLICY = { ALLOW: 'AL', BLOCK: 'BL' };

const createMasterdata = async ({ huQty, huQty2 = null, orderQty, allowSkippingRejectedReason = false, pickAboveHUQtyPolicy = PICK_ABOVE_HU_QTY_POLICY.BLOCK, isShowPromptWhenOverPicking = false, huPackingInstructions = 'LU_CU' }) => await Backend.createMasterdata({
    language: 'en_US',
    request: {
        login: { user: { language: 'en_US' } },
        mobileConfig: {
            picking: {
                aggregationType: 'sales_order',
                allowPickingAnyCustomer: true,
                createShipmentPolicy: 'CL',
                allowPickingAnyHU: true,
                pickTo: ['LU_TU', 'TU', 'LU_CU', 'CU'],
                shipOnCloseLU: false,
                allowCompletingPartialPickingJob: true,
                // sticky setting: set explicitly, so a partial pick always asks for the reason of the rest (unless a test turns it on)
                allowSkippingRejectedReason,
                showPromptWhenOverPicking: isShowPromptWhenOverPicking,
                pickAboveHUQtyPolicy,
            },
        },
        bpartners: { BP1: {} },
        warehouses: { wh: {} },
        pickingSlots: { slot1: {} },
        products: { P1: { price: 1 } },
        packingInstructions: {
            PI1: { tu: 'TU', product: 'P1', qtyCUsPerTU: 100, lu: 'LU', qtyTUsPerLU: 20 },
            LU_CU: { cu: true, lu: 'LU', qtyTUsPerLU: 1 },
        },
        handlingUnits: {
            HU1: { product: 'P1', warehouse: 'wh', qty: huQty, ...(huPackingInstructions ? { packingInstructions: huPackingInstructions } : {}) },
            ...(huQty2 != null ? { HU2: { product: 'P1', warehouse: 'wh', qty: huQty2, ...(huPackingInstructions ? { packingInstructions: huPackingInstructions } : {}) } } : {}),
        },
        salesOrders: {
            SO1: {
                bpartner: 'BP1',
                warehouse: 'wh',
                datePromised: '2025-03-01T00:00:00.000+02:00',
                lines: [{ product: 'P1', qty: orderQty }],
            },
        },
    },
});

const scanHU = async (hu) => {
    await BarcodeScannerComponent.type(hu.qrCode);
    await GetQuantityDialog.waitForDialog();
};

const startJobAndScanHU = async (masterdata) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await PickingJobsListScreen.filterByDocumentNo(masterdata.salesOrders.SO1.documentNo);
    const { pickingJobId } = await PickingJobsListScreen.startJob({ documentNo: masterdata.salesOrders.SO1.documentNo });
    await PickingJobScreen.scanPickingSlot({ qrCode: masterdata.pickingSlots.slot1.qrCode, expectNextScreen: 'PickLineScanScreen', gotoPickingJobScreen: true });
    await PickingJobScreen.setTargetLU({ lu: masterdata.packingInstructions.PI1.luName });

    await scanHU(masterdata.handlingUnits.HU1);
    return { pickingJobId };
};

const expectNothingPicked = async ({ masterdata, pickingJobId, huQty }) => await Backend.expect({
    pickings: { [pickingJobId]: { shipmentSchedules: { P1: { qtyPicked: [] } } } },
    hus: { [masterdata.handlingUnits.HU1.qrCode]: { huStatus: 'A', storages: { P1: `${huQty} PCE` } } },
});

// noinspection JSUnusedLocalSymbols
test('HU holds less than the order line needs - the HU qty is offered and picked, the rest gets a reason', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Pick by HU - qty limited to the HU content (HU 16, order line 30)');
    allure.severity('critical');

    const masterdata = await createMasterdata({ huQty: 16, orderQty: 30 });
    const { pickingJobId } = await startJobAndScanHU(masterdata);

    await GetQuantityDialog.fillAndPressDone({ expectQtyEntered: '16', qtyNotFoundReason: QTY_NOT_FOUND_REASON_NOT_FOUND });
    await PickingJobScreen.waitForScreen();

    await Backend.expect({
        pickings: {
            [pickingJobId]: {
                shipmentSchedules: {
                    P1: { qtyPicked: [{ qtyPicked: '16 PCE', qtyTUs: 1, qtyLUs: 1, vhu: 'vhu1', tu: 'vhu1', lu: 'lu1', processed: false, shipmentLineId: '-' }] },
                },
            },
        },
        hus: {
            [masterdata.handlingUnits.HU1.qrCode]: { storages: { P1: '0 PCE' } },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('HU holds less than the order line needs - the HU qty is offered (HU 2, order line 4)', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Pick by HU - qty limited to the HU content (HU 2, order line 4)');
    allure.severity('normal');

    const masterdata = await createMasterdata({ huQty: 2, orderQty: 4 });
    await startJobAndScanHU(masterdata);

    await GetQuantityDialog.expectQtyEntered(2);
});

// noinspection JSUnusedLocalSymbols
test('HU holds less than the order line needs - more than the HU holds cannot be confirmed', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Pick by HU - more than the HU holds is refused (HU 16, order line 30, typed 30)');
    allure.severity('critical');

    const masterdata = await createMasterdata({ huQty: 16, orderQty: 30 });
    const { pickingJobId } = await startJobAndScanHU(masterdata);

    await GetQuantityDialog.typeQtyEntered(30);
    await GetQuantityDialog.expectQtyValidationError('The scanned HU holds only 16');
    await GetQuantityDialog.expectDoneDisabled();

    await expectNothingPicked({ masterdata, pickingJobId, huQty: 16 });
});

// noinspection JSUnusedLocalSymbols
test('over-pick prompt on - more than the HU holds still cannot be confirmed', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Pick by HU - over-pick prompt on, more than the HU holds is refused (HU 16, order line 30, typed 31)');
    allure.severity('normal');

    const masterdata = await createMasterdata({ huQty: 16, orderQty: 30, isShowPromptWhenOverPicking: true });
    const { pickingJobId } = await startJobAndScanHU(masterdata);

    await GetQuantityDialog.expectQtyEntered(16);
    await GetQuantityDialog.typeQtyEntered(31);
    await GetQuantityDialog.expectQtyValidationError('The scanned HU holds only 16');
    await GetQuantityDialog.expectDoneDisabled();

    await expectNothingPicked({ masterdata, pickingJobId, huQty: 16 });
});

// noinspection JSUnusedLocalSymbols
test('policy ALLOW - the order line qty is offered and the missing qty is made up (unchanged behaviour)', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Pick by HU - policy ALLOW keeps the order line qty and the virtual inventory (HU 16, order line 30)');
    allure.severity('normal');

    const masterdata = await createMasterdata({ huQty: 16, orderQty: 30, pickAboveHUQtyPolicy: PICK_ABOVE_HU_QTY_POLICY.ALLOW });
    const { pickingJobId } = await startJobAndScanHU(masterdata);

    await GetQuantityDialog.fillAndPressDone({ expectQtyEntered: '30' });
    await PickingJobScreen.waitForScreen();

    await Backend.expect({
        pickings: { [pickingJobId]: { shipmentSchedules: { P1: { qtyPicked: [{ qtyPicked: '30 PCE', qtyTUs: 1, qtyLUs: 1, vhu: 'vhu1', tu: 'vhu1', lu: 'lu1', processed: false, shipmentLineId: '-' }] } } } },
    });
});

const pickHUEmptyThenUnpackOntoIt = async ({ pickAboveHUQtyPolicy, getTargetCode }) => {
    // a plain CU HU, as scanned on the shop floor (HU QR code of unit type V)
    const masterdata = await createMasterdata({ huQty: 16, orderQty: 30, pickAboveHUQtyPolicy, huPackingInstructions: null });
    const huQRCode = masterdata.handlingUnits.HU1.qrCode;
    await startJobAndScanHU(masterdata);
    // with ALLOW the dialog offers the line's 30; the picker types what the HU holds
    await GetQuantityDialog.fillAndPressDone(pickAboveHUQtyPolicy === PICK_ABOVE_HU_QTY_POLICY.BLOCK
        ? { expectQtyEntered: '16', qtyNotFoundReason: QTY_NOT_FOUND_REASON_NOT_FOUND }
        : { expectQtyEntered: '30', qtyEntered: 16, qtyNotFoundReason: QTY_NOT_FOUND_REASON_NOT_FOUND });
    await PickingJobScreen.waitForScreen();
    await Backend.expect({
        title: 'after pick: the HU was picked empty and destroyed',
        hus: { [huQRCode]: { huStatus: 'D', storages: { P1: '0 PCE' } } },
    });

    await PickingJobScreen.clickLineButton({ index: 1 });
    await PickingJobLineScreen.waitForScreen();
    await PickingJobLineScreen.clickStepButton({ index: 0 });
    await PickingJobStepScreen.unpick({ targetHUQRCode: getTargetCode(masterdata.handlingUnits.HU1) });
    await PickingJobLineScreen.goBack();
    await PickingJobScreen.waitForScreen();
    // the line falls back to 0 picked once the unpack has committed, so the backend read below sees the committed state
    await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '0 Stk' });

    await Backend.expect({
        title: 'after unpack onto the same HU: it is active again and holds its 16 PCE',
        hus: { [huQRCode]: { huStatus: 'A', storages: { P1: '16 PCE' } } },
    });
};

// noinspection JSUnusedLocalSymbols
test('HU picked empty - unpack the step back onto the same HU (policy ALLOW)', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Unpack onto the scanned HU after it was picked empty, policy ALLOW (CU HU 16, order line 30, picked 16)');
    allure.severity('critical');

    await pickHUEmptyThenUnpackOntoIt({ pickAboveHUQtyPolicy: PICK_ABOVE_HU_QTY_POLICY.ALLOW, getTargetCode: (hu) => hu.qrCode });
});

// noinspection JSUnusedLocalSymbols
test('HU picked empty - unpack the step back onto the same HU by typing its HU id (policy BLOCK)', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Unpack onto the HU picked empty, target given by typing the HU id, policy BLOCK (CU HU 16, order line 30, picked 16)');
    allure.severity('critical');

    await pickHUEmptyThenUnpackOntoIt({ pickAboveHUQtyPolicy: PICK_ABOVE_HU_QTY_POLICY.BLOCK, getTargetCode: (hu) => hu.huId });
});

// noinspection JSUnusedLocalSymbols
test('short pick from HU1 with the reason skipped - the next HU offers the qty still missing (policy BLOCK)', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Pick by HU - skipped reject reason on HU1 (2 of 10), HU2 (150) offers the remaining 8');
    allure.severity('critical');

    const masterdata = await createMasterdata({ huQty: 2, huQty2: 150, orderQty: 10, allowSkippingRejectedReason: true });
    const { pickingJobId } = await startJobAndScanHU(masterdata);

    // HU1 holds 2 of the 10 needed: the rest is left open without a reject reason
    await GetQuantityDialog.fillAndPressDone({ expectQtyEntered: '2', qtyNotFoundReason: QTY_NOT_FOUND_REASON_IGNORE });
    await PickingJobScreen.waitForScreen();
    await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '2 Stk' });

    // HU2 offers what is still missing: not 0, not the whole 10, not what HU2 holds (150)
    await scanHU(masterdata.handlingUnits.HU2);
    await GetQuantityDialog.fillAndPressDone({ expectQtyEntered: '8' });
    await PickingJobScreen.waitForScreen();
    await PickingJobScreen.expectLineButton({ index: 1, qtyPicked: '10 Stk' });

    await Backend.expect({
        pickings: {
            [pickingJobId]: {
                shipmentSchedules: {
                    P1: {
                        qtyPicked: [
                            { qtyPicked: '2 PCE', qtyTUs: 1, qtyLUs: 1, vhu: 'vhu1', tu: 'vhu1', lu: 'lu1', processed: false, shipmentLineId: '-' },
                            { qtyPicked: '8 PCE', qtyTUs: 1, qtyLUs: 1, vhu: 'vhu2', tu: 'vhu2', lu: 'lu1', processed: false, shipmentLineId: '-' },
                        ],
                    },
                },
            },
        },
        hus: {
            [masterdata.handlingUnits.HU1.qrCode]: { storages: { P1: '0 PCE' } },
            [masterdata.handlingUnits.HU2.qrCode]: { storages: { P1: '142 PCE' } },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('reject reason skipping off - the reason of a short pick stays mandatory', async ({ page }) => {
    allure.epic('E0105: Picking');
    allure.tag('F00230: MobileUI Picking');
    allure.tag('F00230');
    allure.story('Pick by HU - skipping the reject reason off: no skip offered, Done disabled until a reason is chosen (HU holds 2, order line 10)');
    allure.severity('normal');

    const masterdata = await createMasterdata({ huQty: 2, orderQty: 10, allowSkippingRejectedReason: false });
    await startJobAndScanHU(masterdata);

    await GetQuantityDialog.expectQtyEntered(2);
    await GetQuantityDialog.expectQtyNotFoundReasonOffered({ reason: QTY_NOT_FOUND_REASON_IGNORE, offered: false });
    await GetQuantityDialog.expectQtyNotFoundReasonOffered({ reason: QTY_NOT_FOUND_REASON_NOT_FOUND });
    await GetQuantityDialog.expectDoneDisabled();
    await GetQuantityDialog.clickQtyNotFoundReason({ reason: QTY_NOT_FOUND_REASON_NOT_FOUND });
    await GetQuantityDialog.expectDoneEnabled();
});
