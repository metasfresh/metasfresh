import { expect } from "@playwright/test";
import { test } from "../../playwright.config";
import { allure } from "allure-playwright";
import { Backend } from "../utils/Backend";
import { LoginPage } from "../utils/pages/LoginPage";
import { DashboardPage } from "../utils/pages/DashboardPage";
import { FRONTEND_BASE_URL, VERY_SLOW_ACTION_TIMEOUT } from "../utils/common";
import { openWindowOnOwnRows } from "../utils/WebAPISetup";
import { WEBAPI_BASE_URL } from "../utils/WebAPIValidation";
import {
  CT_PENDING_RESULT_WINDOW_ID,
  CT_TOUR_WINDOW_ID,
} from "../utils/WindowIds";

/** the date-time columns of the tab Stopps */
const STOPS_DATE_TIME_COLUMNS = [
  "CT_ETA_Arrived",
  "CT_ETA_Done",
  "CT_ResultAt",
  "CT_AssignedReceivedAt",
  "CT_LastEventAt",
];

const LANGUAGES = [
  { language: "de_DE", label: "German" },
  { language: "en_US", label: "English" },
];

/**
 * Two Connect-Transport tours of the carrier's feedback: the tour T1 with the stops of the orders SO1 and SO2,
 * the tour T2 with the stop of the order SO3. Each order is for its own customer: a stop is an address of a run, and
 * one stop is on one tour only. The stops are the delivery plannings metasfresh creates for the
 * orders (their shipper creates delivery plannings); the tours are what the tour_assigned file leaves.
 */
const createToursFixture = async (language) =>
  Backend.createMasterdata({
    language,
    request: {
      login: { user: { language } },
      bpartners: {
        C1: { isCustomer: true, isSoPriceList: true },
        C2: { isCustomer: true, isSoPriceList: true },
        C3: { isCustomer: true, isSoPriceList: true },
      },
      products: {
        P1: { type: "Item", prices: [{ price: 10.0, currencyCode: "EUR" }] },
      },
      warehouses: { wh: {} },
      shippers: { ct: { isCreateDeliveryPlanning: true } },
      salesOrders: {
        SO1: {
          bpartner: "C1",
          warehouse: "wh",
          shipper: "ct",
          datePromised: tomorrow(),
          lines: [{ product: "P1", qty: 1 }],
        },
        SO2: {
          bpartner: "C2",
          warehouse: "wh",
          shipper: "ct",
          datePromised: tomorrow(),
          lines: [{ product: "P1", qty: 2 }],
        },
        SO3: {
          bpartner: "C3",
          warehouse: "wh",
          shipper: "ct",
          datePromised: tomorrow(),
          lines: [{ product: "P1", qty: 3 }],
        },
      },
      ctTours: {
        T1: { salesOrders: ["SO1", "SO2"], isWithPendingResult: true },
        T2: { salesOrders: ["SO3"] },
      },
    },
  });

const tomorrow = () => new Date(Date.now() + 24 * 60 * 60 * 1000).toISOString();

/**
 * Opens the tour in the tour window and returns the ids of the rows its tab "Stopps" lists, once the tab shows
 * `expectedCount` rows. A tab that is not linked to its tour lists far more rows (every delivery planning).
 */
const openTourAndReadStops = async ({ page, ctTourId, expectedCount }) =>
  await test.step(`Open tour ${ctTourId} and read its tab Stopps`, async () => {
    // waits for the rows on the page, not for the tab's response (a response wait can be missed: claude-docs/selectors-and-gotchas.md)
    await page.goto(
      `${FRONTEND_BASE_URL}/window/${CT_TOUR_WINDOW_ID}/${ctTourId}`,
    );

    // the tour window has one grid: its tab Stopps
    const rows = page.locator('tr[data-testid^="table-row-"]');
    await expect(
      rows,
      `the tab Stopps of tour ${ctTourId} lists only the stops of that tour`,
    ).toHaveCount(expectedCount, {
      timeout: VERY_SLOW_ACTION_TIMEOUT,
    });
    const testIds = await rows.evaluateAll((trs) =>
      trs.map((tr) => tr.getAttribute("data-testid")),
    );
    return testIds
      .map((testId) => Number(testId.replace("table-row-", "")))
      .sort((a, b) => a - b);
  });

