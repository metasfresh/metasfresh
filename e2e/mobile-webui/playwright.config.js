// @ts-check
import { defineConfig, devices, test as testOrig } from '@playwright/test';
import { setCurrentPage, resetErrorWatchers } from "./tests/utils/common";
import { installFakeCameraIfBrowserExposesNone } from "./tests/utils/fakeCamera";
import { trackInFlightXhr } from "./tests/utils/inFlightXhr";
import { restoreSysconfigsChangedByTest } from "./tests/utils/screens/Backend";
import os from 'os';

// Base Chromium launch args for the Mobile Chrome project. Exported so a spec that must add an arg
// (e.g. --lang to reproduce a device browser language) can spread these instead of duplicating the
// list: Playwright replaces launchOptions.args wholesale rather than merging, so without a shared
// source every such spec would carry its own copy that silently drifts when an arg is added here.
export const MOBILE_CHROME_LAUNCH_ARGS = [
    '--no-sandbox', // Avoids sandboxing issues inside Docker
    '--unsafely-treat-insecure-origin-as-secure=http://app-test:8282,http://mobile:80,http://mobile', // Treats these as secure origins so navigator.mediaDevices (secure-context-only) is defined at http://mobile (mirrors production HTTPS)
    '--disable-features=StrictOriginPolicy,HttpsOnlyMode,BlockInsecurePrivateNetworkRequests', // Disables HSTS enforcement
    '--disable-site-isolation-trials', // Helps disable security sandboxing
    '--disable-web-security', // Disables web security (CORS, mixed content, etc.)
    '--ignore-certificate-errors', // Ignores SSL certificate errors
    '--allow-insecure-localhost', // Allows HTTP on local addresses
    '--allow-running-insecure-content', // Allows mixed content (HTTP on HTTPS)
    '--use-fake-ui-for-media-stream', // Suppress getUserMedia permission dialog in CI (no physical camera)
    // Provide a synthetic camera so getUserMedia() succeeds in CI. NOTE: reachable only
    // via navigator.mediaDevices, which plain-HTTP non-localhost origins do not expose --
    // see tests/utils/fakeCamera.js, which fills that gap.
    '--use-fake-device-for-media-stream',
];

// Larger screen kept for the POS specs (tests/spec/pos): the POS UI is not a handheld-scanner screen, so it
// stays on the Pixel 5 screen size instead of the 320x534 default of the Mobile Chrome project below.
// A POS spec applies it with `test.use(POS_SCREEN)`, which is scoped to that file.
export const POS_SCREEN = {
    viewport: devices['Pixel 5'].viewport,
    screen: devices['Pixel 5'].screen,
};

/**
 * @see https://playwright.dev/docs/test-configuration
 */
export default defineConfig({
    testDir: './tests',
    workers: 1, // Runs test files sequentially
    fullyParallel: false, // Run tests in files in parallel
    forbidOnly: !!process.env.CI, // Fail the build on CI if you accidentally left test.only in the source code.
    retries: process.env.CI ? 2 : 0, // Retry on CI only
    reporter: [ // See https://playwright.dev/docs/test-reporters
        ['list'],
        ['html', { outputFolder: 'playwright-report/html', open: 'never' }],
        ['junit', { outputFile: 'playwright-report/junit/results.xml' }],
        ['allure-playwright', {
            resultsDir: 'allure-results',
            detail: true,
            suiteTitle: true,
            links: {
                issue: {
                    nameTemplate: 'GitHub Issue #%s',
                    urlTemplate: 'https://github.com/metasfresh/metasfresh/issues/%s',
                },
                tms: {
                    nameTemplate: 'Feature %s',
                    urlTemplate: 'https://docs.google.com/spreadsheets/d/1HYDaiNZVseCg4WtIaxJQ-LLclNl7vkHXp6WsMEaKK9A/edit#gid=1284833774',
                },
            },
            categories: [
                { name: 'Timing/Timeout issues', messageRegex: '.*timeout.*|.*timed out.*|.*waiting.*' },
                { name: 'Backend API errors', messageRegex: '.*Backend API error.*|.*500.*|.*503.*' },
                { name: 'Network errors', messageRegex: '.*network.*|.*connection.*|.*ECONNREFUSED.*' },
            ],
            environmentInfo: {
                os_platform: os.platform(),
                os_release: os.release(),
                node_version: process.version,
                test_environment: process.env.CI ? 'CI' : 'Local',
            },
        }],
    ],
    timeout: 120000, // Set global timeout
    /* Shared settings for all the projects below. See https://playwright.dev/docs/api/class-testoptions. */
    use: {
        /* Base URL to use in actions like `await page.goto('/')`. */
        // baseURL: 'http://127.0.0.1:3000',

        /* Collect trace when retrying the failed test. See https://playwright.dev/docs/trace-viewer */
        //trace: 'on-first-retry',
        // CI sets PLAYWRIGHT_TRACE=retain-on-failure (traces of passed tests were 93 % of the uploaded results);
        // local runs record every trace, which the evidence-video captioner needs.
        trace: process.env.PLAYWRIGHT_TRACE || 'on',

        react: true,  // Enables React component detection

        // actionTimeout: 60000, // per action timeout

        video: 'on',
    },

    projects: [
        {
            name: 'Mobile Chrome',
            use: {
                ...devices['Pixel 5'],
                // Smallest real handheld scanner we support (Zebra MC3300x, 320x534 CSS px): every spec must pass
                // at this size, so a layout that works here works on the larger devices too (e.g. Zebra TC22, 360x720).
                // Keeps the Pixel 5 touch / mobile / user-agent emulation; only the screen size is replaced.
                viewport: { width: 320, height: 534 },
                screen: { width: 320, height: 534 },
                launchOptions: {
                    args: [...MOBILE_CHROME_LAUNCH_ARGS],
                },
            },
        },
    ],
});

export const testContext = {};

export const test = testOrig.extend({
    page: async ({ page }, use) => {
        setCurrentPage(page);
        resetErrorWatchers();
        Object.keys(testContext).forEach(key => delete testContext[key]);
        await installFakeCameraIfBrowserExposesNone(page);
        await trackInFlightXhr(page);

        try {
            await use(page);
        } finally {
            await restoreSysconfigsChangedByTest();
        }
    },
});
