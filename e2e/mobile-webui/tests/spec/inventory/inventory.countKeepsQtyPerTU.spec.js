import { test } from "../../../playwright.config";
import { allure } from 'allure-playwright';
import { ApplicationsListScreen } from "../../utils/screens/ApplicationsListScreen";
import { Backend } from "../../utils/screens/Backend";
import { LoginScreen } from "../../utils/screens/LoginScreen";
import { InventoryJobsListScreen } from '../../utils/screens/inventory/InventoryJobsListScreen';
import { InventoryJobScreen } from '../../utils/screens/inventory/InventoryJobScreen';

const QTY_PER_TU = 10;
const QTY_TUS_PER_PALLET = 68;

const createMasterdata = async ({ qtyTUs }) => {
    return await Backend.createMasterdata({
        language: 'en_US',
        request: {
            login: { user: { language: 'en_US', workplace: "workplace1" } },
            warehouses: { "wh": {} },
            workplaces: { workplace1: { warehouse: 'wh' } },
            products: { "P1": {} },
            packingInstructions: { "PI": { lu: "LU", qtyTUsPerLU: QTY_TUS_PER_PALLET, tu: "TU", product: "P1", qtyCUsPerTU: QTY_PER_TU } },
            handlingUnits: { "HU1": { product: 'P1', warehouse: 'wh', packingInstructions: 'PI', qty: qtyTUs * QTY_PER_TU } },
            inventories: {
                "inv1": {
                    warehouse: 'wh',
                    date: '2025-03-01T00:00:00.000+02:00',
                    products: ['P1'],
                }
            },
        }
    });
}

const expectPallet = async ({ huQRCode, qtyTUs }) => {
    const qty = `${qtyTUs * QTY_PER_TU} PCE`;
    await Backend.expect({
        hus: {
            [huQRCode]: { huStatus: 'A', storages: { P1: qty }, tus: [{ isAggregatedTU: true, qtyTUs, storages: { P1: qty } }] },
        },
    });
}

const countPalletAndExpectTUs = async ({ qtyTUsBooked, qtyCount, qtyTUsExpected }) => {
    const masterdata = await createMasterdata({ qtyTUs: qtyTUsBooked });
    const huQRCode = masterdata.handlingUnits.HU1.qrCode;
    const qtyBooked = `${qtyTUsBooked * QTY_PER_TU} Stk`;

    await expectPallet({ huQRCode, qtyTUs: qtyTUsBooked });

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('inventory');
    await InventoryJobsListScreen.waitForScreen();
    await InventoryJobsListScreen.startJob({ index: 1 });

    await InventoryJobScreen.countHU({
        locatorQRCode: masterdata.warehouses.wh.locatorQRCode,
        huQRCode,
        expectQtyBooked: qtyBooked,
        qtyCount,
    });
    await InventoryJobScreen.expectLineButton({
        productId: masterdata.products.P1.id,
        locatorId: masterdata.warehouses.wh.locatorId,
        qtyBooked,
        qtyCount: `${qtyCount} Stk`,
    });
    await InventoryJobScreen.complete();

    await expectPallet({ huQRCode, qtyTUs: qtyTUsExpected });
}

// noinspection JSUnusedLocalSymbols
test('Counting less than booked keeps the qty per TU and removes TUs', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0370: Intralogistic (HUs)');
    allure.tag('F5310');
    allure.story('Inventory - Count keeps the qty per TU');
    allure.severity('critical');

    await countPalletAndExpectTUs({ qtyTUsBooked: 68, qtyCount: 250, qtyTUsExpected: 25 });
});

// noinspection JSUnusedLocalSymbols
test('Counting more than booked keeps the qty per TU and adds TUs', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0370: Intralogistic (HUs)');
    allure.tag('F5310');
    allure.story('Inventory - Count keeps the qty per TU');
    allure.severity('critical');

    await countPalletAndExpectTUs({ qtyTUsBooked: 8, qtyCount: 550, qtyTUsExpected: 55 });
});
