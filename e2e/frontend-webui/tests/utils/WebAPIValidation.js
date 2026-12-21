import { getPage } from './common';
import { expect } from '@playwright/test';

/**
 * WebAPI Validation Utilities
 *
 * These utilities help verify record state and validation by querying the metasfresh WebAPI.
 * They're essential for ensuring records are properly saved before attempting to add child records.
 *
 * CRITICAL: Record Validity Check
 * ===============================
 * The WebAPI returns a `valid` field in the response. If `valid: false`, changes made in the
 * UI WILL NOT BE SAVED. Always call `assertRecordIsValid()` before attempting to modify records.
 *
 * Key Concept:
 * - Records must be VALID before changes can be saved
 * - Records must be SAVED before child records (tabs) can be added
 * - WebAPI provides complete validation status including mandatory fields
 * - Auto-fill: Some mandatory fields are auto-set when key fields (like C_BPartner) are filled
 *
 * Usage Pattern:
 * 1. Navigate to record
 * 2. **MANDATORY**: Call assertRecordIsValid() - if valid=false, changes won't save!
 * 3. Fill parent record fields (e.g., Business Partner in Sales Order)
 * 4. Check validation status via getRecordData()
 * 5. Fill any remaining mandatory fields
 * 6. Verify record is saved via waitForRecordSaved()
 * 7. Only then proceed to add child records (order lines, etc.)
 */

export const WEBAPI_BASE_URL = process.env.WEBAPI_BASE_URL || 'http://localhost:8080/rest/api';

/**
 * Get a window's LIST-VIEW layout (grid columns + filter descriptors) from the WebAPI.
 *
 * This is the language-invariant way to assert what the backend actually builds for a list view:
 * grid columns arrive as `elements[].fields[].field` and filter parameters as
 * `filters[].parameters[].parameterName` — both are AD_Column ColumnNames, not localized captions.
 *
 * @param {number|string} windowId - AD_Window_ID (e.g., 140 for Product)
 * @param {string} viewType - 'grid' (default) or 'list'
 * @returns {Promise<Object>} the view layout JSON
 */
export async function getViewLayout(windowId, viewType = 'grid') {
  const page = getPage();

  const response = await page.request.get(
      `${WEBAPI_BASE_URL}/documentView/${windowId}/layout?viewType=${viewType}`,
      { headers: { 'Content-Type': 'application/json' } },
  );

  if (!response.ok()) {
    throw new Error(`HTTP ${response.status()}: ${response.statusText()} — view layout of window ${windowId}`);
  }

  return await response.json();
}

/**
 * Grid column ColumnNames of a view layout (see {@link getViewLayout}).
 * @returns {string[]}
 */
export function getViewLayoutColumnNames(layout) {
  return (layout.elements || []).flatMap((element) => (element.fields || []).map((field) => field.field));
}

/**
 * Filter parameter ColumnNames of a view layout (see {@link getViewLayout}).
 *
 * The backend nests the standard filter descriptors one level deeper than a filter group:
 * `filters[].includedFilters[].parameters[]`. A filter group's own `parameters[]` is normally empty,
 * so BOTH levels are collected here — reading only the outer one silently yields an empty list and
 * turns every "is this field filterable?" assertion into a false negative.
 *
 * @returns {string[]}
 */
export function getViewLayoutFilterParameterNames(layout) {
  const parameterNames = (parameters) => (parameters || []).map((param) => param.parameterName);

  return (layout.filters || []).flatMap((filter) => [
    ...parameterNames(filter.parameters),
    ...(filter.includedFilters || []).flatMap((includedFilter) => parameterNames(includedFilter.parameters)),
  ]);
}

