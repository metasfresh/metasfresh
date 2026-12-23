import {
  extractErrorCodeFromAxiosError,
  extractUserFriendlyErrorMessageFromAxiosError,
} from '../../../../../utils/toast';
import { trl } from '../../../../../utils/translations';

const FALLBACK_MESSAGE_KEY = 'activities.picking.notEligibleHUBarcode';

/**
 * @param axiosError why the backend refused to issue the scanned HU
 * @return the backend's reason if it is translated (only a translated message has an error code),
 *         else the generic "HU barcode not matching"
 */
export const computeScanRefusedMessage = (axiosError) =>
  extractErrorCodeFromAxiosError(axiosError)
    ? extractUserFriendlyErrorMessageFromAxiosError({ axiosError, fallbackMessageKey: FALLBACK_MESSAGE_KEY })
    : trl(FALLBACK_MESSAGE_KEY);
