import { expect } from '@playwright/test';
import { Backend, getBackendBaseUrl } from './Backend';
import { LoginPage } from './pages/LoginPage';
import { DashboardPage } from './pages/DashboardPage';
import { FRONTEND_BASE_URL, getPage, SLOW_ACTION_TIMEOUT, VERY_SLOW_ACTION_TIMEOUT } from './common';
import { WEBAPI_BASE_URL } from './WebAPIValidation';
import { SALES_ORDER_WINDOW_ID, SALES_INVOICE_WINDOW_ID, SHIPMENT_WINDOW_ID } from './WindowIds';

/**
 * Test data for the Outbound Documents window (`C_Doc_Outbound_Log`, window 540170): one per-run business
 * partner with completed sales orders, shipments and invoices. Each completed document gets its `AD_Archive`
 * and its `C_Doc_Outbound_Log` row asynchronously, so the creation waits until the expected rows are listed.
 */

export const OUTBOUND_LOG_WINDOW_ID = 540170;
export const ARCHIVE_WINDOW_ID = 540176;

const ROW_TIMEOUT_MS = 180_000;

/** `C_Doc_Outbound_Log.AD_Table_ID` (as listed by the window) -> document table and the window that shows the document */
const DOC_TABLES = {
  259: { docTableName: 'C_Order', docWindowId: SALES_ORDER_WINDOW_ID },
  319: { docTableName: 'M_InOut', docWindowId: SHIPMENT_WINDOW_ID },
  318: { docTableName: 'C_Invoice', docWindowId: SALES_INVOICE_WINDOW_ID },
};

const buildMasterdataRequest = ({ language, orders, shipments, invoices }) => {
  if (shipments > orders || invoices > orders) {
    throw new Error(`shipments (${shipments}) and invoices (${invoices}) are created from the orders, so each needs at most ${orders}`);
  }
  const request = {
    login: { user: { language } },
    // invoiceRule 'I' (Immediate): the invoice does not depend on a delivery, so orders, shipments and invoices
    // can be requested independently of each other.
    bpartners: { C1: { isCustomer: true, isSoPriceList: true, invoiceRule: 'I' } },
    products: { P1: { name: 'OUTLOG', type: 'Item', prices: [{ price: 10.0, currencyCode: 'EUR' }] } },
    warehouses: { wh: {} },
    salesOrders: {},
    shipments: {},
    invoices: {},
  };
  for (let i = 1; i <= orders; i++) {
    request.salesOrders[`SO${i}`] = {
      bpartner: 'C1',
      warehouse: 'wh',
      datePromised: new Date(Date.now() + 24 * 60 * 60 * 1000).toISOString(),
      lines: [{ product: 'P1', qty: 1 }],
    };
  }
  for (let i = 1; i <= shipments; i++) {
    request.shipments[`SH${i}`] = { salesOrder: `SO${i}` };
  }
  for (let i = 1; i <= invoices; i++) {
    request.invoices[`INV${i}`] = { salesOrder: `SO${i}` };
  }
  return request;
};

/** Rows of the Outbound Documents window of one business partner, in the order the window lists them. */
const fetchOutboundLogRows = async (page, bpartnerId) => {
  const createViewResponse = await page.request.post(`${WEBAPI_BASE_URL}/documentView/${OUTBOUND_LOG_WINDOW_ID}`, {
    data: {
      documentType: String(OUTBOUND_LOG_WINDOW_ID),
      viewType: 'grid',
      filters: [
        {
          filterId: 'default',
          parameters: [
            { parameterName: 'C_BPartner_ID', value: String(bpartnerId) },
            { parameterName: 'DocStatus', value: 'CO' },
            { parameterName: 'IsActive', value: true },
          ],
        },
      ],
    },
  });
  expect(createViewResponse.ok(), `create outbound log view: HTTP ${createViewResponse.status()}`).toBeTruthy();
  const { viewId } = await createViewResponse.json();

  const rowsResponse = await page.request.get(`${WEBAPI_BASE_URL}/documentView/${OUTBOUND_LOG_WINDOW_ID}/${viewId}?firstRow=0&pageLength=100`);
  expect(rowsResponse.ok(), `read outbound log view: HTTP ${rowsResponse.status()}`).toBeTruthy();
  const { result } = await rowsResponse.json();

  return result.map((row) => {
    const tableId = Number(row.fieldsByName.AD_Table_ID.value.key);
    const docTable = DOC_TABLES[tableId];
    expect(docTable, `unexpected AD_Table_ID ${tableId} in outbound log row ${row.id}`).toBeTruthy();
    return {
      logId: Number(row.id),
      documentNo: row.fieldsByName.DocumentNo.value,
      docTableName: docTable.docTableName,
      docWindowId: docTable.docWindowId,
      recordId: Number(row.fieldsByName.Record_ID.value),
    };
  });
};

