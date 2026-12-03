import { formatPickedOfTarget } from '../../../../apps/picking/cuQtyEntry/formatPickedOfTarget';

describe('formatPickedOfTarget', () => {
  it('same unit once', () =>
    expect(formatPickedOfTarget({ qtyPicked: 4, qtyToPick: 8, uom: 'Stk' })).toBe('4 / 8 Stk'));
  it('nothing picked', () =>
    expect(formatPickedOfTarget({ qtyPicked: 0, qtyToPick: 8, uom: 'Stk' })).toBe('0 / 8 Stk'));
  it('kg vs g: each keeps its unit', () =>
    expect(formatPickedOfTarget({ qtyPicked: 0.5, qtyToPick: 2, uom: 'kg' })).toBe('500 g / 2 kg'));
});
