import { expect } from '@playwright/test';
import { test } from '../../playwright.config';
import { allure } from 'allure-playwright';
import { Backend } from '../utils/Backend';
import { LoginPage } from '../utils/pages/LoginPage';
import { DashboardPage } from '../utils/pages/DashboardPage';
import { getPage } from '../utils/common';
import { BUSINESS_PARTNER_WINDOW_ID, PRODUCT_WINDOW_ID } from '../utils/WindowIds';
import { WEBAPI_BASE_URL } from '../utils/WebAPIValidation';

/**
 * A user whose role cannot open a record must not reach that record's attachments, comments and change log
 * either; a normal user still can.
 *
 * The WebUI offers a role without access to a window no way to reach these endpoints, so the spec replays the
 * server calls with the logged-in user's session (page.request shares the browser session cookie), the same way
 * role-create-restriction.spec.js replays the Quick Input create. Assertions: a refused call answers an error status
 * and names the record permission exception in the error response's language-independent field `exception`; the data
 * is unchanged. Never the localized error text.
 *
 * Record: a business partner created through the masterdata API, with one attachment and one comment.
 *
 * Role without access to the record: the role is created with `windowsWithoutAccess: [business partner window]`
 * (see JsonCreateRoleRequest) and with `includedRoles: []`, because the default included role (WebUI) has access
 * to that window. So the spec covers a record the role cannot open because of the window; a record that is
 * refused because of its organization is not covered here.
 *
 * A second business partner checks that an attachment can be fetched only through its own record. For a record that
 * does not exist, a user who may open the window gets "not found" (404).
 */

const H = { 'Content-Type': 'application/json' };
const SECRET_FILE_CONTENT = 'secret-attachment-content-record-access-spec';
const SECRET_COMMENT = 'secret-comment-record-access-spec';
const INTRUDER_COMMENT = 'intruder-comment-must-not-be-stored';
const NON_EXISTING_RECORD_ID = '999999999';
const RECORD_PERMISSION_EXCEPTION = 'de.metas.ui.web.window.exceptions.DocumentPermissionException';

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
    let exception;
    try {
        exception = JSON.parse(text).exception;
    } catch {
        exception = undefined; // not JSON: fails below
    }
    expect(exception, `${what} must be refused by the record permission check (was ${shown})`).toBe(RECORD_PERMISSION_EXCEPTION);
    return text;
};

const loginAs = async (who, user, { fresh = false } = {}) => await test.step(`Log in as the ${who}`, async () => {
    if (fresh) await getPage().context().clearCookies();
    await LoginPage.goto();
    await LoginPage.login(user);
    await DashboardPage.expectVisible();
});

const recordUrl = (recordId) => `${WEBAPI_BASE_URL}/window/${BUSINESS_PARTNER_WINDOW_ID}/${recordId}`;

const uploadFile = (page, recordId, name, content) =>
    page.request.post(`${recordUrl(recordId)}/attachments`, {
        multipart: { file: { name, mimeType: 'text/plain', buffer: Buffer.from(content) } },
    });

const addComment = (page, recordId, text) =>
    page.request.post(`${recordUrl(recordId)}/comments`, { headers: H, data: { text } });

