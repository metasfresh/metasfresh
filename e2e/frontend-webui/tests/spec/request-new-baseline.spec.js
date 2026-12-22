import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../utils/Backend';
import { LoginPage } from '../utils/pages/LoginPage';
import { DashboardPage } from '../utils/pages/DashboardPage';
import { FRONTEND_BASE_URL, SLOW_ACTION_TIMEOUT, VERY_SLOW_ACTION_TIMEOUT } from '../utils/common';

/**
 * Baseline: "New" in the standard Request window (Vorgang, AD_Window 201) works end to end.
 *
 * Opening "New" runs the column default / auto-apply-validation-rule logic for every R_Request column.
 * If that logic breaks (e.g. a column configured with auto-apply validation rule but a non-table
 * reference), "New" ends on a "Document not found" page and no request can be created at all.
 * This test creates a request through the WebUI exactly as a user does and finds it in the list.
 */

const REQUEST_WINDOW_ID = 201;

// components/notifications/Notification.js renders <div class="notification-item error">
const NOTIFICATION_ERROR = '.notification-item.error';

test.describe('Request window (Vorgang): New', () => {
    test('New request can be saved and is listed', async ({ page }) => {
        allure.epic('E0270: CRM');
        allure.story('Request window — New opens, saves and lists a new request');
        allure.tag('F00855: Request Management');
        allure.tag('F00855');
        allure.severity('critical');
        test.setTimeout(120000);

        const summary = `Baseline request ${Date.now()}`;

        await test.step('Create test user and log in', async () => {
            const masterdata = await Backend.createMasterdata({
                request: { login: { user: { language: 'en_US' } } },
            });
            await LoginPage.goto();
            await LoginPage.login(masterdata.login.user);
            await DashboardPage.expectVisible();
        });

        await test.step('Open the Request window and click New', async () => {
            await page.goto(`${FRONTEND_BASE_URL}/window/${REQUEST_WINDOW_ID}`);
            await page.locator('.header-item-container').first().waitFor({ state: 'visible', timeout: VERY_SLOW_ACTION_TIMEOUT });
            await page.keyboard.press('Alt+1'); // action menu
            await page.locator('#subheaderNav_new').click({ timeout: VERY_SLOW_ACTION_TIMEOUT });

            // A failed New ends on a "Document not found" page and never opens the form.
            // Wait for whichever comes first, then assert on the form itself.
            const form = page.locator('.form-field-Summary').first();
            const notFound = page.getByText('Document not found').first();
            await form.or(notFound).or(page.locator(NOTIFICATION_ERROR).first())
                .waitFor({ state: 'visible', timeout: VERY_SLOW_ACTION_TIMEOUT });
            await expect(notFound, 'New must not end on "Document not found"').toHaveCount(0);
            await expect(page.locator(NOTIFICATION_ERROR), 'New must not show an error').toHaveCount(0);
            await expect(form, 'New must open the form').toBeVisible();
            await expect(page).toHaveURL(new RegExp(`/window/${REQUEST_WINDOW_ID}/\\d+`));
        });

        let documentNo;
        await test.step('Fill the Summary (the only mandatory field to fill) and save', async () => {
            const field = page.locator('.form-field-Summary textarea, .form-field-Summary input').first();
            await field.fill(summary);
            // the WebUI saves on blur: await the PATCH round trip and require it to succeed
            const patch = page.waitForResponse(
                (r) => r.request().method() === 'PATCH' && r.url().includes(`/window/${REQUEST_WINDOW_ID}/`),
                { timeout: SLOW_ACTION_TIMEOUT });
            await field.blur();
            expect((await patch).ok(), 'saving the Summary must succeed').toBeTruthy();
            await expect(page.locator(NOTIFICATION_ERROR), 'saving must not show an error').toHaveCount(0);

            documentNo = (await page.locator('.form-field-DocumentNo input').first().inputValue()).replace(/[<>\s]/g, '');
            expect(documentNo, 'the new request has a document no.').toMatch(/^\d+$/);
        });

        await test.step('The new request is in the list view', async () => {
            // The list shows one page of 15 rows (frontend utils/documentListHelper.js DEFAULT_PAGE_LENGTH) in the window's default order,
            // which is oldest-first (ties on DueType/Priority are broken by DocumentNo ascending) => once 15 requests exist the new one is
            // on a later page. Sort by "No." descending (newest first) before looking the row up;
            // the header click toggles the direction depending on the current state, so the request + URL checks below pin it to descending.
            await page.goto(`${FRONTEND_BASE_URL}/window/${REQUEST_WINDOW_ID}`);
            const noHeader = page.locator('thead th').filter({ has: page.locator('[data-testid="resize-handle-DocumentNo"]') });
            await noHeader.waitFor({ state: 'visible', timeout: VERY_SLOW_ACTION_TIMEOUT });
            // register the wait BEFORE the click: the sorted page of the view must be fetched
            const sorted = page.waitForResponse(
                (r) => r.request().method() === 'GET' && r.url().includes('orderBy=-DocumentNo'),
                { timeout: SLOW_ACTION_TIMEOUT });
            await noHeader.locator('.sort-menu').click();
            expect((await sorted).ok(), 'sorting the list by No. descending must succeed').toBeTruthy();
            await expect(page).toHaveURL(/sort=-DocumentNo/);
            const row = page.locator('tbody tr td').filter({ hasText: new RegExp(`^\\s*${documentNo}\\s*$`) });
            await expect(row.first(), `list (newest no. first) contains the new request no. ${documentNo}`).toBeVisible({ timeout: VERY_SLOW_ACTION_TIMEOUT });
        });
    });
});
