import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import path from 'path';
import { Backend } from '../utils/Backend';
import { OutboundLogFixture } from '../utils/OutboundLogFixture';
import { selectRows, SLOW_ACTION_TIMEOUT } from '../utils/common';
import { readZipEntries } from '../utils/ZipReader';
import { closeActionsMenu, closeQuickActionsDropdown, DOWNLOAD_PROCESS_TESTID, DOWNLOAD_QUICK_ACTION_TESTID, openQuickActionsDropdown, downloadPdfMessages, openActionsMenu, expectedPdfName, lastArchiveSha256, rowLocatorOf, runDownloadPdf, selectAllRows, sha256 } from '../utils/DownloadPdfHelpers';

/**
 * Outbound Documents: process "Download PDF" (`C_Doc_Outbound_Log_DownloadPDF`), the selection limit
 * (`de.metas.archive.download.MaxSelectionSize`) and the zip threshold (`de.metas.archive.download.ZipIfMoreThan`).
 *
 * Features tested (from Google Sheets):
 * - F36020: Outbound Documents
 *
 * Each test sets the two settings (and `SKIP_WP_PROCESSOR_FOR_AUTOMATION` = N, which the archives of the test
 * documents need) before its data is created, resets the web API caches after the login, and `afterEach`
 * restores the defaults (500 / 500) the same way.
 *
 * Data: one per-run business partner with completed sales orders, shipments and invoices (OutboundLogFixture);
 * the window is filtered by that partner, the list shows 15 rows per page.
 */

const MAX_SELECTION_SIZE = 'de.metas.archive.download.MaxSelectionSize';
const ZIP_IF_MORE_THAN = 'de.metas.archive.download.ZipIfMoreThan';
const MASS_PRINT_TESTID = 'action-C_Doc_Outbound_Log_MassPrint';
const DISABLED_ITEM_CLASS = /subheader-item-disabled/;
const messagesEn = downloadPdfMessages('en_US');

const writeSettings = async ({ maxSelectionSize, zipIfMoreThan }) => {
  await Backend.setSysconfigs({
    [MAX_SELECTION_SIZE]: String(maxSelectionSize),
    [ZIP_IF_MORE_THAN]: String(zipIfMoreThan),
    // the system default: the async processor must run so that the archives of the test documents are created
    // (a cucumber run may leave it 'Y'); not restored afterwards, 'N' is the normal state of the stack
    SKIP_WP_PROCESSOR_FOR_AUTOMATION: 'N',
  });
};

/** Creates the test data (this logs in) and then drops the web API caches, so the new settings are read. */
const createRowsWithSettings = async (settings, request) => {
  await writeSettings(settings);
  const result = await OutboundLogFixture.createOutboundLogs(request);
  await Backend.resetWebApiCaches();
  return result;
};

const allureMeta = (story) => {
  allure.epic('E0280: Document and Email Management');
  allure.tag('F36020: Outbound Documents');
  allure.tag('F36020');
  allure.story(story);
  allure.severity('critical');
  allure.parameter('Language', 'en_US');
  allure.tag('en_US');
};

/** The greyed-out reason line (`<small>`) of an Actions menu item. */
const reasonOf = async (item) => (await item.locator('small').innerText()).trim();

/** Opens the actions list and asserts "Download PDF" is shown greyed out with the given reason. */
const expectDownloadDisabled = async (page, reason) => {
  await openActionsMenu(page);
  const item = page.getByTestId(DOWNLOAD_PROCESS_TESTID);
  await expect(item, 'Download PDF is offered in the Actions menu').toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
  await expect(item, 'Download PDF is greyed out').toHaveClass(DISABLED_ITEM_CLASS);
  expect((await reasonOf(item)).replace(/^\(|\)$/g, '')).toBe(reason);
  await closeActionsMenu(page);
};

const expectDownloadEnabled = async (page) => {
  await openActionsMenu(page);
  const item = page.getByTestId(DOWNLOAD_PROCESS_TESTID);
  await expect(item, 'Download PDF is offered in the Actions menu').toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
  await expect(item, 'Download PDF is enabled').not.toHaveClass(DISABLED_ITEM_CLASS);
  await closeActionsMenu(page);
};

/** Opens the quick-actions dropdown and asserts "Download PDF" is listed in it, enabled (it is not greyed out). */
const expectQuickActionEnabled = async (page, what) => {
  await openQuickActionsDropdown(page);
  const item = page.getByTestId(DOWNLOAD_QUICK_ACTION_TESTID);
  await expect(item, `Download PDF is a quick action with ${what}`).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
  await expect(item, `Download PDF quick action is enabled with ${what}`).not.toHaveClass(/quick-actions-item-disabled/);
  await closeQuickActionsDropdown(page);
};

