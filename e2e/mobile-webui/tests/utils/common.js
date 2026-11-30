import { test } from '../../playwright.config';
import { expect } from '@playwright/test';
import { ErrorScreen } from './screens/ErrorScreen';
import { ErrorToast } from './dialogs/ErrorToast';

export const FRONTEND_BASE_URL = process.env.FRONTEND_BASE_URL || 'http://localhost:3001/mobile';

export const VERY_FAST_ACTION_TIMEOUT = 1000; // 1sec
export const FAST_ACTION_TIMEOUT = 5000; // 5sec
// Window for the keyboard barcode-reader hook to flush a scanned barcode (rateMs default 300ms).
// Used only for the negative dedup assertion (count must NOT change), where there's no new DOM to poll.
export const BARCODE_HOOK_FLUSH_MS = 500;
export const SLOW_ACTION_TIMEOUT = 20000; // 20sec
export const VERY_SLOW_ACTION_TIMEOUT = 40000; //40sec
export const ID_BACK_BUTTON = '#Back-button';

export let page = null;

// Browser-console recording. Some app code paths are invisible on screen but log a diagnostic before
// falling back to a state that looks exactly like the normal one; the logged line is then the only
// observable that tells the two apart (see
// DistributionLinePickFromScreen.expectHUScanNotCausedByFailedHULookup). Recording is armed with the
// page fixture, so no spec has to set anything up and a normal run pays no timing cost.
//
// Cap on the messages one test keeps, so a chatty page cannot grow the buffer without bound. Anything
// past the cap is counted, not kept — see expectNoConsoleMessageMatching for why the count matters.
const MAX_RECORDED_CONSOLE_MESSAGES = 5000;

// The recorder of the CURRENT test, or null before the page fixture armed one.
let consoleRecorder = null;

// Each recorder owns its OWN buffer and counters, closed over by its handler — never a module-level
// binding. A handler that closed over the *binding* would keep writing into whatever buffer is current,
// so a page still emitting after the next test started would pollute that test's buffer and produce a
// RED attributed to the wrong test.
const startConsoleRecorder = (currentPage) => {
    const messages = [];
    let droppedMessageCount = 0;
    const handler = (message) => {
        if (messages.length < MAX_RECORDED_CONSOLE_MESSAGES) {
            messages.push(`${message.type()}: ${message.text()}`);
        } else {
            droppedMessageCount++;
        }
    };
    currentPage.on('console', handler);
    return {
        messages,
        getDroppedMessageCount: () => droppedMessageCount,
        stop: () => currentPage.off('console', handler),
    };
};

export const setCurrentPage = (currentPage) => {
    // Stop the previous test's recorder so its page cannot go on feeding a listener we no longer read.
    consoleRecorder?.stop();
    page = currentPage;
    consoleRecorder = startConsoleRecorder(currentPage);
}

// Sysconfig rows the current test overwrote, each with its value from BEFORE the test's first overwrite of that row
// (first previous value per name+clientId+orgId wins). Filled by Backend's sysconfig-writing calls; the page fixture
// restores them after every test, also a failed one, so no spec needs its own afterEach.
let sysconfigsToRestore = [];

const isSameRow = (a, b) => a.name === b.name && a.clientId === b.clientId && a.orgId === b.orgId;

/** @param {{previousSysconfigs?: Array<{name: string, value: ?string, clientId: number, orgId: number}>}} response as returned by the backend */
export const rememberSysconfigsToRestore = ({ previousSysconfigs }) => {
    (previousSysconfigs ?? [])
        .filter((previous) => !sysconfigsToRestore.some((remembered) => isSameRow(remembered, previous)))
        .forEach((previous) => sysconfigsToRestore.push(previous));
};

/** Returns the remembered values and forgets them, so a failing restore cannot leak into the next test. */
export const takeSysconfigsToRestore = () => {
    const result = sysconfigsToRestore;
    sysconfigsToRestore = [];
    return result;
};