export const OutboundLogFixture = {
  /**
   * Creates a per-run business partner with `orders` completed sales orders, `shipments` completed shipments
   * (of the first orders) and `invoices` invoices (of the first orders), logs in, and waits until the Outbound
   * Documents window lists one row per document.
   *
   * @returns {Promise<{bpartnerName: string, rows: Array<{logId: number, documentNo: string, docTableName: string, docWindowId: number, recordId: number}>}>}
   */
  createOutboundLogs: async ({ language = 'en_US', orders = 0, shipments = 0, invoices = 0 }) => {
    const page = getPage();
    const masterdata = await Backend.createMasterdata({
      request: buildMasterdataRequest({ language, orders, shipments, invoices }),
    });
    // No explicit name: C_BPartner.Name defaults to its Value.
    const bpartner = masterdata.bpartners.C1;

    await LoginPage.goto();
    await LoginPage.login(masterdata.login.user);
    await DashboardPage.expectVisible();

    const expectedCount = orders + shipments + invoices;
    let rows = [];
    try {
      await expect
        .poll(
          async () => {
            rows = await fetchOutboundLogRows(page, bpartner.id);
            return rows.length;
          },
          {
            message: `outbound log rows (orders ${orders}, shipments ${shipments}, invoices ${invoices}) of ${bpartner.bpartnerCode}`,
            timeout: ROW_TIMEOUT_MS,
            intervals: [3000],
          }
        )
        .toBe(expectedCount);
    } catch (error) {
      throw new Error(`${error.message}\nOutbound log rows found: ${JSON.stringify(rows)}`);
    }

    return { bpartnerName: bpartner.bpartnerCode, rows };
  },

  /** Sets `C_Doc_Outbound_Log.IsActive` of the given rows via the frontendTesting endpoint. */
  setOutboundLogActive: async (logIds, isActive) => {
    const response = await getPage().request.post(`${await getBackendBaseUrl()}/frontendTesting/docOutboundLog/active`, {
      data: { docOutboundLogIds: logIds, active: isActive },
      headers: { 'Content-Type': 'application/json' },
    });
    expect(response.ok(), `set C_Doc_Outbound_Log.IsActive=${isActive} of ${logIds}: HTTP ${response.status()} ${await response.text()}`).toBeTruthy();
  },

  /** The `AD_Archive_ID`s of the document of the row (attachment entries `ARR_<id>`). */
  archiveIdsOf: async (row) => {
    const response = await getPage().request.get(`${WEBAPI_BASE_URL}/window/${row.docWindowId}/${row.recordId}/attachments`);
    expect(response.ok(), `attachments of ${row.docTableName} ${row.recordId}: HTTP ${response.status()}`).toBeTruthy();
    const entries = await response.json();
    return entries
      .filter((entry) => entry.id && String(entry.id).startsWith('ARR_'))
      .map((entry) => Number(String(entry.id).substring('ARR_'.length)));
  },

  /** Sets `AD_Archive.IsActive` = false for the archives of the row's document, as a user does in the Archive window (540176). */
  deactivateArchives: async (row) => {
    const page = getPage();
    const archiveIds = await OutboundLogFixture.archiveIdsOf(row);
    expect(archiveIds.length, `archives of ${row.docTableName} ${row.recordId}`).toBeGreaterThan(0);
    for (const archiveId of archiveIds) {
      const response = await page.request.patch(`${WEBAPI_BASE_URL}/window/${ARCHIVE_WINDOW_ID}/${archiveId}`, {
        data: [{ op: 'replace', path: 'IsActive', value: false }],
        headers: { 'Content-Type': 'application/json' },
      });
      expect(response.ok(), `PATCH Archive ${archiveId} IsActive=false: HTTP ${response.status()} ${await response.text()}`).toBeTruthy();
    }
  },

  /** Opens the Outbound Documents window (540170) in the UI, filtered by the business partner. */
  openFilteredOutboundLog: async (page, bpartnerName) => {
    await page.goto(`${FRONTEND_BASE_URL}/window/${OUTBOUND_LOG_WINDOW_ID}`);
    await page.locator('.document-list-wrapper, .document-list').waitFor({ state: 'visible', timeout: VERY_SLOW_ACTION_TIMEOUT });

    // The default filter (Status, Active) is the second filter button; its panel holds the Business Partner lookup.
    await page.locator('.filters-not-frequent .btn-filter').click();
    const lookupInput = page.locator('#lookup_C_BPartner_ID input');
    await lookupInput.waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
    await lookupInput.fill(bpartnerName);
    await page.locator('.input-dropdown-list-option').filter({ hasText: bpartnerName }).first().click();
    await page.getByTestId('filter-apply-button').click();
    await page.locator('.filters-overlay').waitFor({ state: 'detached', timeout: SLOW_ACTION_TIMEOUT });
    await page.locator('tr[data-testid^="table-row-"]').first().waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
  },
};
