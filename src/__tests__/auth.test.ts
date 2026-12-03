import MobilePaymentsSdkReactNative from '../base_sdk';
import {
  observeAuthorizationChanges,
  stopObservingAuthorizationChanges,
} from '../managers/auth';

jest.mock('../base_sdk', () => ({
  __esModule: true,
  default: {
    addListener: jest.fn(),
    removeListeners: jest.fn(),
    addAuthorizationObserver: jest.fn().mockResolvedValue(undefined),
    removeAuthorizationObserver: jest.fn().mockResolvedValue(undefined),
  },
}));

beforeEach(() => {
  jest.clearAllMocks();
});

it('does nothing when stopping before an observer is registered', () => {
  expect(() => stopObservingAuthorizationChanges()).not.toThrow();
  expect(
    MobilePaymentsSdkReactNative.removeAuthorizationObserver
  ).not.toHaveBeenCalled();
});

it('removes the listener and native observer only once across repeated stops', () => {
  const subscription = observeAuthorizationChanges(jest.fn());
  const remove = jest.spyOn(subscription, 'remove');

  stopObservingAuthorizationChanges();
  stopObservingAuthorizationChanges();

  expect(remove).toHaveBeenCalledTimes(1);
  expect(
    MobilePaymentsSdkReactNative.removeAuthorizationObserver
  ).toHaveBeenCalledTimes(1);
});