/**
 * Assert the app did NOT log a console message matching `pattern` so far in this test.
 * Not a polling assertion: use it only for a message the app would have logged *before* a state you
 * have already awaited (otherwise it can pass simply because the log has not happened yet).
 */
export const expectNoConsoleMessageMatching = ({ pattern, because }) => {
    // A NEGATIVE assertion must never pass by omission. Two ways this one could:
    //  - no recorder armed at all (the page fixture did not run) -> the buffer is trivially empty;
    //  - the recorder hit its cap -> a matching message may have been dropped rather than never logged.
    expect(consoleRecorder, 'no console recorder is armed, so the absence of a message proves nothing').not.toBeNull();
    expect(
        consoleRecorder.getDroppedMessageCount(),
        `the console recorder hit its ${MAX_RECORDED_CONSOLE_MESSAGES}-message cap, so a matching message may have been`
        + ` dropped rather than never logged - the absence assertion below would be vacuous`
    ).toEqual(0);

    expect(consoleRecorder.messages.filter((message) => pattern.test(message)), because).toEqual([]);
};

// Capture mode — OFF by default. When the env flag UAT_CAPTURE is set, the run is a deliberate
// recording run for a UAT/documentation video; otherwise this is a no-op and the test runs at
// full speed. The test's normal/CI speed is never affected.
// See skill playwright-video-delivery § "Test speed vs. recording speed".
export const UAT_CAPTURE = !!process.env.UAT_CAPTURE;

// Hold the currently-painted screen long enough for the video recorder to capture it — e.g. freshly
// entered values, which Playwright otherwise fills + confirms before the recorder receives a frame
// showing them (it receives frames only when the page repaints; see below). NO-OP unless
// UAT_CAPTURE is set — so this can only ever slow a deliberate capture run, never a normal/CI run;
// the value is therefore generous for legibility, not a marginal minimum.
const CAPTURE_HOLD_MS = 500;
export const holdForCaptureIfEnabled = async () => {
    if (!UAT_CAPTURE || page == null) return;
    // NOT a plain waitForTimeout(): the recorder only receives a frame when the page repaints, and a screen
    // that has just turned static can reach it only with the next repaint — after the hold. Measured on the
    // LU target list: no frame arrived during the whole 500 ms hold, so the list was in no recorded frame.
    // Repaint an invisible pixel on every animation frame while holding, so the held screen is recorded.
    await page.evaluate((holdMs) => new Promise((resolve) => {
        const marker = document.createElement('div');
        marker.style.cssText = 'position:fixed;left:0;top:0;width:1px;height:1px;opacity:0.01;pointer-events:none';
        document.body.appendChild(marker);
        const end = performance.now() + holdMs;
        let toggle = false;
        const repaint = () => {
            toggle = !toggle;
            marker.style.backgroundColor = toggle ? '#000' : '#fff';
            if (performance.now() < end) {
                requestAnimationFrame(repaint);
            } else {
                marker.remove();
                resolve();
            }
        };
        requestAnimationFrame(repaint);
    }), CAPTURE_HOLD_MS);
};

// Bring an element the test is asserting on into the recorded viewport, then hold it there. Playwright's
// toBeVisible() only requires a non-empty bounding box, NOT that the element is inside the viewport — so an
// offered target that renders below the fold satisfies the assertion while appearing in no recorded frame,
// producing a video whose caption claims something its frames never show. NO-OP unless UAT_CAPTURE is set,
// so a normal/CI run neither scrolls nor waits.
export const revealForCaptureIfEnabled = async (locator) => {
    if (!UAT_CAPTURE) return;
    // NOT scrollIntoViewIfNeeded(): it only has to make an element *actionable*, so it does nothing once
    // the browser deems it near enough — which still leaves it under the bottom bar. Measured by rendering
    // this issue's six recordings with that API and reading the frames: 3 of the 6 (receiving_lu_only,
    // receiving_skip_target_step, receiving_no_catchweight) showed no target row at all. Legibility on
    // video needs full centering, so ask for it explicitly.
    await locator.evaluate((el) => el.scrollIntoView({ block: 'center', inline: 'nearest' }));
    await holdForCaptureIfEnabled();
};

