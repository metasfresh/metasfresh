import React from 'react';
import '@testing-library/jest-dom';
import { render, screen } from '@testing-library/react';
import { Provider } from 'react-redux';
import { combineReducers, createStore } from 'redux';

import counterpart from 'counterpart';
import { setupCounterpart } from '../../../../utils/translations';
import GetQuantityDialog from '../../../../components/dialogs/GetQuantityDialog';
import { reducer as settings } from '../../../../reducers/settings';

jest.mock('../../../../utils/ui_trace', () => ({
  trace: jest.fn(),
  traceFunction: (func) => func,
  traceLogWarn: jest.fn(),
  putContext: jest.fn(),
}));
jest.mock('../../../../utils/audio', () => ({ beep: jest.fn() }));
jest.mock('../../../../utils/toast', () => ({
  toastError: jest.fn(),
  toastErrorFromObj: jest.fn(),
  toastNotification: jest.fn(),
}));

const renderDialog = (props = {}) =>
  render(
    <Provider store={createStore(combineReducers({ settings }))}>
      <GetQuantityDialog qtyTarget={10} qtyInitial={5} uom="PCE" onCloseDialog={jest.fn()} {...props} />
    </Provider>
  );

describe('GetQuantityDialog: caption of the confirm button', () => {
  beforeAll(() => {
    setupCounterpart();
    counterpart.setLocale('en');
  });

  it('German: Picken', () => {
    counterpart.setLocale('de');
    renderDialog({ confirmCaptionKey: 'activities.picking.confirmPick' });
    expect(screen.getByTestId('done-button')).toHaveTextContent('Picken');
    counterpart.setLocale('en');
  });
  it('default (any caller that passes no caption): Done', () => {
    renderDialog();
    expect(screen.getByTestId('done-button')).toHaveTextContent('Done');
  });
  it('with confirmCaptionKey: Pick; the close-target button keeps its text', () => {
    renderDialog({ confirmCaptionKey: 'activities.picking.confirmPick', isShowCloseTargetButton: true });
    expect(screen.getByTestId('done-button')).toHaveTextContent('Pick');
    expect(screen.getByText('Done and close target LU')).toBeInTheDocument();
  });
});
