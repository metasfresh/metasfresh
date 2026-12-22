import { allure } from 'allure-playwright';
import { Backend } from '../../utils/screens/Backend';
import { test } from '../../../playwright.config';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { ManufacturingJobsListScreen } from '../../utils/screens/manufacturing/ManufacturingJobsListScreen';
import { ManufacturingJobScreen } from '../../utils/screens/manufacturing/ManufacturingJobScreen';
import { RawMaterialIssueLineScreen } from '../../utils/screens/manufacturing/issue/RawMaterialIssueLineScreen';
import { RawMaterialIssueLineScanScreen } from '../../utils/screens/manufacturing/issue/RawMaterialIssueLineScanScreen';
import { GetQuantityDialog } from '../../utils/screens/picking/GetQuantityDialog';
import { YesNoDialog } from '../../utils/dialogs/YesNoDialog';

// An issue step whose HU is used up (and so destroyed) keeps showing the number of the label the operator scanned:
// right after the issue and also when the job is opened again.

const EMPTIED_REASON = 'E';

// HU is created first and holds less than the order needs, so it is planned first, with its whole content.
// HU_OTHER covers the rest and is not issued.
const createMasterdata = async ({ orderQty, packingInstructions, hu }) => {
    return await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US' } },
            mobileConfig: {
                manufacturing: { isAllowEmptyingHUs: true, isConfirmEmptyingHU: true, isAllowIssuingAnyHU: false },
            },
            uoms: { KGM: { precision: 5 } },
            warehouses: { wh: {} },
            products: {
                COMP: { uom: 'KGM' },
                BOM: { bom: { lines: [{ product: 'COMP', qty: orderQty, uom: 'KGM' }] } },
            },
            packingInstructions,
            handlingUnits: {
                HU: { product: 'COMP', warehouse: 'wh', ...hu },
                HU_OTHER: { product: 'COMP', warehouse: 'wh', qty: 10 },
            },
            manufacturingOrders: {
                PP1: { warehouse: 'wh', product: 'BOM', qty: 1, datePromised: '2026-03-30T00:00:00.000+02:00' },
            },
        },
    });
};

const openIssueLine = async (masterdata) => {
    await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
    await ManufacturingJobScreen.clickIssueButton({ index: 1 });
};

const loginAndOpenIssueLine = async (masterdata) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();
    await openIssueLine(masterdata);
};

const scanHU = async (masterdata, { expectQtyEntered }) => {
    await RawMaterialIssueLineScreen.openScanScreen();
    await RawMaterialIssueLineScanScreen.typeQRCode(masterdata.handlingUnits.HU.qrCode);
    await GetQuantityDialog.waitForDialog();
    await GetQuantityDialog.expectQtyEntered(expectQtyEntered);
};

const expectHUStepNowAndAfterReopeningTheJob = async (masterdata, { qtyIssued }) => {
    const { qrCode } = masterdata.handlingUnits.HU;

    await RawMaterialIssueLineScreen.waitForScreen();
    await RawMaterialIssueLineScreen.expectStepForHU({ huQRCode: qrCode, qtyIssued });
    await Backend.expect({ hus: { [qrCode]: { huStatus: 'D' } } });

    await RawMaterialIssueLineScreen.goBack();
    await ManufacturingJobScreen.goBack();
    await openIssueLine(masterdata);
    await RawMaterialIssueLineScreen.expectStepForHU({ huQRCode: qrCode, qtyIssued });
};

const reportAs = (story) => {
    allure.epic('E0160: Manufacturing Execution');
    allure.tag('F8030: MobileUI Manufacturing');
    allure.tag('F8030');
    allure.story(story);
    allure.severity('normal');
};

// noinspection JSUnusedLocalSymbols
test('An HU declared empty keeps its number on the issue step', async ({ page }) => {
    reportAs('An HU declared empty keeps its number on the issue step');
    const masterdata = await createMasterdata({ orderQty: 5, hu: { qty: 4 } });
    await loginAndOpenIssueLine(masterdata);

    await scanHU(masterdata, { expectQtyEntered: '4' });
    await GetQuantityDialog.typeQtyEntered('3.5');
    await GetQuantityDialog.clickQtyNotFoundReason({ reason: EMPTIED_REASON });
    await GetQuantityDialog.clickDone();
    await YesNoDialog.waitForDialog();
    await YesNoDialog.expectPromptContains('remaining 500 g');
    await YesNoDialog.clickYesButton();

    await expectHUStepNowAndAfterReopeningTheJob(masterdata, { qtyIssued: '3.5 kg' });
});

// noinspection JSUnusedLocalSymbols
test('An HU issued completely keeps its number on the issue step', async ({ page }) => {
    reportAs('An HU issued completely keeps its number on the issue step');
    const masterdata = await createMasterdata({ orderQty: 5, hu: { qty: 4 } });
    await loginAndOpenIssueLine(masterdata);

    await scanHU(masterdata, { expectQtyEntered: '4' });
    await GetQuantityDialog.clickDone();

    await expectHUStepNowAndAfterReopeningTheJob(masterdata, { qtyIssued: '4 kg' });
});

// noinspection JSUnusedLocalSymbols
test('A pallet issued completely keeps its number on the issue step', async ({ page }) => {
    reportAs('A pallet issued completely keeps its number on the issue step');
    // the 2 full TUs on the pallet are one aggregate HU, which has its own (alternative) step on the line
    const masterdata = await createMasterdata({
        orderQty: 12,
        packingInstructions: {
            PALLET_PI: { lu: 'PALLET_LU', qtyTUsPerLU: 2, tu: 'PALLET_TU', product: 'COMP', qtyCUsPerTU: 5 },
        },
        hu: { packingInstructions: 'PALLET_PI', qty: 10 },
    });
    await loginAndOpenIssueLine(masterdata);

    await scanHU(masterdata, { expectQtyEntered: '10' });
    await GetQuantityDialog.clickDone();

    await expectHUStepNowAndAfterReopeningTheJob(masterdata, { qtyIssued: '10 kg' });
});
