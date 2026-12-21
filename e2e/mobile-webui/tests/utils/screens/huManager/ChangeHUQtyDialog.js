import { test } from '../../../../playwright.config';
import { page, SLOW_ACTION_TIMEOUT } from '../../common';
import { expect } from '@playwright/test';

const NAME = 'ChangeHUQtyDialog';
/** @returns {import('@playwright/test').Locator} */
const containerElement = () => page.getByTestId('ChangeHUQtyDialog');

export const ChangeHUQtyDialog = {
    waitForDialog: async () => await test.step(`${NAME} - Wait to open`, async () => {
        await containerElement().waitFor({ timeout: SLOW_ACTION_TIMEOUT });
    }),

    waitForDialogToClose: async () => await test.step(`${NAME} - Wait to close`, async () => {
        await containerElement().waitFor({ state: 'detached', timeout: SLOW_ACTION_TIMEOUT });
    }),

    expectVisible: async () => await test.step(`${NAME} - Expect to be displayed`, async () => {
        await expect(containerElement()).toBeVisible();
    }),

    expectFieldValue: async ({ field, expectedValue }) => await test.step(`${NAME} - Expect "${field}" to have value "${expectedValue}"`, async () => {
        await ChangeHUQtyDialog.expectVisible();
        await expect(page.getByTestId(field)).toHaveValue(expectedValue);
    }),

    type: async ({ field, value }) => await test.step(`${NAME} - Type into ${field}: ${value}`, async () => {
        await ChangeHUQtyDialog.expectVisible();
        await page.getByTestId(field).type(value);
    }),

    enterQty: async (value) => await test.step(`${NAME} - Enter qty ${value}`, async () => {
        await ChangeHUQtyDialog.expectVisible();
        await page.getByTestId('qtyEntered').fill(value);
    }),

    expectQtyValidationError: async (expectedText) => await test.step(`${NAME} - Expect qty validation error '${expectedText}'`, async () => {
        await expect(page.getByTestId('qty-validation-error')).toContainText(expectedText);
    }),

    expectNoQtyValidationError: async () => await test.step(`${NAME} - Expect no qty validation error`, async () => {
        await expect(page.getByTestId('qty-validation-error')).toHaveText(/^\s*$/);
    }),

    expectOKDisabled: async () => await test.step(`${NAME} - Expect OK button disabled`, async () => {
        await expect(page.getByTestId('ok-button')).toBeDisabled();
    }),

    expectOKEnabled: async () => await test.step(`${NAME} - Expect OK button enabled`, async () => {
        await expect(page.getByTestId('ok-button')).toBeEnabled();
    }),

    clickCancel: async () => await test.step(`${NAME} - Click Cancel`, async () => {
        await ChangeHUQtyDialog.expectVisible();
        await page.getByTestId('cancel-button').tap();
        await ChangeHUQtyDialog.waitForDialogToClose();
    }),

    /** Taps OK twice in a row, the second tap not waiting for the first one to be processed. */
    doubleTapOK: async () => await test.step(`${NAME} - Double tap OK`, async () => {
        await ChangeHUQtyDialog.expectVisible();
        const { x, y, width, height } = await page.getByTestId('ok-button').boundingBox();
        await page.touchscreen.tap(x + width / 2, y + height / 2);
        await page.touchscreen.tap(x + width / 2, y + height / 2);
        await ChangeHUQtyDialog.waitForDialogToClose();
    }),

    clickOK: async () => await test.step(`${NAME} - Click OK`, async () => {
        await ChangeHUQtyDialog.expectVisible();
        await page.getByTestId('ok-button').tap();
        await ChangeHUQtyDialog.waitForDialogToClose();
    }),
};