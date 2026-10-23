package dev.trainingplus

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import dev.trainingplus.core.designsystem.OpenTrainingTheme
import dev.trainingplus.feature.workouts.ClubFailure
import dev.trainingplus.feature.workouts.ClubMembershipCodec
import dev.trainingplus.feature.workouts.ClubMembershipSnapshot
import dev.trainingplus.feature.workouts.MembershipFailure
import dev.trainingplus.feature.workouts.MembershipLoad
import dev.trainingplus.feature.workouts.ClubsContent
import dev.trainingplus.feature.workouts.ClubsState
import dev.trainingplus.feature.workouts.PublicClub
import dev.trainingplus.feature.workouts.PublicClubLoad
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Deterministic UI states; production never substitutes fixtures for network responses. */
class PublicClubsUiTest {
    @get:Rule val compose = createComposeRule()
    private val club = PublicClub(
        "c1c40526-b908-4f09-ac5e-682df787c812", "Public club UI fixture", "Madrid", "ES",
        "Public description", "CLUB", "Europe/Madrid",
    )

    @Test fun publicDirectorySearchAndDetailCallbacks() {
        var submitted = ""
        var selected = ""
        compose.setContent {
            OpenTrainingTheme(darkTheme = false) {
                ClubsContent(
                    ClubsState(items = listOf(club), loaded = true), false, {},
                    { submitted = it }, {}, { selected = it }, {},
                )
            }
        }
        compose.onNodeWithTag("clubs-directory").assertIsDisplayed()
        compose.onNodeWithTag("clubs-search").performScrollTo().performTextReplacement("Madrid")
        compose.onNodeWithTag("clubs-search-submit").performClick()
        compose.runOnIdle { assertEquals("Madrid", submitted) }
        compose.onNodeWithTag("club-${club.id}").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(club.id, selected) }
        compose.onNodeWithTag("clubs-empty").assertDoesNotExist()
    }

    @Test fun unavailableIsNeverPresentedAsAnEmptyDirectory() {
        compose.setContent {
            OpenTrainingTheme(darkTheme = false) {
                ClubsContent(ClubsState(loaded = true, failure = ClubFailure.UNAVAILABLE), false, {}, {}, {}, {}, {})
            }
        }
        compose.onNodeWithTag("clubs-error").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("clubs-empty").assertDoesNotExist()
        compose.onNodeWithTag("clubs-retry").performScrollTo().assertIsDisplayed()
    }

    @Test fun spanishDetailShowsPublicDataAndHonestIdentityGate() {
        compose.setContent {
            OpenTrainingTheme(darkTheme = false) {
                ClubsContent(
                    ClubsState(selectedId = club.id, detail = PublicClubLoad(club)), true, {}, {}, {}, {}, {},
                )
            }
        }
        compose.onNodeWithTag("club-detail-name").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Public club UI fixture").assertIsDisplayed()
        compose.onNodeWithTag("clubs-sign-in-required").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Inicia sesión en tu cuenta en línea").assertIsDisplayed()
    }

    @Test fun offlinePublicCacheIsExplicitlyLabelledAlongsideFailure() {
        compose.setContent {
            OpenTrainingTheme(darkTheme = false) {
                ClubsContent(
                    ClubsState(items = listOf(club), loaded = true, failure = ClubFailure.UNAVAILABLE, cachedAt = 100L),
                    false, {}, {}, {}, {}, {},
                )
            }
        }
        compose.onNodeWithTag("clubs-error").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("clubs-cached").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("club-${club.id}").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("clubs-empty").assertDoesNotExist()
    }

    private val userId = "a1c40526-b908-4f09-ac5e-682df787c812"

    private fun snapshot(status: String?, favourite: Boolean = false, retryAt: String? = null) = ClubMembershipSnapshot(
        ClubMembershipCodec.profile(
            """{"id":"$userId","username":"athlete.one","displayName":"A","role":"MEMBER","mustChangePassword":false,
            "favouriteClubId":${if (favourite) "\"${club.id}\"" else "null"},"enabled":true,"version":"AAAAAAAAC1E="}""",
        ),
        ClubMembershipCodec.memberships(
            """{"items":[${status?.let {
                """{"id":"b1c40526-b908-4f09-ac5e-682df787c812","clubId":"${club.id}","userId":"$userId","username":"athlete.one",
                "status":"$it","message":null,"createdAt":"2026-01-01T00:00:00Z","decidedAt":null,
                "retryAt":${retryAt?.let { r -> "\"$r\"" } ?: "null"},"version":"AAAAAAAAB1E="}"""
            } ?: ""}],"nextCursor":null}""",
        ),
    )

    private fun detail(load: MembershipLoad, join: (String, String) -> Unit = { _, _ -> }, favourite: (String?) -> Unit = {}) {
        compose.setContent {
            OpenTrainingTheme(darkTheme = false) {
                ClubsContent(
                    ClubsState(selectedId = club.id, detail = PublicClubLoad(club), membership = load), false, {}, {}, {}, {}, {},
                    onlineUsername = "athlete.one", requestJoin = join, setFavourite = favourite,
                )
            }
        }
    }

    @Test fun signedInNonMemberCanRequestToJoinButFeedStaysLocked() {
        var request: Pair<String, String>? = null
        detail(MembershipLoad(snapshot(null)), join = { handle, message -> request = handle to message })
        compose.onNodeWithTag("club-feed-locked").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Published club WODs").assertDoesNotExist()
        compose.onNodeWithTag("club-join-message").performScrollTo().performTextReplacement("Hello coach")
        compose.onNodeWithTag("club-request-join").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("athlete.one" to "Hello coach", request) }
    }

    @Test fun pendingAndCooldownStatesAreExplicitWithoutJoinOrFeed() {
        detail(MembershipLoad(snapshot("PENDING")))
        compose.onNodeWithTag("club-membership-pending").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("club-membership-refresh").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("club-request-join").assertDoesNotExist()
        compose.onNodeWithTag("club-favourite").assertDoesNotExist()
        compose.onNodeWithTag("club-feed-locked").performScrollTo().assertIsDisplayed()
    }

    @Test fun cooldownShowsRetryDateAndBlocksRequests() {
        detail(MembershipLoad(snapshot("REJECTED", retryAt = "2999-01-01T00:00:00Z")))
        compose.onNodeWithTag("club-membership-cooldown").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("club-request-join").assertDoesNotExist()
        compose.onNodeWithTag("club-feed-locked").performScrollTo().assertIsDisplayed()
    }

    @Test fun approvedMemberSeesFeedAndCanSetFavourite() {
        var chosen: String? = "unset"
        detail(MembershipLoad(snapshot("APPROVED")), favourite = { chosen = it })
        compose.onNodeWithTag("club-membership-approved").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("club-feed-locked").assertDoesNotExist()
        compose.onNodeWithText("Published club WODs").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("club-favourite").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(club.id, chosen) }
    }

    @Test fun membershipLoadFailureIsExplicitAndRetryable() {
        detail(MembershipLoad(failure = MembershipFailure.UNAVAILABLE))
        compose.onNodeWithTag("club-membership-error").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("club-membership-retry").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("club-feed-locked").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("club-request-join").assertDoesNotExist()
    }
}