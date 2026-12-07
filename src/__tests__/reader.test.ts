import { DeviceEventEmitter, Platform } from 'react-native';
import MobilePaymentsSdkReactNative from '../base_sdk';
import { setReaderChangedCallback } from '../managers/reader';

jest.mock('../base_sdk', () => ({
  __esModule: true,
  default: {
    addListener: jest.fn(),
    removeListeners: jest.fn(),
    addReaderChangedCallback: jest.fn().mockResolvedValue(undefined),
    removeReaderChangedCallback: jest.fn().mockResolvedValue(undefined),
  },
}));

const addObserver = jest.mocked(
  MobilePaymentsSdkReactNative.addReaderChangedCallback
);
const removeObserver = jest.mocked(
  MobilePaymentsSdkReactNative.removeReaderChangedCallback
);
const readerChange = { change: 'ADDED' };

afterEach(() => {
  jest.restoreAllMocks();
  jest.clearAllMocks();
});

it('shares an iOS native observer until the last callback unsubscribes', () => {
  jest.replaceProperty(Platform, 'OS', 'ios');
  const firstCallback = jest.fn();
  const secondCallback = jest.fn();
  const unsubscribeFirst = setReaderChangedCallback(firstCallback);
  const unsubscribeSecond = setReaderChangedCallback(secondCallback);

  expect(addObserver).toHaveBeenCalledTimes(1);
  const refId = addObserver.mock.calls[0]?.[0];
  DeviceEventEmitter.emit('ReaderChanged', readerChange);
  expect(firstCallback).toHaveBeenCalledTimes(1);
  expect(firstCallback).toHaveBeenCalledWith(readerChange);
  expect(secondCallback).toHaveBeenCalledTimes(1);

  unsubscribeFirst();
  unsubscribeFirst();
  expect(removeObserver).not.toHaveBeenCalled();
  DeviceEventEmitter.emit('ReaderChanged', readerChange);
  expect(firstCallback).toHaveBeenCalledTimes(1);
  expect(secondCallback).toHaveBeenCalledTimes(2);

  unsubscribeSecond();
  unsubscribeSecond();
  expect(removeObserver).toHaveBeenCalledTimes(1);
  expect(removeObserver).toHaveBeenCalledWith(refId);
  DeviceEventEmitter.emit('ReaderChanged', readerChange);
  expect(secondCallback).toHaveBeenCalledTimes(2);

  const nextCallback = jest.fn();
  const unsubscribeNext = setReaderChangedCallback(nextCallback);
  expect(addObserver).toHaveBeenCalledTimes(2);
  DeviceEventEmitter.emit('ReaderChanged', readerChange);
  expect(nextCallback).toHaveBeenCalledTimes(1);
  unsubscribeNext();
  expect(removeObserver).toHaveBeenCalledTimes(2);
});
