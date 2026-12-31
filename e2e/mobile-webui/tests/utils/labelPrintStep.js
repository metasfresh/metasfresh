import { Backend } from './screens/Backend';
import { test } from '../../playwright.config';

/** AD_WF_Node of the production workflow: the activity after the receipt, caption "QR Label drucken" */
const LABEL_NODE_ID = 540275;
export const LABEL_CAPTION = 'QR Label drucken';

/**
 * For specs which label the received goods: call at the top level of the spec file.
 * Before each test the node after the receipt becomes the label step, printing nothing; afterwards both are restored.
 */
export const useLabelPrintStep = () => {
    let wfNodeStateToRestore;

    // the hooks must declare the page fixture: Backend uses the page of the current test
    test.beforeEach(async ({ page }) => {
        wfNodeStateToRestore = undefined;
        // Without a finished goods label configured, nothing is printed; the step only marks the received HUs and completes.
        // The seed configures one by sysconfig, and printing it needs the print directory of a deployed server.
        // The previous value is restored automatically after the test.
        await Backend.setSystemSysconfigs({ 'de.metas.handlingunits.FinishedGoodsLabel.AD_Process_ID': '-1' });
        wfNodeStateToRestore = await Backend.setWFNodeFlags({ adWfNodeId: LABEL_NODE_ID, activityType: 'PrintReceivedHUQRCodes' });
    });

    // restore in afterEach so it runs even when the test body fails or times out
    test.afterEach(async ({ page }) => {
        if (wfNodeStateToRestore) {
            await Backend.setWFNodeFlags(wfNodeStateToRestore);
            wfNodeStateToRestore = undefined;
        }
    });
};