/**
 * Get a window's SINGLE-RECORD (detail) layout from the WebAPI.
 *
 * Unlike {@link getViewLayout} (the list/grid layout), this is the detail-form layout the desktop
 * frontend renders field labels from. Elements arrive nested under
 * `sections[].columns[].elementGroups[].elementsLine[].elements[]`; each element carries its
 * localized `caption` (the AD_Element_Trl.Name for the SESSION's AD_Language — exactly the caption
 * the frontend paints as the field's `label.form-control-label`) and its `fields[].field` (the
 * language-invariant AD_Column ColumnName).
 *
 * @param {number|string} windowId - AD_Window_ID (e.g., 344 for Product Costs)
 * @returns {Promise<Object>} the window layout JSON
 */
export async function getWindowLayout(windowId) {
  const page = getPage();

  const response = await page.request.get(
      `${WEBAPI_BASE_URL}/window/${windowId}/layout`,
      { headers: { 'Content-Type': 'application/json' } },
  );

  if (!response.ok()) {
    throw new Error(`HTTP ${response.status()}: ${response.statusText()} — window layout of ${windowId}`);
  }

  return await response.json();
}

/**
 * The localized field LABEL the backend serves for a given ColumnName in a window's detail layout
 * (see {@link getWindowLayout}) — i.e. the AD_Element_Trl.Name in the current session's AD_Language,
 * which is exactly the caption the frontend renders. Returns `undefined` if the field is not laid out.
 *
 * This is the language-INDEPENDENT source of truth for a field's label: the expectation is fetched
 * per session/language at runtime from the backend, never hardcoded per language. Use it to assert a
 * rendered label without pinning a caption string literal (see
 * `e2e/frontend-webui/CLAUDE.md` § "Specs MUST be language-independent").
 *
 * @param {Object} layout - a layout object from {@link getWindowLayout}
 * @param {string} fieldName - AD_Column ColumnName (e.g. 'CoProductCostDistributionPercent')
 * @returns {string|undefined} the element caption, or undefined if the field is not in the layout
 */
export function getFieldLabelFromLayout(layout, fieldName) {
  let found;

  const walk = (node) => {
    if (found !== undefined || node == null) {
      return;
    }
    if (Array.isArray(node)) {
      node.forEach(walk);
      return;
    }
    if (typeof node === 'object') {
      const fields = node.fields;
      if (
        Array.isArray(fields) &&
        fields.some((f) => f && f.field === fieldName) &&
        typeof node.caption === 'string'
      ) {
        found = node.caption;
        return;
      }
      Object.values(node).forEach(walk);
    }
  };

  walk(layout);
  return found;
}

/**
 * Get the related-document references of a record (the Alt+6 "related documents" list) from the WebAPI.
 *
 * Reads the same server-sent-events endpoint the WebUI uses; the stream ends with a COMPLETED event,
 * so the whole response body is available once the request returns.
 *
 * @param {string} windowId - Window ID
 * @param {string} recordId - Record ID
 * @param {string} [tabId] - Tab ID; with `rowId`, reads the references of that included row instead of the document
 * @param {string} [rowId] - Row ID within the tab (requires `tabId`; exactly one of the two throws)
 * @returns {Promise<Object[]>} the references (`internalName`, `id`, `targetWindowId`, `documentsCount`, ...)
 */
export async function getDocumentReferences(windowId, recordId, tabId, rowId) {
  if ((tabId == null) !== (rowId == null)) {
    // one of the two alone would silently read the references of the whole document instead of the row's
    throw new Error(`getDocumentReferences(${windowId}, ${recordId}): pass both tabId and rowId (row references) or neither (document references); got tabId=${tabId}, rowId=${rowId}`);
  }
  const page = getPage();

  const included = tabId != null ? `/${tabId}/${rowId}` : '';
  const response = await page.request.get(`${WEBAPI_BASE_URL}/window/${windowId}/${recordId}${included}/references/sse`, {
    headers: { Accept: 'text/event-stream' },
  });
  if (!response.ok()) {
    throw new Error(`HTTP ${response.status()} reading references of window ${windowId} record ${recordId}${included}`);
  }

  const events = (await response.text())
    .split('\n')
    .filter((line) => line.startsWith('data:'))
    .map((line) => JSON.parse(line.substring('data:'.length).trim()));
  if (!events.some((event) => event.type === 'COMPLETED')) {
    throw new Error(`References stream of window ${windowId} record ${recordId}${included} ended without its COMPLETED event`);
  }
  return events
    .filter((event) => event.type === 'PARTIAL_RESULT' && event.partialGroup)
    .flatMap((event) => event.partialGroup.references || []);
}

