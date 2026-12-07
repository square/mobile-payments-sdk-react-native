package com.mobilepaymentssdkreactnative

import com.facebook.react.bridge.ReadableArray
import com.facebook.react.bridge.ReadableMap
import com.facebook.react.bridge.WritableMap
import com.facebook.react.bridge.WritableNativeArray
import com.facebook.react.bridge.WritableNativeMap
import com.squareup.sdk.mobilepayments.authorization.AuthorizationState
import com.squareup.sdk.mobilepayments.authorization.AuthorizedLocation
import com.squareup.sdk.mobilepayments.cardreader.CardEntryMethod
import com.squareup.sdk.mobilepayments.cardreader.ReaderChangedEvent
import com.squareup.sdk.mobilepayments.cardreader.ReaderInfo
import com.squareup.sdk.mobilepayments.cardreader.ReaderSettings
import com.squareup.sdk.mobilepayments.cardreader.RetryConnectionResult
import com.squareup.sdk.mobilepayments.core.TimeOfDay
import com.squareup.sdk.mobilepayments.core.Result.Failure
import com.squareup.sdk.mobilepayments.payment.AdditionalPaymentMethod
import com.squareup.sdk.mobilepayments.payment.AdditionalPaymentMethod.Type
import com.squareup.sdk.mobilepayments.payment.CurrencyCode
import com.squareup.sdk.mobilepayments.settings.SdkSettings
import com.squareup.sdk.mobilepayments.settings.TrackingConsentState
import com.squareup.sdk.mobilepayments.payment.DelayAction
import com.squareup.sdk.mobilepayments.payment.Money
import com.squareup.sdk.mobilepayments.payment.CardPaymentDetails
import com.squareup.sdk.mobilepayments.payment.CashPaymentDetails
import com.squareup.sdk.mobilepayments.payment.PaymentProcessingFee
import com.squareup.sdk.mobilepayments.payment.Card
import com.squareup.sdk.mobilepayments.payment.Payment
import com.squareup.sdk.mobilepayments.payment.PaymentManager
import com.squareup.sdk.mobilepayments.payment.Payment.OfflineStatus
import com.squareup.sdk.mobilepayments.payment.Payment.OfflinePayment
import com.squareup.sdk.mobilepayments.payment.Payment.OnlinePayment
import com.squareup.sdk.mobilepayments.payment.Payment.SourceType
import com.squareup.sdk.mobilepayments.payment.Payment.SourceType.BANK_ACCOUNT
import com.squareup.sdk.mobilepayments.payment.Payment.SourceType.CARD
import com.squareup.sdk.mobilepayments.payment.Payment.SourceType.CARD_ON_FILE
import com.squareup.sdk.mobilepayments.payment.Payment.SourceType.CASH
import com.squareup.sdk.mobilepayments.payment.Payment.SourceType.EXTERNAL
import com.squareup.sdk.mobilepayments.payment.Payment.SourceType.SQUARE_ACCOUNT
import com.squareup.sdk.mobilepayments.payment.Payment.SourceType.UNKNOWN
import com.squareup.sdk.mobilepayments.payment.Payment.SourceType.WALLET
import com.squareup.sdk.mobilepayments.payment.PaymentParameters
import com.squareup.sdk.mobilepayments.payment.ProcessingMode
import com.squareup.sdk.mobilepayments.payment.PromptMode
import com.squareup.sdk.mobilepayments.payment.PromptParameters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun ReadableMap.readPaymentParameters(): PaymentParameters {
  // Required fields
  val amountMoney = convertToMoney(getMap("amountMoney"))
  val processingMode = convertToProcessingMode(getIntOrNull("processingMode"))
  requireNotNull(amountMoney) { "Amount money is required" }
  requireNotNull(processingMode) { "processingMode is required" }
  val allowCardSurcharge = getBooleanOrNull("allowCardSurcharge") ?: false

  // Optional fields
  val acceptPartialAuthorization = getBooleanOrNull("acceptPartialAuthorization")
  val appFeeMoney = convertToMoney(getMap("appFeeMoney"))
  val autocomplete = getBooleanOrNull("autocomplete")
  val customerId = getString("customerId")
  val delayAction = convertToDelayAction(getIntOrNull("delayAction"))
  // The JS API takes seconds (as on iOS), but the Android SDK expects milliseconds.
  val delayDuration = getDoubleOrNull("delayDuration")?.let { (it * 1000).toLong() }
  val locationId = getString("locationId")
  val note = getString("note")
  val orderId = getString("orderId")
  val referenceId = getString("referenceId")
  val statementDescription = getString("statementDescription")
  val teamMemberId = getString("teamMemberId")
  val tipMoney = convertToMoney(getMap("tipMoney"))
  val paymentAttemptId = getString("paymentAttemptId") ?: ""

  val builder = PaymentParameters.Builder(amountMoney, processingMode, allowCardSurcharge, paymentAttemptId)
  acceptPartialAuthorization?.let { builder.acceptPartialAuthorization(it) }
  appFeeMoney?.let { builder.appFeeMoney(it) }
  autocomplete?.let { builder.autocomplete(it) }
  customerId?.let { builder.customerId(it) }
  delayAction?.let { builder.delayAction(it) }
  delayDuration?.let { builder.delayDuration(it) }
  locationId?.let { builder.locationId(it) }
  note?.let { builder.note(it) }
  orderId?.let { builder.orderId(it) }
  referenceId?.let { builder.referenceId(it) }
  statementDescription?.let { builder.statementDescription(it) }
  teamMemberId?.let { builder.teamMemberId(it) }
  tipMoney?.let { builder.tipMoney(it) }

  return builder.build()
}

