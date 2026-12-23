import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../utils/Backend';
import { LoginPage } from '../utils/pages/LoginPage';
import { DashboardPage } from '../utils/pages/DashboardPage';
import { FRONTEND_BASE_URL, getPage, SLOW_ACTION_TIMEOUT } from '../utils/common';
import { SALES_ORDER_WINDOW_ID } from '../utils/WindowIds';
import { WEBAPI_BASE_URL } from '../utils/WebAPIValidation';

/**
 * A board card shows a record, so it follows the access rules of that record: a user who cannot open the record can
 * neither read nor add, move or remove its card. A user who can open it works with the board as usual.
 *
 * Board: the built-in board 540000 (table C_Order, sales order window). It is shared by all tests of the instance, so:
 * - cards are addressed by the order ids this spec created, never by position or count;
 * - lane ids are read from the board;
 * - `test.afterEach` takes the spec's own cards off again, as the default user;
 * - the last lane is used by the deactivated-order test only.
 *
 * The calls are replayed with the logged-in user's session (page.request shares the browser session cookie), the same
 * way record-access-for-attachments-and-comments.spec.js does it. A refused call is recognised by the
 * language-independent field `exception` of the error response, never by the localized error text.
 *
 * Every order gets a business partner of its own. The card shows the partner's name, so the unique partner code tells
 * whether a response or the page contains the card of that order. (The document number does not serve for this: it is
 * not part of the card, and as a short number it can occur by chance.)
 *
 * Role without access to the orders: created with `windowsWithoutAccess: [sales order window]` and with
 * `includedRoles: []`, because the default included role (WebUI) has access to that window.
 *
 * Role that sees only a part of the orders: created with `includedRoles: []` only. It may open the sales order window,
 * but has access to the main organisation only (the default included role sees all organisations), so it cannot open
 * an order of the second organisation. The default user sees both.
 */

const BOARD_ID = 540000;
const BOARD_URL = `${WEBAPI_BASE_URL}/board/${BOARD_ID}`;
const H = { 'Content-Type': 'application/json' };
const RECORD_PERMISSION_EXCEPTION = 'de.metas.ui.web.window.exceptions.DocumentPermissionException';
const DATE_PROMISED = '2027-01-15T10:00:00.000+01:00';
const LANGUAGE = 'en_US';

//
// Clean-up: the default user of the running test, the orders it may have put on the board, the extra sessions it opened
//
const cleanup = { defaultUser: undefined, orderIds: new Set(), contexts: [] };

/** The name of the exception in an error response, or undefined if the response has none. */
const exceptionOf = (text) => {
    try {
        return JSON.parse(text).exception;
    } catch {
        return undefined; // not JSON
    }
};

/**
 * Checks that a call was refused because the role cannot open the record: an error status other than 401 (401 would
 * mean that the caller was not logged in at all), and an error response whose field `exception` is the record
 * permission exception - so a call that fails for any other reason does not count as refused.
 * Returns the response text for further checks.
 */
const expectRefusedByRecordPermission = async (response, what) => {
    const status = response.status();
    const text = await response.text();
    const shown = `${status}: ${text.slice(0, 300)}`;
    expect(status >= 400 && status !== 401, `${what} must be refused (was ${shown})`).toBe(true);
    expect(exceptionOf(text), `${what} must be refused by the record permission check (was ${shown})`).toBe(RECORD_PERMISSION_EXCEPTION);
    return text;
};

/**
 * Checks that a call was refused because the user cannot see this one record: "not found" (404) or the record permission
 * exception, never with the card of the order. Which of the two is answered depends on whether another user has the
 * record open at the moment.
 */
const expectRefusedForRecord = async (response, what, order) => {
    const status = response.status();
    const text = await response.text();
    const shown = `${status}: ${text.slice(0, 300)}`;
    const isRefused = status === 404 || (status >= 400 && exceptionOf(text) === RECORD_PERMISSION_EXCEPTION);
    expect(isRefused, `${what} must be refused as "not found" or by the record permission check (was ${shown})`).toBe(true);
    expect(text, `${what}: the refused response must not carry the card`).not.toContain(order.partnerCode);
};

