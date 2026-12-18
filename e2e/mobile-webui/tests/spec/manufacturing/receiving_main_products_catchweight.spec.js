import { Backend } from '../../utils/screens/Backend';
import { test } from '../../../playwright.config';
import { allure } from 'allure-playwright';
import { LoginScreen } from '../../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../../utils/screens/ApplicationsListScreen';
import { ManufacturingJobsListScreen } from '../../utils/screens/manufacturing/ManufacturingJobsListScreen';
import { ManufacturingJobScreen } from '../../utils/screens/manufacturing/ManufacturingJobScreen';
import { MaterialReceiptLineScreen } from '../../utils/screens/manufacturing/receipt/MaterialReceiptLineScreen';

const createMasterdata = async ({ finishedProductUOMConfigs = {} } = {}) => {
    return await Backend.createMasterdata({
        language: "en_US",
        request: {
            login: {
                user: { language: "en_US" },
            },
            mobileConfig: {
                manufacturing: {
                    // finishes without issuing the raw material by hand: «Rohmaterial zuteilen erzwingen» off for this test user
                    isEnforceRawMaterialIssue: false,
                },
            },
            warehouses: {
                "wh": {},
            },
            products: {
                "COMP1": {},
                "COMP2": {},
                "BOM": {
                    uomConversions: [{ from: 'PCE', to: 'KGM', multiplyRate: 0.10, isCatchUOMForProduct: true }],
                    bom: {
                        lines: [
                            { product: 'COMP1', qty: 1 },
                            { product: 'COMP2', qty: 2 },
                        ]
                    },
                    ...finishedProductUOMConfigs,
                },
            },
            packingInstructions: {
                "BOM_PI": { lu: "LU", qtyTUsPerLU: 20, tu: "TU", product: "BOM", qtyCUsPerTU: 4 },
            },
            handlingUnits: {
                "HU_COMP1": { product: 'COMP1', warehouse: 'wh', qty: 1000 },
                "HU_COMP2": { product: 'COMP2', warehouse: 'wh', qty: 1000 },
            },
            manufacturingOrders: {
                "PP1": {
                    warehouse: 'wh',
                    product: 'BOM',
                    qty: 100,
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                },
                "PP2": {
                    warehouse: 'wh',
                    product: 'BOM',
                    qty: 100,
                    datePromised: '2025-03-01T00:00:00.000+02:00',
                }
            },
        }
    });
}

// noinspection JSUnusedLocalSymbols
test('To a new TU, manual input', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.tag('F8030: MobileUI Manufacturing');
        allure.tag('F8030');  // Standalone tag for Tags section;
    allure.story('Receive main products with catch weight');
    allure.severity('normal');

    const masterdata = await createMasterdata();

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();
    const { jobId } = await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });

    await ManufacturingJobScreen.clickReceiveButton({ index: 1 }); // i.e., main product
    await MaterialReceiptLineScreen.selectNewTUTarget({ tuPIItemProductTestId: masterdata.packingInstructions.BOM_PI.tuPIItemProductTestId });
    await MaterialReceiptLineScreen.receiveQty({
        switchToManualInput: true,
        qtyEntered: 9,
        catchWeight: 0.900,
        expectGoBackToJob: true
    });
    await ManufacturingJobScreen.expectReceiveButton({
        index: 1,
        qtyToReceive: '100 Stk',
        qtyReceived: '9 Stk',
        //catchWeight: '900 g', // not displayed, missing feature
    });
    await Backend.expect({
        manufacturings: {
            [jobId]: {
                receivedHUs: [
                    { tu: 'tu1', qty: '4 PCE' },
                    { tu: 'tu2', qty: '4 PCE' },
                    { tu: 'tu3', qty: '1 PCE' },
                ]
            }
        },
        hus: {
            'tu1': {
                storages: { 'BOM': '4 PCE' },
                // TODO: to be fixed, atm the 900g are spreaded equally between TUs, 300g each.
                // see de/metas/handlingunits/picking/candidate/commands/PackedHUWeightNetUpdater.java:162
                // attributes: { 'WeightNet': '0.400' }
            },
            'tu2': {
                storages: { 'BOM': '4 PCE' },
                // attributes: { 'WeightNet': '0.400' }
            },
            'tu3': {
                storages: { 'BOM': '1 PCE' },
                // attributes: { 'WeightNet': '0.100' }
            },
        }
    });

    await ManufacturingJobScreen.complete();
});

// noinspection JSUnusedLocalSymbols
test('To a new TU, scanning L+M QR codes', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.tag('F8030: MobileUI Manufacturing');
        allure.tag('F8030');  // Standalone tag for Tags section;
    allure.story('Receive main products with catch weight');
    allure.severity('normal');

    const masterdata = await createMasterdata();

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();
    const { jobId } = await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });

    await ManufacturingJobScreen.clickReceiveButton({ index: 1 }); // i.e., main product
    await MaterialReceiptLineScreen.selectNewTUTarget({ tuPIItemProductTestId: masterdata.packingInstructions.BOM_PI.tuPIItemProductTestId });
    await MaterialReceiptLineScreen.receiveQty({
        catchWeightQRCode: [
            'LMQ#1#0.101#08.11.2025#500',
            'LMQ#1#0.101#08.11.2025#500',
            'LMQ#1#0.101#08.11.2025#500'
        ],
        expectGoBackToJob: false
    });
    await MaterialReceiptLineScreen.goBack();
    await Backend.expect({
        manufacturings: {
            [jobId]: {
                receivedHUs: [
                    { tu: 'tu1', qty: '1 PCE' },
                    { tu: 'tu1', qty: '1 PCE' },
                    { tu: 'tu1', qty: '1 PCE' },
                ]
            }
        },
        hus: {
            'tu1': {
                storages: { 'BOM': '3 PCE' },
                attributes: { 'WeightNet': '0.303', 'Lot-Nummer': '500', 'HU_BestBeforeDate': '2025-11-08' }
            }
        }
    })
    await ManufacturingJobScreen.expectReceiveButton({
        index: 1,
        qtyToReceive: '100 Stk',
        qtyReceived: '3 Stk',
        //catchWeight: '303 g', // not displayed, missing feature
    })

    await ManufacturingJobScreen.complete();
});

