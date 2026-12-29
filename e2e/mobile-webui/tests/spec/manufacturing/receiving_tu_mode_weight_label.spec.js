import { Backend } from '../../utils/screens/Backend';
import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { ManufacturingJobsListScreen } from '../../utils/screens/manufacturing/ManufacturingJobsListScreen';
import { ManufacturingJobScreen } from '../../utils/screens/manufacturing/ManufacturingJobScreen';
import { MaterialReceiptLineScreen } from '../../utils/screens/manufacturing/receipt/MaterialReceiptLineScreen';
import { GetQuantityDialog } from '../../utils/screens/picking/GetQuantityDialog';

// Scanning weight labels on a catch-weight product whose receipt line counts TUs (scan not mandatory, weight
// captured at receipt): each scanned label is one piece with its own weight, lot and best-before date. The pieces
// fill the current TU up to its packing (2 pieces), then a new TU starts. A typed quantity still counts TUs.
const L_M_CODE = 'LMQ#1#0.101#08.11.2025#500';
const L_M_CODE_2 = 'LMQ#1#0.093#15.11.2025#501';
const L_M_CODE_3 = 'LMQ#1#0.097#22.11.2025#502';
const BEST_BEFORE_DAYS = 70;

const LOT_NO = 'Lot-Nummer';
const BEST_BEFORE_DATE = 'HU_BestBeforeDate';
// the default pair (the editable-attribute list is global, so other specs rely on it)
const DEFAULT_EDITABLE_ATTRIBUTES = [LOT_NO, BEST_BEFORE_DATE];
const createMasterdata = async () => {
    return await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US' } },
            productCategories: { 'mfgCat': { attributeSetName: 'mfgAttrSet' } },
            attributes: {
                'lotNumberAttr': { value: LOT_NO, attributeSetNames: ['mfgAttrSet'] },
                'bestBeforeDateAttr': { value: BEST_BEFORE_DATE, attributeSetNames: ['mfgAttrSet'] },
            },
            mobileConfig: {
                manufacturing: {
                    isFinishedGoodsCatchWeightScanRequired: false,
                    receiveUnitType: 'TU',
                    editableAttributes: DEFAULT_EDITABLE_ATTRIBUTES,
                },
            },
            warehouses: { 'wh': {} },
            products: {
                'COMP1': { productCategory: 'mfgCat' },
                'BOM': {
                    productCategory: 'mfgCat',
                    uomConversions: [{ from: 'PCE', to: 'KGM', multiplyRate: 0.10, isCatchUOMForProduct: true }],
                    bestBeforeDays: BEST_BEFORE_DAYS,
                    bom: { lines: [{ product: 'COMP1', qty: 1 }] },
                },
            },
            packingInstructions: {
                'BOM_PI': { lu: 'LU', qtyTUsPerLU: 20, tu: 'TU', product: 'BOM', qtyCUsPerTU: 4 },
                // one piece per TU: every receipt of one piece fills one TU
                'BOM_PI_1PCE': { lu: 'LU1', qtyTUsPerLU: 20, tu: 'TU1', product: 'BOM', qtyCUsPerTU: 1 },
                // two pieces per TU: the third receipt in TU mode needs a second TU
                'BOM_PI_2PCE': { lu: 'LU2', qtyTUsPerLU: 20, tu: 'TU2', product: 'BOM', qtyCUsPerTU: 2 },
            },
            handlingUnits: {
                'HU_COMP1': { product: 'COMP1', warehouse: 'wh', qty: 1000 },
            },
            manufacturingOrders: {
                'PP1': {
                    warehouse: 'wh',
                    product: 'BOM',
                    qty: 100,
                    piItemProduct: 'TU2',
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                },
            },
        },
    });
};

const startJob = async (masterdata) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();
    return await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
};

