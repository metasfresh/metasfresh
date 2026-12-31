import { load } from 'redux-localstorage-simple';
import { computeApplicationStateKey } from '../apps';
import { APPLICATION_ID_Picking } from '../apps/picking';
import { updateUserEditable } from '../reducers/wfProcesses/utils';

/**
 * States which are not kept in the browser's localStorage.
 *
 * The picking UI state holds a question to the operator whose answer handler lives only in memory. Restored after a
 * page reload, the question would be shown again but could never be answered, and it would block every application.
 */
export const NOT_PERSISTED_STATES = ['appHandler', 'router', computeApplicationStateKey(APPLICATION_ID_Picking)];

/**
 * A job is locked until the server has answered the request to complete one of its activities. After a page reload
 * nobody waits for that answer anymore, so nothing would unlock the job.
 */
const unlockWFProcess = (wfProcess) => {
  const lockedActivities = Object.values(wfProcess.activities).filter(({ dataStored }) => dataStored.processing);
  if (!lockedActivities.length) return;

  lockedActivities.forEach(({ dataStored }) => delete dataStored.processing);
  updateUserEditable({ draftWFProcess: wfProcess });
};

/**
 * Loads the state saved in localStorage, without what makes sense only until the page is reloaded:
 * the {@link NOT_PERSISTED_STATES}, which an older version of the app might have saved, and the locks of jobs.
 */
export const loadPersistedState = () => {
  const state = { ...load() };
  NOT_PERSISTED_STATES.forEach((key) => delete state[key]);
  Object.values(state.wfProcesses ?? {}).forEach(unlockWFProcess);
  return state;
};
