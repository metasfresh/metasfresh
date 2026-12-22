import React from 'react';
import '@testing-library/jest-dom';
import { render } from '@testing-library/react';
import { Provider } from 'react-redux';
import { combineReducers, createStore } from 'redux';

import MaterialReceiptLineScreen from '../../../../../containers/activities/manufacturing/receipt/MaterialReceiptLineScreen';
import { reducer as settings } from '../../../../../reducers/settings';

let mockHeaderEntry;
jest.mock('../../../../../actions/HeaderActions', () => ({
  updateHeaderEntry: (entry) => {
    mockHeaderEntry = entry;
    return { type: 'test/updateHeaderEntry' };
  },
}));
jest.mock('../../../../../hooks/useScreenDefinition', () => ({
  useScreenDefinition: () => ({ history: {}, url: '/mfg', wfProcessId: 'wf1', activityId: 'a1', lineId: 'l1' }),
}));
// The remaining qty the screen hands to the receive button is what the qty dialog prefills and sends.
let mockQtyTarget;
jest.mock('../../../../../containers/activities/manufacturing/receipt/PickQuantityButton', () => (props) => {
  // eslint-disable-next-line react/prop-types
  mockQtyTarget = props.qtyTarget;
  return null;
});
jest.mock('../../../../../reducers/wfProcesses', () => ({
  getWfProcess: () => ({ id: 'wf1' }),
  getActivityByIdFromWFProcess: () => ({}),
  getLineByIdFromActivity: () => ({
    uom: 'kg',
    qtyToReceive: 74.52,
    qtyReceived: 35,
    availableReceivingTargets: { values: [] },
    availableReceivingTUTargets: { values: [] },
  }),
  getCustomQRCodeFormats: () => undefined,
}));
jest.mock('../../../../../reducers/wfProcesses/picking/getReadAttributesFromActivity', () => ({
  getReadOnlyAttributesFromActivity: () => [],
}));

it('shows and hands over the remaining qty to receive without a floating-point artifact', () => {
  render(
    <Provider store={createStore(combineReducers({ settings }))}>
      <MaterialReceiptLineScreen />
    </Provider>
  );

  const headerValues = mockHeaderEntry.values.map(({ value }) => value);
  expect(headerValues).toContain('39.52 kg'); // not 39.519999999999996 kg
  expect(mockQtyTarget).toBe(39.52);
});