fun ReadableMap.readPromptParameters(): PromptParameters {
  // Required fields
  val modeAsInt = getIntOrNull("mode")
  val paymentMethodsArray = getArray("additionalMethods")

  val mode = convertToPromptMode(modeAsInt)
  val additionalPaymentMethods = convertToAdditionalPaymentMethods(paymentMethodsArray)

  return PromptParameters(
    mode = mode,
    additionalPaymentMethods = additionalPaymentMethods,
  )
}


/**
 * Converts a string to a [CurrencyCode] enum.
 *
 * A missing or unrecognised currency is a caller bug, not something we can guess at: silently
 * falling back to USD would charge the card in the wrong currency. Throws
 * [IllegalArgumentException] so `startPayment` rejects with `INVALID_PAYMENT_PARAMETERS`.
 */
fun convertToCurrencyCode(value: String?): CurrencyCode {
  requireNotNull(value) { "currencyCode is required" }
  return requireNotNull(CurrencyCode.entries.firstOrNull { it.name == value.uppercase() }) {
    "Unknown currencyCode '$value'"
  }
}

fun convertToMoney(map: ReadableMap?) : Money? {
  if (map == null) return null
  return Money(
    // A Money without an amount is not "free", it is a caller bug. Reject instead of charging 0.
    amount = requireNotNull(map.getLongOrNull("amount")) { "Money amount is required" },
    currencyCode = convertToCurrencyCode(map.getString("currencyCode"))
  )
}

fun convertToDelayAction(value: Int?) = when (value) {
  0 -> DelayAction.CANCEL
  1 -> DelayAction.COMPLETE
  else -> null
}

fun convertToProcessingMode(value: Int?) = when (value) {
  0 -> ProcessingMode.ONLINE_ONLY
  1 -> ProcessingMode.OFFLINE_ONLY
  2 -> ProcessingMode.AUTO_DETECT
  // An unknown mode must NOT fall back to AUTO_DETECT: that can store a payment offline that the
  // caller never agreed to take offline. Returning null lets `readPaymentParameters` reject it.
  else -> null
}

fun convertToPromptMode(value: Int?) = when (value) {
  0 -> PromptMode.DEFAULT
  else -> PromptMode.DEFAULT
}

