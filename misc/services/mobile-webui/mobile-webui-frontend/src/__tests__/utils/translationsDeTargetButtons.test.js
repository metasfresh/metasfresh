import translations_de from '../../utils/translations_de';

describe('German texts of the picking target buttons', () => {
  it('target buttons for a new LU / TU are feminine (migration 5839250 sets the same texts as AD_Message)', () => {
    expect(translations_de.activities.picking.pickingTarget.New).toBe('Neue LU');
    expect(translations_de.activities.picking.tuPickingTarget.New).toBe('Neue TU');
  });
});