/**
 * Get the accounting facts (Fact_Acct rows) a document was posted with, read through its "Accounting facts"
 * related-document reference — the same path the WebUI's Alt+6 zoom takes. Independent of whether the
 * document's window shows a Posted field.
 *
 * @param {string} windowId - Window ID of the posted document
 * @param {string} recordId - Record ID of the posted document
 * The server lists a reference only when it has at least one record, so "no Fact_Acct reference" means "no facts
 * (yet)": an unposted document and one whose facts reference is not configured look the same here. A test that
 * expects facts is the positive control for the latter.
 *
 * @returns {Promise<Object[]>} the fact rows' `fieldsByName`; empty while the document has no facts
 */
export async function getAccountingFacts(windowId, recordId) {
  const page = getPage();

  const reference = (await getDocumentReferences(windowId, recordId)).find((ref) => ref.internalName === 'Fact_Acct');
  if (!reference || !reference.documentsCount) {
    return [];
  }

  const viewResponse = await page.request.post(`${WEBAPI_BASE_URL}/documentView/${reference.targetWindowId}`, {
    data: {
      documentType: String(reference.targetWindowId),
      viewType: 'grid',
      referencing: { documentType: String(windowId), documentId: String(recordId), referenceId: reference.id },
    },
  });
  if (!viewResponse.ok()) {
    throw new Error(`HTTP ${viewResponse.status()} creating the accounting facts view of window ${windowId} record ${recordId}`);
  }
  const { viewId } = await viewResponse.json();

  const rowsResponse = await page.request.get(
    `${WEBAPI_BASE_URL}/documentView/${reference.targetWindowId}/${viewId}?firstRow=0&pageLength=500`
  );
  if (!rowsResponse.ok()) {
    throw new Error(`HTTP ${rowsResponse.status()} reading the accounting facts of window ${windowId} record ${recordId}`);
  }
  const rows = (await rowsResponse.json()).result || [];
  if (rows.length !== reference.documentsCount) {
    throw new Error(
      `Accounting facts view of window ${windowId} record ${recordId} returned ${rows.length} rows, its reference counts ${reference.documentsCount}`
    );
  }
  return rows.map((row) => row.fieldsByName);
}

/**
 * Get complete record data including validation status from WebAPI.
 *
 * @param {string} windowId - Window ID (e.g., '143' for Sales Order)
 * @param {string} recordId - Record ID (e.g., '1000020')
 * @param {Object} [options]
 * @param {boolean} [options.advanced=false] - also return the fields that only the record's Advanced Edit shows
 *   (the plain GET leaves them out of fieldsByName)
 * @returns {Promise<Object>} Record data including fieldsByName, validStatus, saveStatus, includedTabsInfo
 *
 * @example
 * const recordData = await getRecordData('143', '1000020');
 * console.log('Is saved:', recordData.saveStatus.saved);
 * console.log('Can add lines:', recordData.includedTabsInfo['AD_Tab-187'].allowCreateNew);
 * const withAdvancedFields = await getRecordData('167', '1000004', { advanced: true });
 */
