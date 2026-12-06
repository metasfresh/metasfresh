import { ID_BACK_BUTTON, page, SLOW_ACTION_TIMEOUT } from "../../common";
import { expect } from '@playwright/test';
import { PickingJobScreen } from './PickingJobScreen';
import { test } from "../../../../playwright.config";
import { expect } from "@playwright/test";

const NAME = 'SelectPickTargetTUScreen';
/** @returns {import('@playwright/test').Locator} */
const containerElement = () => page.locator('#SelectPickTargetScreen');
/** The screen's own content block; the container also holds the footer Back / Home buttons. */
const contentSection = () => containerElement().getByTestId('select-pick-target-content');

export const SelectPickTargetTUScreen = {
    waitForScreen: async () => await test.step(`${NAME} - Wait for screen`, async () => {
        // Use .first() to handle the brief transition where two #SelectPickTargetScreen
        // elements coexist in the DOM (one for LU, one for TU) during navigation.
        await containerElement().first().waitFor({ timeout: SLOW_ACTION_TIMEOUT });
        await page.locator('.loading').first().waitFor({ state: 'detached', timeout: SLOW_ACTION_TIMEOUT });
    }),

    /** Asserts the TU list screen is not on screen */
    expectNotShown: async () => await test.step(`${NAME} - Expect screen not shown`, async () => {
        await expect(containerElement()).toHaveCount(0);
    }),

    clickTUButton: async ({ tu }) => await test.step(`${NAME} - Click TU button`, async () => {
        await page.locator('button').filter({ hasText: tu }).tap();
    }),

    clickCloseTargetButton: async () => await test.step(`${NAME} - Click Close Target TU button`, async () => {
        await page.locator('#CloseTarget-button').tap();
    }),

    expectOnlyCloseOffered: async () => await test.step(`${NAME} - Expect only the Close target button offered`, async () => {
        await contentSection().locator('#CloseTarget-button').waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
        await expect(contentSection().locator('button')).toHaveCount(1, { timeout: SLOW_ACTION_TIMEOUT });
    }),

    expectTargetOffered: async ({ tu }) => await test.step(`${NAME} - Expect TU '${tu}' offered`, async () => {
        await contentSection().locator('button').filter({ hasText: tu }).first().waitFor({ state: 'visible', timeout: SLOW_ACTION_TIMEOUT });
    }),

    goBack: async () => await test.step(`${NAME} - Go back`, async () => {
        await page.locator(ID_BACK_BUTTON).tap();
        await PickingJobScreen.waitForScreen();
    }),
};