fun convertToAdditionalPaymentMethods(array: ReadableArray?): List<Type> {
  // If nothing provided → fallback to all methods
  if (array == null) return AdditionalPaymentMethod.allPaymentMethods

  // If explicitly empty → return empty list
  if (array.size() == 0) return emptyList()

  val result = mutableListOf<Type>()

  for (i in 0 until array.size()) {
    if (array.getType(i) != com.facebook.react.bridge.ReadableType.String) continue

    val value = array.getString(i)?.uppercase() ?: continue

    val type = when (value) {
      "KEYED" -> Type.KEYED
      "CASH" -> Type.CASH
      else -> null
    }

    type?.let { result.add(it) }
  }

  // Optional fallback if nothing valid was provided
  return if (result.isEmpty()) {
    AdditionalPaymentMethod.allPaymentMethods
  } else {
    result
  }
}

fun ReadableMap.getBooleanOrNull(key: String): Boolean? {
  return if (hasKey(key)) getBoolean(key) else null
}

/** Reads a JS number as a [Long], rejecting fractions. */
fun ReadableMap.getLongOrNull(key: String): Long? {
  if (!hasKey(key) || isNull(key)) return null
  val value = getDouble(key)
  require(value.isFinite() && value == Math.rint(value)) { "'$key' must be a whole number, got $value" }
  return value.toLong()
}

fun ReadableMap.getDoubleOrNull(key: String): Double? {
  return if (hasKey(key) && !isNull(key)) getDouble(key) else null
}

fun ReadableMap.getIntOrNull(key: String): Int? {
  return if (hasKey(key)) getInt(key) else null
}

fun Money?.toMoneyMap(): ReadableMap {
  return WritableNativeMap().apply {
    putDouble("amount", this@toMoneyMap?.amount?.toDouble() ?: 0.0)
    putString("currencyCode", this@toMoneyMap?.currencyCode?.name ?: CurrencyCode.USD.name)
  }
}
private fun SourceType.toEnumInt(): Int = when (this) {
  BANK_ACCOUNT -> 0
  CARD -> 1
  CASH -> 2
  EXTERNAL -> 3
  SQUARE_ACCOUNT -> 4
  UNKNOWN -> 5
  WALLET -> 6
  // 5 was reused for CARD_ON_FILE, so card-on-file payments surfaced in JS as UNKNOWN.
  CARD_ON_FILE -> 7
}

fun Payment.toPaymentMap(): ReadableMap {
  return WritableNativeMap().apply {
    putMap("amountMoney", amountMoney.toMoneyMap())
    putMap("appFeeMoney", appFeeMoney.toMoneyMap())
    putString("createdAt", createdAt.toIsoInstantString())
    putString("locationId", locationId)
    putString("orderId", orderId)
    putString("referenceId", referenceId)
    putInt("sourceType", sourceType.toEnumInt())
    putMap("tipMoney", tipMoney.toMoneyMap())
    putMap("totalMoney", totalMoney.toMoneyMap())
    putString("updatedAt", updatedAt.toIsoInstantString())
    putMap("cashDetails", cashDetails?.toCashDetailsMap())
    when (this@toPaymentMap) {
      is OfflinePayment -> {
        putString("paymentType", "OFFLINE")
        putString("uploadedAt", uploadedAt?.toIsoInstantString())
        putString("localId", localId)
        putString("id", id)
        putString("status", status.toOfflineStatusString())
        putMap("cardDetails", cardDetails?.toCardDetailsMap())
      }
      is OnlinePayment -> {
        putString("paymentType", "ONLINE")
        putString("id", id)
        putString("status", status.toPaymentStatusString())
        putMap("cardDetails", cardDetails?.toCardDetailsMap())
        putString("customerId", customerId)
        putString("note", note)
        putString("teamMemberId", teamMemberId)
        putString("statementDescription", statementDescription)
        putString("receiptNumber", receiptNumber)
        putString("receiptUrl", receiptUrl)
        putMap("capabilities", capabilities.toCapabilitiesMap())
        putArray("processingFee", processingFee.toProcessingFeeArray())
      }
    }
  }
}

