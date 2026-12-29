import axios from 'axios';
import MockAdapter from 'axios-mock-adapter';

import { getCards } from '../../actions/BoardActions';

const BOARD_ID = 540001;
const CARD_LIST_URL = `${config.API_URL}/board/${BOARD_ID}/card`;

const card = (cardId) => ({ cardId, caption: `card ${cardId}` });

const requestedCardIds = (request) =>
  new URL(request.url, 'http://localhost').searchParams
    .get('cardIds')
    .split(',')
    .map(Number);

// Answers like the backend: an object keyed by card id
const answerWithRequestedCards = (request) => [
  200,
  Object.fromEntries(requestedCardIds(request).map((id) => [id, card(id)])),
];

describe('BoardActions - getCards', () => {
  let mockAxios;

  beforeEach(() => {
    mockAxios = new MockAdapter(axios);
  });

  afterEach(() => {
    mockAxios.restore();
  });

  it('sends no request for an empty list and returns no cards', async () => {
    const cards = await getCards(BOARD_ID, []);

    expect(cards).toEqual([]);
    expect(mockAxios.history.get).toHaveLength(0);
  });

  it('returns the cards in the order of the given ids', async () => {
    mockAxios
      .onGet(`${CARD_LIST_URL}?cardIds=12,7`)
      .reply(200, { 7: card(7), 12: card(12) });

    const cards = await getCards(BOARD_ID, [12, 7]);

    expect(cards).toEqual([card(12), card(7)]);
  });

  it('leaves out ids missing in the answer', async () => {
    mockAxios
      .onGet(`${CARD_LIST_URL}?cardIds=12,9,7`)
      .reply(200, { 7: card(7), 12: card(12) });

    const cards = await getCards(BOARD_ID, [12, 9, 7]);

    expect(cards).toEqual([card(12), card(7)]);
  });

  it('asks in blocks of 200 ids', async () => {
    // descending, so that the order of the ids differs from the key order of the answers
    const cardIds = Array.from({ length: 401 }, (_, index) => 1401 - index);
    mockAxios.onGet().reply(answerWithRequestedCards);

    const cards = await getCards(BOARD_ID, cardIds);

    expect(mockAxios.history.get.map(requestedCardIds)).toEqual([
      cardIds.slice(0, 200),
      cardIds.slice(200, 400),
      cardIds.slice(400),
    ]);
    expect(cards).toEqual(cardIds.map(card));
  });

  it('rejects when a request fails', async () => {
    const cardIds = Array.from({ length: 201 }, (_, index) => index + 1);
    mockAxios
      .onGet()
      .replyOnce(answerWithRequestedCards)
      .onGet()
      .replyOnce(500);

    await expect(getCards(BOARD_ID, cardIds)).rejects.toThrow(
      'Request failed with status code 500'
    );
  });
});
