import { current, isDraft } from 'immer';
import * as CompleteStatus from '../../constants/CompleteStatus';
import { registerHandler } from './activityStateHandlers';
import {
  FORGET_CU_ENTRY,
  FORGET_PENDING_SCAN,
  REMEMBER_CU_ENTRY,
  REMEMBER_PENDING_SCAN,
} from '../../apps/picking/redux/PickingActionTypes';

const COMPONENT_TYPE = 'picking/pickProducts';

export const pickingReducer = ({ draftState, action }) => {
  switch (action.type) {
    case REMEMBER_CU_ENTRY: {
      const { wfProcessId, activityId, lineId, lastTypedQty } = action.payload;
      const draftActivity = draftState[wfProcessId]?.activities?.[activityId];
      if (draftActivity?.dataStored) {
        draftActivity.dataStored.cuEntry = { lineId, lastTypedQty };
      }
      return draftState;
    }
    case REMEMBER_PENDING_SCAN: {
      const { wfProcessId, activityId, lineId, scannedBarcode, qtyEntered } = action.payload;
      const draftActivity = draftState[wfProcessId]?.activities?.[activityId];
      if (draftActivity?.dataStored) {
        const previous = draftActivity.dataStored.cuEntry;
        const lastTypedQty = previous?.lineId === lineId ? previous.lastTypedQty : undefined;
        draftActivity.dataStored.cuEntry = { lineId, lastTypedQty, pendingScan: { scannedBarcode, qtyEntered } };
      }
      return draftState;
    }
    case FORGET_PENDING_SCAN: {
      const { wfProcessId, activityId } = action.payload;
      const draftActivity = draftState[wfProcessId]?.activities?.[activityId];
      if (draftActivity?.dataStored?.cuEntry) {
        delete draftActivity.dataStored.cuEntry.pendingScan;
      }
      return draftState;
    }
    case FORGET_CU_ENTRY: {
      const { wfProcessId, activityId } = action.payload;
      const draftActivity = draftState[wfProcessId]?.activities?.[activityId];
      if (draftActivity?.dataStored) {
        delete draftActivity.dataStored.cuEntry;
      }
      return draftState;
    }
    default:
      return draftState;
  }
};

export const getCUEntry = ({ activity, lineId }) => {
  const cuEntry = activity?.dataStored?.cuEntry;
  return cuEntry && cuEntry.lineId === lineId ? cuEntry : null;
};

const extractDraftMapKeys = (draftMap) => {
  return isDraft(draftMap) ? Object.keys(current(draftMap)) : Object.keys(draftMap);
};

const allocatePickingAlternatives = ({ draftActivityDataStored, lineId, stepId }) => {
  const draftStep = draftActivityDataStored.lines[lineId].steps[stepId];

  //
  // Deallocate everything related to this step
  deallocateQtyAvailable({ draftActivityDataStored, stepId });

  //
  // Iterate and consider already picked alternatives
  const alternativeIds = extractDraftMapKeys(draftStep.pickFromAlternatives);
  let qtyToAllocateRemaining = draftStep.mainPickFrom.qtyRejected;
  for (let alternativeId of alternativeIds) {
    const pickFromAlternative = draftStep.pickFromAlternatives[alternativeId];

    if (pickFromAlternative.qtyPicked || pickFromAlternative.qtyRejected) {
      allocateQtyAvailable({
        draftActivityDataStored,
        stepId,
        alternativeId,
        qtyToAllocate: pickFromAlternative.qtyPicked || 0,
      });

      pickFromAlternative.qtyToPick = pickFromAlternative.qtyPicked + pickFromAlternative.qtyRejected;
      pickFromAlternative.isAllocated = true;
      pickFromAlternative.isDisplayed = true;

      qtyToAllocateRemaining -= pickFromAlternative.qtyPicked;
    } else {
      pickFromAlternative.isAllocated = false;
      pickFromAlternative.isDisplayed = false;
    }
  }

  //
  // Iterate and allocate the remaining items (which were not already considered)
  for (let alternativeId of alternativeIds) {
    const pickFromAlternative = draftStep.pickFromAlternatives[alternativeId];
    //console.log(`>>> qtyToAllocateRemaining=${qtyToAllocateRemaining}, alternativeId=${alternativeId}, isAllocated=${pickFromAlternative.isAllocated}`);

    if (!pickFromAlternative.isAllocated) {
      if (qtyToAllocateRemaining <= 0) {
        pickFromAlternative.qtyToPick = 0;
        pickFromAlternative.isAllocated = true;
        pickFromAlternative.isDisplayed = false;
        //console.log('   => qtyToPick=ZERO, isDisplayed=false');
      } else {
        const qtyAvailableInPool = computeQtyAvailableToAllocate({
          draftActivityDataStored,
          alternativeId,
        });
        //console.log('qtyAvailableInPool=', qtyAvailableInPool);

        const qtyToAllocateThisStep = Math.min(qtyToAllocateRemaining, qtyAvailableInPool);
        //console.log('qtyToAllocateThisStep=', qtyToAllocateThisStep);

        allocateQtyAvailable({
          draftActivityDataStored,
          stepId,
          alternativeId,
          qtyToAllocate: qtyToAllocateThisStep,
        });

        pickFromAlternative.qtyToPick = qtyToAllocateThisStep;
        pickFromAlternative.isAllocated = true;
        pickFromAlternative.isDisplayed = true;

        qtyToAllocateRemaining -= qtyToAllocateThisStep;

        //console.log(`   => qtyToPick=${pickFromAlternative.qtyToPick}, isDisplayed=true`);
      }
    }
  }
};

