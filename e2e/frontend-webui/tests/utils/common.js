import { randomBytes } from 'node:crypto';
import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { ErrorToast } from './components/ErrorToast';

export const FRONTEND_BASE_URL = process.env.FRONTEND_BASE_URL || 'http://localhost:3000';

export const VERY_FAST_ACTION_TIMEOUT = 1000;    // 1 second
export const FAST_ACTION_TIMEOUT = 5000;         // 5 seconds
export const SLOW_ACTION_TIMEOUT = 20000;        // 20 seconds
export const VERY_SLOW_ACTION_TIMEOUT = 40000;   // 40 seconds

export const getPage = () => global.currentPage;

/** A short token that is unique per call (time in base 36 plus 2 random bytes), for test-data names and values. */
export const newUnique = () => `${Date.now().toString(36)}${randomBytes(2).toString('hex')}`;

// Sysconfig rows the current test overwrote, each with its value from BEFORE the test's first overwrite of that row
// (first previous value per name+clientId+orgId wins). Filled by Backend's sysconfig-writing calls; the page fixture
// restores them after every test, also a failed one, so no spec needs its own afterEach.
let sysconfigsToRestore = [];

const isSameRow = (a, b) => a.name === b.name && a.clientId === b.clientId && a.orgId === b.orgId;

// The backend resets these to their defaults on every master data request and reports their previous values too.
const SCANNER_SYSCONFIG_PREFIX = 'mobileui.frontend.barcodeScanner.';

/**
 * Remembers the previous value of each row the request changed, so the page fixture can restore it after the test.
 * Left out: a row the request wrote with the value it already had, and a barcode-scanner row the request did not
 * write itself (the next master data request resets it again).
 * @param {{previousSysconfigs?: Array<{name: string, value: ?string, clientId: number, orgId: number}>}} response as returned by the backend
 * @param {Object<string, string>} [written] the sysconfigs the request wrote explicitly, by name
 */
export const rememberSysconfigsToRestore = ({ previousSysconfigs }, written) => {
  const writtenByName = written ?? {};
  const isChange = (previous) =>
    previous.name in writtenByName
      ? previous.value !== writtenByName[previous.name]
      : !previous.name.startsWith(SCANNER_SYSCONFIG_PREFIX);
  (previousSysconfigs ?? [])
    .filter(isChange)
    .filter((previous) => !sysconfigsToRestore.some((remembered) => isSameRow(remembered, previous)))
    .forEach((previous) => sysconfigsToRestore.push(previous));
};

/** Returns the remembered values; they stay remembered until forgetSysconfigsToRestore, so a failed restore is retried. */
export const getSysconfigsToRestore = () => [...sysconfigsToRestore];

/** Forgets the remembered values; call only after the restore succeeded. */
export const forgetSysconfigsToRestore = () => {
  sysconfigsToRestore = [];
};

/**
 * Selects the given grid rows: the first one with a plain click, the others with Ctrl/Cmd+click. Starting
 * from the WebUI's default single-row selection it selects nothing else; rows that are already selected
 * besides the first row are not deselected.
 * The WebUI selects a table's first row by itself when the rows arrive, or when they change and no valid
 * selection is left (frontend `reducers/tables.js`, `CREATE_TABLE` / `UPDATE_TABLE`). A plain click on the
 * only selected row deselects it (frontend `Table.handleClick`), so the first row is clicked only when it is
 * not selected yet.
 *
 * Use this for every row selection instead of a bare `row.click()`: a click on the auto-selected row
 * deselects it, and retrying the click (`expect(...).toPass()`) only hides that.
 *
 * @param {import('@playwright/test').Locator[]} rows - visible grid rows (`tr[data-testid="table-row-<id>"]`)
 */