export async function getRecordData(windowId, recordId, { advanced = false } = {}) {
  try {
    const page = getPage();

    // Use Playwright's page.request to make API call with browser's cookies
    const response = await page.request.get(`${WEBAPI_BASE_URL}/window/${windowId}/${recordId}${advanced ? '?advanced=true' : ''}`, {
      headers: {
        'Content-Type': 'application/json',
      },
    });

    if (!response.ok()) {
      throw new Error(`HTTP ${response.status()}: ${response.statusText()}`);
    }

    const data = await response.json();

    // Response is an array with one element (the record)
    const recordData = data[0];
    return recordData;
  } catch (error) {
    console.error(`Failed to fetch record data for window ${windowId}, record ${recordId}:`, error.message);
    throw error;
  }
}

/**
 * MANDATORY: Assert that a record is valid before attempting to modify it.
 *
 * CRITICAL: If `valid: false`, changes made in the UI WILL NOT BE SAVED!
 * This is a common cause of silent failures in E2E tests.
 *
 * @param {string} windowId - Window ID (e.g., '123' for Business Partner)
 * @param {string} recordId - Record ID
 * @param {string} [context] - Optional context for error message (e.g., 'before setting PO_PaymentTerm_ID')
 * @throws {Error} If record is not valid
 *
 * @example
 * // ALWAYS call this before modifying a record via API
 * await assertRecordIsValid('123', bpartnerId, 'before API modification');
 * // Note: UI-based methods like BusinessPartnerPage.setPOPaymentTerm() handle this internally
 */
export async function assertRecordIsValid(windowId, recordId, context = '') {
  const recordData = await getRecordData(windowId, recordId);

  const isValid = recordData.valid === true || recordData.validStatus?.valid === true;
  const reason = recordData.validStatus?.reason || 'Unknown reason';

  if (!isValid) {
    const contextMsg = context ? ` (${context})` : '';
    const errorMsg = `Record ${windowId}/${recordId} is NOT VALID${contextMsg}. Reason: ${reason}. Changes will NOT be saved!`;
    console.error(errorMsg);

    // Log additional details for debugging
    if (recordData.validStatus) {
      console.error('validStatus:', JSON.stringify(recordData.validStatus, null, 2));
    }

    // Collect invalid fields for detailed error
    const invalidFields = [];
    if (recordData.fieldsByName) {
      for (const [fieldName, fieldData] of Object.entries(recordData.fieldsByName)) {
        if (fieldData.validStatus && !fieldData.validStatus.valid) {
          invalidFields.push(`${fieldName}: ${fieldData.validStatus.reason}`);
        }
      }
    }
    if (invalidFields.length > 0) {
      console.error('Invalid fields:', invalidFields.join(', '));
    }

    throw new Error(errorMsg);
  }

  console.log(`Record ${windowId}/${recordId} is VALID${context ? ` (${context})` : ''}`);
  return true;
}

/**
 * Get complete record data for an INCLUDED (child-tab) row from the WebAPI.
 *
 * The included-row endpoint is /window/{windowId}/{parentId}/{tabId}/{rowId}
 * (the top-level {@link getRecordData} hits /window/{windowId}/{recordId}). Use this
 * to read a child-tab row back as the system of record — e.g. asserting a persisted
 * value key: `(await getIncludedRecordData(...)).fieldsByName.<Col>.value.key`.
 *
 * @param {string} windowId - Parent window ID (e.g. '123' for Business Partner)
 * @param {string} parentId - Parent record ID (e.g. the C_BPartner_ID)
 * @param {string} tabId - Included tab ID (e.g. 'AD_Tab-540653')
 * @param {string} rowId - Included row ID
 * @returns {Promise<Object>} Row data including fieldsByName, validStatus, saveStatus
 *
 * @example
 * const row = await getIncludedRecordData('123', bpartnerId, 'AD_Tab-540653', rowId);
 * expect(row.fieldsByName.IsAutoPrint.value.key).toBe('Y');
 */