const computeQtyAvailableToAllocate = ({ draftActivityDataStored, alternativeId }) => {
  const pickFromAlternativesPool = draftActivityDataStored.pickFromAlternativesPool;
  const poolItem = pickFromAlternativesPool[alternativeId];
  if (!poolItem) {
    return 0;
  }

  return poolItem.qtyAvailable - computeQtyAllocated(poolItem);
};

const computeQtyAllocated = (alternativesPoolItem) => {
  if (!alternativesPoolItem.allocatedQtys) {
    return 0;
  }

  return Object.values(alternativesPoolItem.allocatedQtys).reduce((acc, qty) => acc + qty, 0);
};

const allocateQtyAvailable = ({ draftActivityDataStored, stepId, alternativeId, qtyToAllocate }) => {
  const pickFromAlternativesPool = draftActivityDataStored.pickFromAlternativesPool;

  const poolItem = pickFromAlternativesPool[alternativeId];
  if (!poolItem.allocatedQtys) {
    poolItem.allocatedQtys = {};
  }

  poolItem.allocatedQtys[stepId] = qtyToAllocate;
};

const deallocateQtyAvailable = ({ draftActivityDataStored, stepId }) => {
  const pickFromAlternativesPool = draftActivityDataStored.pickFromAlternativesPool;
  const alternativeIds = extractDraftMapKeys(pickFromAlternativesPool);

  for (let alternativeId of alternativeIds) {
    const poolItem = pickFromAlternativesPool[alternativeId];
    if (poolItem.allocatedQtys && poolItem.allocatedQtys[stepId]) {
      poolItem.allocatedQtys[stepId] = 0;
    }
  }
};
export const computePickFromStatus = (pickFrom) => {
  return pickFrom.qtyPicked || pickFrom.qtyRejected ? CompleteStatus.COMPLETED : CompleteStatus.NOT_STARTED;
};

const updateActivityStatusFromLines = ({ draftActivityDataStored }) => {
  draftActivityDataStored.completeStatus = computeActivityStatusFromLines({ draftActivityDataStored });
};

const computeActivityStatusFromLines = ({ draftActivityDataStored }) => {
  const lineIds = extractDraftMapKeys(draftActivityDataStored.lines);

  const lineStatuses = [];
  lineIds.forEach((lineId) => {
    const draftLine = draftActivityDataStored.lines[lineId];
    const lineCompleteStatus = draftLine.completeStatus || CompleteStatus.NOT_STARTED;
    if (!lineStatuses.includes(lineCompleteStatus)) {
      lineStatuses.push(lineCompleteStatus);
    }
  });

  return CompleteStatus.reduceFromCompleteStatuesUniqueArray(lineStatuses);
};

//
//
// ----------------------------------------------------------------------------
//
//

const normalizePickingLines = (lines) => {
  return lines.reduce((accum, line, index) => {
    accum[line.pickingLineId] = {
      ...line,
      sortingIndex: index,
      steps: normalizePickingSteps(line.steps),
    };
    return accum;
  }, {});
};

