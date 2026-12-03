import { test } from "../../../playwright.config";
import { expect } from "@playwright/test";
import { page } from "../../utils/common";
import { Backend } from "../../utils/screens/Backend";
import { PickLineScanScreen } from "../../utils/screens/picking/PickLineScanScreen";
import { GetQuantityDialog } from "../../utils/screens/picking/GetQuantityDialog";
import { PickingJobScreen } from "../../utils/screens/picking/PickingJobScreen";
import { allureMeta, book, createMasterdata, graiTuType, labelOf, MODE_MANUAL, openLine, restoreSysconfigsAfterEach, scanLabel, startJob, uniqueFormatName, uniqueLot, setLUTarget } from "../../utils/cuQtyEntryCommon";
import { createScanEachMasterdata, openScanEachLine, packLabelOf, scanPack } from "../../utils/cuQtyEntryScanEach";
import { LAYOUT_LANGUAGES, setViewport } from "../../utils/layout";
import { txt } from "../../utils/cuQtyEntryMessages";

restoreSysconfigsAfterEach(test);

/** Mobile picking UX follow-up: scan prompt, booking toast, quantity window rows, button row, Pick caption */

/** Zebra handheld and a current phone; explicit list on purpose (not PHONE_VIEWPORTS) */
const VIEWPORTS = [{ width: 360, height: 720 }, { width: 393, height: 727 }];

const SUCCESS_TOAST = '.Toastify__toast--success';

const toastWithText = (text) => page.locator(SUCCESS_TOAST).filter({ hasText: text });

const scanEachMasterdata = async ({ qty = 8, ...rest } = {}) =>
    await createScanEachMasterdata({ packFormatName: uniqueFormatName(), orders: [{ key: 'A', qty }], ...rest });

for (const lang of LAYOUT_LANGUAGES) {
    test.describe(`language ${lang}`, () => {
        test.use({ locale: lang.replace('_', '-') });

        // noinspection JSUnusedLocalSymbols
        test(`AC27 scan prompt names the expected code: Scan each, before a TU 'TU scannen', after Weiteres TU 'Packetikett scannen' (${lang})`, async ({ page: _page }) => {
            allureMeta('UX follow-up scan prompt');
            const masterdata = await scanEachMasterdata();
            await startJob(masterdata, { qtyToDeliver: 8 });
            await openScanEachLine({ index: 1, openTU: false });
            await PickLineScanScreen.expectScanPrompt(txt(lang, 'scanTU'));
            await PickLineScanScreen.openTU();
            await PickLineScanScreen.expectScanPrompt(txt(lang, 'scanPackLabel'));
        });

        // noinspection JSUnusedLocalSymbols
        test(`AC27 Scan once: first screen says 'TU scannen'; a Manual line keeps 'Barcode scannen' (${lang})`, async ({ page: _page }) => {
            allureMeta('UX follow-up scan prompt');
            const masterdata = await createMasterdata({ formatName: uniqueFormatName(), orders: [{ key: 'A', qty: 8 }] });
            await startJob(masterdata, { qtyToDeliver: 8 });
            await openLine({ index: 1 });
            await PickLineScanScreen.expectScanPrompt(txt(lang, 'scanTU'));
        });

        // noinspection JSUnusedLocalSymbols
        test(`AC28 Scan once: booking toast 'x gebucht - Ist y / z'; Weiteres TU says nothing booked yet (${lang})`, async ({ page: _page }) => {
            allureMeta('UX follow-up booking toast');
            const masterdata = await createMasterdata({ formatName: uniqueFormatName(), orders: [{ key: 'A', qty: 8 }] });
            await startJob(masterdata, { qtyToDeliver: 8 });
            await openLine({ index: 1 });
            await scanLabel(labelOf({ masterdata }));
            await PickLineScanScreen.openTU();
            await expect(toastWithText(txt(lang, 'nextTUOpenedNothingBooked'))).toBeVisible();
            await book({ qty: 4, expectedQtyTarget: 4 });
            await expect(toastWithText(lang === 'en_US' ? '4 pcs booked' : '4 Stk gebucht')).toBeVisible();
            await expect(toastWithText('4 / 8')).toBeVisible();
        });

        // noinspection JSUnusedLocalSymbols
        test(`AC28 Scan each: every pack label scan shows the booking toast (${lang})`, async ({ page: _page }) => {
            allureMeta('UX follow-up booking toast');
            const masterdata = await scanEachMasterdata();
            const lot = uniqueLot();
            await startJob(masterdata, { qtyToDeliver: 8 });
            await openScanEachLine({ index: 1 });
            await scanPack(packLabelOf({ masterdata, lot, packId: 1 }));
            await expect(toastWithText('1 / 8')).toBeVisible();
            await scanPack(packLabelOf({ masterdata, lot, packId: 2 }));
            await expect(toastWithText('2 / 8')).toBeVisible();
        });

        // noinspection JSUnusedLocalSymbols
        test(`AC28 booking that completes the line shows no booking toast (${lang})`, async ({ page: _page }) => {
            allureMeta('UX follow-up booking toast');
            const masterdata = await scanEachMasterdata({ qty: 1 });
            await startJob(masterdata, { qtyToDeliver: 1 });
            await openScanEachLine({ index: 1 });
            await scanPack(packLabelOf({ masterdata, lot: uniqueLot(), packId: 1 }));
            await PickingJobScreen.waitForScreen();
            await expect(page.locator(SUCCESS_TOAST).filter({ hasText: '/ 1' })).toHaveCount(0);
        });

        // noinspection JSUnusedLocalSymbols
        test(`AC29 quantity window shows the open TU and picked / to pick; Manual shows neither (${lang})`, async ({ page: _page }) => {
            allureMeta('UX follow-up quantity window rows');
            const masterdata = await createMasterdata({ formatName: uniqueFormatName(), orders: [{ key: 'A', qty: 8 }] });
            await startJob(masterdata, { qtyToDeliver: 8 });
            await openLine({ index: 1 });
            await scanLabel(labelOf({ masterdata }));
            await PickLineScanScreen.openTU();
            const caption = (await page.getByTestId('openTU-caption').innerText()).trim();
            await GetQuantityDialog.expectUserInfoValue({ captionKey: 'activities.picking.tuPickingTarget.Current', expectedValue: caption.split('\n').pop() });
            await GetQuantityDialog.expectUserInfoValue({ captionKey: 'activities.picking.picked', expectedValue: '0 / 8' });
            await book({ qty: 4, expectedQtyTarget: 4 });
            await GetQuantityDialog.expectUserInfoValue({ captionKey: 'activities.picking.picked', expectedValue: '4 / 8' });
        });
    });
}

