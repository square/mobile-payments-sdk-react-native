import MobilePaymentsSdkReactNative from '../base_sdk';
import { Platform } from 'react-native';
import { nativeEventEmitter } from '../internal/events';
import type { CardEntryMethod } from '../models/enums';
import type {
  IdempotencyKeyData,
  Money,
  OfflinePayment,
  Payment,
  PaymentParameters,
  PromptParameters,
} from '../models/objects';

// Take payments: https://developer.squareup.com/docs/mobile-payments-sdk/ios/take-payments
export const startPayment = (
  paymentParameters: PaymentParameters,
  promptParameters: PromptParameters
): Promise<Payment> => {
  return MobilePaymentsSdkReactNative.startPayment(
    paymentParameters,
    promptParameters
  );
};

export const getIdempotencyKey = (
  paymentAttemptId: string
): Promise<string | null> => {
  return MobilePaymentsSdkReactNative.getIdempotencyKey(paymentAttemptId);
};

export const isPaymentInProgress = (): Promise<boolean> => {
  return MobilePaymentsSdkReactNative.isPaymentInProgress();
};

export const getAllIdempotencyKeys = (): Promise<IdempotencyKeyData[]> => {
  return Platform.select({
    android: () => MobilePaymentsSdkReactNative.getAllIdempotencyKeys(),
    ios: () =>
      Promise.reject(new Error('This feature is only available on Android.')),
  })!();
};

export const completePayment = (paymentId: string): Promise<Payment> => {
  return Platform.select({
    android: () => MobilePaymentsSdkReactNative.completePayment(paymentId),
    ios: () =>
      Promise.reject(new Error('This feature is only available on Android.')),
  })!();
};

export const getAvailableCardEntryMethods = (): Promise<CardEntryMethod[]> => {
  return MobilePaymentsSdkReactNative.getAvailableCardEntryMethods();
};

let cardEntryMethodListenerCount = 0;

export const setAvailableCardEntryMethodsCallback = (
  callback: (methods: CardEntryMethod[]) => void
): (() => void) => {
  const subscription = nativeEventEmitter.addListener(
    'AvailableCardEntryMethodsChanged',
    (event: { methods: CardEntryMethod[] }) => callback(event.methods)
  );
  cardEntryMethodListenerCount += 1;
  if (cardEntryMethodListenerCount === 1) {
    MobilePaymentsSdkReactNative.setAvailableCardEntryMethodChangedCallback(
      true
    );
  }

  let removed = false;
  return () => {
    if (removed) return;
    removed = true;
    subscription.remove();
    cardEntryMethodListenerCount -= 1;
    if (cardEntryMethodListenerCount === 0) {
      MobilePaymentsSdkReactNative.setAvailableCardEntryMethodChangedCallback(
        false
      );
    }
  };
};

export const cancelPayment = (): Promise<void> => {
  return MobilePaymentsSdkReactNative.cancelPayment();
};

export namespace OfflinePaymentQueue {
  export const getPayments = (): Promise<OfflinePayment[]> => {
    return MobilePaymentsSdkReactNative.getPayments();
  };

  export const getTotalStoredPaymentAmount = (): Promise<Money> => {
    return MobilePaymentsSdkReactNative.getTotalStoredPaymentAmount();
  };
}
