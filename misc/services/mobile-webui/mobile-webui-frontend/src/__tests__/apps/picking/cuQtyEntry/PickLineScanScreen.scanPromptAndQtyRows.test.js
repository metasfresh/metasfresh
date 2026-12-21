import {
  computeConfirmCaptionKey,
  computeQtyWindowUserInfo,
  computeScanPromptText,
} from '../../../../containers/activities/picking/PickLineScanScreen';

import counterpart from 'counterpart';
import { setupCounterpart } from '../../../../utils/translations';

describe('computeScanPromptText', () => {
  beforeAll(() => {
    setupCounterpart();
    counterpart.setLocale('de');
  });

  it('label line, no TU: scan TU', () =>
    expect(computeScanPromptText({ isLabelRequiredLine: true, tuPickingTarget: null })).toBe('TU scannen'));
  it('label line, TU open: scan pack label', () =>
    expect(computeScanPromptText({ isLabelRequiredLine: true, tuPickingTarget: { caption: 'TU1' } })).toBe(
      'Packetikett scannen'
    ));
  it('manual line: standard text', () =>
    expect(computeScanPromptText({ isLabelRequiredLine: false, tuPickingTarget: null })).toBeUndefined());
});

describe('computeQtyWindowUserInfo', () => {
  const base = { qtyPicked: 4, qtyToPick: 8, uom: 'Stk' };
  it('label line with open TU: TU and picked rows', () =>
    expect(
      computeQtyWindowUserInfo({ ...base, isLabelRequiredLine: true, tuPickingTarget: { caption: 'TU1' } })
    ).toEqual([
      { captionKey: 'activities.picking.tuPickingTarget.Current', value: 'TU1' },
      { captionKey: 'activities.picking.pickedOfTarget', value: '4 / 8 Stk' },
    ]));
  it('label line without TU: picked row only', () =>
    expect(computeQtyWindowUserInfo({ ...base, isLabelRequiredLine: true, tuPickingTarget: null })).toEqual([
      { captionKey: 'activities.picking.pickedOfTarget', value: '4 / 8 Stk' },
    ]));
  it('manual line: no rows', () =>
    expect(computeQtyWindowUserInfo({ ...base, isLabelRequiredLine: false, tuPickingTarget: null })).toBeUndefined());
});

describe('computeConfirmCaptionKey', () => {
  it('label line: Pick', () =>
    expect(computeConfirmCaptionKey({ isLabelRequiredLine: true })).toBe('activities.picking.confirmPick'));
  it('manual line: standard caption (undefined)', () =>
    expect(computeConfirmCaptionKey({ isLabelRequiredLine: false })).toBeUndefined());
});
