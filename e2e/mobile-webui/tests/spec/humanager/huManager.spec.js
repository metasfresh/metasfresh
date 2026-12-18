import { test } from "../../../playwright.config";
import { allure } from 'allure-playwright';
import { Backend } from "../../utils/screens/Backend";
import { LoginScreen } from "../../utils/screens/LoginScreen";
import { ApplicationsListScreen } from "../../utils/screens/ApplicationsListScreen";
import { HUManagerScreen } from '../../utils/screens/huManager/HUManagerScreen';
import { ChangeHUQtyDialog } from '../../utils/screens/huManager/ChangeHUQtyDialog';
import { CLEARANCE_STATUS_Quarantined } from '../../utils/screens/huManager/ClearanceDialog';

const createMasterdata = async () => {
    return await Backend.createMasterdata({
        language: "en_US",
        request: {
            login: {
                user: { language: "en_US" },
            },
            products: {
                "P1": {},
            },
            warehouses: {
                "wh1": {},
                "wh2": {},
            },
            packingInstructions: {
                "PI": { lu: "LU", qtyTUsPerLU: 20, tu: "TU", product: "P1", qtyCUsPerTU: 4 },
            },
            handlingUnits: {
                "HU1": { product: 'P1', warehouse: 'wh1', qty: 80 }
            },
            generatedHUQRCodes: { g1: { packingInstructions: 'LU', product: 'P1' } }
        }
    });
}

// noinspection JSUnusedLocalSymbols
const createMasterdataAndScanByHUQRCode = async ({ page }) => {
    const masterdata = await createMasterdata();

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('huManager');
    await HUManagerScreen.waitForScreen();

    await HUManagerScreen.scanHUQRCode({ huQRCode: masterdata.handlingUnits.HU1.qrCode });
    await HUManagerScreen.expectValue({ name: 'qty-value', expectedValue: '80 PCE' });

    return masterdata;
}

// noinspection JSUnusedLocalSymbols
test('Check action buttons order', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0370: Intralogistic (HUs)');
    allure.tag('F5120');
    allure.story('HU Manager - UI Layout');
    allure.severity('normal');

    const masterdata = await createMasterdata();

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('huManager');
    await HUManagerScreen.waitForScreen();
    await HUManagerScreen.scanHUQRCode({ huQRCode: masterdata.handlingUnits.HU1.qrCode });

    await HUManagerScreen.expectButtonsInOrder([
        'move-button',
        'set-clearance-button',
        'bulk-actions-button',
        'change-qty-button',
        'print-labels-button',
        'scan-grai-button',
        'dispose-button',
        'scan-again-button'
    ]);
});

// noinspection JSUnusedLocalSymbols
test('Dispose HU', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0370: Intralogistic (HUs)');
    allure.tag('F5120');
    allure.story('HU Manager - Dispose');
    allure.severity('critical');

    await createMasterdataAndScanByHUQRCode({ page });
    await HUManagerScreen.dispose();
});

// noinspection JSUnusedLocalSymbols
test('Move HU using locator code', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0370: Intralogistic (HUs)');
    allure.tag('F5120');
    allure.story('HU Manager - Move');
    allure.severity('critical');

    const masterdata = await createMasterdataAndScanByHUQRCode({ page });

    await HUManagerScreen.expectValue({ name: 'locator-value', expectedValue: masterdata.warehouses.wh1.locatorCode });
    await HUManagerScreen.move({ qrCode: masterdata.warehouses.wh2.locatorCode });
    await HUManagerScreen.waitForScreen();
    await HUManagerScreen.scanHUQRCode({ huQRCode: masterdata.handlingUnits.HU1.qrCode });
    await HUManagerScreen.expectValue({ name: 'locator-value', expectedValue: masterdata.warehouses.wh2.locatorCode });
});

// noinspection JSUnusedLocalSymbols
test('Change Qty', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0370: Intralogistic (HUs)');
    allure.tag('F5120');
    allure.story('HU Manager - Change Quantity');
    allure.severity('critical');

    const masterdata = await createMasterdataAndScanByHUQRCode({ page });

    await HUManagerScreen.changeQty({ expectQtyEntered: '80', qtyEntered: '100', description: 'test' });
    await HUManagerScreen.waitForScreen();
    await HUManagerScreen.expectVisible();
    await HUManagerScreen.scanHUQRCode({ huQRCode: masterdata.handlingUnits.HU1.qrCode });
    await HUManagerScreen.expectValue({ name: 'qty-value', expectedValue: '100 PCE' });
});

