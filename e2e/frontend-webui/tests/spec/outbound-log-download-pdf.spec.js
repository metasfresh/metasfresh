import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import path from 'path';
import { Backend } from '../utils/Backend';
import { OutboundLogFixture, OUTBOUND_LOG_WINDOW_ID } from '../utils/OutboundLogFixture';
import { getFieldData, getTabRows } from '../utils/WebAPIValidation';
import { selectRows, SLOW_ACTION_TIMEOUT } from '../utils/common';
import { downloadPdfMessages, expectedPdfName, lastArchiveSha256, rowLocatorOf, runDownloadPdf, selectAllRows, sha256 } from '../utils/DownloadPdfHelpers';

/**
 * Outbound Documents: process "Download PDF" (`C_Doc_Outbound_Log_DownloadPDF`), main flow with the default
 * settings (`de.metas.archive.download.MaxSelectionSize` 500, `de.metas.archive.download.ZipIfMoreThan` 500).
 *
 * Features tested (from Google Sheets):
 * - F36020: Outbound Documents
 *
 * The browser receives one file per PDF: the specs count the `download` events of the page until the process
 * notification is shown plus 2 s, save each file and compare its name and its SHA-256 with the PDF the document
 * has (the last `AD_Archive` of the document, read through the attachments endpoint of the document's window).
 *
 * Data: one per-run business partner with completed sales orders, shipments and invoices (OutboundLogFixture);
 * the window is filtered by that partner, the list shows 15 rows per page.
 */

/** What `C_Doc_Outbound_Log` shows of the rows that "no data change" (no print mark, no e-mail, no history line) must keep. */
const readLogState = async (rows) => {
  const state = {};
  for (const row of rows) {
    const printed = await getFieldData(OUTBOUND_LOG_WINDOW_ID, row.logId, 'DateLastPrint');
    const emailed = await getFieldData(OUTBOUND_LOG_WINDOW_ID, row.logId, 'DateLastEMail');
    const lines = await getTabRows(OUTBOUND_LOG_WINDOW_ID, row.logId, OUTBOUND_LOG_LINES_TAB_ID);
    state[row.logId] = { dateLastPrint: printed.value ?? null, dateLastEMail: emailed.value ?? null, lineCount: (lines ?? []).length };
  }
  return state;
};

const OUTBOUND_LOG_LINES_TAB_ID = 'AD_Tab-540475';

const sendTests = [
  { language: 'en_US', label: 'English' },
  { language: 'de_DE', label: 'German' },
];

const messagesEn = downloadPdfMessages('en_US');

const allureMeta = (story, language) => {
  allure.epic('E0280: Document and Email Management');
  allure.tag('F36020: Outbound Documents');
  allure.tag('F36020');
  allure.story(story);
  allure.severity('critical');
  allure.parameter('Language', language);
  allure.tag(language);
};

