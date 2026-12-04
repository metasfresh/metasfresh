import { MANUAL_POLICY } from './cuQtyEntryPolicy';

/**
 * Message key when a label-required-mode line cannot be picked because no source HU ("Kommissionieren aus") is known; null when it can.
 * Shared by the line tap and the label scan.
 */
// @VisibleForTesting
export const computePickFromRefusalMessageKey = ({ cuQtyEntryPolicy = MANUAL_POLICY, sourceHUQRCode }) =>
  cuQtyEntryPolicy.isLabelRequired && !sourceHUQRCode ? 'picking.pickFromRequired' : null;