private fun OfflineStatus.toOfflineStatusString() : String =
  when (this) {
    OfflineStatus.QUEUED -> "QUEUED"
    OfflineStatus.UPLOADED -> "UPLOADED"
    OfflineStatus.FAILED_TO_UPLOAD -> "FAILED_TO_UPLOAD"
    OfflineStatus.FAILED_TO_PROCESS -> "FAILED_TO_PROCESS"
    OfflineStatus.PROCESSED -> "PROCESSED"
  }

private fun CardPaymentDetails.toCardDetailsMap(): ReadableMap {
  return WritableNativeMap().apply {
    putMap("card", card.toCardMap())
    putString("entryMethod", entryMethod.toEntryString())
    when (this@toCardDetailsMap) {
      is CardPaymentDetails.OfflineCardPaymentDetails -> {
        putString("applicationIdentifier", applicationId)
        putString("applicationName", applicationName)
      }
      is CardPaymentDetails.OnlineCardPaymentDetails -> {
        putString("applicationIdentifier", applicationId)
        putString("applicationName", applicationName)
        putString("authorizationCode", authorizationCode)
        putString("status", status.toCardPaymentStatusString())
        putMap("appliedCardSurchargeDetails", appliedCardSurchargeDetails?.toSurchargeDetailsMap())
        putString("verificationMethod", verificationMethod?.toVerificationMethodString())
        putString("verificationResults", verificationResults?.toVerificationResultString())
      }
    }
  }
}

private fun Card.toCardMap(): ReadableMap {
  return WritableNativeMap().apply {
    putString("brand", brand.toBrandString())
    putString("cardCoBrand", cardCoBrand.toCoBrandString())
    putString("coBrand", cardCoBrand.toCoBrandString())
    putString("lastFourDigits", lastFourDigits)
    putInt("expirationMonth", expirationMonth)
    putInt("expirationYear", expirationYear)
    putString("cardholderName", cardholderName)
    putString("id", id)
    putString("bin", bin)
  }
}

private fun CardPaymentDetails.EntryMethod.toEntryString(): String =
  when(this) {
    CardPaymentDetails.EntryMethod.KEYED -> "KEYED"
    CardPaymentDetails.EntryMethod.SWIPED -> "SWIPED"
    CardPaymentDetails.EntryMethod.EMV -> "EMV"
    CardPaymentDetails.EntryMethod.CONTACTLESS -> "CONTACTLESS"
    CardPaymentDetails.EntryMethod.ON_FILE -> "ON_FILE"
  }

private fun Card.Brand.toBrandString(): String =
  when(this) {
    Card.Brand.OTHER_BRAND -> "OTHER_BRAND"
    Card.Brand.VISA -> "VISA"
    Card.Brand.MASTERCARD -> "MASTERCARD"
    Card.Brand.AMERICAN_EXPRESS -> "AMERICAN_EXPRESS"
    Card.Brand.DISCOVER -> "DISCOVER"
    Card.Brand.DISCOVER_DINERS -> "DISCOVER_DINERS"
    Card.Brand.EBT -> "EBT"
    Card.Brand.JCB -> "JCB"
    Card.Brand.CHINA_UNIONPAY -> "CHINA_UNIONPAY"
    Card.Brand.SQUARE_GIFT_CARD -> "SQUARE_GIFT_CARD"
    Card.Brand.EFTPOS -> "EFTPOS"
    Card.Brand.FELICA -> "FELICA"
    Card.Brand.INTERAC -> "INTERAC"
    Card.Brand.SQUARE_CAPITAL_CARD -> "SQUARE_CAPITAL_CARD"
  }

private fun Card.CoBrand.toCoBrandString(): String =
  when(this) {
    Card.CoBrand.AFTERPAY -> "AFTERPAY"
    Card.CoBrand.CLEARPAY -> "CLEARPAY"
    Card.CoBrand.NONE -> "NONE"
    Card.CoBrand.UNKNOWN -> "UNKNOWN"
  }