export async function getIncludedRecordData(windowId, parentId, tabId, rowId) {
  try {
    const page = getPage();

    const response = await page.request.get(
      `${WEBAPI_BASE_URL}/window/${windowId}/${parentId}/${tabId}/${rowId}`,
      { headers: { 'Content-Type': 'application/json' } }
    );

    if (!response.ok()) {
      throw new Error(`HTTP ${response.status()}: ${response.statusText()}`);
    }

    const data = await response.json();

    // The included-row endpoint may return the row directly or wrapped in a
    // single-element array; unwrap defensively.
    return Array.isArray(data) ? data[0] : data;
  } catch (error) {
    console.error(
      `Failed to fetch included record data for window ${windowId}, parent ${parentId}, tab ${tabId}, row ${rowId}:`,
      error.message
    );
    throw error;
  }
}

/**
 * Get validation status for a record.
 *
 * @param {string} windowId - Window ID
 * @param {string} recordId - Record ID
 * @returns {Promise<Object>} Validation status { valid, reason, fieldName, missingFields }
 *
 * @example
 * const validation = await getValidationStatus('143', '1000020');
 * if (!validation.valid) {
 *   console.log('Missing fields:', validation.missingFields);
 *   console.log('Reason:', validation.reason);
 * }
 */
export async function getValidationStatus(windowId, recordId) {
  const recordData = await getRecordData(windowId, recordId);

  const validation = {
    valid: recordData.validStatus?.valid || false,
    reason: recordData.validStatus?.reason || null,
    fieldName: recordData.validStatus?.fieldName || null,
    missingFields: [],
  };

  // Collect all invalid mandatory fields
  if (recordData.fieldsByName) {
    for (const [fieldName, fieldData] of Object.entries(recordData.fieldsByName)) {
      if (
        fieldData.mandatory &&
        fieldData.validStatus &&
        !fieldData.validStatus.valid &&
        fieldData.validStatus.reason &&
        fieldData.validStatus.reason !== 'not validated yet'
      ) {
        validation.missingFields.push({
          field: fieldName,
          caption: fieldData.field,
          reason: fieldData.validStatus.reason,
          value: fieldData.value,
        });
      }
    }
  }

  return validation;
}

/**
 * Get save status for a record.
 *
 * @param {string} windowId - Window ID
 * @param {string} recordId - Record ID
 * @returns {Promise<Object>} Save status { saved, presentInDatabase, hasChanges, error, reason }
 *
 * @example
 * const saveStatus = await getSaveStatus('143', '1000020');
 * if (!saveStatus.saved) {
 *   console.log('Record not saved:', saveStatus.reason);
 * }
 */
export async function getSaveStatus(windowId, recordId) {
  const recordData = await getRecordData(windowId, recordId);
  return recordData.saveStatus || {};
}

/**
 * Check if a tab allows creating new records.
 * This is essential before attempting to add child records (e.g., order lines).
 *
 * @param {string} windowId - Window ID
 * @param {string} recordId - Record ID
 * @param {string} tabId - Tab ID (e.g., 'AD_Tab-187' for Sales Order Lines)
 * @returns {Promise<Object>} Tab info { allowCreateNew, allowCreateNewReason, allowDelete }
 *
 * @example
 * const tabInfo = await getTabInfo('143', '1000020', 'AD_Tab-187');
 * if (!tabInfo.allowCreateNew) {
 *   console.log('Cannot add lines:', tabInfo.allowCreateNewReason);
 *   // Common reason: "ParentDocumentNew" - parent must be saved first
 * }
 */
export async function getTabInfo(windowId, recordId, tabId) {
  const recordData = await getRecordData(windowId, recordId);

  if (!recordData.includedTabsInfo || !recordData.includedTabsInfo[tabId]) {
    throw new Error(`Tab ${tabId} not found in window ${windowId} record ${recordId}`);
  }

  return recordData.includedTabsInfo[tabId];
}

