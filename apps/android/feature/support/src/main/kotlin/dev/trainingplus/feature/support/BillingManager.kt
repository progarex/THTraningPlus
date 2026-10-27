package dev.trainingplus.feature.support

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Billing operations the Tip Jar needs. [BillingManager] is the Google Play implementation; tests use a fake. */
interface TipBilling {
    val connection: StateFlow<TipConnection>

    /** One-shot outcomes (thanks, pending, cancelled, failed). Collected by a single owner. */
    val events: Flow<TipEvent>

    /** Connects to Google Play, or retries after [TipConnection.UNAVAILABLE]. Safe to call repeatedly. */
    fun start()

    suspend fun loadOffers(): OffersResult

    /** Opens the Google Play checkout. Every outcome is reported through [events]. */
    fun purchase(
        activity: Activity,
        productId: String,
    )

    /** Finishes tips paid outside the checkout callback: pending payments that completed, or interrupted consumption. */
    fun refreshPurchases()

    fun close()
}

sealed interface OffersResult {
    data class Loaded(
        val offers: List<TipOffer>,
    ) : OffersResult

    data class Failed(
        val reason: TipFailure,
    ) : OffersResult
}

/**
 * Google Play Billing for consumable tips.
 *
 * - Tips are consumed with [BillingClient.consumeAsync] (never acknowledged), so the same tier can be bought again.
 * - Nothing is unlocked by a tip, so there is no entitlement to protect and no backend verification; the worst a
 *   forged purchase could do is show a thank-you dialog.
 * - Google Play refunds purchases that are not consumed within 3 days. Pending or interrupted tips are therefore
 *   finished on every [refreshPurchases] and, if needed, at app start via [TipJarStartup].
 * - All callbacks are funnelled onto the main thread through [scope], so the mutable state below is single-threaded.
 */