// noinspection JSUnusedLocalSymbols
test('Scanned pieces fill the TU, one per label', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('A scanned weight label is one piece, also when the line counts TUs');
    allure.severity('critical');

    const masterdata = await createMasterdata();
    const { jobId } = await startJob(masterdata);
    const newTUTarget = { tuPIItemProductTestId: masterdata.packingInstructions.BOM_PI_2PCE.tuPIItemProductTestId };

    await test.step('Scan 3 labels onto a new TU', async () => {
        await ManufacturingJobScreen.clickReceiveButton({ index: 1 });
        await MaterialReceiptLineScreen.selectNewTUTarget(newTUTarget);
        await MaterialReceiptLineScreen.clickReceiveQtyButton();
        for (const qrCode of [L_M_CODE, L_M_CODE_2, L_M_CODE_3]) {
            await GetQuantityDialog.scanCatchWeightQRCodeAndWaitForReceipt({ qrCode });
        }
        await GetQuantityDialog.clickCloseScanner();

        await Backend.expect({
            title: 'Two pieces in the first TU, the third in a second one',
            manufacturings: {
                [jobId]: {
                    receivedHUs: [
                        { tu: 'tu1', qty: '1 PCE' },
                        { tu: 'tu1', qty: '1 PCE' },
                        { tu: 'tu2', qty: '1 PCE' },
                    ],
                },
            },
            hus: {
                tu1: {
                    storages: { BOM: '2 PCE' },
                    attributes: { 'WeightNet': '0.194' },
                    cus: [
                        { qty: '1 PCE', attributes: { 'WeightNet': '0.101', 'Lot-Nummer': '500', 'HU_BestBeforeDate': '2025-11-08' } },
                        { qty: '1 PCE', attributes: { 'WeightNet': '0.093', 'Lot-Nummer': '501', 'HU_BestBeforeDate': '2025-11-15' } },
                    ],
                },
                tu2: {
                    storages: { BOM: '1 PCE' },
                    attributes: { 'WeightNet': '0.097' },
                    cus: [
                        { qty: '1 PCE', attributes: { 'WeightNet': '0.097', 'Lot-Nummer': '502', 'HU_BestBeforeDate': '2025-11-22' } },
                    ],
                },
            },
        });

        await MaterialReceiptLineScreen.goBack();
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '50 TU', qtyReceived: '2 TU' });
    });

    await test.step('Type 1 TU onto a new TU', async () => {
        await ManufacturingJobScreen.clickReceiveButton({ index: 1 });
        await MaterialReceiptLineScreen.selectNewTUTarget(newTUTarget);
        await MaterialReceiptLineScreen.receiveQty({ switchToManualInput: true, qtyEntered: '1', catchWeight: '0.200' });

        await Backend.expect({
            title: 'A typed quantity counts TUs: 1 TU of 2 pieces',
            manufacturings: {
                [jobId]: {
                    receivedHUs: [
                        { tu: 'tu1', qty: '1 PCE' },
                        { tu: 'tu1', qty: '1 PCE' },
                        { tu: 'tu2', qty: '1 PCE' },
                        { tu: 'tu3', qty: '2 PCE' },
                    ],
                },
            },
            // the typed TU is a new one: the second TU keeps its one piece
            hus: {
                tu2: { storages: { BOM: '1 PCE' } },
                tu3: { storages: { BOM: '2 PCE' }, attributes: { 'WeightNet': '0.200' } },
            },
        });
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive: '50 TU', qtyReceived: '3 TU' });
    });
});

// noinspection JSUnusedLocalSymbols
test('Scanned pieces onto a new pallet', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.feature('F8034: Manufacturing Workflow Activity - Material Receipt');
    allure.tag('F8034');
    allure.story('A scanned weight label is one piece, also when the line counts TUs');
    allure.severity('critical');

    const masterdata = await createMasterdata();
    const { jobId } = await startJob(masterdata);

    await ManufacturingJobScreen.clickReceiveButton({ index: 1 });
    await MaterialReceiptLineScreen.selectNewLUTarget({ luPIItemTestId: masterdata.packingInstructions.BOM_PI_2PCE.luPIItemTestId });
    await MaterialReceiptLineScreen.clickReceiveQtyButton();

    await test.step('Label 1: one piece onto the new pallet, the dialog stays open', async () => {
        await GetQuantityDialog.scanCatchWeightQRCodeAndWaitForReceipt({ qrCode: L_M_CODE });
        await Backend.expect({
            title: 'The first label is one piece',
            manufacturings: {
                [jobId]: {
                    receivedHUs: [{ lu: 'lu1', qty: '1 PCE' }],
                },
            },
        });
        await GetQuantityDialog.waitForDialog();
    });

    await test.step('Labels 2 and 3 onto the same pallet', async () => {
        await GetQuantityDialog.scanCatchWeightQRCodeAndWaitForReceipt({ qrCode: L_M_CODE_2 });
        await GetQuantityDialog.scanCatchWeightQRCodeAndWaitForReceipt({ qrCode: L_M_CODE_3 });
        await GetQuantityDialog.clickCloseScanner();

        await Backend.expect({
            title: 'Three pieces on one pallet, in a TU of 2 and a TU of 1',
            manufacturings: {
                [jobId]: {
                    receivedHUs: [
                        { lu: 'lu1', qty: '1 PCE' },
                        { lu: 'lu1', qty: '1 PCE' },
                        { lu: 'lu1', qty: '1 PCE' },
                    ],
                },
            },
            hus: {
                lu1: {
                    storages: { BOM: '3 PCE' },
                    attributes: { 'WeightNet': '0.291' },
                    tus: [
                        // the new pallet's (empty) aggregate of full TUs: the first piece is a partial TU, so it went into a real TU
                        { isAggregatedTU: true },
                        {
                            storages: { BOM: '2 PCE' },
                            cus: [
                                { qty: '1 PCE', attributes: { 'WeightNet': '0.101', 'Lot-Nummer': '500', 'HU_BestBeforeDate': '2025-11-08' } },
                                { qty: '1 PCE', attributes: { 'WeightNet': '0.093', 'Lot-Nummer': '501', 'HU_BestBeforeDate': '2025-11-15' } },
                            ],
                        },
                        {
                            storages: { BOM: '1 PCE' },
                            cus: [
                                { qty: '1 PCE', attributes: { 'WeightNet': '0.097', 'Lot-Nummer': '502', 'HU_BestBeforeDate': '2025-11-22' } },
                            ],
                        },
                    ],
                },
            },
        });
    });
});
