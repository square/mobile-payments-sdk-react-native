import { NativeEventEmitter } from 'react-native';
import MobilePaymentsSdkReactNative from '../base_sdk';
import {
  getAvailableCardEntryMethods,
  setAvailableCardEntryMethodsCallback,
} from '../managers/payment';
import {
  CardBrand,
  CardCoBrand,
  CardEntryMethod,
  CardPaymentStatus,
  EntryMethod,
  OfflinePaymentStatus,
  PaymentStatus,
} from '../models/enums';

jest.mock('../base_sdk', () => ({
  __esModule: true,
  default: {
    addListener: jest.fn(),
    removeListeners: jest.fn(),
    getAvailableCardEntryMethods: jest.fn(async () => ['EMV', 'CONTACTLESS']),
    setAvailableCardEntryMethodChangedCallback: jest.fn(),
  },
}));

it('matches the strings delivered by the native bridge', async () => {
  expect(await getAvailableCardEntryMethods()).toContain(CardEntryMethod.EMV);
  expect(PaymentStatus.COMPLETED).toBe('COMPLETED');
  expect(PaymentStatus.INITIALIZED).toBe('INITIALIZED');
  expect(PaymentStatus.PENDING).toBe('PENDING');
  expect(OfflinePaymentStatus.QUEUED).toBe('QUEUED');
  expect(CardPaymentStatus.CAPTURED).toBe('CAPTURED');
  expect(EntryMethod.EMV).toBe('EMV');
  expect(CardBrand.VISA).toBe('VISA');
  expect(CardCoBrand.AFTERPAY).toBe('AFTERPAY');
});

it('keeps one native callback until the final subscriber unsubscribes', () => {
  const first = jest.fn();
  const second = jest.fn();
  const setNativeCallback =
    MobilePaymentsSdkReactNative.setAvailableCardEntryMethodChangedCallback;
  const unsubscribeFirst = setAvailableCardEntryMethodsCallback(first);
  const unsubscribeSecond = setAvailableCardEntryMethodsCallback(second);
  const emitter = new NativeEventEmitter(MobilePaymentsSdkReactNative);
  const methods = ['EMV', 'CONTACTLESS'];

  expect(setNativeCallback).toHaveBeenCalledTimes(1);
  expect(setNativeCallback).toHaveBeenLastCalledWith(true);
  emitter.emit('AvailableCardEntryMethodsChanged', { methods });
  expect(first).toHaveBeenCalledWith(methods);
  expect(second).toHaveBeenCalledWith(methods);

  unsubscribeFirst();
  unsubscribeFirst();
  expect(setNativeCallback).toHaveBeenCalledTimes(1);
  emitter.emit('AvailableCardEntryMethodsChanged', { methods });
  expect(first).toHaveBeenCalledTimes(1);
  expect(second).toHaveBeenCalledTimes(2);

  unsubscribeSecond();
  expect(setNativeCallback).toHaveBeenCalledTimes(2);
  expect(setNativeCallback).toHaveBeenLastCalledWith(false);
});
