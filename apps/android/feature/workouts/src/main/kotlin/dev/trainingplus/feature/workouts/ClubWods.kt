package dev.trainingplus.feature.workouts

// Online feature — disabled unless FeatureFlags.ONLINE_ENABLED. See docs/online-feature.md.

import dev.trainingplus.core.model.ClubLogoSnapshot
import dev.trainingplus.core.model.ClubProvenance
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.util.UUID

data class ClubWod(
    val id: String,
    val clubId: String,
    val date: String,
    val title: String,
    val notes: String,
    val version: String,
    val workout: LibraryWorkout,
) {
    fun forLogging(
        club: PublicClub,
        logo: ClubLogoSnapshot?,
    ): LibraryWorkout {
        require(club.id == clubId)
        require(!club.hasLogo || logo != null) { "Download the authorized club logo before logging." }
        val provenance =
            ClubProvenance(
                club.id, club.name, id, date, club.version, version, workout.id,
                if (club.hasLogo) "/clubs/${club.id}/logo" else null, logo.takeIf { club.hasLogo },
            )
        return workout.copy(
            id = "club-$clubId-$id-$version",
            clubProvenance = provenance,
        )
    }
}

data class ClubWodPage(val items: List<ClubWod>, val nextCursor: String?)

data class TodayClubWods(val club: PublicClub?, val date: String?, val items: List<ClubWod>)

object ClubWodCodec {
    private fun items(body: kotlinx.serialization.json.JsonObject): List<ClubWod> =
        body.getValue("items").jsonArray.mapNotNull { element ->
            val value = element.jsonObject
            if (value.getValue("status").jsonPrimitive.content != "PUBLISHED") return@mapNotNull null

            fun text(key: String) = value.getValue(key).jsonPrimitive.also { require(it.isString) }.content
            val workout = LibraryJson.decodeFromString<LibraryWorkout>(value.getValue("workout").toString())
            require(workout.clubProvenance == null) { "Unexpected remote attribution" }
            require(workout.name.isNotBlank() && workout.blocks.isNotEmpty())
            ClubWod(
                text("id").also { UUID.fromString(it) },
                text("clubId").also { UUID.fromString(it) },
                text("date").also { LocalDate.parse(it) },
                text("title").also { require(it.length in 1..120) },
                text("notes").also { require(it.length <= 4000) },
                text("version").also { require(it.length in 1..100) },
                workout,
            )
        }.also { require(it.map(ClubWod::id).distinct().size == it.size) }

    fun page(
        body: String,
        clubId: String,
        from: String,
        to: String,
    ): ClubWodPage {
        val value = Json.parseToJsonElement(body).jsonObject
        val items = items(value)
        require(items.all { it.clubId == clubId && it.date in from..to })
        val cursor =
            value.getValue("nextCursor").let {
                if (it == JsonNull) null else it.jsonPrimitive.content.also { token -> UUID.fromString(token) }
            }
        return ClubWodPage(items, cursor)
    }

    fun today(body: String): TodayClubWods {
        val value = Json.parseToJsonElement(body).jsonObject
        val club = value.getValue("club").let { if (it == JsonNull) null else PublicClubCodec.club(it.jsonObject, false) }
        val date = value.getValue("date").let { if (it == JsonNull) null else it.jsonPrimitive.content.also(LocalDate::parse) }
        val items = items(value)
        require(items.all { it.clubId == club?.id && it.date == date })
        require((club == null) == (date == null))
        return TodayClubWods(club, date, items)
    }

    fun path(
        clubId: String,
        from: String,
        to: String,
        cursor: String? = null,
    ): String {
        UUID.fromString(clubId)
        val start = LocalDate.parse(from)
        val end = LocalDate.parse(to)
        require(!end.isBefore(start) && java.time.temporal.ChronoUnit.DAYS.between(start, end) <= 31)
        cursor?.let { UUID.fromString(it) }
        return "/clubs/$clubId/wods?from=$from&to=$to&limit=100" + if (cursor == null) "" else "&cursor=$cursor"
    }
}