export async function selectRows(rows) {
  expect(rows.length, 'selectRows needs at least one row').toBeGreaterThan(0);
  const [firstRow, ...otherRows] = rows;
  const isFirstRowSelected = await firstRow.evaluate((el) => el.classList.contains('row-selected'));
  if (!isFirstRowSelected) {
    await firstRow.click();
  }
  for (const row of otherRows) {
    await row.click({ modifiers: ['ControlOrMeta'] });
  }
  for (const row of rows) {
    await expect(row, 'every row must be selected').toHaveClass(/row-selected/);
  }
}

/**
 * Selects the given grid rows: the first one with a plain click, the others with Ctrl/Cmd+click. Starting
 * from the WebUI's default single-row selection it selects nothing else; rows that are already selected
 * besides the first row are not deselected.
 * The WebUI selects a table's first row by itself when the rows arrive, or when they change and no valid
 * selection is left (frontend `reducers/tables.js`, `CREATE_TABLE` / `UPDATE_TABLE`). A plain click on the
 * only selected row deselects it (frontend `Table.handleClick`), so the first row is clicked only when it is
 * not selected yet.
 *
 * Use this for every row selection instead of a bare `row.click()`: a click on the auto-selected row
 * deselects it, and retrying the click (`expect(...).toPass()`) only hides that.
 *
 * @param {import('@playwright/test').Locator[]} rows - visible grid rows (`tr[data-testid="table-row-<id>"]`)
 */
export async function selectRows(rows) {
  expect(rows.length, 'selectRows needs at least one row').toBeGreaterThan(0);
  const [firstRow, ...otherRows] = rows;
  const isFirstRowSelected = await firstRow.evaluate((el) => el.classList.contains('row-selected'));
  if (!isFirstRowSelected) {
    await firstRow.click();
  }
  for (const row of otherRows) {
    await row.click({ modifiers: ['ControlOrMeta'] });
  }
  for (const row of rows) {
    await expect(row, 'every row must be selected').toHaveClass(/row-selected/);
  }
}

/**
 * Waits for the next animation frame plus one timer turn, then sends a marker request from the
 * page and waits until Playwright reports it. Requests are reported in the order the page starts
 * them, so every request started before the marker - synchronously by an event handler, or by a
 * promise callback or zero-delay timer already queued, e.g. the PATCH a field sends when it is
 * left - has been reported to `request` listeners by then.
 *
 * A request the UI starts only after waiting for a server answer can still come later, so a
 * check that "no request was sent" must be paired with an observable outcome (editor closed,
 * value shown, value after a reload).
 */
export async function flushPendingUiTasks(page) {
  const marker = `ui-flush-barrier-${Date.now()}-${Math.random().toString(36).slice(2)}`;
  const markerSent = page.waitForRequest((request) => request.url().includes(marker), {
    timeout: SLOW_ACTION_TIMEOUT,
  });
  await page.evaluate(
    (markerParam) =>
      new Promise((resolve) => {
        requestAnimationFrame(() =>
          setTimeout(() => {
            // only the request matters, not its answer
            fetch(`/favicon.ico?${markerParam}`, { method: 'HEAD' }).catch(() => {});
            resolve();
          }, 0)
        );
      }),
    marker
  );
  await markerSent;
}

/**
 * Waits until the page has finished loading every web font it has started to load. A text set in
 * a font that arrives later is laid out again with the font's own metrics, so a geometry baseline
 * must be measured after this.
 */
export async function waitForWebFonts(page) {
  await page.evaluate(() => document.fonts.ready.then(() => undefined));
}

/**
 * Resolves when a Lookup's typeahead answered a query: a GET with `?query=` for a document field,
 * a POST with `{query}` for a view-filter parameter.
 *
 * @param {Page} page
 * @param {string|function(string): boolean} expectedQuery - the exact query text, or a predicate
 */
export function waitForTypeaheadAnswer(page, expectedQuery) {
  const isExpected =
    typeof expectedQuery === 'function' ? expectedQuery : (query) => query === expectedQuery;
  return page.waitForResponse(
    (response) => {
      if (!response.url().includes('/typeahead')) {
        return false;
      }
      const request = response.request();
      const query =
        request.method() === 'POST'
          ? (request.postDataJSON() || {}).query
          : new URL(response.url()).searchParams.get('query');
      return typeof query === 'string' && isExpected(query);
    },
    { timeout: SLOW_ACTION_TIMEOUT }
  );
}

