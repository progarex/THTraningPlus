package dev.trainingplus

import android.os.Bundle
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.feature.share.ClubLogoImages
import dev.trainingplus.feature.workouts.AccountFailure
import dev.trainingplus.feature.workouts.ClubStatusState
import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.feature.workouts.OnlineAccountState
import dev.trainingplus.feature.workouts.OnlineAccountViewModel
import dev.trainingplus.feature.workouts.OnlineAccounts
import dev.trainingplus.feature.workouts.PasswordAccountClient
import dev.trainingplus.feature.workouts.PasswordAccountTransport
import dev.trainingplus.feature.workouts.PublicClub
import dev.trainingplus.feature.workouts.PublicClubCodec
import dev.trainingplus.feature.workouts.PublicClubTransport
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import java.util.UUID

/**
 * Explicit opt-in only (`-e liveOnline true`): runs against the build-configured API and creates one
 * unprivileged account that is deleted in cleanup. Optional `-e liveClubName <exact listed name>` selects
 * the club; otherwise the first listed club is used. Optional `-e liveJoinRequest true` submits a real
 * join request, which is removed with the temporary account. No seed club names are assumed.
 */
class LiveOnlineIntegrationTest {
    private val arguments = InstrumentationRegistry.getArguments()

    @get:Rule(order = 0)
    val liveGuard = object : ExternalResource() {
        override fun before() {
            assumeTrue("Live acceptance requires explicit liveOnline=true", arguments.getString("liveOnline") == "true")
        assumeTrue("Online features are disabled in this build", dev.trainingplus.core.featureflags.FeatureFlags.ONLINE_ENABLED)
            // AGP reinstalls the instrumented app per run; seed a minimal local profile only when none exists.
            val database = JournalDatabase.open(InstrumentationRegistry.getInstrumentation().targetContext)
            try {
                if (database.settings().read() == null) {
                    database.settings().write(AppSettingsRow(payload = """{"unit":"kg","theme":"dark","locale":"en"}"""))
                }
                if (database.training().profile() == null) {
                    database.training().saveProfile(LocalProfileRow(payload = """{"name":"Live QA athlete"}"""))
                }
            } finally {
                database.close()
            }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun present(tag: String) = compose.onAllNodes(hasTestTag(tag))
        .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

    private fun waitFor(tag: String) = compose.waitUntil(45_000) { present(tag) }

    private fun accountModel() = ViewModelProvider(compose.activity)[OnlineAccountViewModel::class.java]

    private fun accountState(): OnlineAccountState {
        var state = OnlineAccountState()
        compose.runOnIdle { state = accountModel().state.value }
        return state
    }

    private fun waitAccount(username: String?) {
        compose.waitUntil(45_000) { accountState().let { !it.busy && it.username == username } }
    }

    private fun scrollList(list: String, tag: String) {
        compose.onNodeWithTag(list).performScrollToNode(hasTestTag(tag))
    }

    /**
     * Invoke native accessibility actions without putting secret input in action descriptions,
     * assertion parameters, semantics dumps or failure causes. The production submit clears it.
     */
    private fun submitCredentials(username: String, password: CharArray, registration: Boolean) {
        compose.onNodeWithTag("account-username").performScrollTo().performTextReplacement(username)
        if (registration) {
            compose.onNodeWithTag("account-display-name").performScrollTo()
                .performTextReplacement("Development integration account")
        }
        val setText = compose.onNodeWithTag("account-password").performScrollTo().fetchSemanticsNode()
            .config[SemanticsActions.SetText].action ?: error("Password field unavailable")
        try {
            compose.runOnIdle { check(setText(AnnotatedString(String(password)))) }
            compose.waitForIdle()
            val buttons = compose.onAllNodes(hasTestTag("account-submit"))
                .fetchSemanticsNodes(atLeastOneRootRequired = false)
            check(buttons.size == 1)
            val submit = buttons.single().config[SemanticsActions.OnClick].action
            compose.runOnIdle { check(submit?.invoke() == true) }
        } finally {
            compose.runOnIdle { setText(AnnotatedString("")) }
        }
    }

    private fun selectClub(client: PasswordAccountClient): PublicClub {
        val requested = arguments.getString("liveClubName")?.trim()?.takeIf { it.isNotEmpty() }
        val response = PublicClubTransport(client).get(PublicClubCodec.directoryPath(requested.orEmpty()))
        check(response.status == 200)
        val items = PublicClubCodec.page(response.body).items
        return if (requested == null) {
            items.firstOrNull() ?: error("No listed clubs")
        } else {
            items.firstOrNull { it.name == requested } ?: error("Requested club is not listed")
        }
    }

    @Test
    fun liveStatusAuthenticatedClubsLogosMembershipAndAccountLifecycle() {
        var stage = "local profile prerequisite"
        val entropy = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val password = Base64.getUrlEncoder().withoutPadding().encodeToString(entropy).toCharArray()
        entropy.fill(0)
        val wrongPassword = CharArray(password.size) { index ->
            if (index == 0) (if (password[index] == 'a') 'b' else 'a') else password[index]
        }
        val suffixBytes = ByteArray(3).also { SecureRandom().nextBytes(it) }
        val suffix = suffixBytes.joinToString("") { "%02x".format(it) }
        val username = "integration-native-$suffix"
        val handle = "it-$suffix"
        suffixBytes.fill(0)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = JournalDatabase.open(context)
        val nativeClient = OnlineAccounts.client(context)
        var createdId: String? = null
        var deleted = false
        try {
            val originalProfile = database.training().profile()
            check(originalProfile != null) { "Local profile prerequisite missing" }

            stage = "build-authorized status without a user session"
            val status = PasswordAccountClient(PasswordAccountTransport()).status()
            check(ClubStatusState(configured = true).received(status).let { it.visible && !it.failure })

            stage = "status-gated Clubs navigation"
            check(accountState().username == null) { "Start acceptance with the online account signed out" }
            waitFor("nav-clubs")
            compose.onNodeWithTag("nav-clubs").performClick()
            waitFor("clubs-sign-in")
            check(!present("clubs-empty") && !present("club-detail"))

            stage = "native registration"
            compose.onNodeWithTag("clubs-sign-in").performScrollTo().performClick()
            waitFor("online-account")
            compose.onNodeWithTag("account-mode").performScrollTo().performClick()
            submitCredentials("  ${username.uppercase(Locale.ROOT)}  ", password, registration = true)
            waitAccount(username)
            val userId = requireNotNull(accountState().userId)
            check(UUID.fromString(userId).toString().equals(userId, true))
            createdId = userId
            // Only the validated cleanup UUID is emitted, never credentials, bearer or response data.
            InstrumentationRegistry.getInstrumentation().sendStatus(
                0, Bundle().apply { putString("createdUserId", userId) },
            )

            stage = "current-user profile is an enabled member"
            val me = nativeClient.request("GET", "/me")
            check(me.status == 200)
            Json.parseToJsonElement(me.body).jsonObject.let {
                check(it.getValue("id").jsonPrimitive.content == userId)
                check(it.getValue("role").jsonPrimitive.content == "MEMBER")
                check(it.getValue("enabled").jsonPrimitive.boolean)
                check(it.getValue("displayName").jsonPrimitive.content == "Development integration account")
            }

            stage = "authenticated discovery"
            val club = selectClub(nativeClient)
            compose.onNodeWithTag("account-back").performScrollTo().performClick()
            waitFor("clubs-directory")
            compose.waitUntil(45_000) {
                present("clubs-error") || (!present("clubs-loading") &&
                    runCatching { scrollList("clubs-directory", "club-${club.id}") }.isSuccess)
            }
            check(!present("clubs-error") && !present("clubs-cached") && !present("clubs-sign-in"))
            arguments.getString("liveClubName")?.trim()?.takeIf { it.isNotEmpty() }?.let { name ->
                compose.onNodeWithTag("clubs-search").performScrollTo().performTextReplacement(name)
                compose.onNodeWithTag("clubs-search-submit").performScrollTo().performClick()
                compose.waitUntil(45_000) { !present("clubs-loading") }
                check(!present("clubs-error"))
            }
            scrollList("clubs-directory", "club-${club.id}")
            compose.onNodeWithTag("club-${club.id}").performClick()
            waitFor("club-detail-name")
            compose.waitUntil(45_000) { !present("club-detail-loading") }
            check(!present("clubs-error") && !present("clubs-cached"))
            check(compose.onAllNodes(hasText(club.name), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())

            stage = "authenticated logo"
            if (club.hasLogo) {
                val logo = nativeClient.logo(club.id)
                check(logo.status == 200)
                ClubLogoImages.snapshot(logo.bytes, logo.contentType)
                compose.waitUntil(45_000) {
                    compose.onAllNodes(hasContentDescription(club.name), useUnmergedTree = true)
                        .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
            }
            check(compose.onAllNodes(hasText("Club logo unavailable", substring = true))
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty())

            stage = "membership onboarding"
            scrollList("club-detail", "club-membership")
            compose.waitUntil(45_000) { !present("club-membership-loading") }
            check(!present("club-membership-error"))
            check(present("club-membership-none") && present("club-request-join"))
            scrollList("club-detail", "club-feed-locked")
            if (arguments.getString("liveJoinRequest") == "true") {
                scrollList("club-detail", "club-join-handle")
                compose.onNodeWithTag("club-join-handle").performTextReplacement(handle)
                scrollList("club-detail", "club-request-join")
                compose.onNodeWithTag("club-request-join").performClick()
                compose.waitUntil(45_000) { present("club-membership-pending") || present("club-join-error") }
                check(present("club-membership-pending") && present("club-feed-locked"))
            }

            stage = "native logout and wrong-password failure"
            compose.onNodeWithTag("club-detail").performScrollToNode(hasTestTag("clubs-back"))
            compose.onNodeWithTag("clubs-back").performClick()
            compose.onNodeWithTag("nav-settings").performClick()
            compose.onNodeWithTag("settings-online-account").performScrollTo().performClick()
            waitFor("online-account")
            compose.onNodeWithTag("account-logout").performScrollTo().performClick()
            waitAccount(null)
            if (present("account-display-name")) compose.onNodeWithTag("account-mode").performScrollTo().performClick()
            submitCredentials(username, wrongPassword, registration = false)
            compose.waitUntil(45_000) { accountState().let { !it.busy && it.failure != null } }
            check(accountState().username == null && accountState().failure == AccountFailure.INVALID_CREDENTIALS)

            stage = "same-account login and account deletion"
            submitCredentials(username, password, registration = false)
            waitAccount(username)
            check(accountState().userId == userId)
            compose.runOnIdle { accountModel().deleteAccount() }
            waitAccount(null)
            check(accountState().failure == null)
            deleted = true
            check(PasswordAccountClient(PasswordAccountTransport()).authenticate(username, password.copyOf()).failure ==
                AccountFailure.INVALID_CREDENTIALS)
            check(database.training().profile() == originalProfile)
        } catch (error: Throwable) {
            // Never attach the original failure or its message: UI/network exceptions may include secret input.
            // Only the stage, exception type and closed failure enums are reported.
            val account = try { accountState() } catch (_: Throwable) { null }
            val diagnostics = buildString {
                append("stage=").append(stage)
                append("; error=").append(error.javaClass.simpleName)
                append("; accountFailure=").append(account?.failure?.name ?: "none")
                append("; accountBusy=").append(account?.busy)
                append("; signedIn=").append(account?.username != null)
                append("; retryAfter=").append(account?.retryAfterSeconds ?: "none")
                append("; visibleTags=").append(DIAGNOSTIC_TAGS.filter { tag -> try { present(tag) } catch (_: Throwable) { false } })
            }
            InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply { putString("liveDiagnostics", diagnostics) })
            throw AssertionError("Live online acceptance failed: $diagnostics")
        } finally {
            try {
                if (createdId != null && !deleted) {
                    val cleanup = PasswordAccountClient(PasswordAccountTransport())
                    if (cleanup.authenticate(username, password.copyOf()).failure == null) cleanup.deleteAccount()
                }
            } catch (_: Throwable) { /* Cleanup is best-effort; createdUserId was reported for manual removal. */ }
            password.fill('\u0000')
            wrongPassword.fill('\u0000')
            try {
                compose.runOnIdle { if (!accountModel().state.value.busy && accountModel().state.value.username != null) accountModel().logout() }
            } catch (_: Throwable) { /* Best-effort in-memory session cleanup without diagnostics. */ }
            database.close()
        }
    }

    private companion object {
        val DIAGNOSTIC_TAGS = listOf(
            "online-account", "account-error", "account-loading", "account-signed-in", "account-display-name",
            "account-submit", "nav-clubs", "clubs-sign-in", "clubs-directory", "clubs-error", "clubs-cached",
            "clubs-status-error", "club-detail", "club-membership-error", "club-membership-none", "club-membership-pending",
            "club-join-error", "club-feed-locked",
        )
    }
}
