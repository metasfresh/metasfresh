import React from 'react';
import { Provider } from 'react-redux';
import { combineReducers, createStore } from 'redux';
import { render } from '@testing-library/react';
import Cookies from 'js-cookie';

import { ProvideAuth } from '../../hooks/useAuth';
import appHandler from '../../reducers/appHandler';

jest.mock('js-cookie');

const USER = { userId: 1, username: 'user1', userFullname: 'User One' };
const COOKIES = { Token: 'token1', Language: 'en_US', UserFullname: 'User One', LoginUser: JSON.stringify(USER) };

const loginFromCookies = (cookies = COOKIES) => {
  Cookies.get.mockImplementation((name) => cookies[name]);
  render(
    <Provider store={createStore(combineReducers({ appHandler }))}>
      <ProvideAuth>
        <div />
      </ProvideAuth>
    </Provider>
  );
};

const getTraceUser = () => JSON.parse(window.sessionStorage.getItem('uiTraceUser'));
const setTraceUser = (user) => window.sessionStorage.setItem('uiTraceUser', JSON.stringify(user));

describe('login from cookies', () => {
  const originalLocation = window.location;

  afterEach(() => {
    window.location = originalLocation;
    window.sessionStorage.clear();
    jest.clearAllMocks();
  });

  it.each([
    ['https:', true],
    ['http:', false],
  ])('on %s every login cookie is written with secure=%s', (protocol, isSecure) => {
    delete window.location;
    window.location = { protocol, href: `${protocol}//localhost/` };

    loginFromCookies();

    const written = Cookies.set.mock.calls.map(([name, , options]) => [name, !!options.secure]);
    expect(Object.fromEntries(written)).toEqual({
      Token: isSecure,
      Language: isSecure,
      UserFullname: isSecure,
      LoginUser: isSecure,
    });
  });

  it('restores the user of the UI trace', () => {
    loginFromCookies();

    expect(getTraceUser()).toEqual({ ...USER, language: 'en_US' });
  });

  it('does not restore the user of a previous login', () => {
    // an older version of the app, still open in another tab, logged in somebody else: it does not know LoginUser
    loginFromCookies({ ...COOKIES, Token: 'token2', UserFullname: 'User Two' });

    expect(getTraceUser()).toBeNull();
    expect(Cookies.remove).toHaveBeenCalledWith('LoginUser');
  });

  it('forgets the user the tab already has, if somebody else is logged in', () => {
    setTraceUser(USER);
    loginFromCookies({ ...COOKIES, Token: 'token2', UserFullname: 'User Two' });

    expect(getTraceUser()).toBeNull();
  });

  it('keeps the user the tab already has, if the login was stored by an older version', () => {
    setTraceUser(USER);
    loginFromCookies({ ...COOKIES, LoginUser: undefined });

    expect(getTraceUser()).toEqual(USER);
  });

  it('starts also with an unreadable user cookie', () => {
    loginFromCookies({ ...COOKIES, LoginUser: '{bad' });

    expect(getTraceUser()).toBeNull();
  });
});
