import { expect } from '@playwright/test';
import crypto from 'crypto';
import fs from 'fs';
import path from 'path';
import { Backend } from './Backend';
import { OutboundLogFixture, OUTBOUND_LOG_WINDOW_ID } from './OutboundLogFixture';
import { getRecordData, WEBAPI_BASE_URL } from './WebAPIValidation';
import { SLOW_ACTION_TIMEOUT, VERY_SLOW_ACTION_TIMEOUT } from './common';

/**
 * Helpers of the "Download PDF" specs (`C_Doc_Outbound_Log_DownloadPDF` on the Outbound Documents window):
 * the download capture, the process run, the select-all, and the expected name / bytes of a row's PDF.
 */

// bound as a view action (AD_Table_Process.WEBUI_ViewAction=Y), so it is in the view header's "Actions" menu (Alt+1)
export const DOWNLOAD_PROCESS_TESTID = 'action-C_Doc_Outbound_Log_DownloadPDF';
const ACTIONS_MENU = '.subheader-container';
// also bound as a quick action (AD_Table_Process.WEBUI_ViewQuickAction=Y), next to the default quick action Mass Print PDF
export const DOWNLOAD_QUICK_ACTION_TESTID = 'quick-action-C_Doc_Outbound_Log_DownloadPDF';

/** Opens the view header's "Actions" menu (Alt+1). */
export const openActionsMenu = async (page) => {
  // no click elsewhere first: it would clear the row selection the menu's preconditions are computed for
  await page.keyboard.press('Alt+1');
  await page.locator(ACTIONS_MENU).waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
};

/** Opens the quick-actions dropdown (the arrow next to the default quick-action button). */
export const openQuickActionsDropdown = async (page) => {
  await page.getByTestId('quick-action-dropdown-toggle').click();
};

/**
 * Closes the quick-actions dropdown and waits until it is gone. It has no Escape handling, and a click outside
 * clears the row selection (or is intercepted, as is the toggle while it is open): the toggle shortcut (Alt+L) closes it.
 */
export const closeQuickActionsDropdown = async (page) => {
  await page.keyboard.press('Alt+L');
  await page.locator('.quick-actions-dropdown').waitFor({ state: 'hidden', timeout: SLOW_ACTION_TIMEOUT });
};

export const closeActionsMenu = async (page) => {
  await page.keyboard.press('Escape');
  await page.locator(ACTIONS_MENU).waitFor({ state: 'hidden', timeout: SLOW_ACTION_TIMEOUT });
};
/**
 * The messages of "Download PDF" in `adLanguage` (AD_Message / AD_Message_Trl), formatted by the backend.
 * `shownDocumentNos` is the list as the message shows it (comma-separated, `, …` after the first 10).
 */
export const downloadPdfMessages = (adLanguage) => ({
  sentAsSeparateFiles: async (count) =>
    await Backend.formatADMessage({ adMessage: 'DownloadOutboundPdfs.SentAsSeparateFiles', adLanguage, params: [String(count)] }),
  sentAsOneZip: async (count) =>
    await Backend.formatADMessage({ adMessage: 'DownloadOutboundPdfs.SentAsOneZip', adLanguage, params: [String(count)] }),
  skippedWithoutPdf: async (count, shownDocumentNos) =>
    await Backend.formatADMessage({ adMessage: 'DownloadOutboundPdfs.SkippedWithoutPdf', adLanguage, params: [String(count), shownDocumentNos] }),
  tooManyRecordsSelected: async (maxSelectionSize) =>
    await Backend.formatADMessage({ adMessage: 'ProcessPreconditionsResolution_TooManyRecordsSelected', adLanguage, params: [maxSelectionSize] }),
});

const ORG_ANY_KEY = '0'; // AD_Org '*'
const EXTRA_WAIT_AFTER_NOTIFICATION_MS = 2000;

export const sha256 = (buffer) => crypto.createHash('sha256').update(buffer).digest('hex');

/** Name, document type and org of the row as `ArchiveFileNameService.computePdfFileName` builds the file name from them. */
export const expectedPdfName = async (row) => {
  const record = await getRecordData(OUTBOUND_LOG_WINDOW_ID, row.logId);
  const org = record.fieldsByName.AD_Org_ID.value;
  const docType = record.fieldsByName.C_DocType_ID.value;
  const documentNo = record.fieldsByName.DocumentNo.value;
  expect(docType, `C_Doc_Outbound_Log.C_DocType_ID of ${row.logId}`).toBeTruthy();
  const orgPart = org && String(org.key) !== ORG_ANY_KEY ? `${org.caption}-` : '';
  return `${orgPart}${docType.caption}-${documentNo}.pdf`;
};

