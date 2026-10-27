package dev.trainingplus.feature.support

/**
 * Tip tiers sold as consumable one-time products in Google Play.
 *
 * Product ids are currency-neutral on purpose: an id can never be renamed or reused once created in Play Console,
 * and each tier is priced per country there (for example 1.99 USD / 1.99 EUR, 4.99, 14.99). The app never hardcodes
 * a price; it always shows the localized price Google Play returns.
 */
enum class TipTier(
    val productId: String,
    val emoji: String,
    private val en: String,
    private val es: String,
) {
    COFFEE("tip_coffee", "\u2615", "Buy me a coffee", "Inv\u00edtame un caf\u00e9"),
    MEAL("tip_meal", "\uD83C\uDF5D", "Buy me a meal", "Inv\u00edtame a comer"),
    GENEROUS("tip_generous", "\uD83C\uDFC6", "Generous tip", "Propina generosa"),
    ;

    fun label(spanish: Boolean): String = if (spanish) es else en

    companion object {
        val productIds: List<String> = entries.map { it.productId }

        fun fromProductId(productId: String): TipTier? = entries.firstOrNull { it.productId == productId }
    }
}

/** A tier as currently offered by Google Play, with the price already localized for the user's country. */
data class TipOffer(
    val productId: String,
    val formattedPrice: String,
    val priceMicros: Long,
    val currencyCode: String,
    val playName: String,
) {
    val tier: TipTier? get() = TipTier.fromProductId(productId)
}

/** Shown on the tier button, e.g. "$1.99 · Buy me a coffee" or "1,99 € · Invítame un café". */
fun TipOffer.buttonLabel(spanish: Boolean): String = "$formattedPrice \u00b7 ${tier?.label(spanish) ?: playName}"

enum class TipConnection { CONNECTING, READY, UNAVAILABLE }

/** Why a tip could not be completed; mapped to friendly, localized text by the screen. */
enum class TipFailure {
    /** Play Store missing, signed out, blocked (e.g. kids mode) or billing not supported on this device. */
    BILLING_UNAVAILABLE,

    /** No connection to Google Play right now; the user can retry. */
    NETWORK,

    /** The card or payment method was declined, including insufficient funds. */
    PAYMENT_DECLINED,

    /** The products are not set up / not available in this country yet. */
    PRODUCT_UNAVAILABLE,

    /** The tip was paid but could not be finished yet; it is finished automatically later. Don't ask to pay again. */
    NOT_FINISHED,

    /** Anything else. */
    GENERIC,
}

sealed interface TipEvent {
    /** The tip was paid and consumed, so the same tier can be bought again. */
    data class Thanks(
        val productId: String,
    ) : TipEvent

    /** Payment awaits completion (e.g. cash at a store). It is consumed automatically once Google Play confirms it. */
    data class Pending(
        val productId: String,
    ) : TipEvent

    data object Cancelled : TipEvent

    data class Failed(
        val reason: TipFailure,
    ) : TipEvent
}
