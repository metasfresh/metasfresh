import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import crypto from 'crypto';
import fs from 'fs';
import path from 'path';
import { OutboundLogFixture, OUTBOUND_LOG_WINDOW_ID } from '../utils/OutboundLogFixture';
import { getFieldData, getRecordData, getTabRows, WEBAPI_BASE_URL } from '../utils/WebAPIValidation';
import { selectRows, SLOW_ACTION_TIMEOUT, VERY_SLOW_ACTION_TIMEOUT } from '../utils/common';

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

const DOWNLOAD_PROCESS_TESTID = 'quick-action-C_Doc_Outbound_Log_DownloadPDF';
const OUTBOUND_LOG_LINES_TAB_ID = 'AD_Tab-540475';
const ORG_ANY_KEY = '0'; // AD_Org '*'
const EXTRA_WAIT_AFTER_NOTIFICATION_MS = 2000;

const sha256 = (buffer) => crypto.createHash('sha256').update(buffer).digest('hex');

/** Name, document type and org of the row as `ArchiveFileNameService.computePdfFileName` builds the file name from them. */
const expectedPdfName = async (row) => {
  const record = await getRecordData(OUTBOUND_LOG_WINDOW_ID, row.logId);
  const org = record.fieldsByName.AD_Org_ID.value;
  const docType = record.fieldsByName.C_DocType_ID.value;
  const documentNo = record.fieldsByName.DocumentNo.value;
  expect(docType, `C_Doc_Outbound_Log.C_DocType_ID of ${row.logId}`).toBeTruthy();
  const orgPart = org && String(org.key) !== ORG_ANY_KEY ? `${org.caption}-` : '';
  return `${orgPart}${docType.caption}-${documentNo}.pdf`;
};

/** SHA-256 of the row document's last archive (highest `AD_Archive_ID`) as the attachments endpoint delivers it. */
const lastArchiveSha256 = async (page, row) => {
  const archiveIds = await OutboundLogFixture.archiveIdsOf(row);
  expect(archiveIds.length, `archives of ${row.docTableName} ${row.recordId}`).toBeGreaterThan(0);
  const archiveId = Math.max(...archiveIds);
  const response = await page.request.get(`${WEBAPI_BASE_URL}/window/${row.docWindowId}/${row.recordId}/attachments/ARR_${archiveId}`);
  expect(response.ok(), `archive ${archiveId} of ${row.docTableName} ${row.recordId}: HTTP ${response.status()}`).toBeTruthy();
  return sha256(await response.body());
};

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

const rowLocatorOf = (page, row) => page.locator(`tr[data-testid="table-row-${row.logId}"]`);

/** Starts the downloads' capture: every `download` event of the page is saved into `outDir`. */
const startDownloadCapture = (page, outDir) => {
  fs.mkdirSync(outDir, { recursive: true });
  const saved = [];
  const pending = [];
  const onDownload = (download) => {
    pending.push(
      (async () => {
        const target = path.join(outDir, `${saved.length + pending.length}-${download.suggestedFilename()}`);
        await download.saveAs(target);
        saved.push({ name: download.suggestedFilename(), path: target, data: fs.readFileSync(target) });
      })()
    );
  };
  page.on('download', onDownload);
  return {
    /** Stops the capture, waits for the pending saves, returns the files. */
    stop: async () => {
      page.off('download', onDownload);
      await Promise.all(pending);
      return saved;
    },
  };
};

/** The selection's process run: starts "Download PDF" from the quick actions, returns the notification text and the downloads. */
const runDownloadPdf = async (page, outDir, expectedNotificationFragment) => {
  const capture = startDownloadCapture(page, outDir);
  await page.getByTestId('quick-action-dropdown-toggle').click();
  await page.getByTestId(DOWNLOAD_PROCESS_TESTID).click({ timeout: SLOW_ACTION_TIMEOUT });
  // The process has no parameters, so a start dialog may or may not appear.
  const startButton = page.getByTestId('process-modal-start-button');
  const isStartDialogShown = await startButton
    .waitFor({ state: 'visible', timeout: 3000 })
    .then(() => true)
    .catch(() => false);
  if (isStartDialogShown) {
    await startButton.click();
  }

  const notification = page.locator('.notification-content').filter({ hasText: expectedNotificationFragment }).first();
  await expect(notification, `notification containing "${expectedNotificationFragment}"`).toBeVisible({ timeout: VERY_SLOW_ACTION_TIMEOUT * 3 });
  const notificationText = (await notification.innerText()).trim();
  await page.waitForTimeout(EXTRA_WAIT_AFTER_NOTIFICATION_MS);
  const downloads = await capture.stop();
  return { notificationText, downloads };
};

