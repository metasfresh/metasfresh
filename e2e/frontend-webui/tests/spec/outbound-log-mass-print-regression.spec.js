import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import pdfParse from 'pdf-parse';
import { OutboundLogFixture } from '../utils/OutboundLogFixture';
import { selectRows, SLOW_ACTION_TIMEOUT, VERY_SLOW_ACTION_TIMEOUT } from '../utils/common';

/**
 * Outbound Documents: mass print regression (TC8).
 *
 * Features tested (from Google Sheets):
 * - F36020: Outbound Documents
 *
 * Pins today's behaviour of the process C_Doc_Outbound_Log_MassPrint ("Mass Print PDF") on 2 selected rows
 * (1 sales order, 1 sales invoice): one merged PDF opens in a new browser tab (the process result of type
 * `openReport`, URL /process/<id>/print/<file>, content-type application/pdf) and the process summary
 * notification (shown for 5 s) appears.
 *
 * Data: one per-run business partner with 2 completed sales orders and the invoice of the first, created
 * through OutboundLogFixture (the documents' PDFs are what the process merges). The first order's row and the
 * invoice row are mass printed.
 *
 * The setup also smoke-checks the two fixture helpers on the second order's row: deactivateArchives
 * (AD_Archive.IsActive = false via the Archive window) and setOutboundLogActive
 * (C_Doc_Outbound_Log.IsActive via the frontendTesting endpoint).
 */

test.describe('Outbound Documents - mass print regression', () => {
  test('Mass Print PDF on 2 rows opens one merged PDF in a new tab (English)', async ({ page }) => {
    // === ALLURE METADATA ===
    allure.epic('E0280: Document and Email Management');
    allure.tag('F36020: Outbound Documents');
    allure.tag('F36020');
    allure.story('Mass Print PDF on selected outbound documents opens the merged PDF');
    allure.severity('critical');
    allure.parameter('Language', 'en_US');
    allure.tag('en_US');

    // 3 s polling of the async archive write (up to 180 s) plus document creation exceeds the 60 s default.
    test.setTimeout(600_000);

    // === TEST DATA: 2 orders and the invoice of the first: the first order's row and the invoice row are mass
    // printed, the second order's row is the extra row for the helper smoke checks ===
    const { bpartnerName, rows } = await OutboundLogFixture.createOutboundLogs({
      language: 'en_US',
      orders: 2,
      invoices: 1,
    });
    expect(rows).toHaveLength(3);
    const orderRows = rows.filter((row) => row.docTableName === 'C_Order');
    const invoiceRow = rows.find((row) => row.docTableName === 'C_Invoice');
    expect(orderRows).toHaveLength(2);
    expect(invoiceRow).toBeTruthy();
    const [orderRow, extraOrderRow] = orderRows;

    // === HELPER SMOKE CHECKS (on the extra row; the window must then no longer list it) ===
    const archiveIdsBefore = await OutboundLogFixture.archiveIdsOf(extraOrderRow);
    expect(archiveIdsBefore.length).toBeGreaterThan(0);
    await OutboundLogFixture.deactivateArchives(extraOrderRow);
    const archiveIdsAfter = await OutboundLogFixture.archiveIdsOf(extraOrderRow);
    expect(archiveIdsAfter, 'deactivated archives are no longer attached').toHaveLength(0);

    await OutboundLogFixture.setOutboundLogActive([extraOrderRow.logId], false);

    // === OPEN THE WINDOW, SELECT THE ORDER ROW AND THE INVOICE ROW ===
    await OutboundLogFixture.openFilteredOutboundLog(page, bpartnerName);
    const rowLocator = (row) => page.locator(`tr[data-testid="table-row-${row.logId}"]`);
    await expect(rowLocator(orderRow)).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    await expect(rowLocator(invoiceRow)).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    await expect(rowLocator(extraOrderRow), 'the inactive row is not listed').toHaveCount(0);
    await selectRows([rowLocator(orderRow), rowLocator(invoiceRow)]);

    // === RUN C_Doc_Outbound_Log_MassPrint ===
    const pagePromise = page.context().waitForEvent('page', { timeout: VERY_SLOW_ACTION_TIMEOUT * 3 });
    const pdfResponsePromise = page.context().waitForEvent('response', {
      predicate: (response) => /\/process\/[^/]+\/[^/]+\/print\//.test(response.url()),
      timeout: VERY_SLOW_ACTION_TIMEOUT * 3,
    });
    await page.getByTestId('quick-action-dropdown-toggle').click();
    await page.getByTestId('quick-action-C_Doc_Outbound_Log_MassPrint').click();
    // The process has no parameters, so a start dialog may or may not appear.
    const startButton = page.getByTestId('process-modal-start-button');
    const isStartDialogShown = await startButton
      .waitFor({ state: 'visible', timeout: 3000 })
      .then(() => true)
      .catch(() => false);
    if (isStartDialogShown) {
      await startButton.click();
    }

    // === ASSERT: a new tab opens and the print URL delivers one PDF ===
    // The tab itself stays on about:blank in headless Chromium (it has no PDF viewer, so the PDF navigation
    // becomes a download); the URL and the content type are therefore asserted on its response.
    await pagePromise;
    const pdfResponse = await pdfResponsePromise;
    expect(pdfResponse.url()).toMatch(/\/process\/.+\/print\//);
    expect(pdfResponse.status()).toBe(200);
    expect(pdfResponse.headers()['content-type']).toContain('application/pdf');
    // the body of a download navigation is not readable from the response: fetch the same URL once more
    const pdfBytes = await (await page.request.get(pdfResponse.url())).body();
    expect(pdfBytes.subarray(0, 5).toString()).toBe('%PDF-');
    // merged: the PDF holds both selected documents (one page each at least) and the invoice's number
    const pdfData = await pdfParse(Buffer.from(pdfBytes));
    expect(pdfData.numpages, 'pages of the merged PDF').toBeGreaterThanOrEqual(2);
    expect(pdfData.text, 'text of the merged PDF').toContain(invoiceRow.documentNo);
    allure.attachment('merged-mass-print.pdf', Buffer.from(pdfBytes), 'application/pdf');

    // === ASSERT: the process summary notification (5 s) is visible ===
    await expect(page.locator('.notification-content').first()).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
  });
});