class BillingManager(
    context: Context,
    private val productIds: List<String> = TipTier.productIds,
) : TipBilling,
    PurchasesUpdatedListener {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val pendingStore = PendingTipStore(appContext)
    private val eventChannel = Channel<TipEvent>(Channel.BUFFERED)
    private val connectionState = MutableStateFlow(TipConnection.CONNECTING)
    private val productCache = mutableMapOf<String, ProductDetails>()

    // Tokens being consumed or already consumed, so a purchase reported twice is never thanked twice.
    private val consumedTokens = mutableSetOf<String>()
    private val announcedPending = mutableSetOf<String>()
    private var connecting = false
    private var reconnectAttempts = 0
    private var reconnectJob: Job? = null
    private var closed = false

    override val connection: StateFlow<TipConnection> = connectionState.asStateFlow()
    override val events: Flow<TipEvent> = eventChannel.receiveAsFlow()

    private val client: BillingClient =
        BillingClient
            .newBuilder(appContext)
            .setListener(this)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            // Re-establishes the service automatically if a call is made while disconnected.
            .enableAutoServiceReconnection()
            .build()

    override fun start() {
        reconnectAttempts = 0
        reconnectJob?.cancel()
        connect()
    }

    private fun connect() {
        if (closed || connecting) return
        if (client.isReady) {
            connectionState.value = TipConnection.READY
            return
        }
        connecting = true
        connectionState.value = TipConnection.CONNECTING
        client.startConnection(
            object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    scope.launch { onSetupFinished(result) }
                }

                override fun onBillingServiceDisconnected() {
                    scope.launch {
                        connecting = false
                        if (!closed) {
                            connectionState.value = TipConnection.CONNECTING
                            scheduleReconnect()
                        }
                    }
                }
            },
        )
    }

    private fun onSetupFinished(result: BillingResult) {
        connecting = false
        if (closed) return
        when (result.responseCode) {
            BillingResponseCode.OK -> {
                reconnectAttempts = 0
                connectionState.value = TipConnection.READY
                refreshPurchases()
            }
            // Permanent for this session: Play Store missing, blocked, or billing unsupported. The user can retry.
            BillingResponseCode.BILLING_UNAVAILABLE,
            BillingResponseCode.FEATURE_NOT_SUPPORTED,
            BillingResponseCode.DEVELOPER_ERROR,
            -> connectionState.value = TipConnection.UNAVAILABLE
            else -> scheduleReconnect()
        }
    }

    /** Exponential backoff (1 s, 2 s, 4 s); after that the screen shows a manual retry. */
    private fun scheduleReconnect() {
        if (closed || reconnectJob?.isActive == true) return
        if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
            connectionState.value = TipConnection.UNAVAILABLE
            return
        }
        val wait = RETRY_BASE_MS shl reconnectAttempts
        reconnectAttempts++
        reconnectJob =
            scope.launch {
                delay(wait)
                connect()
            }
    }

    override suspend fun loadOffers(): OffersResult {
        val params =
            QueryProductDetailsParams
                .newBuilder()
                .setProductList(
                    productIds.map {
                        QueryProductDetailsParams.Product
                            .newBuilder()
                            .setProductId(it)
                            .setProductType(BillingClient.ProductType.INAPP)
                            .build()
                    },
                ).build()
        repeat(QUERY_ATTEMPTS) { attempt ->
            val (result, details) = queryProductDetails(params)
            if (result.responseCode == BillingResponseCode.OK) {
                details.forEach { productCache[it.productId] = it }
                val offers = details.mapNotNull { it.toOffer() }.sortedBy { it.priceMicros }
                return if (offers.isEmpty()) OffersResult.Failed(TipFailure.PRODUCT_UNAVAILABLE) else OffersResult.Loaded(offers)
            }
            if (!isTransient(result.responseCode) || attempt == QUERY_ATTEMPTS - 1) {
                return OffersResult.Failed(tipFailureFor(result.responseCode))
            }
            delay(RETRY_BASE_MS shl attempt)
        }
        return OffersResult.Failed(TipFailure.GENERIC)
    }

    override fun purchase(
        activity: Activity,
        productId: String,
    ) {
        val details = productCache[productId]
        if (details == null) {
            send(TipEvent.Failed(TipFailure.PRODUCT_UNAVAILABLE))
            return
        }
        val productParams =
            BillingFlowParams.ProductDetailsParams
                .newBuilder()
                .setProductDetails(details)
                .apply { details.purchaseOffer()?.offerToken?.let(::setOfferToken) }
                .build()
        val flowParams = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(productParams)).build()
        val result = client.launchBillingFlow(activity, flowParams)
        when (result.responseCode) {
            BillingResponseCode.OK -> Unit // The outcome arrives in onPurchasesUpdated.
            BillingResponseCode.USER_CANCELED -> send(TipEvent.Cancelled)
            // An earlier tip of this tier was paid but not consumed yet: finishing it frees the tier again.
            BillingResponseCode.ITEM_ALREADY_OWNED -> refreshPurchases()
            else -> send(TipEvent.Failed(tipFailureFor(result.responseCode, result.onPurchasesUpdatedSubResponseCode)))
        }
    }

    override fun onPurchasesUpdated(
        result: BillingResult,
        purchases: MutableList<Purchase>?,
    ) {
        val received = purchases.orEmpty().toList()
        scope.launch {
            when (result.responseCode) {
                BillingResponseCode.OK ->
                    if (received.isEmpty()) {
                        send(TipEvent.Failed(TipFailure.GENERIC))
                    } else {
                        received.forEach { handle(it) }
                    }
                BillingResponseCode.USER_CANCELED -> send(TipEvent.Cancelled)
                BillingResponseCode.ITEM_ALREADY_OWNED -> refreshPurchases()
                else -> send(TipEvent.Failed(tipFailureFor(result.responseCode, result.onPurchasesUpdatedSubResponseCode)))
            }
        }
    }

    override fun refreshPurchases() {
        if (closed || !client.isReady) return
        scope.launch { settlePurchases() }
    }

    /** Consumes every paid tip still owned. Returns true when nothing is left to finish later. */
    private suspend fun settlePurchases(): Boolean {
        val (result, purchases) = queryPurchases()
        if (result.responseCode != BillingResponseCode.OK) return false
        var settled = true
        purchases.forEach { if (!handle(it)) settled = false }
        if (settled) pendingStore.clear()
        return settled
    }

    /** Returns false while the purchase still needs work later (pending payment or failed consumption). */
    private suspend fun handle(purchase: Purchase): Boolean {
        val productId = purchase.products.firstOrNull { it in productIds } ?: return true
        return when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> consume(purchase.purchaseToken, productId)
            Purchase.PurchaseState.PENDING -> {
                pendingStore.mark()
                if (announcedPending.add(purchase.purchaseToken)) send(TipEvent.Pending(productId))
                false
            }
            else -> true
        }
    }

    private suspend fun consume(
        token: String,
        productId: String,
    ): Boolean {
        if (!consumedTokens.add(token)) return true
        repeat(CONSUME_ATTEMPTS) { attempt ->
            val result = consumePurchase(token)
            when {
                result.responseCode == BillingResponseCode.OK -> {
                    send(TipEvent.Thanks(productId))
                    return true
                }
                // Already consumed (e.g. by the start-up reconciler): nothing left to do.
                result.responseCode == BillingResponseCode.ITEM_NOT_OWNED -> return true
                !isTransient(result.responseCode) || attempt == CONSUME_ATTEMPTS - 1 -> {
                    consumedTokens.remove(token)
                    pendingStore.mark()
                    send(TipEvent.Failed(TipFailure.NOT_FINISHED))
                    return false
                }
            }
            delay(RETRY_BASE_MS shl attempt)
        }
        return false
    }

    /** Used at app start: connects, finishes outstanding tips, then disconnects. */
    internal fun reconcileAndClose() {
        start()
        scope.launch {
            withTimeoutOrNull(RECONCILE_TIMEOUT_MS) {
                if (connection.first { it != TipConnection.CONNECTING } == TipConnection.READY) settlePurchases()
            }
            close()
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        reconnectJob?.cancel()
        client.endConnection()
        eventChannel.close()
        scope.cancel()
    }

    private fun send(event: TipEvent) {
        eventChannel.trySend(event)
    }

    private suspend fun queryProductDetails(params: QueryProductDetailsParams): Pair<BillingResult, List<ProductDetails>> =
        suspendCancellableCoroutine { continuation ->
            client.queryProductDetailsAsync(params) { result, details ->
                if (continuation.isActive) continuation.resume(result to details.productDetailsList)
            }
        }

    private suspend fun queryPurchases(): Pair<BillingResult, List<Purchase>> =
        suspendCancellableCoroutine { continuation ->
            val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
            client.queryPurchasesAsync(params) { result, purchases ->
                if (continuation.isActive) continuation.resume(result to purchases)
            }
        }

    private suspend fun consumePurchase(token: String): BillingResult =
        suspendCancellableCoroutine { continuation ->
            client.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(token).build()) { result, _ ->
                if (continuation.isActive) continuation.resume(result)
            }
        }

    private companion object {
        const val MAX_RECONNECT_ATTEMPTS = 3
        const val QUERY_ATTEMPTS = 3
        const val CONSUME_ATTEMPTS = 3
        const val RETRY_BASE_MS = 1_000L
        const val RECONCILE_TIMEOUT_MS = 30_000L
    }
}

