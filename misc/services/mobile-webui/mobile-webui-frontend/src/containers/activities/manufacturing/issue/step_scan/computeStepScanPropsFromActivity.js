import {
  getLineByIdFromActivity,
  getQtyRejectedReasonsForStep,
  getScaleDeviceFromActivity,
  getStepByIdFromLine,
} from '../../../../../reducers/wfProcesses';
import { subtractQtys } from '../../../../../utils/qtys';

export const computeStepScanPropsFromActivity = ({ activity, lineId, stepId, isProcessedQtyStillOnScale }) => {
  const line = getLineByIdFromActivity(activity, lineId);
  const step = getStepByIdFromLine(line, stepId);

  const lineUom = line.uom;
  const lineQtyToIssue = line.qtyToIssue;
  const lineQtyToIssueMax = Math.max(line.qtyToIssueMax, lineQtyToIssue);
  const lineQtyIssued = line.qtyIssued;
  const lineQtyToIssueTolerance = line.qtyToIssueTolerance;
  const isWeightable = !!line.weightable;

  const uom = step.uom;
  const stepQtyToIssue = step.qtyToIssue;
  const qtyHUCapacity = step.qtyHUCapacity;
  // Backend-provided: the BOM line's remaining demand (incl. tolerance) converted to this step's
  // stocking UOM and rounded UP. The Qty input is entered in the stocking UOM, so its ceiling must be
  // in that UOM too — the line-level `lineQtyToIssueMax`/`lineQtyIssued` are in the BOM line UOM (e.g. kg)
  // and cannot cap a Stk entry (that let a manual override issue e.g. 30 Stk against a 34.5 kg demand).
  const stepQtyToIssueMax = step.qtyToIssueMax;

  // A weightable line (kg) can be issued from an HU stocked in pieces, e.g. wheels. The operator enters pieces then,
  // so nothing is weighed and no line-level quantity (kg) may be mixed into the quantities of the step.
  const isQtyEnteredInLineUom = uom === lineUom;
  const isWeighed = isWeightable && isQtyEnteredInLineUom;
  const isIssuedQtyStillOnScale = isWeighed && isProcessedQtyStillOnScale;

  // An ALTERNATIVE issue step is a non-FEFO HU of the line's product that the plan did not pre-assign any
  // demand to (the first/earliest-expiring HU already covers the line), so it carries a ZERO target — in
  // the plan it is only a placeholder. FEFO is the DEFAULT suggestion, not a lock: when the operator scans
  // such an HU and it is BOTH emptying-eligible (`allowEmptying` — a single-product TU/VHU, not an
  // aggregate/LU) AND a free-standing top-level HU (`issueFromTopLevelHU` — not a TU nested on a pallet/LU,
  // which is issued/emptied via its pallet and stays a locked placeholder on this line, even though such a
  // TU is itself emptying-eligible), they may still use it — issue from it and/or declare it empty. Only the
  // zero TARGET is lifted to the HU's own content; the max cap stays `stepQtyToIssueMax` — the backend sends
  // the line's remaining demand converted to THIS step's stocking UOM for every step (alternative steps
  // included), so it remains the correct-UOM over-issue guard and issuing from the HU simply reallocates the
  // demand away from the FEFO-preferred HU. A non-eligible alternative keeps its zero placeholder.
  const isEngageableAlternativeHU =
    !!step.alternativeIssue && !!step.allowEmptying && !!step.issueFromTopLevelHU && qtyHUCapacity > 0;
  const effStepQtyToIssue = isEngageableAlternativeHU ? qtyHUCapacity : stepQtyToIssue;

  const qtyToIssueMax = isIssuedQtyStillOnScale
    ? Math.max(lineQtyToIssueMax, 0)
    : Math.max(stepQtyToIssueMax ?? subtractQtys(lineQtyToIssueMax, lineQtyIssued), 0);

  const qtyAlreadyOnScale = isIssuedQtyStillOnScale ? Math.max(lineQtyIssued, 0) : undefined;
  //qtyToIssueMax = Math.min(qtyToIssueMax, qtyHUCapacity); // allow exceeding the HU capacity

  const lineQtyToIssueRemaining = Math.max(subtractQtys(lineQtyToIssue, lineQtyIssued), 0);
  // When the qty is weighed, all terms share the line UOM. Otherwise the target is capped purely in the stocking UOM:
  // stepQtyToIssue and qtyToIssueMax are both in the stocking UOM, while lineQtyToIssueRemaining is in the (different)
  // BOM line UOM — mixing it in would wrongly cap the target (e.g. undo the round-up to a whole stocking unit).
  const qtyToIssueTarget = isWeighed
    ? Math.min(effStepQtyToIssue, lineQtyToIssueRemaining, qtyToIssueMax, qtyHUCapacity)
    : Math.min(effStepQtyToIssue, qtyToIssueMax, qtyHUCapacity);

  console.log('RawMaterialIssueStepScanScreen.getPropsFromState', {
    qtyToIssueTarget,
    qtyToIssueMax,
    qtyHUCapacity,
    qtyAlreadyOnScale,
    //
    line,
    step,
    //
    lineQtyToIssueMax,
    lineQtyToIssueRemaining,
    lineQtyIssued,
    lineQtyToIssue,
    stepQtyToIssue,
  });

  return {
    huQRCode: step.huQRCode,
    uom,
    lineUom,
    qtyToIssueTarget,
    qtyToIssueMax,
    qtyHUCapacity,
    notIssuableMessageKey: getNotIssuableMessageKey({ step, line, lineQtyToIssueRemaining }),
    lineQtyToIssue,
    lineQtyToIssueTolerance,
    lineQtyToIssueRemaining,
    lineQtyIssued,
    isWeightable,
    qtyAlreadyOnScale,
    // Offered on EVERY step: an HU holding more than the step needs is exactly the case an operator
    // must be able to declare not-found / damaged / emptied on, so the list is never suppressed by
    // the step's target being smaller than the HU's content. A reason is still ASKED FOR only once
    // the entered qty falls short of the target (`qtyRejected > 0` in GetQuantityDialog.jsx).
    //
    // The step's own `allowEmptying` flag stays authoritative for the "empty (auto. inventory)" entry
    // — the activity-wide list may still carry it for a step whose source HU must refuse it (e.g. a
    // pallet's primary LU step). See JsonRawMaterialsIssueLineStep#isAllowEmptying (wire key
    // `allowEmptying`).
    qtyRejectedReasons: getQtyRejectedReasonsForStep(activity, step),
    scaleDevice: isWeighed ? getScaleDeviceFromActivity(activity) : null,
    scaleTolerance: isWeighed ? step.scaleTolerance : null,
  };
};

const getNotIssuableMessageKey = ({ step, line, lineQtyToIssueRemaining }) => {
  if (step.blockedByTolerance) {
    return 'activities.manufacturing.notAllowedByTolerance';
  }
  // within the tolerance of its main line, a variant group is fulfilled although something is still left
  return line.isVariantGroupFulfilled && lineQtyToIssueRemaining <= 0
    ? 'activities.manufacturing.nothingLeftToIssue'
    : undefined;
};