const normalizePickingSteps = (steps) => {
  return steps.reduce((accum, step) => {
    accum[step.pickingStepId] = {
      ...step,
      pickFromAlternatives: normalizePickFromAlternatives(step.pickFromAlternatives),
    };
    return accum;
  }, {});
};

const normalizePickFromAlternatives = (pickFromAlternatives) => {
  if (!pickFromAlternatives || !Array.isArray(pickFromAlternatives)) {
    return {};
  }
  return pickFromAlternatives.reduce((accum, alt) => {
    accum[alt.alternativeId] = alt;
    return accum;
  }, {});
};

const mergeActivityDataStoredAndAllocateAlternatives = ({ draftActivityDataStored, fromActivity }) => {
  draftActivityDataStored.customQRCodeFormats = fromActivity.componentProps.customQRCodeFormats;

  const fromPickingJob = fromActivity.componentProps.pickingJob;
  draftActivityDataStored.aggregationType = fromPickingJob.aggregationType;
  draftActivityDataStored.pickFromHU = fromPickingJob.pickFromHU;
  draftActivityDataStored.isLineLevelPickTarget = fromPickingJob.lineLevelPickTarget;
  draftActivityDataStored.luPickingTarget = fromPickingJob.luPickingTarget;
  draftActivityDataStored.tuPickingTarget = fromPickingJob.tuPickingTarget;
  draftActivityDataStored.carrierAdviseAvailable = fromPickingJob.carrierAdviseAvailable;
  draftActivityDataStored.carrierAdviseReadOnly = fromPickingJob.carrierAdviseReadOnly;
  draftActivityDataStored.carrierProductCaption = fromPickingJob.carrierProductCaption;
  draftActivityDataStored.carrierAdviseDisabledReason = fromPickingJob.carrierAdviseDisabledReason;
  draftActivityDataStored.allowedPickToStructures = fromPickingJob.allowedPickToStructures;
  draftActivityDataStored.readAttributes = fromPickingJob.readAttributes ?? [];
  draftActivityDataStored.isAllowSkippingRejectedReason = fromPickingJob.allowSkippingRejectedReason;
  draftActivityDataStored.isShowPromptWhenOverPicking = fromPickingJob.showPromptWhenOverPicking;
  draftActivityDataStored.isLimitPickToHUQty = fromPickingJob.limitPickToHUQty;
  draftActivityDataStored.isAnonymousPickHUsOnTheFly = fromPickingJob.anonymousPickHUsOnTheFly;
  draftActivityDataStored.isCompleteJobAutomatically = fromPickingJob.completeJobAutomatically;
  draftActivityDataStored.isQuickPackAllAllowed = fromPickingJob.quickPackAllAllowed ?? false;
  draftActivityDataStored.isAlwaysAvailableToUser = fromActivity.isAlwaysAvailableToUser ?? false;

  //
  // Copy lines
  draftActivityDataStored.lines = normalizePickingLines(fromPickingJob.lines);
  draftActivityDataStored.qtyRejectedReasons = fromPickingJob.qtyRejectedReasons;

  //
  // Copy Pick From Alternatives Pool
  draftActivityDataStored.pickFromAlternatives = null;
  delete draftActivityDataStored.pickFromAlternatives;
  draftActivityDataStored.pickFromAlternativesPool = fromPickingJob.pickFromAlternatives.reduce(
    (accum, pickFromAlternative) => {
      accum[pickFromAlternative.id] = pickFromAlternative;
      return accum;
    },
    {}
  );

  //
  // Allocate step alternatives against the pool
  const draftLines = draftActivityDataStored.lines;
  for (let lineId of Object.keys(draftLines)) {
    const draftLine = draftLines[lineId];
    for (let stepId of Object.keys(draftLine.steps)) {
      allocatePickingAlternatives({
        draftActivityDataStored,
        lineId,
        stepId,
      });
      //
    }
  }

  updateActivityStatusFromLines({ draftActivityDataStored });

  return draftActivityDataStored;
};

//
//
// ------------------------------------------------------------------------------------
//
//

registerHandler({
  componentType: COMPONENT_TYPE,
  normalizeComponentProps: () => {}, // don't add componentProps to state
  mergeActivityDataStored: ({ draftActivityDataStored, fromActivity }) => {
    mergeActivityDataStoredAndAllocateAlternatives({ draftActivityDataStored, fromActivity });
  },
});