private fun ProductDetails.purchaseOffer(): ProductDetails.OneTimePurchaseOfferDetails? =
    oneTimePurchaseOfferDetailsList?.firstOrNull() ?: oneTimePurchaseOfferDetails

private fun ProductDetails.toOffer(): TipOffer? =
    purchaseOffer()?.let { offer ->
        TipOffer(
            productId = productId,
            formattedPrice = offer.formattedPrice,
            priceMicros = offer.priceAmountMicros,
            currencyCode = offer.priceCurrencyCode,
            playName = name,
        )
    }

/** Errors worth retrying automatically: the service or network may be back a moment later. */
internal fun isTransient(responseCode: Int): Boolean =
    responseCode == BillingResponseCode.SERVICE_DISCONNECTED ||
        responseCode == BillingResponseCode.SERVICE_UNAVAILABLE ||
        responseCode == BillingResponseCode.NETWORK_ERROR ||
        responseCode == BillingResponseCode.ERROR

internal fun tipFailureFor(
    responseCode: Int,
    subResponseCode: Int = BillingClient.OnPurchasesUpdatedSubResponseCode.NO_APPLICABLE_SUB_RESPONSE_CODE,
): TipFailure =
    when {
        subResponseCode == BillingClient.OnPurchasesUpdatedSubResponseCode.PAYMENT_DECLINED_DUE_TO_INSUFFICIENT_FUNDS ->
            TipFailure.PAYMENT_DECLINED
        responseCode == BillingResponseCode.BILLING_UNAVAILABLE ||
            responseCode == BillingResponseCode.FEATURE_NOT_SUPPORTED -> TipFailure.BILLING_UNAVAILABLE
        responseCode == BillingResponseCode.ITEM_UNAVAILABLE ||
            responseCode == BillingResponseCode.DEVELOPER_ERROR -> TipFailure.PRODUCT_UNAVAILABLE
        isTransient(responseCode) -> TipFailure.NETWORK
        else -> TipFailure.GENERIC
    }

/** Remembers that a tip may still need finishing, so start-up only talks to Google Play when there is work to do. */
internal class PendingTipStore(
    context: Context,
) {
    private val preferences = context.getSharedPreferences("tip_jar", Context.MODE_PRIVATE)

    val needsReconcile: Boolean get() = preferences.getBoolean(KEY, false)

    fun mark() = preferences.edit().putBoolean(KEY, true).apply()

    fun clear() = preferences.edit().remove(KEY).apply()

    private companion object {
        const val KEY = "needs_reconcile"
    }
}

object TipJarStartup {
    /**
     * Finishes tips that were paid while the app was closed (a pending cash payment that completed, or a purchase
     * whose consumption was interrupted). Does nothing, and never contacts Google Play, unless such a tip may exist.
     */
    fun reconcileIfNeeded(context: Context) {
        if (!PendingTipStore(context.applicationContext).needsReconcile) return
        BillingManager(context).reconcileAndClose()
    }
}
