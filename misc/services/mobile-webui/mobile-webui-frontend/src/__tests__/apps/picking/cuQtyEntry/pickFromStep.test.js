import { POLICY } from '../../../../__testSupport__/picking/testPolicies';
import { computePickFromRefusalMessageKey } from '../../../../apps/picking/cuQtyEntry/pickFromStep';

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
      expect(computePickFromRefusalMessageKey({ cuQtyEntryPolicy })).toBe('picking.pickFromRequired')
    );
  });
});
