import { MANUAL_POLICY } from './cuQtyEntryPolicy';

/** Id of the "Kommissionieren aus" activity (backend `PickingMobileApplication.ACTIVITY_ID_ScanPickFromHU`); only jobs per product have it */
const PICK_FROM_HU_ACTIVITY_ID = 'scanPickFromHU';

/**
 * Message key when a label-required-mode line cannot be picked because no source HU is known; null when it can.
 * A job per order has no "Kommissionieren aus" step (scanning it first is impossible), so that message names the way out.
 * Shared by the line tap and the label scan.
 */
// @VisibleForTesting
export const computePickFromRefusalMessageKey = ({
  cuQtyEntryPolicy = MANUAL_POLICY,
  sourceHUQRCode,
  hasPickFromStep = true,
}) => {
  if (!cuQtyEntryPolicy.isLabelRequired || sourceHUQRCode) return null;
  return hasPickFromStep ? 'picking.pickFromRequired' : 'picking.pickFromNotAvailable';
};

/** Whether the job has the "Kommissionieren aus" step (only jobs per product have it); true when the job is not known */
export const hasPickFromStepInState = ({ state, wfProcessId }) => {
  const activities = state.wfProcesses?.[wfProcessId]?.activities;
  return !activities || !!activities[PICK_FROM_HU_ACTIVITY_ID];
};