/**
 * Fetch the included-tab rows of a record: GET /window/{windowId}/{recordId}/{tabId}
 * (WindowRestController). Returns the array of row documents (each with fieldsByName).
 *
 * The endpoint's JSON body is a JSONDocumentList ({ result, missingIds, orderBys }), not a
 * bare array — unwrap `.result`.
 *
 * @param {string|number} windowId - Window ID
 * @param {string|number} recordId - Record ID
 * @param {string} tabId - Tab ID (e.g., 'AD_Tab-187' for Sales Order Lines)
 * @returns {Promise<Array>} Array of row documents (each with fieldsByName)
 */
export async function getTabRows(windowId, recordId, tabId) {
  try {
    const page = getPage();
    const response = await page.request.get(
      `${WEBAPI_BASE_URL}/window/${windowId}/${recordId}/${tabId}`,
      { headers: { 'Content-Type': 'application/json' } }
    );
    if (!response.ok()) {
      throw new Error(`HTTP ${response.status()} fetching rows of ${windowId}/${recordId}/${tabId}`);
    }
    const data = await response.json();
    return data.result;
  } catch (error) {
    console.error(`Failed to fetch tab rows for window ${windowId}, record ${recordId}, tab ${tabId}:`, error.message);
    throw error;
  }
}

/**
 * Wait for a record to be saved (with retries).
 * Useful after filling mandatory fields and triggering save.
 *
 * @param {string} windowId - Window ID
 * @param {string} recordId - Record ID
 * @param {Object} options - Options { maxRetries: 10, retryDelayMs: 500 }
 * @returns {Promise<boolean>} True if saved, throws error if timeout
 *
 * @example
 * // After filling fields and triggering save
 * await waitForRecordSaved('143', '1000020');
 * // Now safe to add order lines
 */
export async function waitForRecordSaved(windowId, recordId, options = {}) {
  const { maxRetries = 10, retryDelayMs = 500 } = options;

  for (let i = 0; i < maxRetries; i++) {
    const saveStatus = await getSaveStatus(windowId, recordId);

    if (saveStatus.saved && !saveStatus.error) {
      console.log(`Record ${windowId}/${recordId} is saved (attempt ${i + 1}/${maxRetries})`);
      return true;
    }

    if (saveStatus.error) {
      const validation = await getValidationStatus(windowId, recordId);
      throw new Error(
        `Record ${windowId}/${recordId} has validation errors: ${saveStatus.reason}. Missing fields: ${JSON.stringify(validation.missingFields)}`
      );
    }

    console.log(
      `Waiting for record ${windowId}/${recordId} to be saved (attempt ${i + 1}/${maxRetries}): ${saveStatus.reason || 'not yet saved'}`
    );
    await new Promise((resolve) => setTimeout(resolve, retryDelayMs));
  }

  const validation = await getValidationStatus(windowId, recordId);
  throw new Error(
    `Timeout waiting for record ${windowId}/${recordId} to be saved after ${maxRetries} retries. Missing fields: ${JSON.stringify(validation.missingFields)}`
  );
}

/**
 * Wait for a tab to allow creating new records (with retries).
 * Essential before attempting to add child records like order lines.
 *
 * @param {string} windowId - Window ID
 * @param {string} recordId - Record ID
 * @param {string} tabId - Tab ID
 * @param {Object} options - Options { maxRetries: 10, retryDelayMs: 500 }
 * @returns {Promise<boolean>} True if tab allows new records, throws error if timeout
 *
 * @example
 * // Before adding order lines
 * await waitForTabAllowsNew('143', '1000020', 'AD_Tab-187');
 * // Now safe to add order lines
 */