// noinspection JSUnusedLocalSymbols
test('To a new TU, scanning L+M QR codes from 2 manufacturing orders', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.tag('F8030: MobileUI Manufacturing');
        allure.tag('F8030');  // Standalone tag for Tags section;
    allure.story('Receive main products with catch weight');
    allure.severity('normal');

    const masterdata = await createMasterdata();

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();

    let mainProductsQRCode;
    await test.step("Receive on first manufacturing order", async () => {
        await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });

        mainProductsQRCode = await ManufacturingJobScreen.generateSingleHUQRCode({ piTestId: masterdata.packingInstructions.BOM_PI.tuPITestId, numberOfHUs: 1 });

        await ManufacturingJobScreen.clickReceiveButton({ index: 1 }); // i.e., main product
        await MaterialReceiptLineScreen.selectExistingHUTarget({ huQRCode: mainProductsQRCode });
        await MaterialReceiptLineScreen.receiveQty({
            catchWeightQRCode: ['LMQ#1#0.060#08.11.2025#500', 'LMQ#1#0.041#08.11.2025#500'],
            expectGoBackToJob: false
        });
        await MaterialReceiptLineScreen.goBack();
        await ManufacturingJobScreen.expectReceiveButton({
            index: 1,
            qtyToReceive: '100 Stk',
            qtyReceived: '2 Stk',
            //catchWeight: '101 g', // not displayed, missing feature
        })
        await Backend.expect({
            hus: {
                [mainProductsQRCode]: {
                    storages: { 'BOM': '2 PCE' },
                    attributes: { 'WeightNet': '0.101' }
                }
            }
        });

        await ManufacturingJobScreen.complete();
        // await ManufacturingJobScreen.goBack();
    });

    await test.step("Receive on second manufacturing order in the same HU", async () => {
        await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP2.documentNo });

        await ManufacturingJobScreen.clickReceiveButton({ index: 1 }); // i.e., main product
        await MaterialReceiptLineScreen.selectExistingHUTarget({ huQRCode: mainProductsQRCode });
        await MaterialReceiptLineScreen.receiveQty({
            catchWeightQRCode: ['LMQ#1#0.010#09.11.2025#501', 'LMQ#1#0.020#09.11.2025#501'],
            expectGoBackToJob: false
        });
        await MaterialReceiptLineScreen.goBack();
        await ManufacturingJobScreen.expectReceiveButton({
            index: 1,
            qtyToReceive: '100 Stk',
            qtyReceived: '2 Stk',
            //catchWeight: '30 g', // not displayed, missing feature
        })
        await Backend.expect({
            hus: {
                [mainProductsQRCode]: {
                    storages: { 'BOM': '4 PCE' },
                    attributes: { 'WeightNet': '0.131' }
                }
            }
        });

        await ManufacturingJobScreen.complete();
        // await ManufacturingJobScreen.goBack();
    });
});

// noinspection JSUnusedLocalSymbols
test('TO a new LU, scanning 2 x GTIN codes', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0160: Manufacturing Execution');
    allure.tag('F8030: MobileUI Manufacturing');
        allure.tag('F8030');  // Standalone tag for Tags section;
    allure.story('Receive main products with catch weight');
    allure.severity('normal');

    const masterdata = await createMasterdata({
        finishedProductUOMConfigs: {
            uom: "PCE",
            uomConversions: [
                { from: "PCE", to: "KGM", multiplyRate: 4, isCatchUOMForProduct: true }
            ],
        }
    });

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();
    const { jobId } = await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });

    await ManufacturingJobScreen.clickReceiveButton({ index: 1 });
    await MaterialReceiptLineScreen.selectNewLUTarget({ luPIItemTestId: masterdata.packingInstructions.BOM_PI.luPIItemTestId });
    await MaterialReceiptLineScreen.receiveQtyWithQRCode({
        catchWeightQRCode: [
            '019121234559370931030008321004481124',
        ],
    });

    await MaterialReceiptLineScreen.expectVisible();
    await MaterialReceiptLineScreen.receiveQtyWithQRCode({
        catchWeightQRCode: [
            '019121234559370931030008321004481124',
        ],
    });
    await MaterialReceiptLineScreen.goBack();

    await ManufacturingJobScreen.complete();

    await Backend.expect({
        manufacturings: {
            [jobId]: {
                receivedHUs: [
                    { lu: 'lu1', qty: '1 PCE' },
                    { lu: 'lu1', qty: '1 PCE' },
                ]
            }
        },
        hus: {
            'lu1': {
                huStatus: 'A',
                storages: { 'BOM': '2 PCE' },
                attributes: { 'Lot-Nummer': '04481124' },
                // FIXME: atm we are loading in 2 separate TUs. We will have to fix this in future.
                // tus: [
                //     { storages: { 'BOM': '1 PCE' }, isAggregatedTU: false, qtyTUs: 1 },
                //     { storages: { 'BOM': '1 PCE' }, isAggregatedTU: false, qtyTUs: 1 },
                // ],
            },
        }
    });
});