// Bring an element the test is asserting on into the recorded viewport, then hold it there. Playwright's
// toBeVisible() only requires a non-empty bounding box, NOT that the element is inside the viewport — so an
// offered target that renders below the fold satisfies the assertion while appearing in no recorded frame,
// producing a video whose caption claims something its frames never show. NO-OP unless UAT_CAPTURE is set,
// so a normal/CI run neither scrolls nor waits.
export const revealForCaptureIfEnabled = async (locator) => {
    if (!UAT_CAPTURE) return;
    // NOT scrollIntoViewIfNeeded(): it only has to make an element *actionable*, so it does nothing once
    // the browser deems it near enough — which still leaves it under the bottom bar. Legibility on
    // video needs full centering, so ask for it explicitly.
    await locator.evaluate((el) => el.scrollIntoView({ block: 'center', inline: 'nearest' }));
    await holdForCaptureIfEnabled();
};

export const step = async (title, func) => await test.step(title, async () => await runAndWatchForErrors(func));

/**
 * Simulate a device / browser Back button press (the hardware Back key on a handheld, or the browser
 * Back). This is a pure NO-OP in the app — useDeviceBackButton absorbs it, so the screen does not change
 * and the operator stays where they are. It explicitly does NOT behave like the on-screen footer Back
 * button. Use this to assert the no-op contract; for real Back navigation use a screen object's
 * goBack() (e.g. PickingJobScreen.goBack() / SelectPickTargetLUScreen.goBack()).
 */
export const pressDeviceBack = async () => await step(`Press device/browser Back button`, async () => {
    await page.goBack({ timeout: SLOW_ACTION_TIMEOUT });
});

// Simulates the operator mashing the hardware/browser Back button rapidly: several back traversals
// dispatched within a single event-loop tick (the worst case — exactly what happens on a busy handheld
// when queued hardware-Back presses are delivered in a burst before the page can react). page.goBack()
// awaits each navigation and so cannot reproduce this; firing window.history.back() synchronously can.
export const mashDeviceBack = async (times = 12) => await step(`Mash device/browser Back ${times}x rapidly`, async () => {
    await page.evaluate((n) => {
        for (let i = 0; i < n; i++) window.history.back();
    }, times);
    await page.waitForTimeout(FAST_ACTION_TIMEOUT);
});

// How long an already-painted result screen is held so the video recorder samples it. Playwright's
// screencast samples at ~40ms, so 500ms yields a dozen-odd frames — about 2s at the 0.25x playback
// speed someone uses when checking what a test actually did.
const RESULT_HOLD_MS = 500;

// How long to let a refetch finish before freezing. Deliberately NOT FAST_ACTION_TIMEOUT: this waits
// out a brief post-assertion flicker (the observed refetches settle in ~110-170ms), not a general
// action, and it multiplies into the suite's worst case — so it is sized for the flicker.
const RESULT_SETTLE_TIMEOUT_MS = 1500;

/**
 * Hold the painted screen so the recording shows the result the screen exists to display.
 *
 * This runs on EVERY run, CI included, and that is the point. A result list is asserted and left
 * behind within ~110-170ms (measured off a CI trace), which at the screencast's ~40ms sampling is
 * two or three frames out of the ~400 in a 16s recording — present in principle, unfindable in
 * practice. It used to be opt-in behind UAT_CAPTURE, which meant exactly the runs nobody watches
 * live — CI — were the ones whose recording showed nothing.
 *
 * Cost: one hold per assertion of a settled result list, across 38 call sites in the distribution
 * specs. Typical is the 500ms hold itself, ~19s over a full run — the suite measured 2.1m before and
 * 2.3m after, granularity too coarse to pin the delta more exactly. The WORST case is larger and
 * worth stating: each call can also spend up to RESULT_SETTLE_TIMEOUT_MS twice before giving up, so
 * ~4s per call and ~2.5min over 38 of them if nothing ever settles. Nothing upstream rules that out:
 * the launcher renders its buttons from the last loaded list and paints the spinner ALONGSIDE them
 * (WFLaunchersScreen.jsx), so the caller's assertions pass on the stale-but-correct list while a
 * refetch is still in flight — a refetch that then hangs is invisible to them. The warn below is the
 * safety net for that, not the assertions above.
 *
 * Why no assertion can substitute, and why this may only be called from a screen object and never
 * from a spec: e2e/mobile-webui/CLAUDE.md § "Test scenarios read like a real-life workflow".
 */