// noinspection JSUnusedLocalSymbols
test('AC29 Manual line: quantity window shows no open TU and no picked row', async ({ page: _page }) => {
    allureMeta('UX follow-up quantity window rows');
    const masterdata = await createMasterdata({
        formatName: uniqueFormatName(),
        orders: [{ key: 'A', qty: 8 }],
        customers: [{ customer: 'custA', cuQtyEntryMode: MODE_MANUAL }],
    });
    await startJob(masterdata, { qtyToDeliver: 8 });
    await PickingJobScreen.clickLineButton({ index: 1 });
    await GetQuantityDialog.waitForDialog();
    await expect(page.getByTestId('userInfo_activities.picking.tuPickingTarget.Current')).toHaveCount(0);
    await expect(page.getByTestId('userInfo_activities.picking.picked')).toHaveCount(0);
});

for (const viewport of VIEWPORTS) {
    test.describe(`screen ${viewport.width}x${viewport.height}`, () => {
        test.use({ viewport });

        // noinspection JSUnusedLocalSymbols
        test(`AC30 Scan each: Next TU and Close share the full width, side by side (${viewport.width}x${viewport.height})`, async ({ page: _page }) => {
            allureMeta('UX follow-up button row');
            await setViewport(viewport);
            const masterdata = await scanEachMasterdata();
            await startJob(masterdata, { qtyToDeliver: 8 });
            await openScanEachLine({ index: 1 });
            const next = await PickLineScanScreen.nextTUButtonLocator().boundingBox();
            const close = await PickLineScanScreen.scanEachCloseButton().boundingBox();
            expect(Math.abs(next.y - close.y), 'same row').toBeLessThanOrEqual(2);
            expect(Math.abs(next.width - close.width), 'equal widths').toBeLessThanOrEqual(2);
            const left = Math.min(next.x, close.x);
            const right = Math.max(next.x + next.width, close.x + close.width);
            expect(right - left, 'spans the screen').toBeGreaterThanOrEqual(viewport.width * 0.9);
            expect(left).toBeGreaterThanOrEqual(0);
            expect(right).toBeLessThanOrEqual(viewport.width);
        });
    });
}

// noinspection JSUnusedLocalSymbols
test('AC31 picking quantity window confirms with Pick, "OK und LU schliessen" unchanged on an LU target', async ({ page: _page }) => {
    allureMeta('UX follow-up Pick caption');
    const masterdata = await createMasterdata({ formatName: uniqueFormatName(), orders: [{ key: 'A', qty: 8 }], pickTo: ['LU_TU', 'TU'] });
    await startJob(masterdata, { qtyToDeliver: 8 });
    await openLine({ index: 1 });
    await scanLabel(labelOf({ masterdata }));
    await GetQuantityDialog.expectDoneCaption('Done');
    await GetQuantityDialog.clickCancel();
    await setLUTarget({ lu: masterdata.packingInstructions.P1_20x4.luName });
    await scanLabel(labelOf({ masterdata }));
    await PickLineScanScreen.openTU();
    await GetQuantityDialog.expectDoneCaption('Pick');
    await expect(GetQuantityDialog.doneAndCloseTargetButton()).toContainText('Done and close target LU');
});

// noinspection JSUnusedLocalSymbols
test('AC32 typed count and "Weiteres TU": nothing is booked by the tap, the next Pick books into the new TU', async ({ page: _page }) => {
    allureMeta('UX follow-up Weiteres TU');
    const masterdata = await createMasterdata({ formatName: uniqueFormatName(), orders: [{ key: 'A', qty: 8 }], packingInstructions: graiTuType('G1') });
    const { pickingJobId } = await startJob(masterdata, { qtyToDeliver: 8 });
    await openLine({ index: 1 });
    await scanLabel(labelOf({ masterdata }));
    await PickLineScanScreen.openTU();
    const captionBefore = await page.getByTestId('openTU-caption').innerText();
    await GetQuantityDialog.typeQtyEntered(4);
    await PickLineScanScreen.nextTU();
    await GetQuantityDialog.expectUserInfoValue({ captionKey: 'activities.picking.picked', expectedValue: '0 / 8' });
    expect(await page.getByTestId('openTU-caption').innerText()).not.toEqual(captionBefore);
    await GetQuantityDialog.clickDoneStayOpen({ expectedQtyTarget: 4 });
    await GetQuantityDialog.expectUserInfoValue({ captionKey: 'activities.picking.picked', expectedValue: '4 / 8' });
    await Backend.expect({ pickings: { [pickingJobId]: { shipmentSchedules: { P1: { qtyPicked: [{ qtyPicked: '4 PCE', vhu: 'vhu1', tu: 'tu1' }] } } } } });
});
