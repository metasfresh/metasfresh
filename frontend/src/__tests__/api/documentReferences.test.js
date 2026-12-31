import { referencesEventSource } from '../../api/documentReferences';

describe('referencesEventSource', () => {
  const originalEventSource = global.EventSource;
  let eventSource;

  beforeEach(() => {
    global.EventSource = jest.fn(() => {
      eventSource = { close: jest.fn() };
      return eventSource;
    });
  });

  afterEach(() => {
    global.EventSource = originalEventSource;
  });

  it('completes when the stream ends with an error', () => {
    const onComplete = jest.fn();
    referencesEventSource({ windowId: '143', documentId: '1000', onComplete });

    eventSource.onerror();

    expect(eventSource.close).toHaveBeenCalledTimes(1);
    expect(onComplete).toHaveBeenCalledTimes(1);
  });

  it('completes on the COMPLETED message', () => {
    const onComplete = jest.fn();
    referencesEventSource({ windowId: '143', documentId: '1000', onComplete });

    eventSource.onmessage({ data: JSON.stringify({ type: 'COMPLETED' }) });

    expect(eventSource.close).toHaveBeenCalledTimes(1);
    expect(onComplete).toHaveBeenCalledTimes(1);
  });

  it('hands partial results over and does not complete', () => {
    const onPartialResult = jest.fn();
    const onComplete = jest.fn();
    referencesEventSource({
      windowId: '143',
      documentId: '1000',
      tabId: 'AD_Tab-186',
      rowId: '2000',
      onPartialResult,
      onComplete,
    });

    eventSource.onmessage({
      data: JSON.stringify({ type: 'PARTIAL_RESULT', partialGroup: { a: 1 } }),
    });

    expect(global.EventSource).toHaveBeenCalledWith(
      `${config.API_URL}/window/143/1000/AD_Tab-186/2000/references/sse`,
      { withCredentials: true }
    );
    expect(onPartialResult).toHaveBeenCalledWith({ a: 1 });
    expect(onComplete).not.toHaveBeenCalled();
  });
});