/**
 * Collect uncaught page errors and console.error entries from `page` for a hard
 * zero-error assertion at the end of a scenario. Attach BEFORE navigating.
 */
export function collectPageErrors(page) {
  const errors = [];
  page.on('pageerror', (err) => errors.push(`pageerror: ${err.message}`));
  page.on('console', (msg) => {
    if (msg.type() === 'error') errors.push(`console.error: ${msg.text()}`);
  });
  return errors;
}

/**
 * Wrap a test step function with automatic error detection.
 * If an error toast appears during execution, the step will fail.
 */
export const step = async (title, func) =>
  await test.step(title, async () => await runAndWatchForErrors(func));

let currentErrorWatcherId = 0;
let nextErrorWatcherId = 100;

/**
 * Execute a function while watching for error toasts.
 * Uses Promise.race to fail immediately if an error toast appears.
 */
const runAndWatchForErrors = async (func) => {
  // If already watching for errors (nested call), just execute
  if (currentErrorWatcherId > 0) {
    return await func();
  }

  const watcherId = ++nextErrorWatcherId;
  currentErrorWatcherId = watcherId;

  try {
    return await Promise.race([
      func(),
      ErrorToast.waitToPopup(
        async (toastLocator) => {
          // The toast belongs to a more deeply nested watcher, not to us. Do NOT return: returning
          // resolves this branch, which settles the enclosing Promise.race and abandons func(), so
          // every remaining step and assertion of the caller is silently skipped and the test passes
          // vacuously. Hang instead, so only func() or a toast that IS ours can settle the race.
          // See e2e/CLAUDE.md "An ownership guard inside a Promise.race branch must hang, never return".
          if (currentErrorWatcherId !== watcherId) {
            await new Promise(() => {});
          }

          const textContent = await toastLocator.textContent();
          throw new Error('Unexpected error toast detected: ' + textContent);
        },
        999_000 // Very long timeout - we expect the function to complete first
      ),
    ]);
  } finally {
    // Release the slot only if we still own it. Promise.race does not cancel the losing branch, so an
    // abandoned branch can reach this finally long after the winner unwound and would otherwise clear
    // a slot a newer owner had claimed.
    if (currentErrorWatcherId === watcherId) {
      currentErrorWatcherId = 0;
    }
  }
};

/**
 * Execute a function expecting an error toast to appear.
 * Fails if no error toast appears.
 */
export const expectErrorToast = async (title, func) =>
  await test.step(title, async () => {
    try {
      await Promise.race([
        func(),
        ErrorToast.waitToPopup(
          async () => {
            // Error toast appeared as expected
            return;
          },
          VERY_SLOW_ACTION_TIMEOUT
        ),
      ]);
      throw new Error('Expected error toast to appear but it did not');
    } catch (error) {
      if (error.message.includes('Expected error toast')) {
        throw error;
      }
      // Error toast appeared, test passes
    }
  });

/**
 * True only for a deliberate evidence-capture run (`UAT_CAPTURE=1 npx playwright test ...`).
 * Unset in normal and CI runs.
 */
export const isUatCapture = () => !!process.env.UAT_CAPTURE && process.env.UAT_CAPTURE !== '0';

/**
 * Keep the current screen painted for `ms` so the video recorder captures a state the test would
 * otherwise leave within a frame or two (an open result list, an entered value, a tooltip).
 * No-op unless UAT_CAPTURE is set, so normal and CI runs keep their full speed.
 * Call it from page objects only, never from a spec.
 */
export const holdForCaptureIfEnabled = async (ms = 1500) => {
  if (!isUatCapture()) {
    return;
  }
  await getPage().waitForTimeout(ms);
};
