package dev.trainingplus.feature.support

import android.app.Activity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TipJarViewModelTest {
    private class FakeBilling : TipBilling {
        override val connection = MutableStateFlow(TipConnection.CONNECTING)
        private val channel = Channel<TipEvent>(Channel.UNLIMITED)
        override val events: Flow<TipEvent> = channel.receiveAsFlow()
        var offersResult: OffersResult = OffersResult.Loaded(OFFERS)
        var starts = 0
        var loads = 0
        var refreshes = 0
        var closed = false
        val purchased = mutableListOf<String>()

        override fun start() {
            starts++
        }

        override suspend fun loadOffers(): OffersResult {
            loads++
            return offersResult
        }

        override fun purchase(
            activity: Activity,
            productId: String,
        ) {
            purchased += productId
        }

        override fun refreshPurchases() {
            refreshes++
        }

        override fun close() {
            closed = true
        }

        fun emit(event: TipEvent) = channel.trySend(event)
    }

    // The fake never touches the activity; it is only passed through to the checkout.
    private val activity: Activity = object : Activity() {}

    private lateinit var billing: FakeBilling

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        billing = FakeBilling()
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun readyViewModel(): TipJarViewModel {
        val viewModel = TipJarViewModel(billing)
        billing.connection.value = TipConnection.READY
        return viewModel
    }

    @Test fun connectsOnCreationAndShowsLoadingUntilReady() {
        val viewModel = TipJarViewModel(billing)
        assertEquals(1, billing.starts)
        assertTrue(viewModel.state.value.busy)
        assertFalse(viewModel.state.value.canBuy)
        assertEquals(0, billing.loads)
    }

    @Test fun loadsLivePricesOnceConnected() {
        val viewModel = readyViewModel()
        val state = viewModel.state.value
        assertEquals(OFFERS, state.offers)
        assertFalse(state.busy)
        assertTrue(state.canBuy)
        assertEquals("$1.99 \u00b7 Buy me a coffee", state.offers.first().buttonLabel(spanish = false))
        assertEquals("1,99\u00a0\u20ac \u00b7 Inv\u00edtame un caf\u00e9", EURO_COFFEE.buttonLabel(spanish = true))
    }

    @Test fun successfulTipDisablesButtonsDuringCheckoutThenThanks() {
        val viewModel = readyViewModel()
        viewModel.buy(activity, "tip_meal")
        assertEquals(listOf("tip_meal"), billing.purchased)
        assertEquals("tip_meal", viewModel.state.value.purchasing)
        assertFalse(viewModel.state.value.canBuy)

        viewModel.buy(activity, "tip_coffee") // ignored while a checkout is open
        assertEquals(listOf("tip_meal"), billing.purchased)

        billing.emit(TipEvent.Thanks("tip_meal"))
        assertEquals("tip_meal", viewModel.state.value.thanks)
        assertNull(viewModel.state.value.purchasing)
        viewModel.dismissThanks()
        assertNull(viewModel.state.value.thanks)
    }

    @Test fun sameTierCanBeTippedAgainAfterConsumption() {
        val viewModel = readyViewModel()
        repeat(2) {
            viewModel.buy(activity, "tip_coffee")
            billing.emit(TipEvent.Thanks("tip_coffee"))
            viewModel.dismissThanks()
        }
        assertEquals(listOf("tip_coffee", "tip_coffee"), billing.purchased)
        assertTrue(viewModel.state.value.canBuy)
    }

    @Test fun cancellationAndFailureReEnableButtonsWithANotice() {
        val viewModel = readyViewModel()
        viewModel.buy(activity, "tip_coffee")
        billing.emit(TipEvent.Cancelled)
        assertEquals(TipEvent.Cancelled, viewModel.state.value.notice)
        assertTrue(viewModel.state.value.canBuy)
        viewModel.noticeShown()
        assertNull(viewModel.state.value.notice)

        viewModel.buy(activity, "tip_coffee")
        billing.emit(TipEvent.Failed(TipFailure.PAYMENT_DECLINED))
        assertEquals(TipEvent.Failed(TipFailure.PAYMENT_DECLINED), viewModel.state.value.notice)
        assertNull(viewModel.state.value.thanks)
        assertTrue(viewModel.state.value.canBuy)
    }

    @Test fun pendingPaymentIsShownUntilItCompletes() {
        val viewModel = readyViewModel()
        viewModel.buy(activity, "tip_generous")
        billing.emit(TipEvent.Pending("tip_generous"))
        assertTrue(viewModel.state.value.pending)
        assertTrue(viewModel.state.value.canBuy)

        viewModel.onResume()
        assertEquals(1, billing.refreshes)
        billing.emit(TipEvent.Thanks("tip_generous"))
        assertFalse(viewModel.state.value.pending)
        assertEquals("tip_generous", viewModel.state.value.thanks)
    }

    @Test fun unavailableBillingCanBeRetried() {
        val viewModel = TipJarViewModel(billing)
        billing.connection.value = TipConnection.UNAVAILABLE
        assertFalse(viewModel.state.value.canBuy)
        viewModel.retry()
        assertEquals(2, billing.starts)
    }

    @Test fun priceQueryFailureShowsErrorAndRetryReloads() {
        billing.offersResult = OffersResult.Failed(TipFailure.NETWORK)
        val viewModel = readyViewModel()
        assertEquals(TipFailure.NETWORK, viewModel.state.value.offersError)
        assertFalse(viewModel.state.value.canBuy)

        billing.offersResult = OffersResult.Loaded(OFFERS)
        viewModel.retry()
        assertNull(viewModel.state.value.offersError)
        assertEquals(OFFERS, viewModel.state.value.offers)
        assertEquals(2, billing.loads)
    }

    @Test fun reconnectingDoesNotReloadPricesAlreadyShown() {
        val viewModel = readyViewModel()
        billing.connection.value = TipConnection.CONNECTING
        billing.connection.value = TipConnection.READY
        assertEquals(1, billing.loads)
        assertEquals(OFFERS, viewModel.state.value.offers)
    }

    @Test fun responseCodesMapToFriendlyFailures() {
        assertEquals(TipFailure.BILLING_UNAVAILABLE, tipFailureFor(BillingResponseCode.BILLING_UNAVAILABLE))
        assertEquals(TipFailure.NETWORK, tipFailureFor(BillingResponseCode.NETWORK_ERROR))
        assertEquals(TipFailure.NETWORK, tipFailureFor(BillingResponseCode.SERVICE_UNAVAILABLE))
        assertEquals(TipFailure.PRODUCT_UNAVAILABLE, tipFailureFor(BillingResponseCode.ITEM_UNAVAILABLE))
        assertEquals(
            TipFailure.PAYMENT_DECLINED,
            tipFailureFor(
                BillingResponseCode.ERROR,
                BillingClient.OnPurchasesUpdatedSubResponseCode.PAYMENT_DECLINED_DUE_TO_INSUFFICIENT_FUNDS,
            ),
        )
        assertEquals(TipFailure.GENERIC, tipFailureFor(BillingResponseCode.ITEM_NOT_OWNED))
        assertTrue(isTransient(BillingResponseCode.SERVICE_DISCONNECTED))
        assertFalse(isTransient(BillingResponseCode.USER_CANCELED))
        assertFalse(isTransient(BillingResponseCode.BILLING_UNAVAILABLE))
    }

    @Test fun everyFailureAndNoticeHasTextInBothLanguages() {
        TipFailure.entries.forEach { failure ->
            assertTrue(failureText(failure, spanish = false).isNotBlank())
            assertTrue(failureText(failure, spanish = true) != failureText(failure, spanish = false))
        }
        assertTrue(noticeText(TipEvent.Cancelled, spanish = true).contains("cancelada"))
    }

    @Test fun productIdsAreUniqueCurrencyNeutralAndUnknownIdsFallBackToPlayName() {
        assertEquals(TipTier.productIds.size, TipTier.productIds.toSet().size)
        TipTier.productIds.forEach { assertFalse(it.contains(Regex("usd|eur|\\d"))) }
        val unknown = TipOffer("tip_unknown", "$9.99", 9_990_000, "USD", "Mystery tip")
        assertEquals("$9.99 \u00b7 Mystery tip", unknown.buttonLabel(spanish = false))
    }

    @Test fun buyingBeforePricesLoadIsIgnored() {
        val viewModel = TipJarViewModel(billing)
        viewModel.buy(activity, "tip_coffee")
        assertTrue(billing.purchased.isEmpty())
        assertNull(viewModel.state.value.purchasing)
    }

    @Test fun closingTheScreenEndsTheBillingConnection() {
        val store = ViewModelStore()
        ViewModelProvider.create(store, viewModelFactory { initializer { TipJarViewModel(billing) } })[TipJarViewModel::class]
        assertFalse(billing.closed)
        store.clear()
        assertTrue(billing.closed)
    }

    private companion object {
        val OFFERS =
            listOf(
                TipOffer("tip_coffee", "$1.99", 1_990_000, "USD", "Coffee"),
                TipOffer("tip_meal", "$4.99", 4_990_000, "USD", "Meal"),
                TipOffer("tip_generous", "$14.99", 14_990_000, "USD", "Generous"),
            )
        val EURO_COFFEE = TipOffer("tip_coffee", "1,99\u00a0\u20ac", 1_990_000, "EUR", "Caf\u00e9")
    }
}