// noinspection JSUnusedLocalSymbols
test('Change Qty - entering the unchanged qty still creates a completed inventory', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0370: Intralogistic (HUs)');
    allure.tag('F5120');
    allure.story('HU Manager - Change Quantity');
    allure.severity('critical');

    const masterdata = await createMasterdataAndScanByHUQRCode({ page });

    // The qty field is pre-filled with the current HU qty (80) but only becomes valid once the operator enters a qty: enter the same one.
    await HUManagerScreen.changeQty({ expectQtyEntered: '80', qtyEntered: '80', description: 'same qty' });
    await HUManagerScreen.waitForScreen();
    await HUManagerScreen.expectVisible();
    await HUManagerScreen.scanHUQRCode({ huQRCode: masterdata.handlingUnits.HU1.qrCode });
    await HUManagerScreen.expectValue({ name: 'qty-value', expectedValue: '80 PCE' });

    // The masterdata harness stocks every fresh HU with its own inventory, so scope to this change's description.
    await Backend.expect({
        inventories: {
            [masterdata.handlingUnits.HU1.qrCode]: {
                isExists: true,
                description: 'same qty',
                count: 1,
                docStatus: 'CO',
                qtyBook: 80,
                qtyCount: 80,
            },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('Change Qty - double tap on OK books the counted qty only once', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0370: Intralogistic (HUs)');
    allure.tag('F5120');
    allure.story('HU Manager - Change Quantity');
    allure.severity('critical');

    const masterdata = await createMasterdataAndScanByHUQRCode({ page });
    const huQRCode = masterdata.handlingUnits.HU1.qrCode;

    await HUManagerScreen.changeQty({ expectQtyEntered: '80', qtyEntered: '70', description: 'double tap', doubleTapOK: true });
    await HUManagerScreen.waitForScreen();
    await HUManagerScreen.scanHUQRCode({ huQRCode });
    await HUManagerScreen.expectValue({ name: 'qty-value', expectedValue: '70 PCE' });

    await Backend.expect({
        inventories: {
            [huQRCode]: { isExists: true, description: 'double tap', count: 1, docStatus: 'CO', qtyBook: 80, qtyCount: 70 },
        },
    });
});

// noinspection JSUnusedLocalSymbols
test('Change Qty - entering qty 0 is refused and the HU keeps its qty', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0370: Intralogistic (HUs)');
    allure.tag('F5120');
    allure.story('HU Manager - Change Quantity');
    allure.severity('critical');

    const masterdata = await createMasterdataAndScanByHUQRCode({ page });
    const huQRCode = masterdata.handlingUnits.HU1.qrCode;

    // Qty 0 is refused: message under the field, OK disabled, so nothing can be sent
    await HUManagerScreen.openChangeQtyDialog();
    await ChangeHUQtyDialog.type({ field: 'description', value: 'zero qty' });
    await ChangeHUQtyDialog.enterQty('0');
    await ChangeHUQtyDialog.expectQtyValidationError('Qty must be positive');
    await ChangeHUQtyDialog.expectOKDisabled();
    await ChangeHUQtyDialog.clickCancel();

    // After leaving the dialog the HU still has its qty (checked in the backend, not only on screen) and no inventory was created
    await HUManagerScreen.expectValue({ name: 'qty-value', expectedValue: '80 PCE' });
    await Backend.expect({
        hus: { [huQRCode]: { huStatus: 'A', storages: { P1: '80 PCE' } } },
        inventories: { [huQRCode]: { isExists: false, description: 'zero qty' } },
    });

    // Correcting 0 to a valid qty in the same dialog enables OK again, and the qty is booked
    await HUManagerScreen.openChangeQtyDialog();
    await ChangeHUQtyDialog.enterQty('0');
    await ChangeHUQtyDialog.expectOKDisabled();
    await ChangeHUQtyDialog.enterQty('70');
    await ChangeHUQtyDialog.expectNoQtyValidationError();
    await ChangeHUQtyDialog.expectOKEnabled();
    await ChangeHUQtyDialog.clickOK();
    await HUManagerScreen.waitForScreen();
    await HUManagerScreen.scanHUQRCode({ huQRCode });
    await HUManagerScreen.expectValue({ name: 'qty-value', expectedValue: '70 PCE' });
    await Backend.expect({ hus: { [huQRCode]: { storages: { P1: '70 PCE' } } } });
});

// noinspection JSUnusedLocalSymbols
test('Change Clearance Status', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0370: Intralogistic (HUs)');
    allure.tag('F5120');
    allure.story('HU Manager - Clearance Status');
    allure.severity('normal');

    await createMasterdataAndScanByHUQRCode({ page });

    await HUManagerScreen.expectValueMissing({ name: 'clearanceStatus-value' });
    await HUManagerScreen.expectValueMissing({ name: 'clearanceNote-value' });
    await HUManagerScreen.changeClearanceStatus({ status: CLEARANCE_STATUS_Quarantined, note: 'my status note' });
    await HUManagerScreen.expectValue({ name: 'clearanceStatus-value', expectedInternalValue: CLEARANCE_STATUS_Quarantined });
    await HUManagerScreen.expectValue({ name: 'clearanceNote-value', expectedValue: 'my status note' });
});

// TODO case was broken long time ago - scanning an non existing HU does not work
/*
test('Change Locator of a generated HU QR Code', async ({ page }) => {
    const masterdata = await createMasterdata();

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('huManager');
    await HUManagerScreen.waitForScreen();
    await HUManagerScreen.scanHUQRCode({ huQRCode: masterdata.generatedHUQRCodes.g1.qrCode });

});
 */

// noinspection JSUnusedLocalSymbols
test('Bulk actions - Move', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0370: Intralogistic (HUs)');
    allure.tag('F5120');
    allure.story('HU Manager - Bulk Actions');
    allure.severity('normal');

    const masterdata = await createMasterdataAndScanByHUQRCode({ page });

    await HUManagerScreen.expectValue({ name: 'locator-value', expectedValue: masterdata.warehouses.wh1.locatorCode });
    await HUManagerScreen.bulkActions({ targetLocator: masterdata.warehouses.wh2.locatorQRCode });

    await ApplicationsListScreen.startApplication('huManager');
    await HUManagerScreen.scanHUQRCode({ huQRCode: masterdata.handlingUnits.HU1.qrCode });
    await HUManagerScreen.expectValue({ name: 'locator-value', expectedValue: masterdata.warehouses.wh2.locatorCode });
});

