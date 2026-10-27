package dev.trainingplus.feature.workouts

// Online feature — disabled unless FeatureFlags.ONLINE_ENABLED. See docs/online-feature.md.

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.model.ClubLogoSnapshot
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.feature.share.ClubLogoImages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

data class ClubLogoLoad(
    val snapshot: ClubLogoSnapshot? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

data class WodFeed(
    val items: List<ClubWod> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val nextCursor: String? = null,
    val error: String? = null,
    val from: String = LocalDate.now().minusDays(7).toString(),
    val to: String = LocalDate.now().plusDays(7).toString(),
)

data class MembershipLoad(
    val snapshot: ClubMembershipSnapshot? = null,
    val loading: Boolean = false,
    val failure: MembershipFailure? = null,
    val requesting: Boolean = false,
    val requestFailure: MembershipFailure? = null,
    val retryAfterSeconds: Long? = null,
    val savingFavourite: Boolean = false,
    val favouriteFailure: MembershipFailure? = null,
)

data class ClubsState(
    val query: String = "",
    val items: List<PublicClub> = emptyList(),
    val nextCursor: String? = null,
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val failure: ClubFailure? = null,
    val cachedAt: Long? = null,
    val selectedId: String? = null,
    val detail: PublicClubLoad<PublicClub>? = null,
    val detailLoading: Boolean = false,
    val logos: Map<String, ClubLogoLoad> = emptyMap(),
    val today: TodayClubWods? = null,
    val todayLoading: Boolean = false,
    val todayError: String? = null,
    val wods: WodFeed = WodFeed(),
    val actionError: String? = null,
    val membership: MembershipLoad = MembershipLoad(),
) {
    fun access(clubId: String): ClubAccess = ClubMembershipCodec.access(clubId, membership.snapshot)
}

class ClubsViewModel(application: Application) : AndroidViewModel(application) {
    private val client = OnlineAccounts.client(application)
    private val config = OnlineApiConfig.configured()
    private val statusPreferences = application.getSharedPreferences("club-status-v1", android.content.Context.MODE_PRIVATE)
    private val statusPersistence =
        ClubStatusPersistence(
            config,
            { statusPreferences.getBoolean(it, false) },
            { key, visible -> statusPreferences.edit().putBoolean(key, visible).commit() },
        )
    private val mutableStatus = MutableStateFlow(statusPersistence.initial())
    val status = mutableStatus.asStateFlow()
    private var statusJob: Job? = null
    private val logoSlots = Semaphore(3)
    private val logoJobs = mutableMapOf<String, Job>()
    private var todayJob: Job? = null
    private var wodJob: Job? = null
    private var membershipJob: Job? = null
    private var favouriteJob: Job? = null
    private val memberships = ClubMembershipApi(client)
    private val repository =
        PublicClubRepository(
            PublicClubTransport(client),
            object : PublicClubCache {
                override fun read(key: String): PublicClubCacheEntry? = null

                override fun write(
                    key: String,
                    entry: PublicClubCacheEntry,
                ) = Unit

                override fun remove(key: String) = Unit
            },
        )
    private val mutableState = MutableStateFlow(ClubsState())
    val state = mutableState.asStateFlow()
    private var listJob: Job? = null
    private var detailJob: Job? = null
    private val connectivity = application.getSystemService(ConnectivityManager::class.java)

    private fun connected(): Boolean =
        connectivity.getNetworkCapabilities(connectivity.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

    private val connectionObserver =
        object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities,
            ) {
                viewModelScope.launch {
                    if (connected()) refreshStatus() else markDisconnected()
                }
            }

            override fun onLost(network: Network) {
                viewModelScope.launch { if (!connected()) markDisconnected() }
            }
        }

    init {
        if (config.enabled) connectivity.registerDefaultNetworkCallback(connectionObserver)
    }

    private fun markDisconnected() {
        statusJob?.cancel()
        mutableStatus.value = status.value.copy(live = false, checking = false)
    }

    fun refreshStatus() {
        if (!config.enabled || statusJob?.isActive == true) return
        if (!connected()) {
            markDisconnected()
            return
        }
        mutableStatus.value = status.value.copy(checking = true)
        statusJob =
            viewModelScope.launch {
                val response =
                    withContext(Dispatchers.IO) {
                        try {
                            client.status()
                        } catch (_: java.io.IOException) {
                            AccountHttpResponse(503)
                        }
                    }
                mutableStatus.value = statusPersistence.received(status.value, response)
            }
    }

    override fun onCleared() {
        if (config.enabled) connectivity.unregisterNetworkCallback(connectionObserver)
        super.onCleared()
    }

    fun sessionChanged() {
        listJob?.cancel()
        detailJob?.cancel()
        todayJob?.cancel()
        wodJob?.cancel()
        membershipJob?.cancel()
        favouriteJob?.cancel()
        logoJobs.values.forEach(Job::cancel)
        logoJobs.clear()
        mutableState.value = ClubsState()
    }

    fun start() {
        if (!state.value.loading) search(state.value.query)
        today()
        if (state.value.selectedId == null) refreshMembership()
    }

    private suspend fun fetchMemberships(): ClubMembershipSnapshot? {
        mutableState.value = state.value.copy(membership = state.value.membership.copy(loading = true, failure = null))
        return try {
            val snapshot = withContext(Dispatchers.IO) { memberships.load() }
            mutableState.value = state.value.copy(membership = state.value.membership.copy(snapshot = snapshot, loading = false))
            snapshot
        } catch (error: MembershipException) {
            // A failed reload never keeps a stale approval that could unlock the feed.
            wodJob?.cancel()
            mutableState.value =
                state.value.copy(
                    membership = state.value.membership.copy(snapshot = null, loading = false, failure = error.failure),
                    wods = WodFeed(),
                )
            null
        }
    }

    /** Reloads server membership state; the WOD feed is only requested once access is confirmed. */
    fun refreshMembership() {
        membershipJob?.cancel()
        membershipJob =
            viewModelScope.launch {
                if (fetchMemberships() != null) openFeedIfAllowed()
            }
    }

    private fun openFeedIfAllowed() {
        val club = state.value.detail?.value ?: return
        if (!state.value.access(club.id).canViewFeed) {
            wodJob?.cancel()
            mutableState.value = state.value.copy(wods = WodFeed())
            return
        }
        if (state.value.wods.loaded || state.value.wods.loading) return
        val date = LocalDate.now(ZoneId.of(club.timeZone))
        loadWods(date.minusDays(7).toString(), date.plusDays(7).toString())
    }

    fun requestJoin(
        handle: String,
        message: String,
    ) {
        val club = state.value.detail?.value ?: return
        val current = state.value.membership
        if (current.requesting || !state.value.access(club.id).canRequest) return
        mutableState.value =
            state.value.copy(
                membership = current.copy(requesting = true, requestFailure = null, retryAfterSeconds = null),
            )
        membershipJob?.cancel()
        membershipJob =
            viewModelScope.launch {
                try {
                    val created = withContext(Dispatchers.IO) { memberships.requestJoin(club.id, handle, message) }
                    val membership = state.value.membership
                    mutableState.value =
                        state.value.copy(
                            membership =
                                membership.copy(
                                    requesting = false,
                                    snapshot =
                                        membership.snapshot?.let {
                                            it.copy(
                                                memberships =
                                                    it.memberships.filter {
                                                            item ->
                                                        item.id != created.id
                                                    } + created,
                                            )
                                        },
                                ),
                        )
                    if (fetchMemberships() != null) openFeedIfAllowed()
                } catch (error: MembershipException) {
                    mutableState.value =
                        state.value.copy(
                            membership =
                                state.value.membership.copy(
                                    requesting = false, requestFailure = error.failure, retryAfterSeconds = error.retryAfterSeconds,
                                ),
                        )
                    if (error.failure == MembershipFailure.COOLDOWN_ACTIVE || error.failure == MembershipFailure.HANDLE_TAKEN) {
                        if (fetchMemberships() != null) openFeedIfAllowed()
                    }
                }
            }
    }

    /** Sets (or clears with null) the favourite club, sending the /me row version as If-Match. */
    fun setFavourite(clubId: String?) {
        val current = state.value.membership
        val snapshot = current.snapshot ?: return
        if (current.savingFavourite || (clubId != null && !state.value.access(clubId).canFavourite)) return
        mutableState.value = state.value.copy(membership = current.copy(savingFavourite = true, favouriteFailure = null))
        favouriteJob =
            viewModelScope.launch {
                try {
                    val profile = withContext(Dispatchers.IO) { memberships.setFavourite(clubId, snapshot.profile) }
                    val membership = state.value.membership
                    mutableState.value =
                        state.value.copy(
                            membership = membership.copy(savingFavourite = false, snapshot = membership.snapshot?.copy(profile = profile)),
                        )
                    today()
                } catch (error: MembershipException) {
                    mutableState.value =
                        state.value.copy(
                            membership = state.value.membership.copy(savingFavourite = false, favouriteFailure = error.failure),
                        )
                    if (error.failure == MembershipFailure.VERSION_CONFLICT || error.failure == MembershipFailure.FORBIDDEN) {
                        if (fetchMemberships() != null) openFeedIfAllowed()
                    }
                }
            }
    }

    fun search(query: String) {
        listJob?.cancel()
        mutableState.value =
            state.value.copy(
                query = query.take(100).trim(), items = emptyList(), nextCursor = null,
                loaded = false, loading = true, failure = null, cachedAt = null,
            )
        fetchPage(null)
    }

    fun more() {
        val current = state.value
        if (current.loading || current.cachedAt != null || current.nextCursor == null) return
        mutableState.value = current.copy(loading = true, failure = null)
        fetchPage(current.nextCursor)
    }

    private fun fetchPage(cursor: String?) {
        val query = state.value.query
        listJob =
            viewModelScope.launch {
                val result = withContext(Dispatchers.IO) { repository.directory(query, cursor) }
                val previous = state.value
                mutableState.value =
                    previous.copy(
                        items =
                            if (cursor == null) {
                                result.value?.items.orEmpty()
                            } else {
                                (previous.items + result.value?.items.orEmpty()).distinctBy { it.id }
                            },
                        nextCursor = result.value?.nextCursor ?: if (result.failure != null) previous.nextCursor else null,
                        loaded = true, loading = false, failure = result.failure,
                        cachedAt = result.cachedAt ?: previous.cachedAt,
                    )
                result.value?.items?.forEach(::loadLogo)
            }
    }

    fun select(id: String) {
        detailJob?.cancel()
        wodJob?.cancel()
        mutableState.value = state.value.copy(selectedId = id, detail = null, detailLoading = true, wods = WodFeed(), actionError = null)
        detailJob =
            viewModelScope.launch {
                val result = withContext(Dispatchers.IO) { repository.detail(id) }
                mutableState.value = state.value.copy(detail = result, detailLoading = false)
                result.value?.let {
                    loadLogo(it)
                    membershipJob?.cancel()
                    if (fetchMemberships() != null) openFeedIfAllowed()
                }
            }
    }

    fun closeDetail() {
        detailJob?.cancel()
        wodJob?.cancel()
        mutableState.value = state.value.copy(selectedId = null, detail = null, detailLoading = false)
    }

    fun loadLogo(club: PublicClub) {
        if (!club.hasLogo) return
        val key = logoKey(club)
        if (logoJobs[key]?.isActive == true || state.value.logos[key]?.snapshot != null) return
        mutableState.value = state.value.copy(logos = state.value.logos + (key to ClubLogoLoad(loading = true)))
        logoJobs[key] =
            viewModelScope.launch {
                val result =
                    try {
                        logoSlots.withPermit {
                            withContext(Dispatchers.IO) {
                                val response = client.logo(club.id)
                                check(response.status == 200) { failureMessage(response.status) }
                                check(response.version == club.version) {
                                    "Club logo changed. Refresh the club information before retrying."
                                }
                                ClubLogoLoad(ClubLogoImages.snapshot(response.bytes, response.contentType))
                            }
                        }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        ClubLogoLoad(error = error.message ?: "Club logo unavailable")
                    }
                mutableState.value = state.value.copy(logos = state.value.logos + (key to result))
            }
    }

    fun today() {
        todayJob?.cancel()
        mutableState.value = state.value.copy(today = null, todayLoading = true, todayError = null)
        todayJob =
            viewModelScope.launch {
                try {
                    val result =
                        withContext(Dispatchers.IO) {
                            val response = client.request("GET", "/me/wods/today")
                            check(response.status == 200) { failureMessage(response.status) }
                            ClubWodCodec.today(response.body)
                        }
                    mutableState.value = state.value.copy(today = result, todayLoading = false)
                    result.club?.let(::loadLogo)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    mutableState.value = state.value.copy(todayLoading = false, todayError = error.message ?: "Today's WODs unavailable")
                }
            }
    }

    fun loadWods(
        from: String,
        to: String,
        more: Boolean = false,
    ) {
        val club = state.value.detail?.value ?: return
        if (!state.value.access(club.id).canViewFeed) return
        val cursor = if (more) state.value.wods.nextCursor ?: return else null
        wodJob?.cancel()
        mutableState.value =
            state.value.copy(
                wods = if (more) state.value.wods.copy(loading = true, error = null) else WodFeed(loading = true, from = from, to = to),
            )
        wodJob =
            viewModelScope.launch {
                try {
                    val result =
                        withContext(Dispatchers.IO) {
                            val response = client.request("GET", ClubWodCodec.path(club.id, from, to, cursor))
                            check(response.status == 200) { failureMessage(response.status) }
                            ClubWodCodec.page(response.body, club.id, from, to)
                        }
                    mutableState.value =
                        state.value.copy(
                            wods =
                                state.value.wods.copy(
                                    items = if (more) (state.value.wods.items + result.items).distinctBy(ClubWod::id) else result.items,
                                    loading = false, loaded = true, nextCursor = result.nextCursor,
                                ),
                        )
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    mutableState.value =
                        state.value.copy(
                            wods =
                                state.value.wods.copy(
                                    loading = false, error = error.message ?: "Club WODs unavailable",
                                ),
                        )
                }
            }
    }

    fun log(
        wod: ClubWod,
        club: PublicClub,
        open: (LibraryWorkout) -> Unit,
    ) {
        try {
            val workout = wod.forLogging(club, state.value.logos[logoKey(club)]?.snapshot)
            open(workout)
            mutableState.value = state.value.copy(actionError = null)
        } catch (error: Exception) {
            mutableState.value = state.value.copy(actionError = error.message ?: "Cannot log this WOD")
        }
    }

    companion object {
        fun logoKey(club: PublicClub) = "${club.id}:${club.version}"

        private fun failureMessage(status: Int): String =
            when (status) {
                401 -> "Sign in to your online account, then retry."
                403 -> "Approved club membership is required. Contact your club, then retry."
                404 -> "This club, WOD or logo is no longer available."
                429 -> "Too many requests. Please wait and retry."
                else -> "Online service unavailable ($status). Check your connection and retry."
            }
    }
}