export const holdForVideo = async () => {
    // Freezing blindly is not enough: the launcher list can go back into a spinner right after the
    // assertions pass (a refetch lands), and then the held frames record a loading indicator instead
    // of the result. Settle first, and re-settle if a refetch starts during the freeze, so the frames
    // the recorder takes are of the painted result. Bounded to two attempts -- this only shapes the
    // recording and must never turn into an open-ended wait.
    for (let attempt = 0; attempt < 2; attempt++) {
        await page.locator('.loading').waitFor({ state: 'detached', timeout: RESULT_SETTLE_TIMEOUT_MS }).catch(() => {});
        await page.waitForTimeout(RESULT_HOLD_MS);
        if ((await page.locator('.loading').count()) === 0) {
            return;
        }
    }
    // Never fail a test that has already passed for a recording concern — but do say so, otherwise a
    // creeping refetch latency shows up only as recordings that quietly stop being usable.
    console.warn('[holdForVideo] screen still loading after both settle attempts — this frame will show a spinner');
};

let nextErrorWatcherId = 101;
let currentErrorWatcherId = 0;

/**
 * Clear the error-watcher state. Playwright runs every spec in ONE worker process, so this module's
 * state is shared by all tests; a leaked non-zero id makes every later runAndWatchForErrors take the
 * "already watching" short-circuit and arm NO watcher at all. Called per test from the page fixture.
 */
export const resetErrorWatchers = () => {
    currentErrorWatcherId = 0;
};

const runAndWatchForErrors = async (func) => {
    if (currentErrorWatcherId > 0) {
        // console.log(`Already watching for errors (watcherId=${currentErrorWatcherId}), calling the function directly`);
        return await func();
    }

    const watcherId = ++nextErrorWatcherId;
    currentErrorWatcherId = watcherId;
    // console.log(`Start watching for errors (watcherId=${watcherId})`);
    try {
        return await Promise.race([
            func(),
            ErrorToast.waitToPopup(
                async (toastLocator) => {
                    if (currentErrorWatcherId !== watcherId) {
                        // The toast belongs to an INNER, expected-error watcher. Returning here would
                        // RESOLVE this branch and settle the enclosing Promise.race, silently abandoning
                        // the rest of func() — every remaining step and assertion of the caller would be
                        // skipped and the test would pass vacuously. Never settle: hang this branch and
                        // let the inner watcher consume the toast and func() decide the outcome.
                        await new Promise(() => {});
                    }

                    const textContent = await toastLocator.textContent();
                    // console.log(`Error toast detected (watcherId=${watcherId}): ${textContent}. Throwing error.`)
                    throw new Error('Unexpected error toast detected: ' + textContent);
                },
                999_000
            ),
            ErrorScreen.watchForScreen(async () => {
                throw new Error('Unexpected error screen detected. Usually this is an indicator of development errors. Check console for more info.');
            }),
        ]);
    } finally {
        // Only release the slot if we still own it. Promise.race does not cancel the losing branch, so an
        // abandoned branch can run this finally long after the winner unwound — writing a stale id back
        // over whatever the next caller (or the next TEST) had set.
        if (currentErrorWatcherId === watcherId) {
            currentErrorWatcherId = 0;
        }
    }
}