/** Checks that a call succeeded and returns its JSON body. */
const expectOk = async (response, what) => {
    const text = await response.text();
    expect(response.ok(), `${what} must succeed (was ${response.status()}: ${text.slice(0, 300)})`).toBe(true);
    return text ? JSON.parse(text) : undefined;
};

const loginAs = async (who, user, { fresh = false } = {}) => await test.step(`Log in as the ${who}`, async () => {
    if (fresh) await getPage().context().clearCookies();
    await LoginPage.goto();
    await LoginPage.login(user);
    await DashboardPage.expectVisible();
});

/** Opens a second, independent browser session for the given user and returns its request context. */
const openSession = async (who, user) => await test.step(`Open a second session as the ${who}`, async () => {
    const context = await getPage().context().browser().newContext();
    cleanup.contexts.push(context);
    const { username, password } = user;
    const login = await expectOk(
        await context.request.post(`${WEBAPI_BASE_URL}/login/authenticate`, { headers: H, data: { username, password } }),
        `logging in as the ${who}`);
    expect(login.loginComplete, `the ${who} has exactly one role and organisation to log in with`).toBe(true);
    return context.request;
});

const openOrder = (request, orderId) => request.get(`${WEBAPI_BASE_URL}/window/${SALES_ORDER_WINDOW_ID}/${orderId}`);

const getBoard = (request) => request.get(BOARD_URL);
const getCard = (request, orderId) => request.get(`${BOARD_URL}/card/${orderId}`);
const getCards = (request, orderIds) => request.get(`${BOARD_URL}/card`, { params: { cardIds: orderIds.join(',') } });

const addCard = (request, { laneId, orderId, position }) => {
    cleanup.orderIds.add(orderId);
    return request.post(`${BOARD_URL}/card`, { headers: H, data: { laneId, documentId: orderId, position } });
};

/** Moves a card to the given lane and/or position. */
const moveCard = (request, orderId, { laneId, position }) => request.patch(`${BOARD_URL}/card/${orderId}`, {
    headers: H,
    data: Object.entries({ laneId, position })
        .filter(([, value]) => value !== undefined)
        .map(([path, value]) => ({ op: 'replace', path, value })),
});

const removeCard = (request, orderId) => request.delete(`${BOARD_URL}/card/${orderId}`);

/** Reads the board of a user who may read it. */
const readBoard = async (request) => await expectOk(await getBoard(request), 'reading the board');

/** Creates the "new cards" view (the records that can still be added) and returns the record ids of its first page. */
const readNewCardIds = async (request, { pageLength }) => {
    const view = await expectOk(await request.post(`${BOARD_URL}/newCardsView`, { headers: H }), 'creating the "new cards" view');
    expect(view.viewId, 'the view has an id').toBeTruthy();
    const firstPage = await expectOk(
        await request.get(`${BOARD_URL}/newCardsView/${view.viewId}`, { params: { firstRow: 0, pageLength } }),
        'reading the first page of the "new cards" view');
    return firstPage.result.map((card) => String(card.cardId));
};

/** The id of the lane an order's card is in, or undefined if the order is not on the board. */
const findLaneId = (board, orderId) =>
    board.lanes.find((lane) => lane.cards.some((card) => String(card.cardId) === orderId))?.laneId;

/** The keys of the test's orders in the given lane, in the order in which the board lists them; other cards are left out. */
const orderKeysInLane = (board, laneId, orders) =>
    board.lanes.find((lane) => lane.laneId === laneId).cards
        .map((card) => Object.keys(orders).find((key) => orders[key].id === String(card.cardId)))
        .filter((key) => key !== undefined);

