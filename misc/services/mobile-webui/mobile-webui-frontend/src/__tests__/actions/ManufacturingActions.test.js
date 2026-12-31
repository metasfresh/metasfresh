import { postManufacturingReceiveEventThunk } from '../../actions/ManufacturingActions';
import { postManufacturingReceiveEvent } from '../../api/manufacturing';
import { getLineById } from '../../reducers/wfProcesses';

jest.mock('../../api/manufacturing', () => ({
  postManufacturingIssueEvent: jest.fn(),
  postManufacturingReceiveEvent: jest.fn(),
}));
jest.mock('../../reducers/wfProcesses', () => ({
  getLineById: jest.fn(),
  getStepByIdFromLine: jest.fn(),
}));
jest.mock('../../actions/WorkflowActions', () => ({
  updateWFProcess: jest.fn(),
}));

describe('postManufacturingReceiveEventThunk: receiving target', () => {
  const rememberedPallet = { huQRCode: 'remembered-pallet' };

  const receiveFromForLine = async (line) => {
    getLineById.mockReturnValue(line);
    postManufacturingReceiveEvent.mockResolvedValue({});

    const thunk = postManufacturingReceiveEventThunk({ wfProcessId: 'wf', activityId: 'a1', lineId: 'l1' });
    await thunk(jest.fn(), () => ({}));

    return postManufacturingReceiveEvent.mock.calls[0][0].receiveFrom;
  };

  beforeEach(() => jest.clearAllMocks());

  it('a newly picked TU wins over the remembered pallet', async () => {
    const newTUTarget = { newTU: { tuPIItemProductId: 'tu-1' } };

    const receiveFrom = await receiveFromForLine({ aggregateToTU: newTUTarget, currentReceivingHU: rememberedPallet });

    expect(receiveFrom.aggregateToTU).toEqual(newTUTarget);
    expect(receiveFrom.aggregateToLU).toBeUndefined();
  });

  it('without a new TU the remembered pallet is used', async () => {
    const receiveFrom = await receiveFromForLine({ currentReceivingHU: rememberedPallet });

    expect(receiveFrom.aggregateToLU).toEqual({ existingLU: rememberedPallet });
    expect(receiveFrom.aggregateToTU).toBeUndefined();
  });
});