export const expectErrorToastIf = async (condition, title, func, toastValidator) => {
    if (condition) {
        return await expectErrorToast(title, func, toastValidator);
    } else {
        return await func();
    }
};

/**
 * Grace timeout for the toast to appear AFTER func() has returned cleanly.
 *
 * Some flows render the error toast well after the action that triggers it returns:
 * the GRAI scanner debounces ~1500ms before issuing the REST call, and func() in those
 * tests returns almost immediately (the target screen is already in the DOM, so its
 * waitForScreen() resolves at once). A fixed sleep-then-throw raced the toast wait and,
 * under CI load, the sleep could win even though the (correct) toast appeared shortly
 * after — a false "not detected". We instead actively wait for the toast element for this
 * long, so a late-but-correct toast always wins. Must comfortably exceed the GRAI debounce
 * plus CI scheduling jitter.
 */
const TOAST_GRACE_TIMEOUT = SLOW_ACTION_TIMEOUT; // 20s

export const expectErrorToast = async (title, func, toastValidator) => {
    const watcherId = ++nextErrorWatcherId;

    return await test.step(`Expect error: ${title} (watcherId=${watcherId})`, async () => {
        const executeFuncFailOnSuccess = async () => {
            await func();
            // Grace period: func() returned cleanly but a toast may still be pending render
            // (e.g. the GRAI scanner debounces ~1500ms before its REST call, yet func() returns
            // immediately because the target screen is already on-screen). Instead of sleeping a
            // fixed time and then throwing — which raced the toast wait and could lose to a
            // late-but-correct toast under CI load — we actively wait for the toast element to
            // attach. If it appears, this branch resolves (never throwing) and lets the parallel
            // ErrorToast.waitToPopup branch validate + close it; only a genuine timeout (no toast
            // within TOAST_GRACE_TIMEOUT) declares "not detected". The hang-on-error semantic of
            // Promise.race is preserved: if func() never returns (waiting for a screen that won't
            // come because the error fired instead), we never reach here and the toast branch wins.
            try {
                await ErrorToast.waitToPopup(undefined, TOAST_GRACE_TIMEOUT);
            } catch {
                throw new Error(`Expected error toast not detected (watcherId=${watcherId})`);
            }
            // Toast appeared after func() returned: yield to let the sibling waitToPopup branch
            // (which carries the validator + closePopup) win the race and assert on it.
            await new Promise(() => {});
        }

        const prevWatcherId = currentErrorWatcherId;
        currentErrorWatcherId = watcherId;
        // console.log(`Start expecting errors (watcherId=${watcherId})`);
        try {
            await Promise.race([
                executeFuncFailOnSuccess(),
                ErrorToast.waitToPopup(async (toastLocator) => {
                    if (currentErrorWatcherId !== watcherId) {
                        // The toast belongs to a MORE DEEPLY NESTED expectErrorToast. Same reasoning as in
                        // runAndWatchForErrors: returning would resolve this branch, settle our own
                        // Promise.race and abandon executeFuncFailOnSuccess() — the caller would carry on
                        // believing OUR expected error was validated, when the inner one consumed a
                        // different toast. Hang instead; only our own toast or func() may settle this race.
                        await new Promise(() => {});
                    }

                    const textContent = await toastLocator.textContent();
                    console.log(`[ OK ] Expected error toast detected (watcherId=${watcherId}): ${textContent}`)

                    if (toastValidator) {
                        await toastValidator({ textContent, toast: toastLocator });
                    }

                    await ErrorToast.closePopup();
                })
            ]);
        } finally {
            // Same ownership check as runAndWatchForErrors: never restore over a newer owner.
            if (currentErrorWatcherId === watcherId) {
                currentErrorWatcherId = prevWatcherId;
            }
            // console.log(`Stop expecting errors (watcherId=${watcherId}), set back previous watcher id (${prevWatcherId})`);
        }
    });
};

