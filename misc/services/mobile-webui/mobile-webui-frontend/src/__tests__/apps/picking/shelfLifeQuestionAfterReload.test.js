/* The shelf-life question belongs to the running pick: it must not come back after a page reload. */

// UI tracing writes to IndexedDB, which jsdom lacks. Clicks must still reach the real handlers.
jest.mock('../../../utils/ui_trace', () => ({
  ...jest.requireActual('../../../utils/ui_trace'),
  trace: () => {},
  traceFunction: (func) => func,
}));

// A page load: fresh modules (module variables are lost), the store booted like src/index.js does it.
const bootPage = () => {
  jest.resetModules();
  const React = require('react');
  const ReactDOM = require('react-dom');
  const { act } = require('react-dom/test-utils');
  const { Provider } = require('react-redux');
  const { store } = require('../../../store/store');
  const { loadPersistedState } = require('../../../store/persistedState');
  const ShelfLifeConfirmDialogHost = require('../../../apps/picking/ShelfLifeConfirmDialogHost').default;
  const slice = require('../../../apps/picking/redux/pickingUiSlice');

  const reduxStore = store(loadPersistedState());
  const root = document.createElement('div');
  document.body.appendChild(root);
  act(() => {
    ReactDOM.render(
      <Provider store={reduxStore}>
        <ShelfLifeConfirmDialogHost />
      </Provider>,
      root
    );
  });

  return {
    // same two steps + cleanup as postStepPickedThunk
    ask: () => {
      const answer = new Promise((resolve) => {
        slice.storePendingShelfLifeResolver(resolve);
        act(() => {
          reduxStore.dispatch(slice.setPendingShelfLifeConfirmation({ message: 'RLZ?' }));
        });
      }).then((confirmed) => {
        act(() => {
          reduxStore.dispatch(slice.clearPendingShelfLifeConfirmation());
        });
        return confirmed;
      });
      return answer;
    },
    isQuestionShown: () => root.textContent.includes('RLZ?'),
    click: async (selector) => {
      await act(async () => {
        root.querySelector(selector).click();
      });
    },
  };
};

beforeEach(() => {
  localStorage.clear();
  document.body.innerHTML = '';
});

it.each([
  ['.is-success', true],
  ['.is-danger', false],
])('without a reload, %s answers the question and closes it', async (selector, expected) => {
  const page = bootPage();
  const answer = page.ask();
  expect(page.isQuestionShown()).toBe(true);
  await page.click(selector);
  expect(await answer).toBe(expected);
  expect(page.isQuestionShown()).toBe(false);
});

it('after a reload the question is gone', () => {
  bootPage().ask();
  expect(bootPage().isQuestionShown()).toBe(false);
});

const STORAGE_KEY = 'redux_localstorage_simple';
const STATE_KEY = 'applications/picking';

it('an open question is not saved', () => {
  bootPage().ask();
  expect(Object.keys(JSON.parse(localStorage.getItem(STORAGE_KEY)))).not.toContain(STATE_KEY);
});

it('a question saved by an older version is not restored', () => {
  localStorage.setItem(
    STORAGE_KEY,
    JSON.stringify({ [STATE_KEY]: { pendingShelfLifeConfirmation: { message: 'RLZ?' } } })
  );
  expect(bootPage().isQuestionShown()).toBe(false);
});
