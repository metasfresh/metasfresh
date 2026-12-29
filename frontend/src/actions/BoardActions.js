import axios from 'axios';

/**
 * Max. number of card ids sent in one request.
 * The ids are part of the URL: 200 ids of up to ten digits are about 2 KB,
 * well below the usual limit of 8 KB for the request line and headers.
 */
const MAX_CARD_IDS_PER_REQUEST = 200;

export function getLayout(boardId) {
  return axios.get(
    config.API_URL + '/board/' + boardId + '/newCardsView/layout'
  );
}

export function createView(boardId) {
  return axios.post(config.API_URL + '/board/' + boardId + '/newCardsView');
}

export function getView(boardId, viewId, firstRow) {
  return axios.get(
    config.API_URL +
      '/board/' +
      boardId +
      '/newCardsView' +
      (viewId ? '/' + viewId : '') +
      (viewId ? '?firstRow=' + firstRow + '&pageLength=50' : '')
  );
}

/**
 * Loads the given cards of a board, in blocks of MAX_CARD_IDS_PER_REQUEST ids sent in parallel.
 *
 * @param {number} boardId
 * @param {Array<number>} cardIds
 * @returns {Promise<Array<object>>} the cards in the order of cardIds.
 * Cards the backend does not return (e.g. because the user may not see them) are left out.
 * Rejects if one of the requests fails.
 */
export function getCards(boardId, cardIds) {
  const requests = [];
  for (let i = 0; i < cardIds.length; i += MAX_CARD_IDS_PER_REQUEST) {
    const block = cardIds.slice(i, i + MAX_CARD_IDS_PER_REQUEST);
    requests.push(
      axios.get(
        config.API_URL +
          '/board/' +
          boardId +
          '/card?cardIds=' +
          block.join(',')
      )
    );
  }

  return Promise.all(requests).then((responses) => {
    const cardsById = Object.assign({}, ...responses.map((res) => res.data));

    return cardIds.map((id) => cardsById[id]).filter((card) => !!card);
  });
}

export function addCard(boardId, laneId, cardId, index) {
  return axios.post(config.API_URL + '/board/' + boardId + '/card', {
    laneId: laneId,
    position: index,
    documentId: cardId,
  });
}

export function filterCards(boardId, viewId) {
  return axios.post(
    config.API_URL + '/board/' + boardId + '/newVardsView/' + viewId + '/filter'
  );
}

export function addDashboardWidget(entity, id, pos) {
  return axios.post(config.API_URL + '/dashboard/' + entity + '/new', {
    kpiId: id,
    position: pos,
  });
}

export function removeDashboardWidget(entity, id) {
  return axios.delete(config.API_URL + '/dashboard/' + entity + '/' + id);
}
