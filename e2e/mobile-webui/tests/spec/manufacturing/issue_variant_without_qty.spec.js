import { Backend } from '../../utils/screens/Backend';
import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { expect } from '@playwright/test';
import { expectErrorToast } from '../../utils/common';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { ManufacturingJobsListScreen } from '../../utils/screens/manufacturing/ManufacturingJobsListScreen';
import { ManufacturingJobScreen } from '../../utils/screens/manufacturing/ManufacturingJobScreen';
import { RawMaterialIssueLineScreen } from '../../utils/screens/manufacturing/issue/RawMaterialIssueLineScreen';
import { RawMaterialIssueLineScanScreen } from '../../utils/screens/manufacturing/issue/RawMaterialIssueLineScanScreen';

// A Variant line of the recipe replaces its main line (the Component with the same variant group) and usually has no
// quantity of its own. Both lines share the quantity of the main line: what is issued on one of them is no longer needed on
// the other one.

const MAIN_LINE = 1;
const VARIANT_LINE = 2;

const setAllureMetadata = ({ severity }) => {
    allure.epic('E0160: Manufacturing Execution');
    allure.tag('F8030: MobileUI Manufacturing');
    allure.tag('F8030');
    allure.story('Issue a variant whose recipe line has no quantity');
    allure.severity(severity);
};

const createMasterdata = async ({ isAllowIssuingAnyHU, mainProduct, mainBOMLine, variantProduct, variantBOMLine, qtyRequiredKg, handlingUnits }) => {
    return await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US' } },
            mobileConfig: { manufacturing: { isScanResourceRequired: false, isAllowIssuingAnyHU } },
            // the jobs list is capped by the launchers limit and sorted by DocumentNo; the orders of the sibling specs that
            // share the one E2E DB would crowd this spec's order out of the list
            sysconfigs: { 'WorkflowRestAPIService.LaunchersLimit': '10000' },
            warehouses: { wh: {} },
            products: {
                MAIN: mainProduct,
                VARIANT: variantProduct,
                FG: {
                    bom: {
                        lines: [
                            { product: 'MAIN', qty: qtyRequiredKg, uom: 'KGM', componentType: 'Component', variantGroup: '01', ...mainBOMLine },
                            { product: 'VARIANT', qty: 0, uom: 'KGM', componentType: 'Variant', variantGroup: '01', ...variantBOMLine },
                        ],
                    },
                },
            },
            packingInstructions: {
                PI: { lu: 'LU', qtyTUsPerLU: 20, tu: 'TU', product: 'FG', qtyCUsPerTU: 4 },
            },
            handlingUnits,
            manufacturingOrders: {
                PP1: { warehouse: 'wh', product: 'FG', qty: 1, datePromised: '2025-03-01T00:00:00.000+02:00' },
            },
        },
    });
};

const startJob = async (masterdata) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();
    await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
};

const expectScanRefused = async ({ index, qrCode, expectedMessage }) => await test.step(`Scan for line ${index} is refused: ${expectedMessage}`, async () => {
    await ManufacturingJobScreen.clickIssueButton({ index });
    await RawMaterialIssueLineScreen.openScanScreen();
    await expectErrorToast(expectedMessage, async () => {
        await RawMaterialIssueLineScanScreen.typeQRCode(qrCode);
    }, ({ textContent }) => {
        expect(textContent).toContain(expectedMessage);
    });
    await RawMaterialIssueLineScanScreen.expectVisible();
});

// stocked in pieces, weighed in kg; nominal 6 kg per piece
const WHEEL = { uomConversions: [{ from: 'PCE', to: 'KGM', multiplyRate: 6, isCatchUOMForProduct: true }] };

