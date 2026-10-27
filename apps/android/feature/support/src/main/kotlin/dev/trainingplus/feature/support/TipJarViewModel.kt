package dev.trainingplus.feature.support

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TipJarUiState(
    val connection: TipConnection = TipConnection.CONNECTING,
    val loadingOffers: Boolean = false,
    val offers: List<TipOffer> = emptyList(),
    val offersError: TipFailure? = null,
    /** Product id whose checkout is open; all tier buttons are disabled meanwhile. */
    val purchasing: String? = null,
    /** A tip is waiting for payment confirmation (e.g. cash at a store). */
    val pending: Boolean = false,
    /** Product id to thank the user for; drives the "Thank you!" dialog. */
    val thanks: String? = null,
    /** One-shot message for the snackbar: cancelled, pending or failed. */
    val notice: TipEvent? = null,
) {
    val busy: Boolean get() = connection == TipConnection.CONNECTING || loadingOffers
    val canBuy: Boolean get() = connection == TipConnection.READY && !loadingOffers && purchasing == null && offers.isNotEmpty()
}

class TipJarViewModel(
    private val billing: TipBilling,
) : ViewModel() {
    private val mutableState = MutableStateFlow(TipJarUiState())
    val state: StateFlow<TipJarUiState> = mutableState.asStateFlow()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            billing.connection.collect { connection ->
                mutableState.update { it.copy(connection = connection) }
                if (connection == TipConnection.READY && mutableState.value.offers.isEmpty()) loadOffers()
            }
        }
        viewModelScope.launch { billing.events.collect(::onEvent) }
        billing.start()
    }

    /** Retry after the connection or the price query failed. */
    fun retry() {
        mutableState.update { it.copy(offersError = null) }
        if (state.value.connection == TipConnection.READY) loadOffers() else billing.start()
    }

    /** Called when the screen resumes: finishes pending tips that completed while the user was away. */
    fun onResume() = billing.refreshPurchases()

    fun buy(
        activity: Activity,
        productId: String,
    ) {
        if (!state.value.canBuy) return
        mutableState.update { it.copy(purchasing = productId, notice = null) }
        billing.purchase(activity, productId)
    }

    fun dismissThanks() = mutableState.update { it.copy(thanks = null) }

    fun noticeShown() = mutableState.update { it.copy(notice = null) }

    private fun loadOffers() {
        if (loadJob?.isActive == true) return
        loadJob =
            viewModelScope.launch {
                mutableState.update { it.copy(loadingOffers = true, offersError = null) }
                when (val result = billing.loadOffers()) {
                    is OffersResult.Loaded -> mutableState.update { it.copy(loadingOffers = false, offers = result.offers) }
                    is OffersResult.Failed -> mutableState.update { it.copy(loadingOffers = false, offersError = result.reason) }
                }
            }
    }

    private fun onEvent(event: TipEvent) =
        mutableState.update {
            when (event) {
                is TipEvent.Thanks -> it.copy(purchasing = null, pending = false, thanks = event.productId)
                is TipEvent.Pending -> it.copy(purchasing = null, pending = true, notice = event)
                TipEvent.Cancelled, is TipEvent.Failed -> it.copy(purchasing = null, notice = event)
            }
        }

    override fun onCleared() = billing.close()

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return viewModelFactory { initializer { TipJarViewModel(BillingManager(appContext)) } }
        }
    }
}
