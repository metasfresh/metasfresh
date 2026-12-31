import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import { FRONTEND_BASE_URL, setCurrentPage, SLOW_ACTION_TIMEOUT } from '../utils/common';
import { preparePage } from '../utils/preparePage';
import { Backend } from '../utils/screens/Backend';
import { LoginScreen } from '../utils/screens/LoginScreen';
import { ApplicationsListScreen } from '../utils/screens/ApplicationsListScreen';
import { PickingJobsListScreen } from '../utils/screens/picking/PickingJobsListScreen';

/**
 * UI trace entries carry the user who is logged in, and none when nobody is.
 *
 * The app logs in by itself from its cookies when it is opened in a new browser tab, e.g. after a device restart.
 * The trace keeps the user per tab, so it has to follow that automatic login, and also its absence once the cookies expired.
 */

const setAllureData = (story) => {
    allure.epic('E0295: Frontend MobileUI');
    allure.tag('F12000: Frontend MobileUI');
    allure.tag('F12000');
    allure.story(story);
    allure.severity('normal');
};

const createUser = async () => {
    const masterdata = await Backend.createMasterdata({
        language: 'en_US',
        request: { login: { user: { language: 'en_US' } } },
    });
    return masterdata.login.user;
};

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

const eventsOfTab = async (allEvents, page) => {
    // The app creates the tab id with its first event, which can be a moment after the screen is ready.
    const tabIdHandle = await page.waitForFunction(() => window.sessionStorage.getItem('tab_id'), null, { timeout: SLOW_ACTION_TIMEOUT });
    const tabId = await tabIdHandle.jsonValue();
    return () => allEvents
        .filter((event) => event.device?.tabId === tabId)
        .sort((event1, event2) => event1.timestamp - event2.timestamp);
};

// Only valid once the event with the given name was uploaded.
const isAfter = (getEvents, name) => (event) => event.timestamp > getEvents().find(({ eventName }) => eventName === name).timestamp;

const waitForEvent = async (getEvents, predicate) => await test.step('Wait for the trace event to be uploaded', async () => {
    await expect.poll(() => getEvents().filter(predicate).length, { timeout: SLOW_ACTION_TIMEOUT }).toBeGreaterThan(0);
});

const isSwitchAuthMethod = ({ eventName, caption }) => eventName === 'buttonClick' && caption === 'Switch to...';

const describe = ({ eventName, caption, user }) => ({ eventName, caption, userId: user?.userId, username: user?.username });
const hasUser = ({ userId, username }) => userId != null || username != null;

[
    { loginMethod: 'password', login: LoginScreen.login },
    { loginMethod: 'QR code', login: LoginScreen.loginByQRCode },
].forEach(({ loginMethod, login }) => {
    test(`UI trace keeps the user when the app is reopened in a new tab, until the logout (${loginMethod})`, async ({ page }) => {
        setAllureData('UI trace entries carry the user after the app is reopened without a new login');
        allure.parameter('Login method', loginMethod);

        const user = await createUser();
        const allEvents = collectTraceEvents(page.context());

        await login(user);
        const getEventsOfFirstTab = await eventsOfTab(allEvents, page);
        await waitForEvent(getEventsOfFirstTab, ({ eventName }) => eventName === 'login');
        const { userId, username } = describe(getEventsOfFirstTab().find(({ eventName }) => eventName === 'login'));
        expect(username).toBe(user.username);

        const reopenedPage = await test.step('Close the tab and open the app in a new one', async () => {
            const newPage = await page.context().newPage();
            await preparePage(newPage);
            await page.close();
            setCurrentPage(newPage);
            await newPage.goto(FRONTEND_BASE_URL);
            await ApplicationsListScreen.waitForScreen(); // i.e. no login screen
            return newPage;
        });
        const getEvents = await eventsOfTab(allEvents, reopenedPage);

        await ApplicationsListScreen.startApplication('picking');
        await PickingJobsListScreen.waitForScreen();
        await waitForEvent(getEvents, ({ eventName }) => eventName === 'buttonClick');

        await test.step('Expect the user on every entry, and no login entry', async () => {
            const events = getEvents().map(describe);
            expect(events.filter((event) => event.username !== username || event.userId !== userId)).toEqual([]);
            expect(events.filter((event) => event.eventName === 'login')).toEqual([]);
        });

        await PickingJobsListScreen.goBack();
        await ApplicationsListScreen.logout();
        await waitForEvent(getEvents, ({ eventName }) => eventName === 'logout');

        await test.step('Reload the login screen and switch the login method', async () => {
            await reopenedPage.reload({ waitUntil: 'load' });
            await LoginScreen.waitForScreen();
            await LoginScreen.switchAuthMethod();
        });
        const isAfterLogout = isAfter(getEvents, 'logout');
        await waitForEvent(getEvents, (event) => isAfterLogout(event) && isSwitchAuthMethod(event));

        await test.step('Expect the user on the logout entry and on none after it', async () => {
            const events = getEvents();
            expect(describe(events.find(({ eventName }) => eventName === 'logout')).username).toBe(username);
            expect(events.filter(isAfterLogout).map(describe).filter(hasUser)).toEqual([]);
        });
    });
});

test('UI trace has no user on the login screen after the login expired', async ({ page }) => {
    setAllureData('UI trace entries do not carry the previous user once the login expired');

    const user = await createUser();
    const allEvents = collectTraceEvents(page.context());

    await LoginScreen.login(user);
    const getEvents = await eventsOfTab(allEvents, page);
    await waitForEvent(getEvents, ({ eventName }) => eventName === 'login');

    await test.step('Let the login expire and reload', async () => {
        await page.context().clearCookies();
        await page.reload({ waitUntil: 'load' });
        await LoginScreen.waitForScreen();
    });

    await LoginScreen.switchAuthMethod();
    const isSwitchAfterLogin = (event) => isAfter(getEvents, 'login')(event) && isSwitchAuthMethod(event);
    await waitForEvent(getEvents, isSwitchAfterLogin);

    await test.step('Expect the user on the login entry and none on the login screen', async () => {
        const events = getEvents();
        expect(describe(events.find(({ eventName }) => eventName === 'login')).username).toBe(user.username);
        expect(events.filter(isSwitchAfterLogin).map(describe).filter(hasUser)).toEqual([]);
    });
});