fun Date.toIsoInstantString(): String =
  SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    .apply { timeZone = TimeZone.getTimeZone("UTC") }
    .format(this)

fun AuthorizedLocation.toLocationMap(): WritableMap {
  return WritableNativeMap().apply {
    putString("id", locationId)
    putString("currencyCode", currencyCode.name)
    putString("name", name)
    putNull("mcc")
    putString("merchantId", merchantId)
    putString("businessName", businessName)
    putBoolean("cardProcessingActivated", cardProcessingActivated)
  }
}

fun <S, C> Failure<S, C>.toErrorMap(): WritableMap = WritableNativeMap().apply {
  putString("errorCode", errorCode.toString())
  putString("errorMessage", errorMessage)
  putArray("details", WritableNativeArray().apply {
    details.forEach {
      pushMap(WritableNativeMap().apply {
        putString("category", it.category)
        putString("code", it.code)
        putString("detail", it.detail)
        putString("field", it.field)
      })
    }
  })
  putString("debugCode", debugCode)
  putString("debugMessage", debugMessage)
}

fun AuthorizationState.asString(): String = when {
  isAuthorizationInProgress -> "AUTHORIZING"
  isAuthorized -> "AUTHORIZED"
  else -> "NOT_AUTHORIZED"
}

fun ReaderInfo.toReaderInfoMap(): WritableMap {
  return WritableNativeMap().apply {
    putString("id", id)
    putString("model", model.toModelString())
    putMap("status", status.toStatusMap())
    putString("serialNumber", serialNumber)
    putString("name", name)
    putString("connectionType", connectionType.toConnectionTypeString())
    putMap("batteryStatus", batteryStatus?.toBatteryStatusMap())
    putMap(
      "firmwareInfo",
      firmwareInfo.toFirmwareInfoMap()
    )
    putArray("supportedCardEntryMethods", supportedCardEntryMethods.toCardEntryMethodsArray())
    putBoolean("isForgettable", isForgettable)
    putBoolean("isBlinkable", isBlinkable)
    putArray("warnings", WritableNativeArray().apply {
      warnings.forEach {
        pushString(it.toWarningString())
      }
    })
  }
}

fun ReaderInfo.ReaderFirmwareInfo.toFirmwareInfoMap(): WritableMap  {
  return WritableNativeMap().apply {
    putString("version", version)
    putInt("updatePercentage", updateStatus.toPercent() ?: 0)
    putString("updateStatus", updateStatus.toFirmwareUpdateStatusString())
    putString("updateTime", updateStatus.toUpdateTime()?.toIsoInstantString())
    putString("failureReason", null)
  }
}

fun ReaderInfo.FirmwareUpdateStatus.toPercent() : Int? {
    return when(this) {
      is ReaderInfo.FirmwareUpdateStatus.None -> null
      is ReaderInfo.FirmwareUpdateStatus.InProgress -> this.updatePercentage
      is ReaderInfo.FirmwareUpdateStatus.Pending -> null
    }
}

fun CardEntryMethod.toEntryMethodString(): String {
  return when(this) {
    CardEntryMethod.EMV -> "EMV"
    CardEntryMethod.SWIPED -> "SWIPED"
    CardEntryMethod.CONTACTLESS -> "CONTACTLESS"
  }
}

fun ReaderInfo.BatteryStatus.toBatteryStatusMap(): WritableMap {
  return WritableNativeMap().apply {
    putBoolean("isCharging", isCharging)
    putInt("percent", percent)
  }
}

fun ReaderInfo.ReaderWarning.toWarningString(): String {
  return when(this) {
    ReaderInfo.ReaderWarning.USB_THERMAL_FAULT -> "USB_THERMAL_FAULT"
    ReaderInfo.ReaderWarning.THERMAL_FAULT_DISCONNECT_USB -> "THERMAL_FAULT_DISCONNECT_USB"
    ReaderInfo.ReaderWarning.THERMAL_FAULT_POWER_OFF -> "THERMAL_FAULT_POWER_OFF"
  }
}

