import React from 'react';
import { Provider } from 'react-redux';
import { combineReducers, createStore } from 'redux';
import { render } from '@testing-library/react';
import Cookies from 'js-cookie';

import { ProvideAuth } from '../../hooks/useAuth';
import appHandler from '../../reducers/appHandler';

jest.mock('js-cookie');

const COOKIES = { Token: 'token1', Language: 'en_US', UserFullname: 'User One', UserId: '1', Username: 'user1' };

const loginFromCookies = () => {
  Cookies.get.mockImplementation((name) => COOKIES[name]);
  render(
    <Provider store={createStore(combineReducers({ appHandler }))}>
      <ProvideAuth>
        <div />
      </ProvideAuth>
    </Provider>
  );
};

describe('login cookies', () => {
  const originalLocation = window.location;

  afterEach(() => {
    window.location = originalLocation;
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
      UserId: isSecure,
      Username: isSecure,
    });
  });
});