test.describe('Outbound Documents - Download PDF', () => {
  // the archives of the test documents are created by the async processor; a cucumber run may have left it switched off
  test.beforeEach(async ({ page }) => { // page: the fixture that Backend uses must exist
    await Backend.setSysconfigs({ SKIP_WP_PROCESSOR_FOR_AUTOMATION: 'N' });
  });

  for (const { language, label } of sendTests) {
    test(`3 selected rows, then all 20 rows are downloaded as separate PDFs (${label})`, async ({ page }, testInfo) => {
      allureMeta('Download PDF on selected outbound documents sends one file per PDF', language);
      test.setTimeout(600_000);

      // === TEST DATA: 7 orders, 7 shipments (of them), 6 invoices (of the first 6 orders) = 20 rows, 2 list pages ===
      const { bpartnerName, rows } = await OutboundLogFixture.createOutboundLogs({ language, orders: 7, shipments: 7, invoices: 6 });
      expect(rows).toHaveLength(20);
      await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);
      await expect(page.locator('tr[data-testid^="table-row-"]'), 'rows of list page 1').toHaveCount(15, { timeout: SLOW_ACTION_TIMEOUT });

      const shouldCheckState = language === 'en_US';
      const stateBefore = shouldCheckState ? await readLogState(rows) : null;

      // === (a) 3 rows of page 1 ===
      const selected = rows.slice(0, 3);
      await selectRows(selected.map((row) => rowLocatorOf(page, row)));
      const messages = downloadPdfMessages(language);
      const sentA = await messages.sentAsSeparateFiles(3);
      const resultA = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads-a'), { expectedCount: 3, notificationFragment: sentA });
      expect(resultA.notificationText).toBe(sentA);
      await expectDownloads(page, selected, resultA.downloads);
      if (shouldCheckState) {
        expect(await readLogState(rows), 'C_Doc_Outbound_Log.DateLastPrint, DateLastEMail and C_Doc_Outbound_Log_Line count after run (a)').toEqual(stateBefore);
      }

      // === (b) "select all": 20 rows over both pages (a reload of the list clears the selection of (a)) ===
      await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);
      await selectAllRows(page, 20);
      const sentB = await messages.sentAsSeparateFiles(20);
      const resultB = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads-b'), { expectedCount: 20, notificationFragment: sentB });
      expect(resultB.notificationText).toBe(sentB);
      await expectDownloads(page, rows, resultB.downloads);

      // === no data change (no print mark, no e-mail, no history line) ===
      if (shouldCheckState) {
        expect(await readLogState(rows), 'C_Doc_Outbound_Log.DateLastPrint, DateLastEMail and C_Doc_Outbound_Log_Line count after run (b)').toEqual(stateBefore);
      }
    });
  }

  test('rows without PDF are skipped and named (English)', async ({ page }, testInfo) => {
    allureMeta('Download PDF skips rows without an archived PDF and names them', 'en_US');
    test.setTimeout(600_000);

    const { bpartnerName, rows } = await OutboundLogFixture.createOutboundLogs({ language: 'en_US', orders: 5 });
    expect(rows).toHaveLength(5);
    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);

    // one of 5 rows has no PDF: 4 files, the row named
    await OutboundLogFixture.deactivateArchives(rows[1]);
    await selectRows(rows.map((row) => rowLocatorOf(page, row)));
    const expectedOne = `${await messagesEn.sentAsSeparateFiles(4)}. ${await messagesEn.skippedWithoutPdf(1, rows[1].documentNo)}`;
    const resultOne = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads-one'), { expectedCount: 4, notificationFragment: expectedOne });
    expect(resultOne.notificationText).toBe(expectedOne);
    await expectDownloads(
      page,
      rows.filter((row) => row !== rows[1]),
      resultOne.downloads
    );

    // 2 rows, both without PDF: no file, only the skipped line
    await OutboundLogFixture.deactivateArchives(rows[3]);
    // a reload of the list clears the selection of the first run
    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);
    await selectRows([rowLocatorOf(page, rows[1]), rowLocatorOf(page, rows[3])]);
    const expectedNone = await messagesEn.skippedWithoutPdf(2, `${rows[1].documentNo}, ${rows[3].documentNo}`);
    const resultNone = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads-none'), { expectedCount: 0, notificationFragment: expectedNone });
    expect(resultNone.notificationText).toBe(expectedNone);
    expect(resultNone.downloads, 'files of two rows without PDF').toHaveLength(0);
  });

  test('a row with C_Doc_Outbound_Log.IsActive = false is downloaded and not named as skipped (English)', async ({ page }, testInfo) => {
    allureMeta('Download PDF delivers the PDF of an inactive outbound log row', 'en_US');
    test.setTimeout(600_000);

    const { bpartnerName, rows } = await OutboundLogFixture.createOutboundLogs({ language: 'en_US', orders: 3 });
    expect(rows).toHaveLength(3);
    const inactiveRow = rows[1];
    await OutboundLogFixture.setOutboundLogActive([inactiveRow.logId], false);

    // The window lists active rows only by default: show the inactive rows through the list's IsActive filter.
    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);
    await showInactiveRows(page);
    await selectRows(rows.map((row) => rowLocatorOf(page, row)));

    const expected = await messagesEn.sentAsSeparateFiles(3);
    const result = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads'), { expectedCount: 3, notificationFragment: expected });
    expect(result.notificationText).toBe(expected);
    await expectDownloads(page, rows, result.downloads);
  });

  test('12 of 20 rows without PDF: the skipped list is cut after 10 document numbers (English)', async ({ page }, testInfo) => {
    allureMeta('Download PDF caps the list of skipped rows at 10 document numbers', 'en_US');
    test.setTimeout(600_000);

    const { bpartnerName, rows } = await OutboundLogFixture.createOutboundLogs({ language: 'en_US', orders: 7, shipments: 7, invoices: 6 });
    expect(rows).toHaveLength(20);
    const withoutPdf = rows.slice(2, 14);
    for (const row of withoutPdf) {
      await OutboundLogFixture.deactivateArchives(row);
    }
    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);
    await selectAllRows(page, 20);

    const firstTen = withoutPdf.slice(0, 10).map((row) => row.documentNo);
    const expected = `${await messagesEn.sentAsSeparateFiles(8)}. ${await messagesEn.skippedWithoutPdf(12, `${firstTen.join(', ')}, …`)}`;
    const result = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads'), { expectedCount: 8, notificationFragment: expected });
    expect(result.notificationText).toBe(expected);
    await expectDownloads(
      page,
      rows.filter((row) => !withoutPdf.includes(row)),
      result.downloads
    );
  });
});

/** Shows the inactive rows too: clears the list filter's `IsActive` = Y (its "(clear)" link) and applies the filter. */
const showInactiveRows = async (page) => {
  await page.locator('.filters-not-frequent .btn-filter').click();
  const clearIsActive = page.locator('.filters-overlay .form-field-IsActive .input-side');
  await clearIsActive.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
  await clearIsActive.click();
  await page.getByTestId('filter-apply-button').click();
  await page.locator('.filters-overlay').waitFor({ state: 'detached', timeout: SLOW_ACTION_TIMEOUT });
  await page.locator('tr[data-testid^="table-row-"]').first().waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
};

/** Asserts that exactly one file per row was downloaded, each with the name and bytes of the row's PDF. */
const expectDownloads = async (page, expectedRows, downloads) => {
  expect(downloads, `downloaded files (${downloads.map((d) => d.name).join(', ')})`).toHaveLength(expectedRows.length);
  const byName = new Map(downloads.map((d) => [d.name, d]));
  expect(byName.size, 'file names are distinct').toBe(downloads.length);
  for (const row of expectedRows) {
    const name = await expectedPdfName(row);
    const file = byName.get(name);
    expect(file, `file "${name}" of ${row.docTableName} ${row.documentNo} among: ${[...byName.keys()].join(', ')}`).toBeTruthy();
    expect(sha256(file.data), `SHA-256 of "${name}"`).toBe(await lastArchiveSha256(page, row));
  }
};