fun ReaderInfo.Model.toModelString(): String {
  return when(this) {
    ReaderInfo.Model.MAGSTRIPE -> "MAGSTRIPE"
    ReaderInfo.Model.CONTACTLESS_AND_CHIP -> "CONTACTLESS_AND_CHIP"
    ReaderInfo.Model.TAP_TO_PAY -> "TAP_TO_PAY"
  }
}

fun ReaderInfo.Status.toStatusString(): String {
  return when (this) {
    is ReaderInfo.Status.Ready -> "READY"
    is ReaderInfo.Status.ConnectingToDevice -> "CONNECTING_TO_DEVICE"
    is ReaderInfo.Status.ConnectingToSquare -> "CONNECTING_TO_SQUARE"
    is ReaderInfo.Status.Faulty -> "FAULTY"
    is ReaderInfo.Status.ReaderUnavailable -> "READER_UNAVAILABLE"
  }
}

fun ReaderInfo.Status.toUnavailableReasonString(): String? {
  if (this is ReaderInfo.Status.ReaderUnavailable) {
      return when (reason) {
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.INTERNAL_ERROR -> "INTERNAL_ERROR"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.BLUETOOTH_DISABLED -> "BLUETOOTH_DISABLED"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.BLUETOOTH_FAILURE -> "BLUETOOTH_FAILURE"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.SECURE_CONNECTION_TO_SQUARE_FAILURE -> "SECURE_CONNECTION_TO_SQUARE_FAILURE"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.SECURE_CONNECTION_NETWORK_FAILURE -> "SECURE_CONNECTION_NETWORK_FAILURE"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.OFFLINE_SESSION_EXPIRED -> "OFFLINE_SESSION_EXPIRED"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.READER_UNAVAILABLE_OFFLINE -> "READER_UNAVAILABLE_OFFLINE"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.OFFLINE_MODE_DISABLED -> "OFFLINE_MODE_DISABLED"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.READER_UPDATE_FAILED -> "READER_UPDATE_FAILED"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.BLOCKING_UPDATE -> "BLOCKING_UPDATE"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.MERCHANT_SUSPENDED -> "MERCHANT_SUSPENDED"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.MERCHANT_INELIGIBLE -> "MERCHANT_INELIGIBLE"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.MERCHANT_NOT_ACTIVATED -> "MERCHANT_NOT_ACTIVATED"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.DEVICE_NOT_SUPPORTED -> "DEVICE_NOT_SUPPORTED"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.READER_FIRMWARE_UPDATE_REQUIRED -> "READER_FIRMWARE_UPDATE_REQUIRED"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.READER_NOT_SUPPORTED -> "READER_NOT_SUPPORTED"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.DEVICE_ROOTED -> "DEVICE_ROOTED"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.DEVICE_DEVELOPER_MODE -> "DEVICE_DEVELOPER_MODE"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.DISABLED -> "DISABLED"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.HOST_ID_MISMATCH -> "HOST_ID_MISMATCH"
        ReaderInfo.Status.ReaderUnavailable.ReaderUnavailableReason.MICROPHONE_PERMISSION_REQUIRED -> "MICROPHONE_PERMISSION_REQUIRED"
      }
  }
  return  null;
}

fun ReaderInfo.Status.toStatusMap(): WritableMap {
  return WritableNativeMap().apply {
    putString("readerUnavailableReason", toUnavailableReasonString())
    putString("status", toStatusString())
  }
}

fun ReaderChangedEvent.toChangedEventMap(): WritableMap {
  return WritableNativeMap().apply {
    putString("change", change.toChangeString())
    putMap("reader", reader.toReaderInfoMap())
    putString("readerSerialNumber", readerSerialNumber)
  }
}

