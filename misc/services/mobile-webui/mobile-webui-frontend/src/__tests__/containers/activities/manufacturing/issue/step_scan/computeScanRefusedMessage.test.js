import { computeScanRefusedMessage } from '../../../../../../containers/activities/manufacturing/issue/step_scan/computeScanRefusedMessage';
import { trl } from '../../../../../../utils/translations';

const axiosError = (error) => ({ request: {}, response: { data: { errors: [error] } } });

describe('computeScanRefusedMessage', () => {
  it('shows the translated reason of the backend', () => {
    const error = axiosError({ message: 'Nothing left to issue', errorCode: 'X', userFriendlyError: true });
    expect(computeScanRefusedMessage(error)).toEqual('Nothing left to issue');
  });

  // e.g. "On-the-fly issue schedule creation is only allowed when IsAllowIssuingAnyHU=Y"
  it('hides a backend text without error code: it is not translated', () => {
    const error = axiosError({ message: 'only allowed when ...', userFriendlyError: true });
    expect(computeScanRefusedMessage(error)).toEqual(trl('activities.picking.notEligibleHUBarcode'));
  });

  it('hides an internal error', () => {
    const error = axiosError({ message: 'NullPointerException', errorCode: 'X', userFriendlyError: false });
    expect(computeScanRefusedMessage(error)).toEqual(trl('activities.picking.notEligibleHUBarcode'));
  });

  it('falls back when the error is not a backend answer', () => {
    expect(computeScanRefusedMessage(new Error('boom'))).toEqual(trl('activities.picking.notEligibleHUBarcode'));
  });
});
