import React, { createContext, useContext } from 'react';
import { useDispatch, useStore } from 'react-redux';
import PropTypes from 'prop-types';
import axios from 'axios';
import Cookies from 'js-cookie';

import { loginByQrCode, loginRequest, logoutRequest } from '../api/login';
import { COOKIE_EXPIRATION } from '../constants/Cookie';
import { clearToken, setToken } from '../actions/TokenActions';
import { setLanguage } from '../utils/translations';
import { getIsLoggedInFromState, getTokenFromState } from '../reducers/appHandler';
import * as uiTrace from '../utils/ui_trace/';

const authContext = createContext();

// Provider component that wraps your app and makes auth object ...
// ... available to any child component that calls useAuth().
export function ProvideAuth({ children }) {
  const auth = createAuthObject();

  //
  // If there is no token in the store but we have one in the cookie,
  // then use the cookied and "login" the store.
  // This is useful in order to not lose the token while browser refreshing (F5).
  const token = auth.userToken();
  if (!token) {
    const tokenFromCookie = Cookies.get('Token');
    const languageFromCookie = Cookies.get('Language');
    const userFullnameFromCookies = Cookies.get('UserFullname');
    const userIdFromCookie = Cookies.get('UserId');
    const usernameFromCookie = Cookies.get('Username');
    if (tokenFromCookie) {
      auth.loginByToken({
        token: tokenFromCookie,
        language: languageFromCookie,
        userFullname: userFullnameFromCookies,
        userId: userIdFromCookie,
        username: usernameFromCookie,
      });
      // The UI trace keeps the user per browser tab, so a newly opened tab does not have it yet.
      // Without a username the login was stored by an older version of the app.
      if (usernameFromCookie) {
        uiTrace.restoreUser({
          userId: Number(userIdFromCookie),
          username: usernameFromCookie,
          userFullname: userFullnameFromCookies,
          language: languageFromCookie,
        });
      }
      console.log('ProvideAuth: Logged in by token from cookie');
    } else {
      // Nobody is logged in (anymore), e.g. the cookies expired. The tab may still have the previous user.
      uiTrace.clearUser();
    }
  }

  return <authContext.Provider value={auth}>{children}</authContext.Provider>;
}

ProvideAuth.propTypes = {
  children: PropTypes.oneOfType([PropTypes.arrayOf(PropTypes.node), PropTypes.node]).isRequired,
};
/**
 * @file React hook, that provides components with the authentication abject and
 * re-renders them when authentication changes
 */
export const useAuth = () => {
  return useContext(authContext);
};

// Provider hook that creates auth object and handles state
function createAuthObject() {
  const store = useStore();
  const dispatch = useDispatch();

  const loginByToken = async ({ token, language, userFullname, userId, username }) => {
    // same options for all, so that the token and its user are always stored and sent together
    const cookieOptions = { expires: COOKIE_EXPIRATION, secure: window.location.protocol === 'https:' };

    if (language) {
      setLanguage(language);
      Cookies.set('Language', language, cookieOptions);
    }

    dispatch(setToken({ token, userFullname }));
    Cookies.set('Token', token, cookieOptions);
    Cookies.set('UserFullname', userFullname, cookieOptions);
    if (username) {
      Cookies.set('UserId', userId, cookieOptions);
      Cookies.set('Username', username, cookieOptions);
    } else {
      // don't leave the user of a previous login next to the new token
      Cookies.remove('UserId');
      Cookies.remove('Username');
    }

    axios.defaults.headers.common['Authorization'] = token;
    if (language) {
      axios.defaults.headers.common['Accept-Language'] = language;
    }
  };

  const login = (username, password) => {
    return loginRequest(username, password)
      .then(async ({ error, token, language, userFullname, userId }) => {
        if (error) {
          return Promise.reject(error);
        } else {
          await loginByToken({ token, language, userFullname, userId, username });
          uiTrace.login({ userId, username, userFullname, language, method: 'password' });
          return Promise.resolve();
        }
      })
      .catch((error) => {
        console.error('login error: ', error);
        return Promise.reject(error);
      });
  };

  const qrLogin = (qrCode) => {
    return loginByQrCode(qrCode)
      .then(async ({ error, token, language, userFullname, userId, username }) => {
        if (error) {
          return Promise.reject(error);
        } else {
          await loginByToken({ token, language, userFullname, userId, username });
          uiTrace.login({ userId, username, userFullname, language, method: 'qrCode' });
          return Promise.resolve();
        }
      })
      .catch((error) => {
        console.error('login error: ', error);
        return Promise.reject(error);
      });
  };

  const logout = () => {
    uiTrace.logout();

    logoutRequest().catch((error) => {
      console.error('logout error: ', error);
    });

    dispatch(clearToken());

    Cookies.remove('Token', { expires: COOKIE_EXPIRATION });
    Cookies.remove('UserFullname', { expires: COOKIE_EXPIRATION });
    Cookies.remove('UserId', { expires: COOKIE_EXPIRATION });
    Cookies.remove('Username', { expires: COOKIE_EXPIRATION });

    delete axios.defaults.headers.common['Authorization'];

    return Promise.resolve();
  };

  const getToken = () => getTokenFromState(store.getState());

  const isLoggedIn = () => getIsLoggedInFromState(store.getState());

  return {
    userToken: getToken,
    isLoggedIn,
    isLoggedInNow: isLoggedIn,
    login,
    loginByToken,
    logout,
    qrLogin,
  };
}