/** Opens the board in the browser and waits until the page has subscribed to the board's change events. */
const openBoardPage = async () => await test.step('Open the board in the browser', async () => {
    const page = getPage();
    let isSubscribed = false;
    page.on('websocket', (ws) => ws.on('framesent', ({ payload }) => {
        if (String(payload).includes(`/board/${BOARD_ID}`)) isSubscribed = true;
    }));
    await page.goto(`${FRONTEND_BASE_URL}/board/${BOARD_ID}`);
    await expect.poll(() => isSubscribed, { message: 'the page subscribes to the board', timeout: SLOW_ACTION_TIMEOUT }).toBe(true);
});

const laneCards = (laneIndex) => getPage().locator('.board-lane').nth(laneIndex).locator('.card');

/** Waits until the lane shows exactly the given ones of the test's orders, in this order; other cards are ignored. */
const expectOrdersInLane = async (laneIndex, orders, expectedKeys, what) =>
    await expect.poll(async () => {
        const texts = await laneCards(laneIndex).allTextContents();
        return texts
            .map((text) => Object.keys(orders).find((key) => text.includes(orders[key].partnerCode)))
            .filter((key) => key !== undefined);
    }, { message: what, timeout: SLOW_ACTION_TIMEOUT }).toEqual(expectedKeys);

const expectNoErrorNotification = async () =>
    await expect(getPage().locator('.notification-handler .notification-item.error'), 'no error message pops up').toHaveCount(0);

const mapValues = (object, fn) => Object.fromEntries(Object.entries(object).map(([key, value]) => fn(key, value)));

/**
 * Creates the masterdata: the given sections plus the given sales orders, each with a business partner of its own.
 * Orders have one product line unless they set `lines` themselves.
 * Returns the login users and, per order, its id and the partner code its card shows.
 */
const createMasterdata = async ({ orders, ...sections }) => {
    const masterdata = await Backend.createMasterdata({
        request: {
            ...sections,
            bpartners: mapValues(orders, (key) => [`${key}Customer`, { isCustomer: true, isSoPriceList: true }]),
            products: { product: { prices: [{ price: 10 }] } },
            warehouses: { wh: {} },
            salesOrders: mapValues(orders, (key, order) => [key, {
                bpartner: `${key}Customer`,
                warehouse: 'wh',
                datePromised: DATE_PROMISED,
                lines: [{ product: 'product', qty: 1 }],
                ...order,
            }]),
        },
    });
    expect(masterdata.login.defaultUser, 'masterdata must return the default user').toBeTruthy();
    cleanup.defaultUser = masterdata.login.defaultUser;
    return {
        login: masterdata.login,
        orders: mapValues(orders, (key) => [key, {
            id: String(masterdata.salesOrders[key].id),
            partnerCode: masterdata.bpartners[`${key}Customer`].bpartnerCode,
        }]),
    };
};

const describeTest = () => {
    allure.epic('E0180: System Administration');
    allure.story('Record access — board cards follow the record permission');
    allure.severity('critical');
    test.setTimeout(180000);
};

