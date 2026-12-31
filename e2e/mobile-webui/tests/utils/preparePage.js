import { installFakeCameraIfBrowserExposesNone } from './fakeCamera';
import { trackInFlightXhr } from './inFlightXhr';

/** Installs the in-page helpers the screen objects rely on. Call it for every browser tab, before its first navigation. */
export const preparePage = async (page) => {
    await installFakeCameraIfBrowserExposesNone(page);
    await trackInFlightXhr(page);
};
