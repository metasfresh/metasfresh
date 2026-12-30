import { test } from "../../../playwright.config";
import { allure } from 'allure-playwright';
import { Backend } from "../../utils/screens/Backend";
import { LoginScreen } from "../../utils/screens/LoginScreen";
import { ApplicationsListScreen } from "../../utils/screens/ApplicationsListScreen";
import { HUManagerScreen } from '../../utils/screens/huManager/HUManagerScreen';

const createMasterdataAndOpenHUManager = async ({ qty, qtyTUsPerLU = 20, generateHUQRCodesForAllTUs }) => {
    allure.epic('E0370: Intralogistic (HUs)');
    allure.tag('F5120');
    allure.story('HU Manager - Change Quantity');
    allure.severity('critical');

    const masterdata = await Backend.createMasterdata({
        language: "en_US",
        request: {
            login: { user: { language: "en_US" } },
            warehouses: { "wh": {} },
            products: { "P1": {} },
            packingInstructions: {
                "PI": { lu: "LU", qtyTUsPerLU, tu: "TU", product: "P1", qtyCUsPerTU: 10 },
            },
            handlingUnits: {
                "HU1": { product: 'P1', warehouse: 'wh', packingInstructions: 'PI', qty, generateHUQRCodesForAllTUs },
            },
        }
    });

    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('huManager');
    await HUManagerScreen.waitForScreen();

    return masterdata;
}

const changeQtyOfTU = async ({ huQRCode, shownQty, from, to }) => {
    await HUManagerScreen.scanHUQRCode({ huQRCode });
    await HUManagerScreen.expectValue({ name: 'qty-value', expectedValue: `${shownQty ?? from} PCE` });
    await HUManagerScreen.changeQty({ expectQtyEntered: `${from}`, qtyEntered: `${to}`, description: 'count' });
    await HUManagerScreen.waitForScreen();
    await HUManagerScreen.scanHUQRCode({ huQRCode });
    await HUManagerScreen.expectValue({ name: 'qty-value', expectedValue: `${to} PCE` });
    await HUManagerScreen.clickButton({ testId: 'scan-again-button' });
}

// noinspection JSUnusedLocalSymbols
test('Change the qty of a TU that has its own label twice: it stays on its pallet', async ({ page }) => {
    // 3 full TUs (aggregated) and one TU of 5 with its own label
    const masterdata = await createMasterdataAndOpenHUManager({ qty: 35 });
    const tuQRCode = masterdata.handlingUnits.HU1.tus[0].qrCode;

    await Backend.expect({ title: 'before', hus: { HU1: { huStatus: 'A', storages: { P1: '35 PCE' } } } });

    await changeQtyOfTU({ huQRCode: tuQRCode, from: 5, to: 4 });
    await Backend.expect({ title: 'after 1st change', hus: { HU1: { huStatus: 'A', storages: { P1: '34 PCE' } } } });

    await changeQtyOfTU({ huQRCode: tuQRCode, from: 4, to: 3 });
    await Backend.expect({ title: 'after 2nd change', hus: { HU1: { huStatus: 'A', storages: { P1: '33 PCE' } } } });
});

// noinspection JSUnusedLocalSymbols
test('Change the qty of the only TU of a pallet: the pallet still exists and holds it', async ({ page }) => {
    const masterdata = await createMasterdataAndOpenHUManager({ qty: 5 });
    const tuQRCode = masterdata.handlingUnits.HU1.tus[0].qrCode;

    await changeQtyOfTU({ huQRCode: tuQRCode, from: 5, to: 4 });
    await Backend.expect({ hus: { HU1: { huStatus: 'A', storages: { P1: '4 PCE' } } } });
});

// noinspection JSUnusedLocalSymbols
test('Change the qty of the only TU of a pallet, a full one: the pallet still exists and holds it', async ({ page }) => {
    // a full TU is stored as a group of 1
    await createMasterdataAndOpenHUManager({ qty: 10, generateHUQRCodesForAllTUs: true });
    await Backend.expect({
        title: 'before',
        hus: { HU1: { huStatus: 'A', storages: { P1: '10 PCE' }, tus: [{ tu: 'group', isAggregatedTU: true, qtyTUs: 1, storages: { P1: '10 PCE' } }] } }
    });
    const tuQRCode = await Backend.getHUQRCodeByIdentifier({ identifier: 'group' });

    await changeQtyOfTU({ huQRCode: tuQRCode, from: 10, to: 9 });
    await Backend.expect({ title: 'after 1st change', hus: { HU1: { huStatus: 'A', storages: { P1: '9 PCE' } } } });

    await changeQtyOfTU({ huQRCode: tuQRCode, from: 9, to: 8 });
    await Backend.expect({ title: 'after 2nd change', hus: { HU1: { huStatus: 'A', storages: { P1: '8 PCE' } } } });
});

// noinspection JSUnusedLocalSymbols
test('Change the qty of a TU of a group twice: it stays on its pallet', async ({ page }) => {
    // a full pallet of 3 aggregated TUs, one label printed per TU
    const masterdata = await createMasterdataAndOpenHUManager({ qtyTUsPerLU: 3, generateHUQRCodesForAllTUs: true });
    await Backend.expect({
        title: 'before',
        hus: { HU1: { huStatus: 'A', storages: { P1: '30 PCE' }, tus: [{ tu: 'group', isAggregatedTU: true, qtyTUs: 3, storages: { P1: '30 PCE' } }] } }
    });
    const tuQRCode = await Backend.getHUQRCodeByIdentifier({ identifier: 'group' });

    // the label of a TU of a group shows the qty of the whole group, the qty is changed for the one TU
    await changeQtyOfTU({ huQRCode: tuQRCode, shownQty: 30, from: 10, to: 9 });
    await Backend.expect({ title: 'after 1st change', hus: { HU1: { huStatus: 'A', storages: { P1: '29 PCE' } } } });

    await changeQtyOfTU({ huQRCode: tuQRCode, from: 9, to: 8 });
    await Backend.expect({ title: 'after 2nd change', hus: { HU1: { huStatus: 'A', storages: { P1: '28 PCE' } } } });
});
