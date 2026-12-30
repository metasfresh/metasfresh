import { load } from 'redux-localstorage-simple';
import { computeApplicationStateKey } from '../apps';
import { APPLICATION_ID_Picking } from '../apps/picking';

/**
 * States which are not kept in the browser's localStorage.
 *
 * The picking UI state holds a question to the operator whose answer handler lives only in memory. Restored after a
 * page reload, the question would be shown again but could never be answered, and it would block every application.
 */
export const NOT_PERSISTED_STATES = ['appHandler', 'router', computeApplicationStateKey(APPLICATION_ID_Picking)];

/**
 * Loads the state saved in localStorage, without the {@link NOT_PERSISTED_STATES}.
 * They have to be dropped here too, because an older version of the app might have saved them.
 */
export const loadPersistedState = () => {
  const state = { ...load() };
  NOT_PERSISTED_STATES.forEach((key) => delete state[key]);
  return state;
};