fun ReaderChangedEvent.Change.toChangeString(): String {
  return when(this) {
    ReaderChangedEvent.Change.ADDED -> "ADDED"
    ReaderChangedEvent.Change.CHANGED_STATE -> "CHANGED_STATE"
    ReaderChangedEvent.Change.BATTERY_THRESHOLD -> "BATTERY_THRESHOLD"
    ReaderChangedEvent.Change.BATTERY_CHARGING -> "BATTERY_CHARGING"
    ReaderChangedEvent.Change.FIRMWARE_PROGRESS -> "FIRMWARE_PROGRESS"
    ReaderChangedEvent.Change.REMOVED -> "REMOVED"
    ReaderChangedEvent.Change.WARNING_RAISED -> "WARNING_RAISED"
  }
}

fun ReaderSettings.toReaderSettingsMap(): WritableMap {
  return WritableNativeMap().apply {
    putBoolean("isReducedChargingModeEnabled", isReducedChargingModeEnabled)
    putMap("preferredFirmwareUpdateTime", preferredFirmwareUpdateTime
      ?.toTimeOfDayMap()
    )
  }
}

fun TimeOfDay.toTimeOfDayMap(): WritableMap {
  return WritableNativeMap().apply {
    putInt("hour", hour)
    putInt("minute", minute)
  }
}

fun RetryConnectionResult.toRetryConnectionResultString(): String = when (this) {
  RetryConnectionResult.STARTING_RECONNECTION -> "STARTING_RECONNECTION"
  RetryConnectionResult.READER_ALREADY_CONNECTING_TO_SQUARE -> "READER_ALREADY_CONNECTING_TO_SQUARE"
  RetryConnectionResult.UNABLE_TO_RETRY -> "UNABLE_TO_RETRY"
  RetryConnectionResult.READER_NOT_FOUND -> "READER_NOT_FOUND"
}

fun SdkSettings.toSdkSettingsMap(): WritableMap {
  return WritableNativeMap().apply {
    putString("sdkVersion", sdkVersion)
    putString("sdkEnvironment", sdkEnvironment.name)
    putString("securityComplianceVersion", securityComplianceVersion)
  }
}

fun TrackingConsentState.toTrackingConsentStateString(): String {
  return when (this) {
    TrackingConsentState.PENDING -> "PENDING"
    TrackingConsentState.GRANTED -> "GRANTED"
    TrackingConsentState.DENIED -> "DENIED"
    TrackingConsentState.NOT_REQUIRED -> "NOT_REQUIRED"
  }
}

fun PaymentManager.IdempotencyKeyData.toIdempotencyKeyDataMap(): WritableMap {
  return WritableNativeMap().apply {
    putString("idempotencyKey", idempotencyKey)
    putString("paymentAttemptId", paymentAttemptId)
    putString("updatedAt", updatedAt.toIsoInstantString())
  }
}

fun Set<CardEntryMethod>.toCardEntryMethodsArray(): WritableNativeArray {
  return WritableNativeArray().apply {
    this@toCardEntryMethodsArray.forEach { pushString(it.toEntryMethodString()) }
  }
}

fun ReadableMap.toTimeOfDay(): TimeOfDay {
  val hour = getLongOrNull("hour")
  val minute = getLongOrNull("minute")
  require(hour != null && hour in 0L..23L) { "hour must be between 0 and 23" }
  require(minute != null && minute in 0L..59L) { "minute must be between 0 and 59" }
  return TimeOfDay(hour.toInt(), minute.toInt())
}

fun ReaderInfo.FirmwareUpdateStatus.toFirmwareUpdateStatusString(): String {
  return when(this) {
    is ReaderInfo.FirmwareUpdateStatus.None -> "NONE"
    is ReaderInfo.FirmwareUpdateStatus.Pending -> "PENDING"
    is ReaderInfo.FirmwareUpdateStatus.InProgress -> "IN_PROGRESS"
  }
}

fun ReaderInfo.FirmwareUpdateStatus.toUpdateTime(): Date? {
  return when(this) {
    is ReaderInfo.FirmwareUpdateStatus.Pending -> this.updateDate
    else -> null
  }
}

