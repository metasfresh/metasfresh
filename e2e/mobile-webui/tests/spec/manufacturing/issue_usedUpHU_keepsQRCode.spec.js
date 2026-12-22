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

const createMasterdata = async ({ orderQty, packingInstructions, handlingUnits }) => {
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
            handlingUnits,
            manufacturingOrders: {
                PP1: { warehouse: 'wh', product: 'BOM', qty: 1, datePromised: '2026-03-30T00:00:00.000+02:00' },
            },
        },
    });
};

const createMasterdataWithTwoHUs = async () => await createMasterdata({
    orderQty: 5,
    handlingUnits: {
        // created first -> planned first, with its whole content
        HU: { product: 'COMP', warehouse: 'wh', qty: 4 },
        // covers the rest of the demand, not issued
        HU_OTHER: { product: 'COMP', warehouse: 'wh', qty: 10 },
    },
});

const createMasterdataWithPallet = async () => await createMasterdata({
    orderQty: 10,
    packingInstructions: {
        PALLET_PI: { lu: 'PALLET_LU', qtyTUsPerLU: 2, tu: 'PALLET_TU', product: 'COMP', qtyCUsPerTU: 5 },
    },
    handlingUnits: {
        HU: { product: 'COMP', warehouse: 'wh', packingInstructions: 'PALLET_PI', qty: 10 },
    },
});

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
    const expectHUStep = async () => {
        await RawMaterialIssueLineScreen.expectStepsCount({ count: 2 });
        await RawMaterialIssueLineScreen.expectStepForHU({ huQRCode: qrCode, qtyIssued });
    };

    await RawMaterialIssueLineScreen.waitForScreen();
    await expectHUStep();
    await Backend.expect({ hus: { [qrCode]: { huStatus: 'D' } } });

    await RawMaterialIssueLineScreen.goBack();
    await ManufacturingJobScreen.goBack();
    await openIssueLine(masterdata);
    await expectHUStep();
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
    const masterdata = await createMasterdataWithTwoHUs();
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
    const masterdata = await createMasterdataWithTwoHUs();
    await loginAndOpenIssueLine(masterdata);

    await scanHU(masterdata, { expectQtyEntered: '4' });
    await GetQuantityDialog.clickDone();

    await expectHUStepNowAndAfterReopeningTheJob(masterdata, { qtyIssued: '4 kg' });
});

// noinspection JSUnusedLocalSymbols
test('A pallet issued completely keeps its number on the issue step', async ({ page }) => {
    reportAs('A pallet issued completely keeps its number on the issue step');
    // the second step is the alternative step of the TUs on the pallet: both full TUs are one aggregate HU
    const masterdata = await createMasterdataWithPallet();
    await loginAndOpenIssueLine(masterdata);

    await scanHU(masterdata, { expectQtyEntered: '10' });
    await GetQuantityDialog.clickDone();

    await expectHUStepNowAndAfterReopeningTheJob(masterdata, { qtyIssued: '10 kg' });
});