test.describe('Outbound Documents - Download PDF settings and limits', () => {
  test.afterEach(async () => {
    // both steps are guarded: a failure here must not mask the failure of the test itself
    try {
      await writeSettings({ maxSelectionSize: 500, zipIfMoreThan: 500 });
      await Backend.resetWebApiCaches();
    } catch (err) {
      // a test that failed before the login has no session for the cache reset
      console.log(`[WARN] restoring the settings / resetting the web API caches failed: ${err.message}`);
    }
  });

  test('no row selected: Download PDF is greyed out with the reason of the other processes', async ({ page }) => {
    allureMeta('Download PDF is greyed out while no row is selected');
    test.setTimeout(600_000);

    const { bpartnerName } = await createRowsWithSettings({ maxSelectionSize: 500, zipIfMoreThan: 500 }, { language: 'en_US', orders: 2 });
    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);
    // the window selects its first row when it opens: clear that selection (a Ctrl+click on a selected row deselects it)
    const selectedRows = page.locator('tr.row-selected');
    while ((await selectedRows.count()) > 0) {
      await selectedRows.first().click({ modifiers: ['ControlOrMeta'] });
    }
    await expect(page.locator('tr.row-selected'), 'no row is selected').toHaveCount(0, { timeout: SLOW_ACTION_TIMEOUT });

    await openActionsMenu(page);
    const massPrint = page.getByTestId(MASS_PRINT_TESTID);
    await expect(massPrint, 'Mass Print PDF is greyed out while no row is selected').toHaveClass(DISABLED_ITEM_CLASS, { timeout: SLOW_ACTION_TIMEOUT });
    const noRowsReason = await reasonOf(massPrint);
    expect(noRowsReason, 'reason of Mass Print PDF').toBeTruthy();

    const download = page.getByTestId(DOWNLOAD_PROCESS_TESTID);
    await expect(download, 'Download PDF is offered in the Actions menu').toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    await expect(download, 'Download PDF is greyed out').toHaveClass(DISABLED_ITEM_CLASS);
    expect(await reasonOf(download), 'reason of Download PDF = reason of Mass Print PDF').toBe(noRowsReason);
  });

  test('Download PDF is a quick action with 1, several and all rows selected', async ({ page }) => {
    allureMeta('Download PDF is offered in the quick actions');
    test.setTimeout(600_000);

    const { bpartnerName, rows } = await createRowsWithSettings(
      { maxSelectionSize: 500, zipIfMoreThan: 500 },
      { language: 'en_US', orders: 7, shipments: 7, invoices: 6 }
    );
    expect(rows).toHaveLength(20);
    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);

    await selectRows([rowLocatorOf(page, rows[0])]);
    await expectQuickActionEnabled(page, '1 row selected');

    // a reload of the list clears the selection
    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);
    await selectRows(rows.slice(0, 3).map((row) => rowLocatorOf(page, row)));
    await expectQuickActionEnabled(page, '3 rows selected');

    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);
    await selectAllRows(page, 20);
    await expectQuickActionEnabled(page, 'all 20 rows selected');
  });

  test('MaxSelectionSize 10: select all of 20 is greyed out with the reason, 3 rows are allowed', async ({ page }) => {
    allureMeta('Download PDF is greyed out above MaxSelectionSize');
    test.setTimeout(600_000);

    const { bpartnerName, rows } = await createRowsWithSettings(
      { maxSelectionSize: 10, zipIfMoreThan: 500 },
      { language: 'en_US', orders: 7, shipments: 7, invoices: 6 }
    );
    expect(rows).toHaveLength(20);
    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);

    await selectAllRows(page, 20);
    await expectDownloadDisabled(page, await messagesEn.tooManyRecordsSelected(10));

    // a reload of the list clears the selection
    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);
    await selectRows(rows.slice(0, 3).map((row) => rowLocatorOf(page, row)));
    await expectDownloadEnabled(page);
  });

  test('MaxSelectionSize 2: 3 selected rows on one page are greyed out with the reason', async ({ page }) => {
    allureMeta('Download PDF is greyed out above MaxSelectionSize on one page');
    test.setTimeout(600_000);

    const { bpartnerName, rows } = await createRowsWithSettings({ maxSelectionSize: 2, zipIfMoreThan: 500 }, { language: 'en_US', orders: 3 });
    expect(rows).toHaveLength(3);
    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);

    await selectRows(rows.map((row) => rowLocatorOf(page, row)));
    await expectDownloadDisabled(page, await messagesEn.tooManyRecordsSelected(2));
  });

  test('ZipIfMoreThan 0: 1 row comes as one zip with 1 PDF', async ({ page }, testInfo) => {
    allureMeta('Download PDF zips even one PDF when ZipIfMoreThan is 0');
    test.setTimeout(600_000);

    const { bpartnerName, rows } = await createRowsWithSettings({ maxSelectionSize: 500, zipIfMoreThan: 0 }, { language: 'en_US', orders: 1 });
    expect(rows).toHaveLength(1);
    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);
    await selectRows([rowLocatorOf(page, rows[0])]);

    const expected = await messagesEn.sentAsOneZip(1);
    const result = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads'), { expectedCount: 1, notificationFragment: expected });
    expect(result.notificationText).toBe(expected);
    const entries = expectZip(result);
    expect(entries.map((entry) => entry.name)).toEqual([await expectedPdfName(rows[0])]);
    expect(sha256(entries[0].data), 'SHA-256 of the zip entry').toBe(await lastArchiveSha256(page, rows[0]));
  });

  test('ZipIfMoreThan 10: select all of 20 comes as one zip with 20 unique entries', async ({ page }, testInfo) => {
    allureMeta('Download PDF zips more PDFs than ZipIfMoreThan');
    test.setTimeout(600_000);

    const { bpartnerName, rows } = await createRowsWithSettings(
      { maxSelectionSize: 500, zipIfMoreThan: 10 },
      { language: 'en_US', orders: 7, shipments: 7, invoices: 6 }
    );
    expect(rows).toHaveLength(20);
    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);
    await selectAllRows(page, 20);

    const expected = await messagesEn.sentAsOneZip(20);
    const result = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads'), { expectedCount: 1, notificationFragment: expected });
    expect(result.notificationText).toBe(expected);
    const entries = expectZip(result);
    expect(entries, 'zip entries').toHaveLength(20);
    expect(new Set(entries.map((entry) => entry.name)).size, 'zip entry names are unique').toBe(20);
    const expectedNames = [];
    const expectedHashes = [];
    for (const row of rows) {
      expectedNames.push(await expectedPdfName(row));
      expectedHashes.push(await lastArchiveSha256(page, row));
    }
    expect(entries.map((entry) => entry.name).sort(), 'zip entry names').toEqual(expectedNames.sort());
    expect(entries.map((entry) => sha256(entry.data)).sort(), 'SHA-256 of the zip entries').toEqual(expectedHashes.sort());
  });

  test('ZipIfMoreThan 10: 12 rows of which 3 have no PDF come as 9 separate PDFs, no zip', async ({ page }, testInfo) => {
    allureMeta('Download PDF counts only the found PDFs against ZipIfMoreThan');
    test.setTimeout(600_000);

    const { bpartnerName, rows } = await createRowsWithSettings({ maxSelectionSize: 500, zipIfMoreThan: 10 }, { language: 'en_US', orders: 12 });
    expect(rows).toHaveLength(12);
    const withoutPdf = [rows[2], rows[5], rows[8]];
    for (const row of withoutPdf) {
      await OutboundLogFixture.deactivateArchives(row);
    }
    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);
    // the process lists the skipped documents in selection order; the rows are clicked one by one in this exact order
    const selectionOrder = rows;
    await selectRows(selectionOrder.map((row) => rowLocatorOf(page, row)));
    const skippedInSelectionOrder = selectionOrder.filter((row) => withoutPdf.includes(row));

    const withPdf = rows.filter((row) => !withoutPdf.includes(row));
    const expected = `${await messagesEn.sentAsSeparateFiles(9)}. ${await messagesEn.skippedWithoutPdf(3, skippedInSelectionOrder.map((row) => row.documentNo).join(', '))}`;
    const result = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads'), { expectedCount: 9, notificationFragment: expected });
    expect(result.notificationText).toBe(expected);
    expect(result.downloads, 'downloaded files').toHaveLength(9);
    for (const download of result.downloads) {
      expect(download.name, 'no zip among the downloads').toMatch(/\.pdf$/);
    }
    const names = result.downloads.map((download) => download.name).sort();
    expect(names, 'file names').toEqual((await Promise.all(withPdf.map(expectedPdfName))).sort());
  });
});

/** Asserts that exactly one file was downloaded, named like the zip (the process caption, then the timestamp), and returns its entries. */
const expectZip = ({ downloads, processCaption }) => {
  const escapedCaption = processCaption.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  expect(downloads, `downloaded files (${downloads.map((d) => d.name).join(', ')})`).toHaveLength(1);
  expect(downloads[0].name).toMatch(new RegExp(`^${escapedCaption}_\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}\\.zip$`));
  return readZipEntries(downloads[0].data);
};