test.describe('Record access for board cards', () => {
    // `page` is requested here for all tests, because the helpers use the page of the running test (getPage)
    test.beforeEach(({ page }) => {
        expect(page, 'the test has a page').toBeTruthy();
        cleanup.defaultUser = undefined;
        cleanup.orderIds.clear();
        cleanup.contexts = [];
    });

    test.afterEach(async () => {
        try {
            if (cleanup.defaultUser && cleanup.orderIds.size > 0) {
                const request = await openSession('default user (clean-up)', cleanup.defaultUser);
                const board = await readBoard(request);
                for (const orderId of cleanup.orderIds) {
                    if (findLaneId(board, orderId) === undefined) continue; // the test took it off itself
                    await expectOk(await removeCard(request, orderId), `taking the card of order ${orderId} off the board`);
                }
            }
        } finally {
            for (const context of cleanup.contexts) await context.close();
        }
    });

    test('a role that cannot open the order cannot use its board card', async ({ page }) => {
        describeTest();

        const masterdata = await createMasterdata({
            login: {
                defaultUser: { language: LANGUAGE }, // default role: WebUI
                narrowUser: { language: LANGUAGE, role: 'narrow' },
            },
            roles: {
                narrow: {
                    name: 'NoOrderAccess',
                    includedRoles: [],
                    windowsWithoutAccess: [String(SALES_ORDER_WINDOW_ID)],
                },
            },
            orders: { onBoard: {}, offBoard: {} },
        });
        const { defaultUser, narrowUser } = masterdata.login;
        const { onBoard, offBoard } = masterdata.orders;

        // ---- (1) the default user prepares the board: one order on it, the other one not
        let lane1, lane2;
        await loginAs('default user', defaultUser);
        await test.step('Default user puts one order on the first lane', async () => {
            [lane1, lane2] = (await readBoard(page.request)).lanes;
            const card = await expectOk(
                await addCard(page.request, { laneId: lane1.laneId, orderId: onBoard.id }), 'adding the card');
            expect(card.description, 'the card shows the business partner, so the partner code tells whether card content was returned')
                .toContain(onBoard.partnerCode);

            const board = await readBoard(page.request);
            expect(findLaneId(board, onBoard.id), 'the order is on the first lane').toBe(lane1.laneId);
            expect(findLaneId(board, offBoard.id), 'the other order is not on the board').toBeUndefined();
        });

        // ---- (2) the narrow-role user: everything is refused
        await loginAs('user of a role without access to the orders', narrowUser, { fresh: true });
        await test.step('Contrast: the narrow role cannot open the order itself', async () => {
            await expectRefusedByRecordPermission(await openOrder(page.request, onBoard.id), 'opening the order');
        });

        await test.step('Narrow role: every board call is refused and returns no card content', async () => {
            // in this order: the reads first, so that they are checked on an unchanged board
            const calls = [
                ['reading the board', () => getBoard(page.request)],
                ['reading one card', () => getCard(page.request, onBoard.id)],
                ['reading several cards', () => getCards(page.request, [onBoard.id, offBoard.id])],
                ['adding a card', () => addCard(page.request, { laneId: lane1.laneId, orderId: offBoard.id })],
                ['moving a card', () => moveCard(page.request, onBoard.id, { laneId: lane2.laneId, position: 0 })],
                ['removing a card', () => removeCard(page.request, onBoard.id)],
            ];
            for (const [what, call] of calls) {
                const text = await expectRefusedByRecordPermission(await call(), what);
                expect(text, `${what}: the refused response must not carry the card`).not.toContain(onBoard.partnerCode);
                expect(text, `${what}: the refused response must not carry the other order's card`).not.toContain(offBoard.partnerCode);
            }
        });

        // ---- (3) the refused calls changed nothing
        await loginAs('default user', defaultUser, { fresh: true });
        await test.step('Default user finds the board unchanged', async () => {
            const board = await readBoard(page.request);
            expect(findLaneId(board, onBoard.id), 'the order is still on the first lane').toBe(lane1.laneId);
            expect(findLaneId(board, offBoard.id), 'the other order was not added').toBeUndefined();
        });
    });

    test('a user with access works with the board as before', async ({ page }) => {
        describeTest();

        const masterdata = await createMasterdata({
            login: { defaultUser: { language: LANGUAGE } }, // default role: WebUI
            orders: { onBoard: {}, offBoard: {} },
        });
        const { onBoard, offBoard } = masterdata.orders;
        await loginAs('default user', masterdata.login.defaultUser);

        let lane1, lane2;
        await test.step('Read the board', async () => {
            [lane1, lane2] = (await readBoard(page.request)).lanes;
            await expectOk(await addCard(page.request, { laneId: lane1.laneId, orderId: onBoard.id }), 'adding the first card');
            expect(findLaneId(await readBoard(page.request), onBoard.id), 'the card is on the first lane').toBe(lane1.laneId);
        });

        await test.step('Add a card', async () => {
            const card = await expectOk(
                await addCard(page.request, { laneId: lane1.laneId, orderId: offBoard.id }), 'adding a card');
            expect(String(card.cardId), 'the answer is the card of the order').toBe(offBoard.id);
            expect(card.laneId, 'the card is on the lane it was added to').toBe(lane1.laneId);
            expect(card.description, 'the card shows the order').toContain(offBoard.partnerCode);
        });

        await test.step('Move the card to the second lane', async () => {
            const card = await expectOk(
                await moveCard(page.request, offBoard.id, { laneId: lane2.laneId, position: 0 }), 'moving the card');
            expect(card.laneId, 'the card is on the second lane').toBe(lane2.laneId);
            expect(findLaneId(await readBoard(page.request), offBoard.id), 'the board shows it there').toBe(lane2.laneId);
        });

        await test.step('Read the card alone and together with another one', async () => {
            const card = await expectOk(await getCard(page.request, offBoard.id), 'reading one card');
            expect(card.description, 'the card shows the order').toContain(offBoard.partnerCode);

            const cardsById = await expectOk(await getCards(page.request, [onBoard.id, offBoard.id]), 'reading several cards');
            expect(Object.keys(cardsById).sort(), 'exactly the requested cards').toEqual([onBoard.id, offBoard.id].sort());
        });

        await test.step('Take the first card off and find it in the list of cards to add', async () => {
            await expectOk(await removeCard(page.request, onBoard.id), 'removing the first card');

            const cardIds = await readNewCardIds(page.request, { pageLength: 50 });
            expect(cardIds.length, 'at least the order that was taken off can be added').toBeGreaterThan(0);
            expect(cardIds, 'an order that is on the board is not offered').not.toContain(offBoard.id);
        });

        await test.step('Remove the card', async () => {
            await expectOk(await removeCard(page.request, offBoard.id), 'removing the card');
            expect(findLaneId(await readBoard(page.request), offBoard.id), 'the card is off the board').toBeUndefined();
        });
    });

    test('a deactivated order leaves no card behind', async ({ page }) => {
        describeTest();

        const masterdata = await createMasterdata({
            login: { defaultUser: { language: LANGUAGE } }, // default role: WebUI
            orders: { inactive: { active: false, lines: [] } },
        });
        const { inactive } = masterdata.orders;
        await loginAs('default user', masterdata.login.defaultUser);

        await test.step('Adding the deactivated order fails twice in the same way', async () => {
            // A board holds a record only once, so a row left behind by the first call shows in the second answer.
            const lastLane = (await readBoard(page.request)).lanes.slice(-1)[0];
            const addInactive = async (what) => {
                const response = await addCard(page.request, { laneId: lastLane.laneId, orderId: inactive.id });
                const text = await response.text();
                const shown = `${response.status()}: ${text.slice(0, 300)}`;
                expect(response.status(), `${what} must fail (was ${shown})`).toBeGreaterThanOrEqual(400);
                expect(response.status(), `${what} must not fail for a missing login (was ${shown})`).not.toBe(401);
                expect(exceptionOf(text), `${what} must name the exception (was ${shown})`).toBeTruthy();
                return { text, exception: exceptionOf(text), shown };
            };
            const first = await addInactive('adding the deactivated order');
            const second = await addInactive('adding it again');
            expect(second.text, `the first call must leave no card behind (second answer was ${second.shown})`).not.toContain('already added');
            expect(second.exception, `both answers must be the same error (first ${first.shown}, second ${second.shown})`).toBe(first.exception);
        });
    });

    /** Two orders of the main organisation, one of a second organisation, and a user who sees the main one only. */
    const PARTIAL_ACCESS_MASTERDATA = {
        orgs: { org2: {} },
        login: {
            defaultUser: { language: LANGUAGE }, // default role: WebUI, sees all organisations
            oneOrg: { language: LANGUAGE, role: 'oneOrg' },
        },
        roles: { oneOrg: { name: 'OneOrganisation', includedRoles: [] } },
        orders: { m1: {}, m2: {}, x: { organisation: 'org2', lines: [] } },
    };

    test('an order of another organisation is hidden and refused', async () => {
        describeTest();

        const masterdata = await createMasterdata(PARTIAL_ACCESS_MASTERDATA);
        const { m1, m2, x } = masterdata.orders;
        const defaultUser = await openSession('default user', masterdata.login.defaultUser);
        const oneOrg = await openSession('user of one organisation', masterdata.login.oneOrg);

        await test.step('Precondition: the default user can open the order of the other organisation, the other user cannot', async () => {
            await expectOk(await openOrder(defaultUser, x.id), 'opening the order of the other organisation as the default user');
            await expectOk(await openOrder(oneOrg, m1.id), 'opening an order of the own organisation');
            await expectRefusedForRecord(await openOrder(oneOrg, x.id), 'opening the order of the other organisation', x);
        });

        const [lane1, lane2] = (await readBoard(defaultUser)).lanes;
        await test.step('Default user puts one order of each organisation on the first lane', async () => {
            await expectOk(await addCard(defaultUser, { laneId: lane1.laneId, orderId: m1.id }), 'adding the first card');
            await expectOk(await addCard(defaultUser, { laneId: lane1.laneId, orderId: x.id }), 'adding the second card');
        });
        const expectBoardUnchanged = async (after) => {
            const board = await readBoard(defaultUser);
            expect(findLaneId(board, m1.id), `${after}: the own organisation's order is still on the first lane`).toBe(lane1.laneId);
            expect(findLaneId(board, x.id), `${after}: the other organisation's order is still on the first lane`).toBe(lane1.laneId);
        };
        await expectBoardUnchanged('before the calls of the other user');

        await test.step('The lists leave out the order of the other organisation', async () => {
            const board = await readBoard(oneOrg);
            expect(findLaneId(board, m1.id), 'the board shows the order of the own organisation').toBe(lane1.laneId);
            expect(findLaneId(board, x.id), 'the board must not show the order of the other organisation').toBeUndefined();
            expect(JSON.stringify(board), 'the board must not carry its card content').not.toContain(x.partnerCode);

            const both = await expectOk(await getCards(oneOrg, [m1.id, x.id]), 'reading both cards');
            expect(Object.keys(both), 'only the card of the own organisation is returned').toEqual([m1.id]);
            const hiddenOnly = await expectOk(await getCards(oneOrg, [x.id]), 'reading the hidden card in a list');
            expect(hiddenOnly, 'a list of hidden cards only is empty').toEqual({});
        });

        await test.step('Reading, moving and removing the card of the other organisation is refused', async () => {
            const own = await expectOk(await getCard(oneOrg, m1.id), 'reading the card of the own organisation');
            expect(String(own.cardId), 'contrast: the own card can be read alone').toBe(m1.id);

            await expectRefusedForRecord(await getCard(oneOrg, x.id), 'reading the card', x);
            await expectRefusedForRecord(await moveCard(oneOrg, x.id, { laneId: lane2.laneId, position: 0 }), 'moving the card', x);
            await expectBoardUnchanged('after the refused move');
            await expectRefusedForRecord(await removeCard(oneOrg, x.id), 'removing the card', x);
            await expectBoardUnchanged('after the refused removal');
        });

        await test.step('Adding the order of the other organisation is refused, and it is not offered', async () => {
            // the list of cards to add leaves out what is on the board, so the order is taken off first
            await expectOk(await removeCard(defaultUser, x.id), 'taking the card off as the default user');
            await expectRefusedForRecord(await addCard(oneOrg, { laneId: lane1.laneId, orderId: x.id }), 'adding the order', x);
            expect(findLaneId(await readBoard(defaultUser), x.id), 'the order was not added').toBeUndefined();

            const offeredToDefaultUser = await readNewCardIds(defaultUser, { pageLength: 1000 });
            expect(offeredToDefaultUser, 'contrast: the default user is offered the order').toContain(x.id);
            const offeredToOneOrg = await readNewCardIds(oneOrg, { pageLength: 1000 });
            expect(offeredToOneOrg, 'the own organisation\'s order is offered').toContain(m2.id);
            expect(offeredToOneOrg, 'the other organisation\'s order must not be offered').not.toContain(x.id);
        });
    });

    test('the column refreshes for a user who sees part of it', async ({ page }) => {
        describeTest();

        const masterdata = await createMasterdata(PARTIAL_ACCESS_MASTERDATA);
        const { orders } = masterdata;
        const { m1, m2, x } = orders;
        const defaultUser = await openSession('default user', masterdata.login.defaultUser);

        const [lane1, lane2] = (await readBoard(defaultUser)).lanes;
        await test.step('Default user puts one order of each organisation on the first lane, one on the second', async () => {
            await expectOk(await addCard(defaultUser, { laneId: lane1.laneId, orderId: m1.id }), 'adding the first card');
            await expectOk(await addCard(defaultUser, { laneId: lane1.laneId, orderId: x.id }), 'adding the second card');
            await expectOk(await addCard(defaultUser, { laneId: lane2.laneId, orderId: m2.id }), 'adding the third card');
        });

        await loginAs('user of one organisation', masterdata.login.oneOrg);
        await openBoardPage();
        await test.step('The board shows only the cards of the own organisation', async () => {
            await expectOrdersInLane(1, orders, ['m2'], 'the second lane shows the own card');
            await expectOrdersInLane(0, orders, ['m1'], 'the first lane shows the own card and not the one of the other organisation');
        });

        await test.step('Another user moves a card into the first lane: the lane refreshes without a reload', async () => {
            await expectOk(await moveCard(defaultUser, m2.id, { laneId: lane1.laneId, position: 2 }), 'moving the card');
            await expectOrdersInLane(0, orders, ['m1', 'm2'], 'the first lane shows both own cards and not the one of the other organisation');
            await expectOrdersInLane(1, orders, [], 'the card left the second lane');
            await expect(page.locator('.board .card', { hasText: x.partnerCode }), 'the hidden card is nowhere on the page').toHaveCount(0);
            await expectNoErrorNotification();
        });
    });

    test('a user who sees part of a lane moves cards by the positions they see', async ({ page }) => {
        describeTest();

        const masterdata = await createMasterdata({
            ...PARTIAL_ACCESS_MASTERDATA,
            orders: {
                x: { organisation: 'org2', lines: [] },
                x2: { organisation: 'org2', lines: [] },
                m1: {},
                m2: {},
                m3: {},
            },
        });
        const { orders } = masterdata;
        const { x, x2, m1, m2, m3 } = orders;
        const defaultUser = await openSession('default user', masterdata.login.defaultUser);

        const [lane1, , lane3] = (await readBoard(defaultUser)).lanes;
        expect(lane3.cards, 'precondition: the third lane is empty, so the positions below count this test\'s cards only').toEqual([]);
        const addToLane3 = async (order) =>
            await expectOk(await addCard(defaultUser, { laneId: lane3.laneId, orderId: order.id }), 'adding a card to the third lane');

        /** Checks what the user of one organisation sees, on the page and when reading the board, and that the other cards kept their order. */
        const expectThirdLane = async (expectedKeys, what) => {
            // the page first: it shows the order the server has pushed after the change
            await expectOrdersInLane(2, orders, expectedKeys, `on the page: ${what}`);
            const board = await readBoard(page.request);
            expect(orderKeysInLane(board, lane3.laneId, orders), `when reading the board: ${what}`).toEqual(expectedKeys);
            const allKeys = orderKeysInLane(await readBoard(defaultUser), lane3.laneId, orders);
            expect(allKeys.filter((key) => !expectedKeys.includes(key)), 'the cards this user does not see are still there, in the same order')
                .toEqual(['x', 'x2']);
        };

        await test.step('Default user puts the orders of the other organisation on the third lane, one more order on the first', async () => {
            await addToLane3(x);
            await addToLane3(x2);
            await expectOk(await addCard(defaultUser, { laneId: lane1.laneId, orderId: m3.id }), 'adding a card to the first lane');
        });

        await loginAs('user of one organisation', masterdata.login.oneOrg);
        await openBoardPage();
        await test.step('Default user adds two orders of the own organisation below them', async () => {
            // one by one, so that the page shows the order of the lane from the pushed changes
            await addToLane3(m1);
            await expectOrdersInLane(2, orders, ['m1'], 'the third lane shows the first own card');
            await addToLane3(m2);
            await expectOrdersInLane(2, orders, ['m1', 'm2'], 'the third lane shows the own cards in the order they were added');
        });

        await test.step('The user of one organisation moves the first card they see to the last position they see', async () => {
            await expectOk(await moveCard(page.request, m1.id, { position: 1 }), 'moving the card within the lane');
            await expectThirdLane(['m2', 'm1'], 'the card is at the position the user moved it to');
        });

        await test.step('The user of one organisation moves a card from another lane to the top', async () => {
            await expectOk(await moveCard(page.request, m3.id, { laneId: lane3.laneId, position: 0 }), 'moving the card into the lane');
            await expectThirdLane(['m3', 'm2', 'm1'], 'the card is before the first one the user saw');
        });
    });

    test('the refresh keeps the order and empties a column', async () => {
        describeTest();

        const masterdata = await createMasterdata({
            login: { defaultUser: { language: LANGUAGE } }, // default role: WebUI
            orders: { m1: {}, m2: {} },
        });
        const { orders } = masterdata;
        const { m1, m2 } = orders;
        const secondSession = await openSession('default user', masterdata.login.defaultUser);

        const [lane1, , lane3] = (await readBoard(secondSession)).lanes;
        expect(lane3.cards, 'precondition: the third lane is empty at the start').toEqual([]);
        await test.step('Put two orders on the third lane', async () => {
            await expectOk(await addCard(secondSession, { laneId: lane3.laneId, orderId: m1.id }), 'adding the first card');
            await expectOk(await addCard(secondSession, { laneId: lane3.laneId, orderId: m2.id }), 'adding the second card');
        });

        await loginAs('default user', masterdata.login.defaultUser);
        await openBoardPage();
        await expect(laneCards(2), 'the third lane shows both cards').toHaveCount(2);

        await test.step('A second session moves the second card before the first one, then the first one back to the top', async () => {
            // Two moves: the order in which the board lists the cards when it is opened is not defined, so only the
            // second change is certain to differ from what the page showed before.
            await expectOk(await moveCard(secondSession, m2.id, { position: 0 }), 'moving the second card to the top');
            await expectOrdersInLane(2, orders, ['m2', 'm1'], 'the third lane shows the pushed order');
            await expectOk(await moveCard(secondSession, m1.id, { position: 0 }), 'moving the first card to the top');
            await expectOrdersInLane(2, orders, ['m1', 'm2'], 'the third lane shows the next pushed order');
        });

        await test.step('The second session moves the cards out of the lane one by one', async () => {
            await expectOk(await moveCard(secondSession, m1.id, { laneId: lane1.laneId, position: 0 }), 'moving the first card out');
            await expectOrdersInLane(2, orders, ['m2'], 'the third lane shows the remaining card');
            await expectOk(await moveCard(secondSession, m2.id, { laneId: lane1.laneId, position: 0 }), 'moving the last card out');
            await expect(laneCards(2), 'the third lane is empty').toHaveCount(0);
            await expectOrdersInLane(0, orders, ['m2', 'm1'], 'the first lane shows the moved cards in the pushed order');
            await expectNoErrorNotification();
        });
    });
});