/** Selects every row of the filtered list (the second click of the pagination link selects all pages' rows). */
const selectAllRows = async (page, totalCount) => {
  const link = page.locator('[title="Alt+A"]').first();
  await link.click(); // the whole page
  await link.click(); // all items
  await expect(page.locator('.pagination-link[title="Alt+A"]').locator('xpath=..').getByText(String(totalCount)).first()).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
};

const sendTests = [
  { language: 'en_US', label: 'English', sent: (n) => `PDFs sent as separate files: ${n}` },
  { language: 'de_DE', label: 'German', sent: (n) => `PDFs als einzelne Dateien gesendet: ${n}` },
];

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
  for (const { language, label, sent } of sendTests) {
    test(`3 selected rows, then all 20 rows are downloaded as separate PDFs (${label})`, async ({ page }, testInfo) => {
      allureMeta('Download PDF on selected outbound documents sends one file per PDF', language);
      test.setTimeout(600_000);

      // === TEST DATA: 7 orders, 7 shipments (of them), 6 invoices (of the first 6 orders) = 20 rows, 2 list pages ===
      const { bpartnerName, rows } = await OutboundLogFixture.createOutboundLogs({ language, orders: 7, shipments: 7, invoices: 6 });
      expect(rows).toHaveLength(20);
      await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);
      await expect(page.locator('tr[data-testid^="table-row-"]'), 'rows of list page 1').toHaveCount(15, { timeout: SLOW_ACTION_TIMEOUT });

      const checkState = language === 'en_US';
      const stateBefore = checkState ? await readLogState(rows) : null;

      // === (a) 3 rows of page 1 ===
      const selected = rows.slice(0, 3);
      await selectRows(selected.map((row) => rowLocatorOf(page, row)));
      const resultA = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads-a'), sent(3));
      expect(resultA.notificationText).toBe(sent(3));
      await expectDownloads(page, selected, resultA.downloads);

      // === (b) "select all": 20 rows over both pages ===
      await page.keyboard.press('Escape');
      await selectAllRows(page, 20);
      const resultB = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads-b'), sent(20));
      expect(resultB.notificationText).toBe(sent(20));
      await expectDownloads(page, rows, resultB.downloads);

      // === TC7: no data change (no print mark, no e-mail, no history line) ===
      if (checkState) {
        expect(await readLogState(rows), 'C_Doc_Outbound_Log.DateLastPrint, DateLastEMail and C_Doc_Outbound_Log_Line count after both runs').toEqual(stateBefore);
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
    const expectedOne = `PDFs sent as separate files: 4. Without PDF skipped (1): ${rows[1].documentNo}`;
    const resultOne = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads-one'), 'Without PDF skipped');
    expect(resultOne.notificationText).toBe(expectedOne);
    await expectDownloads(
      page,
      rows.filter((row) => row !== rows[1]),
      resultOne.downloads
    );

    // 2 rows, both without PDF: no file, only the skipped line
    await OutboundLogFixture.deactivateArchives(rows[3]);
    await page.keyboard.press('Escape');
    await selectRows([rowLocatorOf(page, rows[1]), rowLocatorOf(page, rows[3])]);
    const expectedNone = `Without PDF skipped (2): ${rows[1].documentNo}, ${rows[3].documentNo}`;
    const resultNone = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads-none'), 'Without PDF skipped');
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

    const result = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads'), 'PDFs sent as separate files');
    expect(result.notificationText).toBe('PDFs sent as separate files: 3');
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
    const expected = `PDFs sent as separate files: 8. Without PDF skipped (12): ${firstTen.join(', ')}, …`;
    const result = await runDownloadPdf(page, path.join(testInfo.outputDir, 'downloads'), 'Without PDF skipped');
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