test.describe('Record access for attachments, comments and change log', () => {
    test('a role that cannot open a record cannot reach its attachments, comments and change log', async ({ page }) => {
        allure.epic('E0180: System Administration');
        allure.story('Record access — attachments, comments and change log follow the record permission');
        allure.severity('critical');
        test.setTimeout(180000);

        const language = 'en_US';
        const masterdata = await Backend.createMasterdata({
            request: {
                login: {
                    normalUser: { language }, // default role: WebUI
                    narrowUser: { language, role: 'narrow' },
                },
                bpartners: { bp1: {}, bp2: {} },
                roles: {
                    narrow: {
                        name: 'NoRecordAccess',
                        includedRoles: [],
                        windowsWithoutAccess: [String(BUSINESS_PARTNER_WINDOW_ID)],
                    },
                },
            },
        });
        const { normalUser, narrowUser } = masterdata.login;
        expect(normalUser && narrowUser, 'masterdata must return both users').toBeTruthy();
        const recordId = String(masterdata.bpartners.bp1.id);
        const otherRecordId = String(masterdata.bpartners.bp2.id);

        // ---- (1) the normal user prepares the record: one attachment, one comment
        let attachmentId;
        await loginAs('normal user', normalUser);
        await test.step('Normal user attaches a file and writes a comment on the record', async () => {
            const up = await uploadFile(page, recordId, 'secret.txt', SECRET_FILE_CONTENT);
            expect(up.ok(), `normal user must be able to upload (status ${up.status()})`).toBe(true);
            const cm = await addComment(page, recordId, SECRET_COMMENT);
            expect(cm.ok(), `normal user must be able to comment (status ${cm.status()})`).toBe(true);

            const list = await (await page.request.get(`${recordUrl(recordId)}/attachments`)).json();
            expect(list, 'exactly the one prepared attachment').toHaveLength(1);
            attachmentId = list[0].id;
            expect(attachmentId, 'the attachment has an id').toBeTruthy();
        });

        await test.step('The attachment is reachable through its own record only', async () => {
            const viaOther = await page.request.get(`${recordUrl(otherRecordId)}/attachments/${attachmentId}`);
            expect(viaOther.status(), 'fetching it through another record is "not found"').toBe(404);
            expect(await viaOther.text(), 'the response must not carry the file content').not.toContain(SECRET_FILE_CONTENT);
        });

        await test.step('A record that does not exist is "not found"', async () => {
            const missing = recordUrl(NON_EXISTING_RECORD_ID);
            for (const path of ['attachments', `attachments/${attachmentId}`, 'comments', 'changeLog']) {
                const r = await page.request.get(`${missing}/${path}`);
                expect(r.status(), `GET ${path} of a record that does not exist`).toBe(404);
            }
            const comment = await addComment(page, NON_EXISTING_RECORD_ID, 'comment on a record that does not exist');
            expect(comment.status(), 'commenting on a record that does not exist').toBe(404);
            const upload = await uploadFile(page, NON_EXISTING_RECORD_ID, 'missing.txt', 'file for a record that does not exist');
            expect(upload.status(), 'uploading to a record that does not exist').toBe(404);
        });

        // ---- (2) the narrow-role user: everything is refused, nothing changes
        await loginAs('user of a role without access to the record', narrowUser, { fresh: true });
        await test.step('The narrow-role user is logged in and can work in another window', async () => {
            const layout = await page.request.get(`${WEBAPI_BASE_URL}/window/${PRODUCT_WINDOW_ID}/layout`);
            expect(layout.ok(), `the layout of another window is served (status ${layout.status()})`).toBe(true);
        });

        await test.step('Contrast: the narrow role cannot open the record itself', async () => {
            const r = await page.request.get(recordUrl(recordId));
            const text = await expectRefusedByRecordPermission(r, 'opening the record');
            expect(text, 'the refused response must not carry the record').not.toContain(`"id":"${recordId}"`);
        });

        await test.step('Narrow role: attachments, comments and change log are refused', async () => {
            const list = await page.request.get(`${recordUrl(recordId)}/attachments`);
            expect(await expectRefusedByRecordPermission(list, 'listing attachments'), 'the refused listing must not name the attachment')
                .not.toContain('secret.txt');

            const dl = await page.request.get(`${recordUrl(recordId)}/attachments/${attachmentId}`);
            expect(await expectRefusedByRecordPermission(dl, 'downloading the attachment'), 'the refused download must not carry the file content')
                .not.toContain(SECRET_FILE_CONTENT);

            const comments = await page.request.get(`${recordUrl(recordId)}/comments`);
            expect(await expectRefusedByRecordPermission(comments, 'reading comments'), 'the refused response must not carry the comment')
                .not.toContain(SECRET_COMMENT);

            await expectRefusedByRecordPermission(await addComment(page, recordId, INTRUDER_COMMENT), 'writing a comment');

            await expectRefusedByRecordPermission(
                await uploadFile(page, recordId, 'intruder.txt', 'intruder-file-must-not-be-stored'), 'uploading a file');

            await expectRefusedByRecordPermission(await page.request.get(`${recordUrl(recordId)}/changeLog`), 'reading the change log');

            await expectRefusedByRecordPermission(
                await page.request.delete(`${recordUrl(recordId)}/attachments/${attachmentId}`), 'deleting the attachment');
        });

        // ---- (3) the normal user still works, and nothing was changed by the refused calls
        await loginAs('normal user', normalUser, { fresh: true });
        await test.step('Normal user still lists, downloads and comments; the refused calls changed nothing', async () => {
            const listResp = await page.request.get(`${recordUrl(recordId)}/attachments`);
            expect(listResp.ok(), `normal user lists attachments (status ${listResp.status()})`).toBe(true);
            const list = await listResp.json();
            expect(list, 'no attachment added or removed by the narrow role').toHaveLength(1);
            expect(list[0].id).toBe(attachmentId);
            expect(list.map((e) => e.name), 'the intruder file was not stored').not.toContain('intruder.txt');

            const dl = await page.request.get(`${recordUrl(recordId)}/attachments/${attachmentId}`);
            expect(dl.ok(), `normal user downloads the attachment (status ${dl.status()})`).toBe(true);
            expect(await dl.text(), 'the download is the uploaded content').toContain(SECRET_FILE_CONTENT);

            const commentsResp = await page.request.get(`${recordUrl(recordId)}/comments`);
            expect(commentsResp.ok(), `normal user reads comments (status ${commentsResp.status()})`).toBe(true);
            const comments = await commentsResp.json();
            expect(comments.map((c) => c.text), 'only the original comment exists').toEqual([SECRET_COMMENT]);

            const more = await addComment(page, recordId, 'second comment by the normal user');
            expect(more.ok(), `normal user still comments (status ${more.status()})`).toBe(true);
            const after = await (await page.request.get(`${recordUrl(recordId)}/comments`)).json();
            expect(after, 'the normal user comment was stored').toHaveLength(2);

            const log = await page.request.get(`${recordUrl(recordId)}/changeLog`);
            expect(log.ok(), `normal user reads the change log (status ${log.status()})`).toBe(true);
        });
    });
});
