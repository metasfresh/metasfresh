import { test, testContext } from "../../../../playwright.config";
import { expectErrorToast, expectErrorToastIf, holdForCaptureIfEnabled, page, SLOW_ACTION_TIMEOUT, VERY_SLOW_ACTION_TIMEOUT, BARCODE_HOOK_FLUSH_MS } from "../../common";
import { expect } from "@playwright/test";
import { BarcodeScannerComponent } from "../../components/BarcodeScannerComponent";
import { ErrorToast } from "../../dialogs/ErrorToast";
import { expectInsideScreen, measureButtonRow, removeNextTUIconForReference, saveScreenshot } from "../../layout";

const NAME = 'GetQuantityDialog';
/** @returns {import('@playwright/test').Locator} */
const containerElement = () => page.locator('.get-qty-dialog');

export const QTY_NOT_FOUND_REASON_NOT_FOUND = 'N';
// noinspection JSUnusedGlobalSymbols
export const QTY_NOT_FOUND_REASON_DAMAGED = 'D';
export const QTY_NOT_FOUND_REASON_IGNORE = 'IgnoreReason';

export const GetQuantityDialog = {
    /** The dialog element; for layout checks (see utils/layout.js) */
    container: () => containerElement(),

    waitForDialog: async () => await test.step(`${NAME} - Wait for dialog`, async () => {
        await containerElement().waitFor({ timeout: SLOW_ACTION_TIMEOUT });
    }),

    waitToClose: async () => await test.step(`${NAME} - Wait to close`, async () => {
        await containerElement().waitFor({ state: 'detached', timeout: VERY_SLOW_ACTION_TIMEOUT });
    }),

    /** Asserts the dialog is not on screen */
    expectNotShown: async () => await test.step(`${NAME} - Expect dialog not shown`, async () => {
        await expect(containerElement()).toHaveCount(0);
    }),

    /** Asserts the open quantity shown by the dialog (`qty-target`, raw number) */
    expectQtyTarget: async (expected) => await test.step(`${NAME} - Expect qty target '${expected}'`, async () => {
        await expect(GetQuantityDialog.qtyTargetElement()).toBeVisible();
        await expect(GetQuantityDialog.qtyTargetElement()).toHaveAttribute('data-internalvalue', `${expected}`, { timeout: SLOW_ACTION_TIMEOUT });
    }),

    /** Asserts that no rejected quantity / reject reason is shown (Scan once */
    expectNoQtyRejected: async () => await test.step(`${NAME} - Expect no rejected qty`, async () => {
        await expect(page.locator('#qty-rejected')).toHaveCount(0);
    }),

    /** Presses OK in Scan once and stays */
    clickDoneStayOpen: async ({ expectedQtyTarget } = {}) => await test.step(`${NAME} - Press OK, stay on the line`, async () => {
        await GetQuantityDialog.doneButton().tap();
        if (expectedQtyTarget != null) {
            await GetQuantityDialog.expectQtyTarget(expectedQtyTarget);
        }
    }),

    /** Presses OK where the backend must refuse the booking */
    clickDoneRefused: async ({ expectedError, whileToastShown }) => await test.step(`${NAME} - Press OK, expect refusal '${expectedError}'`, async () => {
        await expectErrorToast(
            `${NAME} refusal`,
            async () => {
                await GetQuantityDialog.doneButton().tap();
            },
            async ({ textContent }) => {
                expect(textContent).toContain(expectedError);
                await whileToastShown?.();
            }
        );
        await GetQuantityDialog.waitForDialog();
    }),

    expectQtyEntered: async (expected) => await test.step(`${NAME} - Expect QtyEntered to be '${expected}'`, async () => {
        await expect(GetQuantityDialog.qtyInputField()).toHaveValue(`${expected}`);
    }),

    expectUserInfoValue: async ({ captionKey, expectedValue }) => await test.step(`${NAME} - Expect ${captionKey} to contain '${expectedValue}'`, async () => {
        const testId = `userInfo_${captionKey}`;
        await expect(page.getByTestId(testId)).toContainText(expectedValue);
    }),

    // The caption shown in front of the qty input (the <th> of the row holding #qty-input).
    expectQtyCaption: async (expected) => await test.step(`${NAME} - Expect qty caption '${expected}'`, async () => {
        await expect(containerElement().locator('tr:has(#qty-input) > th')).toHaveText(expected);
    }),

    // The quantity is shown but cannot be changed by the operator.
    expectQtyEnteredFixedAt: async (expected) => await test.step(`${NAME} - Expect QtyEntered fixed at '${expected}'`, async () => {
        const qtyInput = page.locator('#qty-input');
        await expect(qtyInput).toHaveValue(`${expected}`, { timeout: SLOW_ACTION_TIMEOUT });
        await expect(qtyInput).toBeDisabled();
    }),

    // The quantity is pre-filled and the operator can change it.
    expectQtyEnteredEditable: async (expected) => await test.step(`${NAME} - Expect QtyEntered '${expected}' and editable`, async () => {
        const qtyInput = page.locator('#qty-input');
        await expect(qtyInput).toHaveValue(`${expected}`, { timeout: SLOW_ACTION_TIMEOUT });
        await expect(qtyInput).toBeEnabled();
    }),

    /**
     * Asserts the "Picked" row of the quantity window of a label mode: `<picked> / <to pick> <uom>` (e.g. `4 / 8 Stk`).
     * The numbers are matched whole (`4 / 8` does not pass for `14 / 8`).
     */
    expectPickedOfTarget: async ({ picked, toPick }) => await test.step(`${NAME} - Expect picked / to pick '${picked} / ${toPick}'`, async () => {
        await expect(GetQuantityDialog.userInfoRow('activities.picking.pickedOfTarget')).toContainText(new RegExp(`(?:^|\\s)${picked} / ${toPick}(?:\\s|$)`), { timeout: SLOW_ACTION_TIMEOUT });
    }),

    /** Asserts the "Open TU" row of the quantity window of a label mode shows the given TU caption */
    expectOpenTURow: async (caption) => await test.step(`${NAME} - Expect open TU row '${caption}'`, async () => {
        await expect(GetQuantityDialog.userInfoRow('activities.picking.tuPickingTarget.Current')).toContainText(caption, { timeout: SLOW_ACTION_TIMEOUT });
    }),

    /** The row of the dialog's table with the given user info caption key (by data-testid) */
    userInfoRow: (captionKey) => page.getByTestId(`userInfo_${captionKey}`),

    typeQtyEntered: async (qty) => await test.step(`${NAME} - Type QtyEntered '${qty}'`, async () => {
        await GetQuantityDialog.qtyInputField().fill(`${qty}`);
    }),

    expectQtyEnteredVisible: async () => await test.step(`${NAME} - Expect QtyEntered field visible`, async () => {
        await expect(page.locator('#qty-input')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    }),

    expectCatchWeightVisible: async () => await test.step(`${NAME} - Expect CatchWeight field visible`, async () => {
        await expect(page.locator('#catch-weight')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    }),

    // The catch-weight row exists only while the line carries a catch-weight UOM, so what the
    // operator sees when the weight is not captured is the row being ABSENT, not merely hidden.
    expectCatchWeightNotVisible: async () => await test.step(`${NAME} - Expect CatchWeight field not present`, async () => {
        await expect(page.locator('#catch-weight')).toHaveCount(0);
    }),

    expectLotNoVisible: async () => await test.step(`${NAME} - Expect LotNo visible`, async () => {
        await expect(GetQuantityDialog.lotNoField()).toBeVisible();
    }),

    expectLotNoNotVisible: async () => await test.step(`${NAME} - Expect LotNo not visible`, async () => {
        await expect(GetQuantityDialog.lotNoField()).not.toBeVisible();
    }),

    /** Asserts the value of the LotNo field */
    expectLotNoValue: async (expected) => await test.step(`${NAME} - Expect LotNo to be '${expected}'`, async () => {
        await expect(GetQuantityDialog.lotNoField()).toHaveValue(expected);
    }),

    /** The message box: the whole pop-up as drawn */
    messageBox: () => containerElement().locator('.message'),
    /** The table area of the dialog (the part that shrinks and scrolls inside) */
    tableArea: () => containerElement().locator('.table-container'),
    packingName: () => containerElement().locator('#packing-name'),
    firstLabel: () => containerElement().locator('th').first(),

    /** Boxes (Playwright boundingBox) of the quantity field, OK, Cancel and the table area of the dialog */
    measureBoxes: async () => ({
        field: await GetQuantityDialog.qtyInputField().boundingBox(),
        ok: await GetQuantityDialog.doneButton().boundingBox(),
        cancel: await GetQuantityDialog.cancelButton().boundingBox(),
        tableArea: await GetQuantityDialog.tableArea().boundingBox(),
    }),
    /** Sideways scroll of the table area, how much too wide its content is, and where each label starts relative to the area's left edge */
    measureTableAreaSideways: async () => await GetQuantityDialog.tableArea().evaluate((area) => {
        const areaBox = area.getBoundingClientRect();
        const labelLefts = [...area.querySelectorAll('th')].map((th) => Math.round(th.getBoundingClientRect().left - areaBox.left));
        return { scrollLeft: area.scrollLeft, tooWide: area.scrollWidth - area.clientWidth, labelLefts };
    }),
    /** True when the rows are taller than the table area: it scrolls inside */
    isTableAreaScrolling: async () => await GetQuantityDialog.tableArea().evaluate((area) => area.scrollHeight > area.clientHeight),
    /**
     * The table area shrinks to its rows (no empty band, no inner scroll) and never exceeds 70vh: the CSS is `max-height: 70vh`.
     * A forced `height: 70vh` (the "huge gap" defect) fails the first check for a short table.
     */
    expectTableAreaFitsContent: async (viewportHeight) => await test.step(`${NAME} - Expect the table area fits its content, at most 70vh`, async () => {
        const area = GetQuantityDialog.tableArea();
        const { height, contentHeight } = await area.evaluate((el) => ({ height: el.getBoundingClientRect().height, contentHeight: [...el.children].reduce((sum, child) => sum + child.getBoundingClientRect().height, 0) }));
        expect(height, 'Table area is at most 70vh').toBeLessThanOrEqual(viewportHeight * 0.7 + 0.5);
        expect(height, 'Table area shrinks to its content (no forced height)').toBeLessThanOrEqual(contentHeight + 0.5);
        expect(await GetQuantityDialog.isTableAreaScrolling(), 'Table area does not scroll for a short table').toBe(false);
    }),
    /** Boxes and font size of the given buttons of the dialog (by data-testid) */
    measureButtonRow: async (testIds) => await measureButtonRow(containerElement(), testIds),
    /** Reference layout for a check: the barcode icon of the Next TU button of the dialog removed */
    removeNextTUIconForReference: async () => await removeNextTUIconForReference(containerElement()),

    /** Box (Playwright boundingBox) and the styles that decide the look of the buttons OK, Cancel and Next TU of the dialog */
    measureButtons: async () => await test.step(`${NAME} - Measure OK, Cancel and Next TU buttons`, async () => {
        const read = async (button) => {
            const box = await button.boundingBox();
            const style = await button.evaluate((el) => {
                const cs = getComputedStyle(el);
                return { fontSize: cs.fontSize, fontFamily: cs.fontFamily, lineHeight: cs.lineHeight, paddingTop: cs.paddingTop, paddingBottom: cs.paddingBottom, borderTopWidth: cs.borderTopWidth };
            });
            return { ...box, ...style };
        };
        return { ok: await read(GetQuantityDialog.doneButton()), cancel: await read(GetQuantityDialog.cancelButton()), nextTU: await read(GetQuantityDialog.nextTUButton()) };
    }),

    expectBestBeforeDateVisible: async () => await test.step(`${NAME} - Expect BestBeforeDate visible`, async () => {
        await expect(GetQuantityDialog.bestBeforeDateField()).toBeVisible();
    }),

    expectBestBeforeDateNotVisible: async () => await test.step(`${NAME} - Expect BestBeforeDate not visible`, async () => {
        await expect(GetQuantityDialog.bestBeforeDateField()).not.toBeVisible();
    }),

    // ---------------------------------------------------------------------------------------------
    // Generic editable-attributes section (EditableAttributesSection). Used by the mfg receive dialog,
    // where Lot / Best-before / any configured attribute render as attr-<code>-field inside
    // editable-attributes-section - NOT via the picking-only dedicated lotNo/bestBeforeDate rows above.
    //
    // Every method below accepts EITHER a raw M_Attribute code (e.g. a well-known system attribute like
    // 'Lot-Nummer' / 'HU_BestBeforeDate') OR a masterdata identifier (a createMasterdata `attributes`
    // map-key, e.g. 'sizeAttr'). A known identifier resolves to its response-reported per-run code
    // (masterdata.attributes.<id>.attributeValue); anything else falls back to the raw code. This is the
    // single resolution point, so specs reference attributes by identifier and never hardcode a per-run
    // Value string. See resolveAttributeCode() at the bottom of this file.
    // ---------------------------------------------------------------------------------------------
    expectEditableAttributeVisible: async (codeOrIdentifier) => await test.step(`${NAME} - Expect editable attribute '${codeOrIdentifier}' visible`, async () => {
        const code = resolveAttributeCode(codeOrIdentifier);
        await expect(page.getByTestId(`attr-${code}-field`)).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    }),

    expectEditableAttributeNotVisible: async (codeOrIdentifier) => await test.step(`${NAME} - Expect editable attribute '${codeOrIdentifier}' not visible`, async () => {
        const code = resolveAttributeCode(codeOrIdentifier);
        await expect(page.getByTestId(`attr-${code}-field`)).not.toBeVisible();
    }),

    // Stricter than expectEditableAttributeNotVisible: the row is not rendered at all (not merely hidden).
    expectEditableAttributeNotPresent: async (codeOrIdentifier) => await test.step(`${NAME} - Expect editable attribute '${codeOrIdentifier}' not present`, async () => {
        const code = resolveAttributeCode(codeOrIdentifier);
        await expect(page.getByTestId(`attr-${code}-field`)).toHaveCount(0);
    }),

    typeEditableAttribute: async (codeOrIdentifier, value) => await test.step(`${NAME} - Type editable attribute '${codeOrIdentifier}' = '${value}'`, async () => {
        const field = page.getByTestId(`attr-${resolveAttributeCode(codeOrIdentifier)}-field`);
        // the field may already show a pre-filled value, and it does not select its text on focus
        await field.fill('');
        await clickAndType(field, value);
    }),

    // expected as displayed (a date in DD.MM.YYYY), or '' for empty
    expectEditableAttributeValue: async (codeOrIdentifier, expected) => await test.step(`${NAME} - Expect editable attribute '${codeOrIdentifier}' = '${expected}'`, async () => {
        await expect(page.getByTestId(`attr-${resolveAttributeCode(codeOrIdentifier)}-field`)).toHaveValue(`${expected}`);
    }),

    // Like expectEditableAttributeValue, accepting any of the given values (e.g. a receipt-day default when the run may cross midnight).
    expectEditableAttributeValueOneOf: async (codeOrIdentifier, expectedValues) => await test.step(`${NAME} - Expect editable attribute '${codeOrIdentifier}' one of ${expectedValues.join(', ')}`, async () => {
        const anyOf = new RegExp(`^(${expectedValues.map((value) => value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')).join('|')})$`);
        await expect(page.getByTestId(`attr-${resolveAttributeCode(codeOrIdentifier)}-field`)).toHaveValue(anyOf);
    }),

    // Returns the value shown in the field, e.g. a pre-filled one whose exact value the test does not know upfront.
    expectEditableAttributeValueMatching: async (codeOrIdentifier, regex) => await test.step(`${NAME} - Expect editable attribute '${codeOrIdentifier}' matching ${regex}`, async () => {
        const field = page.getByTestId(`attr-${resolveAttributeCode(codeOrIdentifier)}-field`);
        await expect(field).toHaveValue(regex);
        return await field.inputValue();
    }),

    // Date-type editable attribute (renders the DateInput component). Same DD.MM.YYYY display-format
    // contract as the dedicated best-before field; fill() sets the whole value in one event.
    typeEditableAttributeDate: async (codeOrIdentifier, value) => await test.step(`${NAME} - Type editable date attribute '${codeOrIdentifier}' = '${value}'`, async () => {
        const field = page.getByTestId(`attr-${resolveAttributeCode(codeOrIdentifier)}-field`);
        await field.tap();
        await field.fill(value);
    }),

    // LIST-type editable attribute (renders a native <select>). `value` is the M_AttributeValue.Value code.
    selectEditableAttribute: async (codeOrIdentifier, value) => await test.step(`${NAME} - Select editable attribute '${codeOrIdentifier}' = '${value}'`, async () => {
        const field = page.getByTestId(`attr-${resolveAttributeCode(codeOrIdentifier)}-field`);
        // The frontend holds the operator's selection across a background reload, so a single select
        // and verify is enough - the option the operator picked must be the one the control holds.
        await field.selectOption(value);
        await expect(field).toHaveValue(value);
    }),

    expectEditableAttributesSectionVisible: async () => await test.step(`${NAME} - Expect editable-attributes section visible`, async () => {
        await expect(page.getByTestId('editable-attributes-section')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    }),

    expectEditableAttributesSectionNotVisible: async () => await test.step(`${NAME} - Expect editable-attributes section not visible`, async () => {
        await expect(page.getByTestId('editable-attributes-section')).toHaveCount(0);
    }),

    // Asserts the rendered order of the editable-attributes section's rows (attr-<code>-row) equals the
    // given order — proves SeqNo (config order), not e.g. alphabetical, drives field order. Each entry may
    // be a raw code or a masterdata identifier (resolved to its per-run code, same as the methods above).
    expectEditableAttributesOrder: async (codesOrIdentifiersInOrder) => await test.step(`${NAME} - Expect editable attributes in order '${codesOrIdentifiersInOrder.join(', ')}'`, async () => {
        const expectedCodes = codesOrIdentifiersInOrder.map(resolveAttributeCode);
        const rows = page.locator('[data-testid="editable-attributes-section"] [data-testid$="-row"]');
        const actualTestIds = await rows.evaluateAll((elements) => elements.map((el) => el.getAttribute('data-testid')));
        const actualCodes = actualTestIds.map((testId) => testId.replace(/^attr-/, '').replace(/-row$/, ''));
        expect(actualCodes).toEqual(expectedCodes);
    }),

    expectSerialNoScanButtonVisible: async () => await test.step(`${NAME} - Expect SerialNo scan button visible`, async () => {
        await expect(page.getByTestId('serialNo-scan-button')).toBeVisible();
    }),

    expectSerialNoNotVisible: async () => await test.step(`${NAME} - Expect SerialNo controls not visible`, async () => {
        await expect(page.getByTestId('serialNo-scan-button')).not.toBeVisible();
        await expect(page.getByTestId('serialNo-scan-again-button')).not.toBeVisible();
        await expect(page.getByTestId('serialNo-count')).not.toBeVisible();
    }),

    // "X of N scanned" progress text in the qty dialog's serial row.
    expectSerialNoCount: async ({ scanned, total }) => await test.step(`${NAME} - Expect SerialNo count '${scanned} of ${total}'`, async () => {
        await expect(page.getByTestId('serialNo-count')).toContainText(`${scanned} of ${total}`, { timeout: SLOW_ACTION_TIMEOUT });
    }),

    expectSerialNoChipCount: async (expectedCount) => await test.step(`${NAME} - Expect ${expectedCount} SerialNo chip(s)`, async () => {
        await expect(page.getByTestId('serialNo-chip')).toHaveCount(expectedCount, { timeout: SLOW_ACTION_TIMEOUT });
    }),

    // Opens the live multi-scan sub-view, scans each serial (asserting the chip count rises between
    // scans so the keyboard hook flushes each barcode), then taps Done to return to the qty dialog.
    scanSerialNos: async (serialNos) => await test.step(`${NAME} - Scan ${serialNos.length} SerialNo(s)`, async () => {
        const reScan = await page.getByTestId('serialNo-scan-again-button').count() > 0
            && await page.getByTestId('serialNo-scan-again-button').isVisible();
        await page.getByTestId(reScan ? 'serialNo-scan-again-button' : 'serialNo-scan-button').tap();
        // Wait for the scan sub-view to mount (keyboard hook active) before dispatching keystrokes.
        await expect(page.getByTestId('serialNo-scan-done-button')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
        const before = await page.getByTestId('serialNo-chip').count();
        for (let i = 0; i < serialNos.length; i++) {
            await BarcodeScannerComponent.type({ scannedCode: serialNos[i] });
            // assertion between scans → lets the interval flush process each barcode (avoids concat)
            await expect(page.getByTestId('serialNo-chip')).toHaveCount(before + i + 1, { timeout: SLOW_ACTION_TIMEOUT });
        }
        await page.getByTestId('serialNo-scan-done-button').tap();
    }),

    // Scans a serial that is already present; asserts the chip count does NOT change (dedup), and —
    // when expectedError is given — asserts the duplicate-scan error toast.
    scanDuplicateSerialNo: async (serialNo, { expectedError } = {}) => await test.step(`${NAME} - Scan duplicate SerialNo '${serialNo}'`, async () => {
        const reScan = await page.getByTestId('serialNo-scan-again-button').count() > 0
            && await page.getByTestId('serialNo-scan-again-button').isVisible();
        await page.getByTestId(reScan ? 'serialNo-scan-again-button' : 'serialNo-scan-button').tap();
        await expect(page.getByTestId('serialNo-scan-done-button')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
        const before = await page.getByTestId('serialNo-chip').count();

        await expectErrorToastIf(
            !!expectedError,
            `${expectedError}`,
            async () => {
                await BarcodeScannerComponent.type({ scannedCode: serialNo });
                // give the hook time to flush, then assert the count is unchanged (dedup)
                await page.waitForTimeout(BARCODE_HOOK_FLUSH_MS);
                await expect(page.getByTestId('serialNo-chip')).toHaveCount(before);
            },
            ({ textContent }) => expect(textContent).toContain(expectedError)
        );

        await page.getByTestId('serialNo-scan-done-button').tap();
    }),

    typeLotNo: async (lotNo) => await test.step(`${NAME} - Type LotNo '${lotNo}'`, async () => {
        const field = GetQuantityDialog.lotNoField();
        // the field may already show a pre-filled or scanned lot, and it does not select its text on focus
        await field.fill('');
        await clickAndType(field, lotNo);
    }),

    typeBestBeforeDate: async (bestBeforeDate) => await test.step(`${NAME} - Type BestBeforeDate '${bestBeforeDate}'`, async () => {
        // The Best-Before field is a DateInput. With the default config
        // (mobileui.frontend.dateInput.isUseNativeComponent=N) it renders as a text input
        // expecting the DD.MM.YYYY display format; fill() sets the whole value in one event.
        const field = GetQuantityDialog.bestBeforeDateField();
        await field.tap();
        await field.fill(bestBeforeDate);
    }),

    typeCatchWeight: async (qty) => await test.step(`${NAME} - Type CatchWeight '${qty}'`, async () => {
        // Replace `.` with locale-appropriate decimal, e.g., `,` for some regions
        const correctedQty = `${qty}`.replace('.', (1.1).toLocaleString().substring(1, 2));

        const field = GetQuantityDialog.catchWeightField();
        await clickAndType(field, correctedQty);
    }),

    // Types the catch weight EXACTLY as given, one real key press per character (digits and the decimal
    // separator keystroke included), with no locale substitution: what reaches the field is what the
    // operator's keyboard sends, whatever the browser's language is.
    typeCatchWeightKeystrokes: async (keys) => await test.step(`${NAME} - Type CatchWeight keystrokes '${keys}'`, async () => {
        const field = page.locator('#catch-weight');
        // focus first, so the field selects its current text and typing overrides it
        await field.tap();
        await field.pressSequentially(`${keys}`);
    }),

    // Empties the catch weight the way an operator does: select all, Delete.
    clearCatchWeight: async () => await test.step(`${NAME} - Clear CatchWeight`, async () => {
        const field = page.locator('#catch-weight');
        await field.tap();
        await field.press('ControlOrMeta+a');
        await field.press('Delete');
        await expect(field).toHaveValue('');
    }),

    scanCatchWeightQRCode: async ({ qrCode, stepName }) => await test.step(`${NAME} - Scan ${stepName}: ${qrCode}`, async () => {
        const prevQtyTarget = await page.locator('[data-testid="qty-target"]').innerText();

        await BarcodeScannerComponent.typeWhenScannerListens({ scannedCode: qrCode, testId: 'qrCode-input' });
        await page.locator('[data-testid="qrCode-input"]').waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });

        await page.waitForFunction((prevQtyTarget) => {
            const el = document.querySelector('[data-testid="qty-target"]');
            return el && el.textContent !== prevQtyTarget;
        }, prevQtyTarget);

        await page.waitForFunction(
            () => {
                const el = document.querySelector('[data-testid="qrCode-input"]');
                return el && el.value === '';
            });
    }),

    // Scan which receives right away, for where "qty-target" may stay the same after a receipt (e.g. while a TU is
    // being filled): waits for the receipt's response instead.
    scanCatchWeightQRCodeAndWaitForReceipt: async ({ qrCode }) => await test.step(`${NAME} - Scan and wait for the receipt: ${qrCode}`, async () => {
        const responsePromise = page.waitForResponse(
            (response) => response.url().includes('/manufacturing/event') && response.request().method() === 'POST',
            { timeout: SLOW_ACTION_TIMEOUT }
        );
        await BarcodeScannerComponent.typeWhenScannerListens({ scannedCode: qrCode, testId: 'qrCode-input' });
        expect((await responsePromise).ok(), 'receipt event').toBeTruthy();
        await page.locator('.loading').waitFor({ state: 'detached', timeout: SLOW_ACTION_TIMEOUT });
    }),

    // Mandatory catch-weight scan: the dialog opens on the scanner and offers neither the quantity form
    // (so nothing can be confirmed) nor the switch to manual input.
    expectOnlyCatchWeightScanOffered: async () => await test.step(`${NAME} - Expect only the catch weight scan to be offered`, async () => {
        await expect(page.getByTestId('qrCode-input')).toBeAttached({ timeout: SLOW_ACTION_TIMEOUT });
        await expect(page.getByTestId('switchToManualInput-button')).toHaveCount(0);
        await expect(page.locator('#qty-input')).toHaveCount(0);
    }),

    // Mandatory catch-weight scan: a valid scan receives nothing yet, it fills the fields for review.
    scanCatchWeightQRCodeForReview: async ({ qrCode }) => await test.step(`${NAME} - Scan for review: ${qrCode}`, async () => {
        await BarcodeScannerComponent.type(qrCode);
        await expect(page.locator('#qty-input')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
        await expect(page.getByTestId('qrCode-input')).toHaveCount(0);
    }),

    // Mandatory catch-weight scan: a code that cannot be received is rejected with a message,
    // and the scanner stays open with nothing filled in.
    scanCatchWeightQRCodeExpectingError: async ({ qrCode, expectedError }) => await test.step(`${NAME} - Scan ${qrCode}, expecting error '${expectedError}'`, async () => {
        await expectErrorToast(
            expectedError,
            async () => await BarcodeScannerComponent.type(qrCode),
            ({ textContent }) => expect(textContent).toContain(expectedError)
        );
        // the closed message has left the screen (its close animation can outlive the message text)
        await expect(page.locator('.Toastify__toast')).toHaveCount(0, { timeout: SLOW_ACTION_TIMEOUT });
        await GetQuantityDialog.expectOnlyCatchWeightScanOffered();
    }),

    // A piece-goods receipt is entered by hand: no scanner is offered, the quantity form shows right away.
    expectNoScanOffered: async () => await test.step(`${NAME} - Expect no scan offered`, async () => {
        await expect(page.locator('#qty-input')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
        await expect(page.getByTestId('qrCode-input')).toHaveCount(0);
        await expect(page.getByTestId('switchToQrCodeInput-button')).toHaveCount(0);
    }),

    // Back from the quantity form to the catch weight scanner.
    clickSwitchToQRCodeInput: async () => await test.step(`${NAME} - Switch to QR code input`, async () => {
        await page.getByTestId('switchToQrCodeInput-button').tap();
        await expect(page.getByTestId('qrCode-input')).toBeAttached({ timeout: SLOW_ACTION_TIMEOUT });
    }),

    // Returns the lot shown in the field, e.g. a pre-filled one whose exact value the test does not know upfront.
    expectLotNoMatching: async (regex) => await test.step(`${NAME} - Expect LotNo matching ${regex}`, async () => {
        const field = page.getByTestId('lotNo');
        await expect(field).toHaveValue(regex);
        return await field.inputValue();
    }),

    expectLotNo: async (expected) => await test.step(`${NAME} - Expect LotNo '${expected}'`, async () => {
        await expect(page.getByTestId('lotNo')).toHaveValue(`${expected}`);
    }),

    // shown read-only: the receipt generates the lot
    expectLotNoDisabled: async () => await test.step(`${NAME} - Expect LotNo shown but not editable`, async () => {
        await expect(page.getByTestId('lotNo')).toBeVisible();
        await expect(page.getByTestId('lotNo')).toBeDisabled();
    }),

    expectLotNoEditable: async () => await test.step(`${NAME} - Expect LotNo editable`, async () => {
        await expect(page.getByTestId('lotNo')).toBeEnabled();
    }),

    // expected in the displayed format DD.MM.YYYY, or '' for empty
    expectBestBeforeDate: async (expected) => await test.step(`${NAME} - Expect BestBeforeDate '${expected}'`, async () => {
        await expect(page.getByTestId('bestBeforeDate')).toHaveValue(`${expected}`);
    }),

    // Like expectBestBeforeDate, accepting any of the given values (e.g. a receipt-day default when the run may cross midnight).
    expectBestBeforeDateOneOf: async (expectedValues) => await test.step(`${NAME} - Expect BestBeforeDate one of ${expectedValues.join(', ')}`, async () => {
        const anyOf = new RegExp(`^(${expectedValues.map((value) => value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')).join('|')})$`);
        await expect(page.getByTestId('bestBeforeDate')).toHaveValue(anyOf);
    }),

    // The scanner view's close button: leaves the dialog without receiving anything.
    clickCloseScanner: async () => await test.step(`${NAME} - Close scanner`, async () => {
        await page.getByTestId('done-button').tap();
        await GetQuantityDialog.waitToClose();
    }),

    expectCatchWeight: async (expected) => await test.step(`${NAME} - Expect CatchWeight '${expected}'`, async () => {
        await expect(page.locator('#catch-weight')).toHaveValue(`${expected}`);
    }),

    clickQtyNotFoundReason: async ({ reason }) => await test.step(`${NAME} - Click qty not found reason '${reason}'`, async () => {
        await page.getByTestId(`qty-reason-radio-${reason}`).tap();
    }),

    expectQtyNotFoundReason: async ({ reason }) => await test.step(`${NAME} - Expect qty not found reason '${reason}'`, async () => {
        const radioButton = page.getByTestId(`qty-reason-radio-${reason}`);
        await expect(radioButton).toBeChecked();
    }),

    expectDoneDisabled: async () => await test.step(`${NAME} - Expect Done button disabled`, async () => {
        await expect(GetQuantityDialog.doneButton()).toBeDisabled();
    }),

    expectDoneEnabled: async () => await test.step(`${NAME} - Expect Done button enabled`, async () => {
        await expect(GetQuantityDialog.doneButton()).toBeEnabled();
    }),

    expectQtyValidationError: async (expectedText) => await test.step(`${NAME} - Expect qty validation error '${expectedText}'`, async () => {
        await expect(page.getByTestId('qty-validation-error')).toContainText(expectedText);
    }),

    expectQtyNotFoundReasonOffered: async ({ reason, offered = true }) => await test.step(`${NAME} - Expect qty not found reason '${reason}' offered=${offered}`, async () => {
        const radioButton = page.getByTestId(`qty-reason-radio-${reason}`);
        if (offered) {
            await expect(radioButton).toBeVisible();
        } else {
            await expect(radioButton).toHaveCount(0);
        }
    }),

    /**
     * `offered: false` on a single reason (above) passes even if only that one reason were filtered
     * out of an otherwise-rendered group. Use this alongside it when the scenario expects the WHOLE
     * reason group to be absent (e.g. a zero-target step, where the group only renders once
     * `qtyRejected > 0` — `GetQuantityDialog.jsx`), so the test documents "no reasons at all" rather
     * than "at least this one is filtered".
     */
    expectQtyRejectedReasonsGroupVisible: async ({ visible }) => await test.step(`${NAME} - Expect qty-rejected-reasons group visible=${visible}`, async () => {
        const group = page.locator('#qty-rejected');
        if (visible) {
            await expect(group).toBeVisible();
        } else {
            await expect(group).toHaveCount(0);
        }
    }),

    expectQtyNotFoundReasonCaption: async ({ reason, caption }) => await test.step(`${NAME} - Expect qty not found reason '${reason}' caption '${caption}'`, async () => {
        const label = page.getByTestId(`qty-reason-radio-${reason}`).locator('xpath=..');
        await expect(label).toContainText(caption);
    }),

    /** The quantity (count) field, looked up inside the dialog */
    qtyInputField: () => containerElement().locator('#qty-input'),

    /** The LotNo field, looked up inside the dialog */
    lotNoField: () => containerElement().getByTestId('lotNo'),

    /** The best-before date field, looked up inside the dialog */
    bestBeforeDateField: () => containerElement().getByTestId('bestBeforeDate'),

    /** Asserts the caption of the OK button */
    expectDoneCaption: async (expected) => await test.step(`${NAME} - Expect OK button caption '${expected}'`, async () => {
        await expect(GetQuantityDialog.doneButton()).toHaveText(expected, { timeout: SLOW_ACTION_TIMEOUT });
    }),

    /** The Cancel button, looked up inside the dialog */
    cancelButton: () => containerElement().getByTestId('cancel-button'),

    /** The "Weitere TU" (next TU) button, looked up inside the dialog */
    nextTUButton: () => containerElement().getByTestId('next-tu-button'),

    /** The open quantity shown by the dialog (`qty-target`) */
    qtyTargetElement: () => page.getByTestId('qty-target'),

    /** The first row of the dialog's table (the one with the target quantity) */
    firstRow: () => page.locator('tr').filter({ has: GetQuantityDialog.qtyTargetElement() }).first(),

    /** The OK button, looked up inside the dialog; for layout checks (see utils/layout.js) */
    doneButton: () => containerElement().getByTestId('done-button'),

    /** The "OK und LU schließen" button; for layout checks */
    doneAndCloseTargetButton: () => page.getByTestId('confirmDoneAndCloseTarget-button'),

    /** The "switch to manual input" button of a catch weight product; for layout checks */
    switchToManualInputButton: () => page.getByTestId('switchToManualInput-button'),

    /** The catch weight field of the manual input; for layout checks */
    catchWeightField: () => page.locator('#catch-weight'),

    expectSwitchToManualInputVisible: async () => await test.step(`${NAME} - Expect switch to manual input button`, async () => {
        await expect(GetQuantityDialog.switchToManualInputButton()).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    }),

    /** Taps OK without waiting for the dialog to close (a prompt or a refusal may follow) */
    tapDone: async () => await test.step(`${NAME} - Tap OK`, async () => {
        await GetQuantityDialog.doneButton().tap();
    }),

    /** Asserts the validation text under the quantity field is shown */
    expectQtyValidationErrorVisible: async () => await test.step(`${NAME} - Expect qty validation error shown`, async () => {
        await expect(page.getByTestId('qty-validation-error')).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    }),

    /**
     * Cuts the screen height to 55 % (an on-screen keyboard is open), taps the quantity field and asserts that
     * quantity field, OK and Cancel can still be reached
     */
    expectReachableWithKeyboard: async (label, viewport) => await test.step(`${NAME} - Expect ${label} reachable with keyboard`, async () => {
        const smaller = { width: viewport.width, height: Math.round(viewport.height * 0.55) };
        await page.setViewportSize(smaller);
        const qtyInput = GetQuantityDialog.qtyInputField();
        await qtyInput.tap();
        for (const [button, name] of [[GetQuantityDialog.doneButton(), 'OK'], [GetQuantityDialog.cancelButton(), 'Cancel']]) {
            await button.evaluate((el) => el.scrollIntoView({ block: 'center' }));
            await expectInsideScreen(button, `${label} ${name} button with keyboard`, smaller);
        }
        await qtyInput.evaluate((el) => el.scrollIntoView({ block: 'center' }));
        await expectInsideScreen(qtyInput, `${label} quantity field with keyboard`, smaller);
        await saveScreenshot(`${viewport.width}x${smaller.height}-${label}-with-keyboard`);
    }),

    clickDone: async ({ expectedError } = {}) => await test.step(`${NAME} - Press OK`, async () => {
        let doneButton = GetQuantityDialog.doneButton();

        await expectErrorToastIf(
            !!expectedError,
            `${expectedError}`,
            async () => {
                await doneButton.tap();
                await GetQuantityDialog.expectComponentsDisabled();
                await GetQuantityDialog.waitToClose();
            },
            ({ textContent }) => expect(textContent).toContain(expectedError)
        );
    }),

    clickDoneAndCloseTarget: async ({ expectedError } = {}) => await test.step(`${NAME} - Press OK und LU schließen`, async () => {
        const doneAndCloseButton = GetQuantityDialog.doneAndCloseTargetButton();

        // the caption must stay as is (`activities.picking.confirmDoneAndCloseTarget`, EN or DE depending on the session language)
        await expect(doneAndCloseButton).toHaveText(/^\s*(Done and close target LU|OK und LU schließen)\s*$/);

        await expectErrorToastIf(
            !!expectedError,
            `${expectedError}`,
            async () => {
                await doneAndCloseButton.tap();
                await GetQuantityDialog.expectComponentsDisabled();
                await GetQuantityDialog.waitToClose();
            },
            ({ textContent }) => expect(textContent).toContain(expectedError)
        );
    }),

    // Taps OK/Done but does NOT wait for the dialog to close. Used when pressing Done is
    // expected to surface a follow-up dialog on top (e.g. the shelf-life RLZ confirmation),
    // which keeps this qty dialog open until that follow-up is resolved.
    clickDoneExpectingFollowupDialog: async () => await test.step(`${NAME} - Press OK (expecting follow-up dialog)`, async () => {
        await page.getByTestId('done-button').tap();
    }),

    /**
     * Presses Done for a submit the BACKEND is expected to refuse, and asserts the refusal exactly as
     * the mobile UI actually renders it: the error toast carrying the server message, with the dialog
     * left open underneath (nothing was booked, so the operator stays on the step).
     *
     * Deliberately NOT `clickDone({ expectedError })`: that helper's own flow requires the dialog to
     * CLOSE and then dismisses the toast via `.Toastify__close-button--error`. Neither is possible for
     * a server-side refusal on this screen — the dialog stays mounted, and a metasfresh
     * `AdempiereException` toast renders its full "Additional parameters: ..." dump, which on the
     * mobile viewport is taller than the screen, so the toast's close button sits outside the viewport
     * and `tap()` never becomes actionable ("element is outside of the viewport").
     *
     * The toast is therefore left standing: it covers the whole screen, so no further UI interaction
     * is possible after this call — assert the backend state and end the test.
     *
     * While the toast stands, any LATER call wrapped in `common.step()` (the exported `step()`, via
     * `runAndWatchForErrors`) throws "Unexpected error toast detected" the moment it starts watching —
     * so callers must use plain `test.step` calls after this one, exactly as `Backend.expect` does
     * (`screens/Backend.js`), never `step()`.
     */
    clickDoneExpectingBackendRefusal: async ({ expectedError }) => await test.step(`${NAME} - Press OK, expecting the backend to refuse with '${expectedError}'`, async () => {
        await page.getByTestId('done-button').tap();

        await expect(ErrorToast.locator())
            .toContainText(expectedError, { timeout: VERY_SLOW_ACTION_TIMEOUT });

        // Nothing was booked, so the operator is not navigated away.
        await expect(containerElement()).toBeVisible();
    }),

    /**
     * Presses Done and captures the POST request body it fires (matched by a URL substring) — for
     * asserting a wire-level field with no visible UI counterpart (e.g.
     * `issueTo.huWeightGrossBeforeIssue` on the manufacturing issue event).
     * @returns {Promise<object>} the parsed JSON request body.
     */
    clickDoneAndCaptureRequestBody: async ({ urlFragment }) => await test.step(`${NAME} - Press OK (capture request '${urlFragment}')`, async () => {
        const [request] = await Promise.all([
            page.waitForRequest((req) => req.url().includes(urlFragment) && req.method() === 'POST'),
            GetQuantityDialog.clickDone(),
        ]);
        return request.postDataJSON();
    }),

    clickCancel: async () => await test.step(`${NAME} - Press Cancel`, async () => {
        await GetQuantityDialog.cancelButton().tap();
        await GetQuantityDialog.expectComponentsDisabled();
        await GetQuantityDialog.waitToClose();
    }),

    clickManual: async () => await test.step(`${NAME} - Press Manual`, async () => {
        await GetQuantityDialog.switchToManualInputButton().tap();
        // The quantity field appearing is what tells the operator - and us - that the switch happened;
        // atm it is also the only indicator.
        await expect(GetQuantityDialog.qtyInputField()).toBeVisible({ timeout: SLOW_ACTION_TIMEOUT });
    }),

    expectComponentsDisabled: async () => await test.step(`${NAME} - Expect fields and buttons disabled`, async () => {
        await expectMissingOrDisabled(GetQuantityDialog.qtyInputField());
        await expectMissingOrDisabled(GetQuantityDialog.doneButton());
        await expectMissingOrDisabled(GetQuantityDialog.cancelButton());
        await expectMissingOrDisabled(GetQuantityDialog.doneAndCloseTargetButton());
    }),

    fillAndPressDone: async ({ switchToManualInput, expectQtyInputVisible, expectCatchWeightVisible, expectQtyEntered, qtyEntered, lotNo, bestBeforeDate, catchWeight, catchWeightQRCode, qtyNotFoundReason, expectQtyNotFoundReason, expectedError, closeTarget = false }) => await test.step(`${NAME} - Fill dialog`, async () => {
        await GetQuantityDialog.waitForDialog();

        // run this first!
        if (switchToManualInput) {
            await GetQuantityDialog.clickManual();
        }

        if (expectQtyInputVisible) {
            await GetQuantityDialog.expectQtyEnteredVisible();
        }
        if (expectCatchWeightVisible != null) {
            if (expectCatchWeightVisible) {
                await GetQuantityDialog.expectCatchWeightVisible();
            } else {
                await GetQuantityDialog.expectCatchWeightNotVisible();
            }
        }

        if (expectQtyEntered != null) {
            await GetQuantityDialog.expectQtyEntered(expectQtyEntered);
        }
        if (qtyEntered != null) {
            await GetQuantityDialog.typeQtyEntered(qtyEntered);
        }
        if (lotNo != null) {
            await GetQuantityDialog.typeLotNo(lotNo);
        }
        if (bestBeforeDate != null) {
            await GetQuantityDialog.typeBestBeforeDate(bestBeforeDate);
        }
        if (catchWeight != null) {
            await GetQuantityDialog.typeCatchWeight(catchWeight);
        }
        if (catchWeightQRCode != null) {
            const qrCodesArray = Array.isArray(catchWeightQRCode) ? catchWeightQRCode : [catchWeightQRCode];
            const length = qrCodesArray.length;
            for (let idx = 0; idx < length; idx++) {
                const qrCode = qrCodesArray[idx];
                await GetQuantityDialog.scanCatchWeightQRCode({ qrCode, stepName: `#${idx + 1}/${length}` });
            }
        }
        if (expectQtyNotFoundReason != null) {
            await GetQuantityDialog.expectQtyNotFoundReason({ reason: expectQtyNotFoundReason });
        }
        if (qtyNotFoundReason != null) {
            await GetQuantityDialog.clickQtyNotFoundReason({ reason: qtyNotFoundReason });
        }

        // Capture mode only (UAT_CAPTURE): hold the filled dialog on the recorder for a few frames
        // so the entered values are captured before OK closes it. No-op / full speed otherwise.
        await holdForCaptureIfEnabled();

        if (closeTarget) {
            await GetQuantityDialog.clickDoneAndCloseTarget({ expectedError });
        } else {
            await GetQuantityDialog.clickDone({ expectedError });
        }
    }),
};

//
//
//
//
//

// Resolves a code-or-identifier to the actual M_Attribute code used in the attr-<code>-field testId.
// A masterdata identifier (a createMasterdata `attributes` map-key registered in the last response)
// resolves to its per-run Value (masterdata.attributes.<id>.attributeValue); anything else - notably a
// well-known system code such as 'Lot-Nummer' or 'HU_BestBeforeDate' - is returned unchanged.
const resolveAttributeCode = (codeOrIdentifier) =>
    testContext.lastMasterdata?.attributes?.[codeOrIdentifier]?.attributeValue ?? codeOrIdentifier;

const expectMissingOrDisabled = async (locator) => {
    // Element should either not exist (dialog already closed) or be disabled (dialog closing).
    // Race condition: count() > 0 may be true, but by the time toBeDisabled() runs the dialog
    // may have unmounted. In that case, re-check count — if 0, element is gone (OK).
    if (await locator.count() > 0) {
        try {
            await expect(locator).toBeDisabled();
        } catch (e) {
            if (await locator.count() === 0) return;
            throw e;
        }
    }
};

const clickAndType = async (field, value) => {
    // Tap the field before, to gain focus so our code will react and select all text
    await field.tap();
    // ... so when typing, we will actually override the current value
    await field.type(value);

    // cannot check in case of qtys, because we set "0,789" but we get "0.789"
    // const enteredValue = await field.inputValue();
    // if (enteredValue !== value) {
    //     throw new Error(`Expected value '${value}', but got '${enteredValue}'`);
    // }
}
