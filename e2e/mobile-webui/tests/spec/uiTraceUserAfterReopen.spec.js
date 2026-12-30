import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import { FRONTEND_BASE_URL, setCurrentPage, SLOW_ACTION_TIMEOUT } from '../utils/common';
import { trackInFlightXhr } from '../utils/inFlightXhr';
import { Backend } from '../utils/screens/Backend';
import { LoginScreen } from '../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../utils/screens/ApplicationsListScreen';
import { PickingJobsListScreen } from '../utils/screens/picking/PickingJobsListScreen';

/**
 * UI trace entries carry the user, also when the app was reopened without a new login.
 *
 * The app logs in by itself from its cookies when it is opened in a new browser tab, e.g. after a device restart.
 * The trace keeps the user per tab, so it has to get the user from that automatic login too.
 */

// Collects the trace events of all tabs. They share one event store and each tab uploads whatever is in it,
// so the uploading tab says nothing about where an event comes from: the event's own tabId does.
const collectTraceEvents = (context) => {
    const events = [];
    context.on('request', (request) => {
        if (request.method() === 'POST' && request.url().endsWith('/api/v2/trace')) {
            events.push(...request.postDataJSON().events);
        }
    });
    return events;
};

const describe = ({ eventName, caption, user }) => ({ eventName, caption, username: user?.username });

test('UI trace keeps the user when the app is reopened in a new tab, until the logout', async ({ page }) => {
    allure.epic('E0105: Mobile UI');
    allure.story('UI trace entries carry the user after the app is reopened without a new login');
    allure.severity('normal');

    const masterdata = await Backend.createMasterdata({
        language: 'en_US',
        request: { login: { user: { language: 'en_US' } } },
    });
    const { username } = masterdata.login.user;
    const allEvents = collectTraceEvents(page.context());

    await LoginScreen.login(masterdata.login.user);

    const reopenedPage = await test.step('Close the tab and open the app in a new one', async () => {
        const newPage = await page.context().newPage();
        await trackInFlightXhr(newPage);
        await page.close();
        setCurrentPage(newPage);
        await newPage.goto(FRONTEND_BASE_URL);
        await ApplicationsListScreen.waitForScreen(); // i.e. no login screen
        return newPage;
    });
    const tabId = await reopenedPage.evaluate(() => window.sessionStorage.getItem('tab_id'));
    const eventsOfTab = () => allEvents
        .filter((event) => event.device?.tabId === tabId)
        .sort((event1, event2) => event1.timestamp - event2.timestamp);
    const waitForEvent = async (predicate) => await test.step('Wait for the trace event to be uploaded', async () => {
        await expect.poll(() => eventsOfTab().filter(predicate).length, { timeout: SLOW_ACTION_TIMEOUT }).toBeGreaterThan(0);
    });

    await ApplicationsListScreen.startApplication('picking');
    await PickingJobsListScreen.waitForScreen();
    await waitForEvent(({ eventName }) => eventName === 'buttonClick');

    await test.step('Expect the user on every entry, and no login entry', async () => {
        const events = eventsOfTab().map(describe);
        expect(events.filter((event) => event.username !== username)).toEqual([]);
        expect(events.filter((event) => event.eventName === 'login')).toEqual([]);
    });

    await reopenedPage.locator('#Home-button').tap();
    await ApplicationsListScreen.waitForScreen();
    await ApplicationsListScreen.logout();
    await waitForEvent(({ eventName }) => eventName === 'logout');

    await test.step('Reload the login screen and switch the login method', async () => {
        await reopenedPage.reload({ waitUntil: 'load' });
        await LoginScreen.waitForScreen();
        await reopenedPage.locator('.alternative-button').first().tap();
    });
    const isAfterLogout = (event) => event.timestamp > eventsOfTab().find(({ eventName }) => eventName === 'logout').timestamp;
    await waitForEvent((event) => isAfterLogout(event) && event.eventName === 'buttonClick' && event.caption === 'Switch to...');

    await test.step('Expect the user on the logout entry and on none after it', async () => {
        const events = eventsOfTab();
        expect(describe(events.find(({ eventName }) => eventName === 'logout')).username).toBe(username);
        expect(events.filter(isAfterLogout).map(describe).filter((event) => event.username != null)).toEqual([]);
    });
});
