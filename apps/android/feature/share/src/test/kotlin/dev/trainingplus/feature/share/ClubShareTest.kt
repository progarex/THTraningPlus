package dev.trainingplus.feature.share

import dev.trainingplus.core.model.ClubProvenance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClubShareTest {
    @Test fun clubRenderingContractRetainsImmutableSourceAndLocalCardsStayUnbranded() {
        val provenance =
            ClubProvenance(
                "c1c40526-b908-4f09-ac5e-682df787c812",
                "Original Club",
                "c1c40526-b908-4f09-ac5e-682df787c813",
                "2026-10-23",
                "club-v1",
                "wod-v1",
                "fran",
            )
        val local = ShareCardData("Fran", "2026-10-23", "4:25")
        assertNull(local.clubProvenance)
        val club = local.copy(clubProvenance = provenance)
        assertEquals(provenance, club.copy(score = "4:24").clubProvenance)
        assertEquals("Original Club", club.clubProvenance?.clubName)
        assertEquals("OC", clubInitials(" Original   Club "))
        assertEquals("A", clubInitials("Athletes"))
    }

    private fun webp(vararg chunks: Pair<String, ByteArray>): ByteArray {
        val output = java.io.ByteArrayOutputStream()

        fun uint(value: Int) {
            repeat(4) { output.write(value ushr (it * 8) and 255) }
        }
        output.write("RIFF".toByteArray())
        uint(4 + chunks.sumOf { 8 + it.second.size + (it.second.size and 1) })
        output.write("WEBP".toByteArray())
        chunks.forEach { (type, data) ->
            output.write(type.toByteArray())
            uint(data.size)
            output.write(data)
            if (data.size and 1 == 1) output.write(0)
        }
        return output.toByteArray()
    }

    @Test fun logoContainerValidationIsBoundedAndRejectsSpoofedAnimatedOrTruncatedDownloads() {
        val single = webp("VP8 " to byteArrayOf(1, 2))
        ClubLogoImages.validateContainer(single, "image/webp")
        // "ANIM" in opaque image bytes is not itself an animation chunk.
        ClubLogoImages.validateContainer(webp("VP8 " to "ANIM".toByteArray()), "image/webp")
        val rejected =
            listOf(
                byteArrayOf(),
                ByteArray(102401),
                single.copyOf(single.size - 1),
                single.copyOf().apply { this[4] = 127 },
                webp("ANIM" to byteArrayOf(1, 2), "VP8 " to byteArrayOf(1, 2)),
                webp("VP8X" to ByteArray(10).apply { this[0] = 2 }, "VP8 " to byteArrayOf(1, 2)),
                webp("VP8 " to byteArrayOf(1, 2), "VP8L" to byteArrayOf(1, 2)),
            )
        rejected.forEach { assertTrue(runCatching { ClubLogoImages.validateContainer(it, "image/webp") }.isFailure) }
        assertTrue(runCatching { ClubLogoImages.validateContainer(single, "image/svg+xml") }.isFailure)
        assertTrue(runCatching { ClubLogoImages.validateContainer(single, "image/jpeg") }.isFailure)
    }
}