fun ReaderInfo.ConnectionType.toConnectionTypeString(): String {
  return when(this) {
    ReaderInfo.ConnectionType.USB -> "USB"
    ReaderInfo.ConnectionType.BLUETOOTH -> "BLUETOOTH"
    ReaderInfo.ConnectionType.AUDIO -> "AUDIO"
    ReaderInfo.ConnectionType.EMBEDDED -> "EMBEDDED"
  }
}

private fun CashPaymentDetails.toCashDetailsMap(): ReadableMap {
  return WritableNativeMap().apply {
    putMap("buyerSuppliedMoney", buyerSuppliedMoney.toMoneyMap())
    putMap("changeBackMoney", changeBackMoney.toMoneyMap())
  }
}

private fun Payment.Capabilities.toCapabilitiesMap(): ReadableMap {
  return WritableNativeMap().apply {
    putArray("allCapabilities", WritableNativeArray().apply {
      allCapabilities.forEach { pushString(it) }
    })
  }
}

private fun Payment.Status.toPaymentStatusString(): String =
  when (this) {
    Payment.Status.APPROVED -> "APPROVED"
    Payment.Status.COMPLETED -> "COMPLETED"
    Payment.Status.CANCELED -> "CANCELED"
    Payment.Status.FAILED -> "FAILED"
    Payment.Status.UNKNOWN -> "UNKNOWN"
  }

private fun CardPaymentDetails.CardSurchargeDetails.toSurchargeDetailsMap(): ReadableMap {
  return WritableNativeMap().apply {
    putMap("cardSurchargeMoney", cardSurchargeMoney.toMoneyMap())
    putMap("taxOnSurchargeMoney", taxOnSurchargeMoney?.toMoneyMap())
    putMap("totalSurchargeMoney", totalSurchargeMoney.toMoneyMap())
  }
}

private fun CardPaymentDetails.Status.toCardPaymentStatusString(): String =
  when (this) {
    CardPaymentDetails.Status.AUTHORIZED -> "AUTHORIZED"
    CardPaymentDetails.Status.CAPTURED -> "CAPTURED"
    CardPaymentDetails.Status.VOIDED -> "VOIDED"
    CardPaymentDetails.Status.FAILED -> "FAILED"
  }

private fun CardPaymentDetails.VerificationMethod.toVerificationMethodString(): String =
  when (this) {
    CardPaymentDetails.VerificationMethod.PIN -> "PIN"
    CardPaymentDetails.VerificationMethod.SIGNATURE -> "SIGNATURE"
    CardPaymentDetails.VerificationMethod.PIN_AND_SIGNATURE -> "PIN_AND_SIGNATURE"
    CardPaymentDetails.VerificationMethod.ON_DEVICE -> "ON_DEVICE"
    CardPaymentDetails.VerificationMethod.NONE -> "NONE"
  }

private fun CardPaymentDetails.VerificationResult.toVerificationResultString(): String =
  when (this) {
    CardPaymentDetails.VerificationResult.SUCCESS -> "SUCCESS"
    CardPaymentDetails.VerificationResult.FAILURE -> "FAILURE"
    CardPaymentDetails.VerificationResult.UNKNOWN -> "UNKNOWN"
  }

private fun List<PaymentProcessingFee>.toProcessingFeeArray(): WritableNativeArray {
  return WritableNativeArray().apply {
    this@toProcessingFeeArray.forEach { fee ->
      pushMap(WritableNativeMap().apply {
        putString("effectiveAt", fee.effectiveAt.toIsoInstantString())
        putString("type", fee.type.toProcessingFeeTypeString())
        putMap("amountMoney", fee.amountMoney.toMoneyMap())
      })
    }
  }
}

private fun PaymentProcessingFee.Type.toProcessingFeeTypeString(): String =
  when (this) {
    PaymentProcessingFee.Type.INITIAL -> "INITIAL"
    PaymentProcessingFee.Type.ADJUSTMENT -> "ADJUSTMENT"
  }
