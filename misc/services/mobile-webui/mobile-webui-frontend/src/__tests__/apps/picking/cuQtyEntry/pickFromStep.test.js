import { POLICY } from '../../../../__testSupport__/picking/testPolicies';
import {
  computePickFromRefusalMessageKey,
  hasPickFromStepInState,
} from '../../../../apps/picking/cuQtyEntry/pickFromStep';

describe('pick-from check of the label modes (line tap and label scan)', () => {
  it('Manual never needs a source HU', () => {
    expect(computePickFromRefusalMessageKey({ cuQtyEntryPolicy: POLICY.MANUAL })).toBeNull();
  });

  it('a label mode with a source HU: no refusal', () => {
    expect(
      computePickFromRefusalMessageKey({ cuQtyEntryPolicy: POLICY.SCAN_EACH_CU, sourceHUQRCode: 'HU#1#{}' })
    ).toBeNull();
  });

  it('a label mode, step not done: asks to scan "Kommissionieren aus"', () => {
    [POLICY.SCAN_EACH_CU, POLICY.SCAN_ONCE_ENTER_QTY].forEach((cuQtyEntryPolicy) =>
      expect(computePickFromRefusalMessageKey({ cuQtyEntryPolicy, hasPickFromStep: true })).toBe(
        'picking.pickFromRequired'
      )
    );
  });

  it('a label mode on a job without the step (per order): names the way out instead', () => {
    expect(
      computePickFromRefusalMessageKey({ cuQtyEntryPolicy: POLICY.SCAN_ONCE_ENTER_QTY, hasPickFromStep: false })
    ).toBe('picking.pickFromNotAvailable');
  });

  it('the job has the step when its activity list contains it; an unknown job counts as having it', () => {
    const state = (activities) => ({ wfProcesses: { w: { activities } } });
    expect(hasPickFromStepInState({ state: state({ scanPickFromHU: {}, a: {} }), wfProcessId: 'w' })).toBe(true);
    expect(hasPickFromStepInState({ state: state({ a: {} }), wfProcessId: 'w' })).toBe(false);
    expect(hasPickFromStepInState({ state: { wfProcesses: {} }, wfProcessId: 'w' })).toBe(true);
  });
});