export async function waitForTabAllowsNew(windowId, recordId, tabId, options = {}) {
  const { maxRetries = 10, retryDelayMs = 500 } = options;

  for (let i = 0; i < maxRetries; i++) {
    const tabInfo = await getTabInfo(windowId, recordId, tabId);

    if (tabInfo.allowCreateNew) {
      console.log(`Tab ${tabId} in record ${windowId}/${recordId} allows creating new records (attempt ${i + 1}/${maxRetries})`);
      return true;
    }

    console.log(
      `Waiting for tab ${tabId} to allow new records (attempt ${i + 1}/${maxRetries}): ${tabInfo.allowCreateNewReason || 'not yet allowed'}`
    );
    await new Promise((resolve) => setTimeout(resolve, retryDelayMs));
  }

  const tabInfo = await getTabInfo(windowId, recordId, tabId);
  throw new Error(
    `Timeout waiting for tab ${tabId} in record ${windowId}/${recordId} to allow new records after ${maxRetries} retries. Reason: ${tabInfo.allowCreateNewReason}`
  );
}

/**
 * Get detailed field information for a specific field.
 *
 * @param {string} windowId - Window ID
 * @param {string} recordId - Record ID
 * @param {string} fieldName - Field name (e.g., 'M_Warehouse_ID')
 * @param {Object} [options]
 * @param {boolean} [options.advanced=false] - look the field up among the Advanced Edit fields too
 * @returns {Promise<Object>} Field data including value, mandatory, readonly, validStatus
 *
 * @example
 * const warehouseField = await getFieldData('143', '1000020', 'M_Warehouse_ID');
 * console.log('Warehouse value:', warehouseField.value);
 * console.log('Is mandatory:', warehouseField.mandatory);
 * console.log('Is valid:', warehouseField.validStatus.valid);
 */
export async function getFieldData(windowId, recordId, fieldName, { advanced = false } = {}) {
  const recordData = await getRecordData(windowId, recordId, { advanced });

  if (!recordData.fieldsByName || !recordData.fieldsByName[fieldName]) {
    throw new Error(`Field ${fieldName} not found in window ${windowId} record ${recordId}`);
  }

  return recordData.fieldsByName[fieldName];
}

/**
 * Debug helper: Print comprehensive record validation info to console.
 * Useful for understanding why a record won't save or why child records can't be added.
 *
 * @param {string} windowId - Window ID
 * @param {string} recordId - Record ID
 *
 * @example
 * await debugRecordValidation('143', '1000020');
 * // Outputs:
 * // Record 143/1000020 Validation Summary:
 * // - Saved: false
 * // - Valid: false
 * // - Reason: Fill mandatory fields: Warehouse
 * // Missing Fields:
 * // - M_Warehouse_ID: Fill mandatory fields: Warehouse
 * // - C_Currency_ID: Fill mandatory fields: Currency
 * // Tabs:
 * // - AD_Tab-187 (Order Lines): allowCreateNew=false (ParentDocumentNew)
 */
export async function debugRecordValidation(windowId, recordId) {
  try {
    const recordData = await getRecordData(windowId, recordId);
    const validation = await getValidationStatus(windowId, recordId);
    const saveStatus = await getSaveStatus(windowId, recordId);

    console.log(`\n=== Record ${windowId}/${recordId} Validation Summary ===`);
    console.log(`Saved: ${saveStatus.saved}`);
    console.log(`Valid: ${validation.valid}`);
    console.log(`Reason: ${validation.reason || 'N/A'}`);

    if (validation.missingFields.length > 0) {
      console.log('\nMissing Fields:');
      validation.missingFields.forEach((field) => {
        console.log(`  - ${field.field}: ${field.reason} (current value: ${JSON.stringify(field.value)})`);
      });
    }

    if (recordData.includedTabsInfo) {
      console.log('\nTabs:');
      for (const [tabId, tabInfo] of Object.entries(recordData.includedTabsInfo)) {
        console.log(
          `  - ${tabId}: allowCreateNew=${tabInfo.allowCreateNew}${tabInfo.allowCreateNewReason ? ` (${tabInfo.allowCreateNewReason})` : ''}`
        );
      }
    }

    console.log('=====================================\n');
  } catch (error) {
    console.error(`Failed to debug record validation: ${error.message}`);
  }
}