/** SHA-256 of the row document's last archive (highest `AD_Archive_ID`) as the attachments endpoint delivers it. */
export const lastArchiveSha256 = async (page, row) => {
  const archiveIds = await OutboundLogFixture.archiveIdsOf(row);
  expect(archiveIds.length, `archives of ${row.docTableName} ${row.recordId}`).toBeGreaterThan(0);
  const archiveId = Math.max(...archiveIds);
  const response = await page.request.get(`${WEBAPI_BASE_URL}/window/${row.docWindowId}/${row.recordId}/attachments/ARR_${archiveId}`);
  expect(response.ok(), `archive ${archiveId} of ${row.docTableName} ${row.recordId}: HTTP ${response.status()}`).toBeTruthy();
  return sha256(await response.body());
};

export const rowLocatorOf = (page, row) => page.locator(`tr[data-testid="table-row-${row.logId}"]`);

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
    /** Number of downloads started so far (saved or still being saved). */
    count: () => pending.length,
    /** Stops the capture, waits for the pending saves, returns the files. */
    stop: async () => {
      page.off('download', onDownload);
      await Promise.all(pending);
      return saved;
    },
  };
};

/**
 * Confirms the start dialog of a process that has no parameters. A dialog that does not show up within 3 s is not an error.
 */
export const confirmStartDialogIfShown = async (page) => {
  const startButton = page.getByTestId('process-modal-start-button');
  const isStartDialogShown = await startButton
    .waitFor({ state: 'visible', timeout: 3000 })
    .then(() => true)
    .catch(() => false);
  if (isStartDialogShown) {
    await startButton.click();
  }
};

const DOWNLOAD_PAUSE_ALLOWANCE_MS = 1000; // per expected file, on top of the frontend's pause between the files (300 ms)
const MIN_DOWNLOADS_TIMEOUT_MS = 30_000;

/**
 * The selection's process run: starts "Download PDF" from the Actions menu, returns the notification text, the downloads and the menu caption of the process (the zip name starts with it; it is localized, so it is read here).
 *
 * The frontend starts the files one after another with a pause, so the run waits until `expectedCount` downloads
 * have started (at most 30 s + 1 s per file), then 2 s more to catch a surplus file, then returns every file.
 * A notification of an earlier run (it stays visible for 5 s) is waited out first, so the notification read
 * afterwards is the one of this run.
 *
 * @param {{expectedCount: number, notificationFragment: string}} expected
 */
export const runDownloadPdf = async (page, outDir, { expectedCount, notificationFragment }) => {
  await expect(page.locator('.notification-content'), 'notifications of an earlier run are gone').toHaveCount(0, { timeout: SLOW_ACTION_TIMEOUT });
  const capture = startDownloadCapture(page, outDir);
  await openActionsMenu(page);
  const processItem = page.getByTestId(DOWNLOAD_PROCESS_TESTID);
  const processCaption = (await processItem.innerText()).trim();
  await processItem.click({ timeout: SLOW_ACTION_TIMEOUT });
  await confirmStartDialogIfShown(page);

  const notification = page.locator('.notification-content').filter({ hasText: notificationFragment }).first();
  await expect(notification, `notification containing "${notificationFragment}"`).toBeVisible({ timeout: VERY_SLOW_ACTION_TIMEOUT * 3 });
  const notificationText = (await notification.innerText()).trim();
  await expect
    .poll(() => capture.count(), {
      message: `downloads started (expected ${expectedCount})`,
      timeout: MIN_DOWNLOADS_TIMEOUT_MS + expectedCount * DOWNLOAD_PAUSE_ALLOWANCE_MS,
      intervals: [250],
    })
    .toBeGreaterThanOrEqual(expectedCount);
  await page.waitForTimeout(EXTRA_WAIT_AFTER_NOTIFICATION_MS);
  const downloads = await capture.stop();
  return { notificationText, downloads, processCaption };
};

/** Selects every row of the filtered list (the second click of the pagination link selects all pages' rows). */
export const selectAllRows = async (page, totalCount) => {
  const link = page.locator('[title="Alt+A"]').first();
  await link.click(); // the whole page
  await link.click(); // all items
  await expect(page.locator('tr.row-selected').first(), 'rows of the page are selected').toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
  await expect(page.locator('.pagination-link[title="Alt+A"]').locator('xpath=..').getByText(String(totalCount)).first()).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
};
