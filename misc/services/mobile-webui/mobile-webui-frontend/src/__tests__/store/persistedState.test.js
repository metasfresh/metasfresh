/* What the app restores from localStorage after a page reload. */

const WF_PROCESS_ID = 'picking-1';

// A page load: fresh modules, the store booted like src/index.js does it.
const bootPage = () => {
  jest.resetModules();
  const { store } = require('../../store/store');
  const { loadPersistedState } = require('../../store/persistedState');
  const { setActivityProcessing, updateWFProcess } = require('../../actions/WorkflowActions');

  const reduxStore = store(loadPersistedState());
  return {
    openJob: () =>
      reduxStore.dispatch(
        updateWFProcess({
          wfProcess: {
            id: WF_PROCESS_ID,
            headerProperties: { entries: [] },
            activities: [
              { activityId: 'pickLines', componentType: 'test/pickLines', componentProps: {} },
              { activityId: 'complete', componentType: 'common/confirmButton', componentProps: {} },
            ],
          },
        })
      ),
    startCompleting: () =>
      reduxStore.dispatch(
        setActivityProcessing({ wfProcessId: WF_PROCESS_ID, activityId: 'complete', processing: true })
      ),
    getActivities: () => {
      const { activities } = reduxStore.getState().wfProcesses[WF_PROCESS_ID];
      return Object.values(activities).map(({ activityId, dataStored }) => ({
        activityId,
        processing: !!dataStored.processing,
        isUserEditable: dataStored.isUserEditable,
      }));
    },
  };
};

beforeEach(() => localStorage.clear());

it('a job which was being completed is not locked after a reload', () => {
  const page = bootPage();
  page.openJob();
  const activitiesBefore = page.getActivities();
  expect(activitiesBefore.some(({ isUserEditable }) => isUserEditable)).toBe(true);

  page.startCompleting();
  expect(page.getActivities().some(({ isUserEditable }) => isUserEditable)).toBe(false);

  expect(bootPage().getActivities()).toEqual(activitiesBefore);
});

it('a job which was not being completed is restored as it was', () => {
  const page = bootPage();
  page.openJob();

  expect(bootPage().getActivities()).toEqual(page.getActivities());
});