test.describe("Connect-Transport windows - a tour with its stops, and the waiting results", () => {
  test.beforeEach(() => {
    allure.epic("E0360: Transport (Extralogistik)");
    allure.tag("F29093: Tour");
    allure.tag("F29093");
    allure.story("Connect-Transport tour window and waiting-results window");
    allure.severity("critical");
  });

  for (const { language, label } of LANGUAGES) {
    test(`the tab Stopps of a tour lists exactly the stops of that tour; the waiting results open filtered to the unprocessed ones (${label})`, async ({
      page,
    }) => {
      test.setTimeout(300000);
      allure.description(`
## Connect-Transport tour window ${CT_TOUR_WINDOW_ID} and waiting-results window ${CT_PENDING_RESULT_WINDOW_ID}

1. Creates three completed sales orders whose shipper creates delivery plannings, and two Connect-Transport
   tours as the carrier's tour_assigned feedback leaves them: tour T1 with the stops of SO1 and SO2, tour T2
   with the stop of SO3.
2. Opens T1 in the tour window: the tab Stopps lists exactly the two delivery plannings of T1, in no case
   other plannings of the system.
3. Opens T2: the tab Stopps lists exactly its one delivery planning.
4. A waiting result of the first stop of T1: its grid row shows T1, and the zoom opens T1 in the tour window.
5. Opens the waiting-results window: its list is created with the default filter "Processed = No".
`);

      const masterdata = await createToursFixture(language);
      const tour1 = masterdata.ctTours.T1;
      const tour2 = masterdata.ctTours.T2;
      expect(
        tour1.deliveryPlanningIds,
        "tour T1 has the stops of SO1 and SO2",
      ).toHaveLength(2);
      expect(
        tour2.deliveryPlanningIds,
        "tour T2 has the stop of SO3",
      ).toHaveLength(1);

      await LoginPage.goto();
      await LoginPage.login(masterdata.login.user);
      await DashboardPage.expectVisible();

      await test.step("Tour T1: the tab Stopps lists exactly its two stops", async () => {
        const stopIds = await openTourAndReadStops({
          page,
          ctTourId: tour1.ctTourId,
          expectedCount: 2,
        });
        expect(stopIds).toEqual(
          [...tour1.deliveryPlanningIds].sort((a, b) => a - b),
        );

        // the date-time columns are wide enough for date and time (widget size M; without one they get the narrowest column class)
        for (const column of STOPS_DATE_TIME_COLUMNS) {
          await expect(
            page.locator(`[data-testid="column-${column}"]`),
            `column ${column} of the tab Stopps`,
          ).toHaveClass(/\btd-md\b/);
        }
      });

      await test.step("Tour T2: the tab Stopps lists exactly its one stop", async () => {
        const stopIds = await openTourAndReadStops({
          page,
          ctTourId: tour2.ctTourId,
          expectedCount: 1,
        });
        expect(stopIds).toEqual(tour2.deliveryPlanningIds);
      });

      await test.step("A waiting result of a stop of tour T1 shows that tour and zooms into it", async () => {
        await openWindowOnOwnRows(page, CT_PENDING_RESULT_WINDOW_ID, [
          tour1.pendingResultId,
        ]);
        const tourCell = page
          .locator(`tr[data-testid="table-row-${tour1.pendingResultId}"]`)
          .locator('[data-cy="cell-CT_Tour_ID"]');
        await expect(tourCell, "the tour of the waiting result").toContainText(
          tour1.tourRef,
          { timeout: VERY_SLOW_ACTION_TIMEOUT },
        );

        for (const column of ["EventTimestamp", "ReceivedAt"]) {
          await expect(
            page.locator(`[data-testid="column-${column}"]`),
            `column ${column} of the waiting results`,
          ).toHaveClass(/\btd-md\b/);
        }

        await tourCell.click({ button: "right" });
        // the menu caption is translated; the icon is not
        const zoomIntoItem = page
          .locator(".context-menu-open .context-menu-item")
          .filter({ has: page.locator("i.meta-icon-share") });
        await expect(zoomIntoItem).toHaveCount(1);
        const zoomResolved = page.waitForResponse(
          (response) =>
            response.url().includes("/field/CT_Tour_ID/zoomInto") &&
            response.status() === 200,
          { timeout: VERY_SLOW_ACTION_TIMEOUT },
        );
        // a grid zoom opens the target in a new tab
        const tourTabOpened = page.context().waitForEvent("page");
        await zoomIntoItem.click();

        const zoomPayload = await (await zoomResolved).json();
        expect(String(zoomPayload.documentPath.windowId)).toBe(
          String(CT_TOUR_WINDOW_ID),
        );
        expect(String(zoomPayload.documentPath.documentId)).toBe(
          String(tour1.ctTourId),
        );
        const tourTab = await tourTabOpened;
        await tourTab.waitForLoadState("domcontentloaded");
        expect(tourTab.url()).toContain(
          `/window/${CT_TOUR_WINDOW_ID}/${tour1.ctTourId}`,
        );
        await tourTab.close();
      });

      await test.step("The waiting-results window opens with its default filter Processed = No", async () => {
        // Read the list the window created by its viewId in the URL (the frontend sets it once the view exists) and then the view
        // through the web API, rather than catching the creating POST in flight, which can be missed
        // (claude-docs/selectors-and-gotchas.md; same reading as purchase-cockpit-horizon-jump.spec.js).
        const viewIdOf = (url) =>
          new URL(url.toString()).searchParams.get("viewId");
        const previousViewId = viewIdOf(page.url());
        await page.goto(
          `${FRONTEND_BASE_URL}/window/${CT_PENDING_RESULT_WINDOW_ID}`,
        );
        await page.waitForURL(
          (url) => !!viewIdOf(url) && viewIdOf(url) !== previousViewId,
          { timeout: VERY_SLOW_ACTION_TIMEOUT },
        );
        const viewResponse = await page.request.get(
          `${WEBAPI_BASE_URL}/documentView/${CT_PENDING_RESULT_WINDOW_ID}/${viewIdOf(page.url())}?firstRow=0&pageLength=1`,
        );
        expect(viewResponse.ok(), "the list of the window can be read").toBe(
          true,
        );
        const view = await viewResponse.json();

        const processedParameters = (view.filters || []).flatMap((filter) =>
          (filter.parameters || []).filter(
            (parameter) => parameter.parameterName === "Processed",
          ),
        );
        expect(
          processedParameters,
          "the list is filtered by Processed",
        ).toHaveLength(1);
        expect(
          processedParameters[0].value,
          "the default of the filter Processed is No",
        ).toBe(false);

        // the list shows the tour of each waiting result (a link to the tour window)
        await expect(
          page.locator('[data-testid="column-CT_Tour_ID"]'),
          "the list has the column of the tour",
        ).toBeVisible({ timeout: VERY_SLOW_ACTION_TIMEOUT });
      });
    });
  }
});
