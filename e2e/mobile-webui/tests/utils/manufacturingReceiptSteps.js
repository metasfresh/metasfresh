import { test } from '../../playwright.config';
import { LoginScreen } from './screens/LoginScreen';
import { ApplicationsListScreen } from './screens/ApplicationsListScreen';
import { ManufacturingJobsListScreen } from './screens/manufacturing/ManufacturingJobsListScreen';
import { ManufacturingJobScreen } from './screens/manufacturing/ManufacturingJobScreen';

//
// Steps shared by the TU receive mode specs receiving_tu_mode_repeated.spec.js and receiving_tu_mode_packings.spec.js.
// Both work on the manufacturing order PP1 of their masterdata.
//

export const loginAndStartManufacturingJob = async (masterdata) => {
    await LoginScreen.login(masterdata.login.user);
    await ApplicationsListScreen.expectVisible();
    await ApplicationsListScreen.startApplication('mfg');
    await ManufacturingJobsListScreen.waitForScreen();
    return await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
};

/** Leaves the job, opens it again and checks what the receipt line shows. */
export const reopenManufacturingJobAndExpect = async ({ masterdata, qtyToReceive, qtyReceived }) => {
    await test.step('Open the order again', async () => {
        await ManufacturingJobScreen.goBack();
        await ManufacturingJobsListScreen.startJob({ documentNo: masterdata.manufacturingOrders.PP1.documentNo });
        await ManufacturingJobScreen.expectReceiveButton({ index: 1, qtyToReceive, qtyReceived });
    });
};