test.describe('Issue on a Variant line without quantity', () => {
    // noinspection JSUnusedLocalSymbols
    test('Any HU allowed, wheels in pieces: the variant takes over what the main line still needs, then is refused', async ({ page }) => {
        setAllureMetadata({ severity: 'critical' });

        const masterdata = await createMasterdata({
            isAllowIssuingAnyHU: true,
            mainProduct: WHEEL,
            variantProduct: WHEEL,
            qtyRequiredKg: 19.2,
            handlingUnits: {
                MAIN_WHEEL: { product: 'MAIN', warehouse: 'wh', qty: 1, weightNet: 6.42 },
                VARIANT_WHEEL: { product: 'VARIANT', warehouse: 'wh', qty: 1, weightNet: 5.88 },
                VARIANT_STACK: { product: 'VARIANT', warehouse: 'wh', qty: 5, weightNet: 30 },
            },
        });
        await startJob(masterdata);

        await test.step('Issue one wheel of the main product: 13.2 kg are left', async () => {
            await ManufacturingJobScreen.issueRawProduct({ index: MAIN_LINE, qrCode: masterdata.handlingUnits.MAIN_WHEEL.qrCode, expectQtyEntered: '1' });
            await ManufacturingJobScreen.expectIssueButton({ index: MAIN_LINE, qtyToIssue: '19.2 kg', qtyIssued: '6 kg' });
            await ManufacturingJobScreen.expectIssueButton({ index: VARIANT_LINE, qtyToIssue: '13.2 kg', qtyIssued: '0 kg' });
        });
        await test.step('Issue one whole wheel of the variant: 7.2 kg are left', async () => {
            await ManufacturingJobScreen.clickIssueButton({ index: VARIANT_LINE });
            await RawMaterialIssueLineScreen.scanQRCode({
                qrCode: masterdata.handlingUnits.VARIANT_WHEEL.qrCode,
                expectQtyTarget: '13.2 kg',
                expectQtyRemaining: '13.2 kg',
                expectQtyEntered: '1',
            });
            await RawMaterialIssueLineScreen.goBack();
            await ManufacturingJobScreen.expectIssueButton({ index: MAIN_LINE, qtyToIssue: '13.2 kg', qtyIssued: '6 kg' });
            await ManufacturingJobScreen.expectIssueButton({ index: VARIANT_LINE, qtyToIssue: '13.2 kg', qtyIssued: '6 kg' });
            await Backend.expect({
                title: 'the wheel is used up and kept its real weight',
                hus: { VARIANT_WHEEL: { huStatus: 'D', attributes: { WeightNet: '5.880' } } },
            });
        });
        await test.step('A stack of 5 wheels: only 2 are suggested (7.2 kg rounded up to whole wheels)', async () => {
            await ManufacturingJobScreen.clickIssueButton({ index: VARIANT_LINE });
            await RawMaterialIssueLineScreen.scanQRCode({
                qrCode: masterdata.handlingUnits.VARIANT_STACK.qrCode,
                expectQtyTarget: '13.2 kg',
                expectQtyRemaining: '7.2 kg',
                expectQtyEntered: '2',
            });
            await RawMaterialIssueLineScreen.goBack();
            await ManufacturingJobScreen.expectIssueButton({ index: MAIN_LINE, qtyToIssue: '6 kg', qtyIssued: '6 kg' });
            await ManufacturingJobScreen.expectIssueButton({ index: VARIANT_LINE, qtyToIssue: '13.2 kg', qtyIssued: '18 kg' });
            await Backend.expect({
                title: '3 of the 5 wheels stay on stock',
                hus: { VARIANT_STACK: { huStatus: 'A', storages: { VARIANT: '3 PCE' } } },
            });
        });
        await test.step('24 kg of 19.2 kg are issued: the next scan is refused and says why', async () => {
            await expectScanRefused({ index: VARIANT_LINE, qrCode: masterdata.handlingUnits.VARIANT_STACK.qrCode, expectedMessage: 'Nothing left to issue' });
        });
    });

    // noinspection JSUnusedLocalSymbols
    test('Any HU allowed, the variant is issued first: the main line only takes the rest, then is refused', async ({ page }) => {
        setAllureMetadata({ severity: 'critical' });

        const masterdata = await createMasterdata({
            isAllowIssuingAnyHU: true,
            mainProduct: WHEEL,
            variantProduct: WHEEL,
            qtyRequiredKg: 19.2,
            handlingUnits: {
                MAIN_STACK: { product: 'MAIN', warehouse: 'wh', qty: 5, weightNet: 30 },
                VARIANT_STACK: { product: 'VARIANT', warehouse: 'wh', qty: 3, weightNet: 18 },
            },
        });
        await startJob(masterdata);

        await test.step('Issue 3 wheels of the variant: 1.2 kg are left for the main line', async () => {
            await ManufacturingJobScreen.issueRawProduct({ index: VARIANT_LINE, qrCode: masterdata.handlingUnits.VARIANT_STACK.qrCode, expectQtyEntered: '3' });
            await ManufacturingJobScreen.expectIssueButton({ index: MAIN_LINE, qtyToIssue: '1.2 kg', qtyIssued: '0 kg' });
            await ManufacturingJobScreen.expectIssueButton({ index: VARIANT_LINE, qtyToIssue: '19.2 kg', qtyIssued: '18 kg' });
        });
        await test.step('Scan 5 wheels of the main product: only 1 is suggested', async () => {
            await ManufacturingJobScreen.issueRawProduct({ index: MAIN_LINE, qrCode: masterdata.handlingUnits.MAIN_STACK.qrCode, expectQtyEntered: '1' });
            await ManufacturingJobScreen.expectIssueButton({ index: MAIN_LINE, qtyIssued: '6 kg' });
            await Backend.expect({
                title: '4 of the 5 wheels stay on stock',
                hus: { MAIN_STACK: { huStatus: 'A', storages: { MAIN: '4 PCE' } } },
            });
        });
        await test.step('The next scan of the main product is refused and says why', async () => {
            await expectScanRefused({ index: MAIN_LINE, qrCode: masterdata.handlingUnits.MAIN_STACK.qrCode, expectedMessage: 'Nothing left to issue' });
        });
    });

    // The tolerance is a percentage of the line's own quantity, which is 0: the booking would refuse every quantity.
    // noinspection JSUnusedLocalSymbols
    test('Any HU allowed, variant line with an issuing tolerance: refused at the scan, not after the quantity was entered', async ({ page }) => {
        setAllureMetadata({ severity: 'normal' });

        const masterdata = await createMasterdata({
            isAllowIssuingAnyHU: true,
            mainProduct: { uom: 'KGM' },
            variantProduct: { uom: 'KGM' },
            variantBOMLine: { issuingTolerancePerc: 5 },
            qtyRequiredKg: 10,
            handlingUnits: {
                VARIANT_HU: { product: 'VARIANT', warehouse: 'wh', qty: 8 },
            },
        });
        await startJob(masterdata);

        await expectScanRefused({ index: VARIANT_LINE, qrCode: masterdata.handlingUnits.VARIANT_HU.qrCode, expectedMessage: 'Cannot issue more than' });
    });

    // noinspection JSUnusedLocalSymbols
    test('Any HU allowed, stocked in kg: the suggested quantity is what the main line still needs', async ({ page }) => {
        setAllureMetadata({ severity: 'normal' });

        const masterdata = await createMasterdata({
            isAllowIssuingAnyHU: true,
            mainProduct: { uom: 'KGM' },
            variantProduct: { uom: 'KGM' },
            qtyRequiredKg: 10,
            handlingUnits: {
                MAIN_HU: { product: 'MAIN', warehouse: 'wh', qty: 4 },
                VARIANT_HU: { product: 'VARIANT', warehouse: 'wh', qty: 8 },
            },
        });
        await startJob(masterdata);

        await ManufacturingJobScreen.issueRawProduct({ index: MAIN_LINE, qrCode: masterdata.handlingUnits.MAIN_HU.qrCode, expectQtyEntered: '4' });
        await ManufacturingJobScreen.issueRawProduct({ index: VARIANT_LINE, qrCode: masterdata.handlingUnits.VARIANT_HU.qrCode, expectQtyEntered: '6' });
        await ManufacturingJobScreen.expectIssueButton({ index: VARIANT_LINE, qtyIssued: '6 kg' });
    });

    // noinspection JSUnusedLocalSymbols
    test('Any HU allowed, the main line is issued within its tolerance: the variant line is completed too, but may still take the rest', async ({ page }) => {
        setAllureMetadata({ severity: 'normal' });

        const masterdata = await createMasterdata({
            isAllowIssuingAnyHU: true,
            mainProduct: { uom: 'KGM' },
            mainBOMLine: { issuingTolerancePerc: 5 },
            variantProduct: { uom: 'KGM' },
            qtyRequiredKg: 10,
            handlingUnits: {
                MAIN_HU: { product: 'MAIN', warehouse: 'wh', qty: 9.6 },
                VARIANT_HU: { product: 'VARIANT', warehouse: 'wh', qty: 8 },
            },
        });
        await startJob(masterdata);

        await ManufacturingJobScreen.issueRawProduct({ index: MAIN_LINE, qrCode: masterdata.handlingUnits.MAIN_HU.qrCode, expectQtyEntered: '9.6' });
        await ManufacturingJobScreen.expectIssueButton({ index: MAIN_LINE, qtyIssued: '9.6 kg', indicatorColor: 'green' });
        // 0.4 kg: less than 1 kg is displayed in g
        await ManufacturingJobScreen.expectIssueButton({ index: VARIANT_LINE, qtyToIssue: '400 g', qtyIssued: '0 kg', indicatorColor: 'green' });

        await ManufacturingJobScreen.issueRawProduct({ index: VARIANT_LINE, qrCode: masterdata.handlingUnits.VARIANT_HU.qrCode, expectQtyEntered: '0.4' });
        await ManufacturingJobScreen.expectIssueButton({ index: VARIANT_LINE, qtyIssued: '400 g', indicatorColor: 'green' });
    });

    // noinspection JSUnusedLocalSymbols
    test('Only planned HUs allowed, variant line with an issuing tolerance: refused before the quantity dialog opens', async ({ page }) => {
        setAllureMetadata({ severity: 'normal' });

        const masterdata = await createMasterdata({
            isAllowIssuingAnyHU: false,
            mainProduct: WHEEL,
            variantProduct: WHEEL,
            variantBOMLine: { issuingTolerancePerc: 5 },
            qtyRequiredKg: 12,
            handlingUnits: {
                MAIN_STACK: { product: 'MAIN', warehouse: 'wh', qty: 2, weightNet: 12 },
                VARIANT_WHEEL: { product: 'VARIANT', warehouse: 'wh', qty: 1, weightNet: 5.88 },
            },
        });
        await startJob(masterdata);

        await expectScanRefused({
            index: VARIANT_LINE,
            qrCode: masterdata.handlingUnits.VARIANT_WHEEL.qrCode,
            expectedMessage: 'The issuing tolerance of this line does not allow any quantity',
        });
    });

    // The plan made at the job start offers the variant's HUs as alternatives without a suggested quantity, in the unit of the HU:
    // the operator types the number of wheels.
    // noinspection JSUnusedLocalSymbols
    test('Only planned HUs allowed: a wheel of the variant is issued as 1 piece, the main line only takes the rest', async ({ page }) => {
        setAllureMetadata({ severity: 'normal' });

        const masterdata = await createMasterdata({
            isAllowIssuingAnyHU: false,
            mainProduct: WHEEL,
            variantProduct: WHEEL,
            qtyRequiredKg: 12,
            handlingUnits: {
                // the job start needs enough of the main product on stock for the whole order
                MAIN_STACK: { product: 'MAIN', warehouse: 'wh', qty: 2, weightNet: 12 },
                VARIANT_WHEEL_1: { product: 'VARIANT', warehouse: 'wh', qty: 1, weightNet: 5.88 },
                VARIANT_WHEEL_2: { product: 'VARIANT', warehouse: 'wh', qty: 1, weightNet: 6.42 },
            },
        });
        await startJob(masterdata);

        await test.step('Issue one wheel of the variant: 6 kg are left for the main line', async () => {
            await ManufacturingJobScreen.clickIssueButton({ index: VARIANT_LINE });
            await RawMaterialIssueLineScreen.scanQRCode({ qrCode: masterdata.handlingUnits.VARIANT_WHEEL_1.qrCode, expectQtyRemaining: '12 kg', qtyEntered: '1' });
            await RawMaterialIssueLineScreen.goBack();
            await ManufacturingJobScreen.expectIssueButton({ index: VARIANT_LINE, qtyToIssue: '12 kg', qtyIssued: '6 kg' });
            await ManufacturingJobScreen.expectIssueButton({ index: MAIN_LINE, qtyToIssue: '6 kg', qtyIssued: '0 kg' });
            await Backend.expect({
                title: 'the whole wheel is used up and kept its real weight',
                hus: { VARIANT_WHEEL_1: { huStatus: 'D', attributes: { WeightNet: '5.880' } } },
            });
        });
        await test.step('The planned stack of 2 wheels of the main product: only 1 is suggested', async () => {
            await ManufacturingJobScreen.issueRawProduct({ index: MAIN_LINE, qrCode: masterdata.handlingUnits.MAIN_STACK.qrCode, expectQtyEntered: '1' });
            await ManufacturingJobScreen.expectIssueButton({ index: MAIN_LINE, qtyToIssue: '6 kg', qtyIssued: '6 kg' });
            await Backend.expect({
                title: '1 of the 2 wheels stays on stock',
                hus: { MAIN_STACK: { huStatus: 'A', storages: { MAIN: '1 PCE' } } },
            });
        });
        await test.step('The 12 kg are issued: the other planned wheel of the variant is refused', async () => {
            await expectScanRefused({ index: VARIANT_LINE, qrCode: masterdata.handlingUnits.VARIANT_WHEEL_2.qrCode, expectedMessage: 'Nothing left to issue' });
        });
    });
});
