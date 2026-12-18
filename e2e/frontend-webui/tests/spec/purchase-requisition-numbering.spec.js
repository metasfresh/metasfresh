import { randomUUID } from 'node:crypto';
import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { Backend } from '../utils/Backend';
import { LoginPage } from '../utils/pages/LoginPage';
import { patchDocument } from '../utils/WebAPISetup';
import { getRecordData } from '../utils/WebAPIValidation';

const REQUISITION_WINDOW_ID = 322;
const REQUISITION_DOC_TYPE_ID = 1000018;
const WAREHOUSE_ID = 540008;
const PURCHASE_PRICE_LIST_ID = 540005;

const createAndReadRequisition = async (page, changes = []) => {
  const created = await patchDocument(page.request, REQUISITION_WINDOW_ID, 'NEW', null, null, [{ op: 'replace', path: 'C_DocType_ID', value: REQUISITION_DOC_TYPE_ID }, { op: 'replace', path: 'DateRequired', value: new Date(Date.now() + 7 * 86400000).toISOString().slice(0, 10) }, { op: 'replace', path: 'M_Warehouse_ID', value: WAREHOUSE_ID }, { op: 'replace', path: 'M_PriceList_ID', value: PURCHASE_PRICE_LIST_ID }, ...changes]);
  const id = String(created?.id);
  expect(id, `First save should return a requisition ID: ${JSON.stringify(created?.saveStatus)}`).toMatch(/^[1-9]\d*$/);

  const record = await getRecordData(REQUISITION_WINDOW_ID, id, { advanced: true });
  expect(record.saveStatus, `Requisition ${id} should be saved`).toMatchObject({ saved: true });
  expect(record.fieldsByName?.DocumentNo, `Requisition ${id} should expose DocumentNo`).toBeDefined();
  return { id, documentNo: record.fieldsByName.DocumentNo.value };
};

test.describe('Purchase requisition numbering (#5010)', () => {
  test.beforeEach(async ({ page }) => {
    // Login and WebAPI helpers use the page registered by the custom fixture.
    const masterdata = await Backend.createMasterdata({
      request: { login: { user: { language: 'en_US' } } },
    });
    await LoginPage.goto();
    await LoginPage.login(masterdata.login.user);
    await LoginPage.expectLoggedIn();
  });

  test('assigns distinct persisted numbers when DocumentNo is omitted from creation', async ({ page }) => {
    const first = await createAndReadRequisition(page);
    const second = await createAndReadRequisition(page);

    expect(second.id).not.toBe(first.id);
    for (const { id, documentNo } of [first, second]) {
      expect(documentNo, `Persisted DocumentNo of requisition ${id}`).toEqual(expect.stringMatching(/\S/));
      expect(documentNo.trim(), `Requisition ${id} still has a preliminary number`).not.toMatch(/^<.*>$/s);
    }
    expect(second.documentNo).not.toBe(first.documentNo);
  });

  test('preserves a manually supplied number on first save', async ({ page }) => {
    const documentNo = `REQ-${randomUUID().slice(0, 8)}`;
    const saved = await createAndReadRequisition(page, [{ op: 'replace', path: 'DocumentNo', value: documentNo }]);
    expect(saved.documentNo).toBe(documentNo);
  });
});
