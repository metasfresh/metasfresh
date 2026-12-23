import { computeStepScanPropsFromActivity } from '../../../../../../containers/activities/manufacturing/issue/step_scan/computeStepScanPropsFromActivity';

const call_computeStepScanPropsFromActivity = ({ line, step, isProcessedQtyStillOnScale }) => {
  return computeStepScanPropsFromActivity({
    activity: {
      dataStored: {
        lines: {
          L1: {
            uom: 'kg',
            qtyIssued: 0,
            weightable: true,
            ...line,
            steps: {
              S1: {
                huQRCode: 'blabla',
                uom: 'kg',
                ...step,
              },
            },
          },
        },
        qtyRejectedReasons: {
          reasons: [
            { key: 'R1', caption: 'Reason 1' },
            { key: 'E', caption: 'empty (auto. inventory)' },
          ],
        },
        scaleDevice: { key: 'scale01', caption: 'scale 1' },
      },
    },
    lineId: 'L1',
    stepId: 'S1',
    isProcessedQtyStillOnScale,
  });
};

describe('computeStepScanPropsFromActivity', () => {
  it('line qty > step qty', () => {
    const result = call_computeStepScanPropsFromActivity({
      line: { qtyToIssue: 11, qtyToIssueMax: 12 },
      step: { qtyToIssue: 10, qtyHUCapacity: 10 },
    });
    console.log('result', result);
    expect(result.qtyToIssueTarget).toEqual(10);
    expect(result.qtyToIssueMax).toEqual(12);
  });

  // Stk-stocked HU issued against a kg BOM line: the Qty ceiling must be the backend-provided
  // step.qtyToIssueMax (remaining demand converted to the stocking UOM, rounded up = 1 Stk), NOT the
  // raw kg line max (34.5) — otherwise a manual override could issue 34 Stk against a 34.5 kg demand.
  it('non-weightable Stk step caps at the converted step.qtyToIssueMax, not the kg line max', () => {
    const result = call_computeStepScanPropsFromActivity({
      line: { weightable: false, uom: 'kg', qtyToIssue: 34.5, qtyToIssueMax: 34.5, qtyIssued: 0 },
      step: { uom: 'Stk', qtyToIssue: 1, qtyToIssueMax: 1, qtyHUCapacity: 40 },
    });
    expect(result.qtyToIssueMax).toEqual(1); // 1 Stk — not 34.5
    expect(result.qtyToIssueTarget).toEqual(1); // capped in Stk; the kg remaining (34.5) must not leak in
  });

  it('non-weightable step without a backend max falls back to the line remaining (same-UOM)', () => {
    const result = call_computeStepScanPropsFromActivity({
      line: { weightable: false, uom: 'kg', qtyToIssue: 10, qtyToIssueMax: 12, qtyIssued: 3 },
      step: { uom: 'kg', qtyToIssue: 5, qtyHUCapacity: 100 }, // no qtyToIssueMax
    });
    expect(result.qtyToIssueMax).toEqual(12 - 3); // fallback: line max (incl. tolerance) minus issued
    expect(result.qtyToIssueTarget).toEqual(5); // min(stepQtyToIssue, qtyToIssueMax)
  });

  // An engageable ALTERNATIVE HU (non-FEFO, emptying-eligible, free-standing top-level) carries a zero
  // plan target but must open at its own content, so the operator can use it up / empty it.
  it('unlocks an engageable alternative HU: target becomes the HU content, not the locked 0', () => {
    const result = call_computeStepScanPropsFromActivity({
      line: { qtyToIssue: 50, qtyToIssueMax: 50, qtyIssued: 0 },
      step: {
        qtyToIssue: 0,
        qtyToIssueMax: 50,
        qtyHUCapacity: 0.1,
        alternativeIssue: true,
        allowEmptying: true,
        issueFromTopLevelHU: true,
      },
    });
    expect(result.qtyToIssueTarget).toEqual(0.1); // the HU's content, not the zero-target lock
  });

  // Regression: unlocking the alternative step must NOT discard the backend's per-step, step-UOM max. A
  // Stk-stocked alternative HU on a kg line must stay capped at the converted step max (1 Stk), never the
  // raw kg line remaining (34.5) — otherwise an engaged alt HU could over-issue ~34 Stk against 34.5 kg.
  it('engageable alternative Stk HU caps at the backend step max, not the kg line remaining', () => {
    const result = call_computeStepScanPropsFromActivity({
      line: { weightable: false, uom: 'kg', qtyToIssue: 34.5, qtyToIssueMax: 34.5, qtyIssued: 0 },
      step: {
        uom: 'Stk',
        qtyToIssue: 0,
        qtyToIssueMax: 1,
        qtyHUCapacity: 40,
        alternativeIssue: true,
        allowEmptying: true,
        issueFromTopLevelHU: true,
      },
    });
    expect(result.qtyToIssueMax).toEqual(1); // 1 Stk — the kg remaining (34.5) must not leak in
    expect(result.qtyToIssueTarget).toEqual(1); // capped in Stk, not over-issued to 34.5
  });

  it('line qty < step qty', () => {
    const result = call_computeStepScanPropsFromActivity({
      line: { qtyToIssue: 10, qtyToIssueMax: 15, qtyIssued: 3 },
      step: { qtyToIssue: 100, qtyHUCapacity: 100 },
    });
    console.log('result', result);
    expect(result.qtyToIssueTarget).toEqual(10 - 3);
    expect(result.qtyToIssueMax).toEqual(15 - 3);
  });

  it('qtyToIssueTarget is capped at qtyHUCapacity when step has more planned qty than actual HU capacity', () => {
    const result = call_computeStepScanPropsFromActivity({
      line: { qtyToIssue: 20, qtyToIssueMax: 20 },
      step: { qtyToIssue: 20, qtyHUCapacity: 5 },
    });
    // Bug: Math.min(20, 20, 20) = 20 — qtyHUCapacity not in min, dialog suggests 20 when HU only has 5
    // Fix: Math.min(20, 20, 20, 5) = 5
    expect(result.qtyToIssueTarget).toEqual(5);
  });

  // Wheels: weighed in kg on the BOM line, but the HU is stocked (and the qty entered) in pieces.
  describe('weightable kg line, HU stocked in pieces', () => {
    it('the kg left on the line does not cap the target in pieces', () => {
      const result = call_computeStepScanPropsFromActivity({
        line: { uom: 'kg', qtyToIssue: 13.2, qtyToIssueMax: null, qtyIssued: 12.8 },
        step: { uom: 'Stk', qtyToIssue: 1, qtyToIssueMax: 1, qtyHUCapacity: 5 },
      });
      expect(result.qtyToIssueTarget).toEqual(1); // not 0.4
      expect(result.qtyToIssueMax).toEqual(1);
    });

    it('issued qty still on the scale: pieces are not weighed, so kg are neither the max nor subtracted', () => {
      const result = call_computeStepScanPropsFromActivity({
        line: { uom: 'kg', qtyToIssue: 13.2, qtyToIssueMax: null, qtyIssued: 6 },
        step: { uom: 'Stk', qtyToIssue: 2, qtyToIssueMax: 2, qtyHUCapacity: 5 },
        isProcessedQtyStillOnScale: true,
      });
      expect(result.qtyToIssueTarget).toEqual(2);
      expect(result.qtyToIssueMax).toEqual(2); // not 13.2 and not 2 Stk + 6 kg
      expect(result.qtyAlreadyOnScale).toBeUndefined();
    });

    it('no scale is offered: its kg would be taken as pieces', () => {
      const result = call_computeStepScanPropsFromActivity({
        line: { uom: 'kg', qtyToIssue: 13.2, qtyToIssueMax: null, qtyIssued: 0 },
        step: {
          uom: 'Stk',
          qtyToIssue: 1,
          qtyToIssueMax: 3,
          qtyHUCapacity: 1,
          scaleTolerance: { positiveTolerance: 1 },
        },
      });
      expect(result.scaleDevice).toBeNull();
      expect(result.scaleTolerance).toBeNull();
    });
  });

  it('all in kg: the scale is offered', () => {
    const result = call_computeStepScanPropsFromActivity({
      line: { qtyToIssue: 10 },
      step: { qtyToIssue: 6, qtyToIssueMax: 10, qtyHUCapacity: 8, scaleTolerance: { positiveTolerance: 1 } },
    });
    expect(result.scaleDevice).toEqual({ key: 'scale01', caption: 'scale 1' });
    expect(result.scaleTolerance).toEqual({ positiveTolerance: 1 });
  });

  it('issued qty still on the scale, all in kg: the max is the whole line qty', () => {
    const result = call_computeStepScanPropsFromActivity({
      line: { qtyToIssue: 10, qtyToIssueMax: 12, qtyIssued: 2 },
      step: { qtyToIssue: 6, qtyToIssueMax: 10, qtyHUCapacity: 8 },
      isProcessedQtyStillOnScale: true,
    });
    expect(result.qtyToIssueTarget).toEqual(6);
    expect(result.qtyToIssueMax).toEqual(12);
    expect(result.qtyAlreadyOnScale).toEqual(2);
  });

  it('why nothing may be issued on the line', () => {
    const call = (line, step) =>
      call_computeStepScanPropsFromActivity({
        line: { qtyToIssue: 0, ...line },
        step: { qtyToIssue: 0, qtyToIssueMax: 0, qtyHUCapacity: 8, ...step },
      }).notIssuableMessageKey;
    expect(call({ isVariantGroupFulfilled: true })).toEqual('activities.manufacturing.nothingLeftToIssue');
    expect(call({}, { blockedByTolerance: true })).toEqual('activities.manufacturing.notAllowedByTolerance');
    expect(call({})).toBeUndefined();
  });

  it('main line issued within its tolerance: the rest may still be issued on the variant', () => {
    const result = call_computeStepScanPropsFromActivity({
      line: { qtyToIssue: 0.4, qtyIssued: 0, isVariantGroupFulfilled: true },
      step: { qtyToIssue: 0, qtyToIssueMax: 0.4, qtyHUCapacity: 8 },
    });
    expect(result.notIssuableMessageKey).toBeUndefined();
  });

  it('subtracts the issued qty without a floating-point artifact', () => {
    const result = call_computeStepScanPropsFromActivity({
      line: { qtyToIssue: 74.52, qtyToIssueMax: 74.52, qtyIssued: 35 },
      step: { qtyToIssue: 74.52, qtyHUCapacity: 100 },
    });
    expect(result.lineQtyToIssueRemaining).toEqual(39.52); // not 39.519999999999996
    expect(result.qtyToIssueTarget).toEqual(39.52);
    expect(result.qtyToIssueMax).toEqual(39.52);
  });

  it('nothing left to issue: the backend max of 0 caps the target', () => {
    const result = call_computeStepScanPropsFromActivity({
      line: { qtyToIssue: 0, qtyIssued: 0 },
      step: { qtyToIssue: 6, qtyToIssueMax: 0, qtyHUCapacity: 8 },
    });
    expect(result.qtyToIssueTarget).toEqual(0);
    expect(result.qtyToIssueMax).toEqual(0);
  });

  // The reason list is offered on EVERY step, whatever the step's target is next to the HU's own
  // content. Only the per-step eligibility of the "empty (auto. inventory)" reason still filters the
  // list (`step.allowEmptying`, applied by `getQtyRejectedReasonsForStep`).
  it('offers the reasons when the step takes only part of the HU', () => {
    const result = call_computeStepScanPropsFromActivity({
      // HU 0.502 kg against a remaining need of 0.5 kg: the target (0.5) is below the HU's content,
      // which used to suppress the whole reason list.
      line: { qtyToIssue: 0.5, qtyToIssueMax: 0.5 },
      step: { qtyToIssue: 0.5, qtyHUCapacity: 0.502, allowEmptying: true },
    });
    expect(result.qtyToIssueTarget).toEqual(0.5);
    expect(result.qtyRejectedReasons).toEqual([
      { key: 'R1', caption: 'Reason 1' },
      { key: 'E', caption: 'empty (auto. inventory)' },
    ]);
  });

  it('offers the reasons when the step takes the whole HU', () => {
    const result = call_computeStepScanPropsFromActivity({
      line: { qtyToIssue: 0.5, qtyToIssueMax: 0.5 },
      step: { qtyToIssue: 0.5, qtyHUCapacity: 0.5, allowEmptying: true },
    });
    expect(result.qtyRejectedReasons).toEqual([
      { key: 'R1', caption: 'Reason 1' },
      { key: 'E', caption: 'empty (auto. inventory)' },
    ]);
  });

  // ...and the step's own eligibility for "empty (auto. inventory)" is unchanged by dropping the gate:
  // a step whose source HU must refuse it (pallet LU step, multi-product HU) still never sees it.
  it('still filters out the empty reason for a step that does not allow emptying', () => {
    const result = call_computeStepScanPropsFromActivity({
      line: { qtyToIssue: 0.5, qtyToIssueMax: 0.5 },
      step: { qtyToIssue: 0.5, qtyHUCapacity: 0.502, allowEmptying: false },
    });
    expect(result.qtyRejectedReasons).toEqual([{ key: 'R1', caption: 'Reason 1' }]);
  });
});
