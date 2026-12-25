package com.example

import com.example.data.model.Product
import com.example.data.model.ProductVideo
import com.example.data.remote.CLOUDINARY_THUMB_TRANSFORM
import com.example.data.remote.CLOUDINARY_WEBM_TRANSFORM
import com.example.data.remote.CloudinaryUploadResponse
import com.example.data.remote.CloudinaryUploadOutcome
import com.example.data.remote.CloudinaryVideoUploader
import com.example.util.ProductVideoProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.File

class ProductVideoTest {

    @Test
    fun headerValidationDetectsBothWebmAndMp4() {
        val validWebmHeader = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x01, 0x00, 0x00, 0x00) +
            "webm".toByteArray(Charsets.ISO_8859_1)
        val mp4Header = byteArrayOf(0x00, 0x00, 0x00, 0x18) + "ftypmp42".toByteArray(Charsets.ISO_8859_1)
        val isomHeader = byteArrayOf(0x00, 0x00, 0x00, 0x20) + "ftypisom\u0000\u0000\u0002\u0000isom".toByteArray(Charsets.ISO_8859_1)
        val fakeHeader = "not a video at all".toByteArray(Charsets.ISO_8859_1)

        assertTrue(ProductVideoProcessor.hasValidEbmlHeader(validWebmHeader))
        assertTrue(ProductVideoProcessor.containsWebmDocType(validWebmHeader))
        assertFalse(ProductVideoProcessor.hasValidEbmlHeader(mp4Header))
        assertTrue(ProductVideoProcessor.hasValidMp4Header(mp4Header))
        assertTrue(ProductVideoProcessor.hasValidMp4Header(isomHeader))
        assertFalse(ProductVideoProcessor.hasValidMp4Header(fakeHeader))
        assertFalse(ProductVideoProcessor.hasValidEbmlHeader(byteArrayOf(0x1A, 0x45)))

        assertEquals("webm", ProductVideoProcessor.resolveVideoExtension(validWebmHeader, "video/webm", "clip.webm"))
        assertEquals("mp4", ProductVideoProcessor.resolveVideoExtension(mp4Header, "video/mp4", "camera.mp4"))
        assertEquals("mp4", ProductVideoProcessor.resolveVideoExtension(isomHeader, null, "video.bin"))
        assertNull(ProductVideoProcessor.resolveVideoExtension(fakeHeader, "video/mp4", "broken.mp4"))
    }

    @Test
    fun formatHintsMatchExpectedMimeOrExtension() {
        assertTrue(ProductVideoProcessor.isWebmFormatHint("video/webm", "clip.bin"))
        assertTrue(ProductVideoProcessor.isWebmFormatHint(null, "DEMO.WEBM"))
        assertFalse(ProductVideoProcessor.isWebmFormatHint("video/mp4", "demo.mp4"))

        assertTrue(ProductVideoProcessor.isMp4FormatHint("video/mp4", "clip.bin"))
        assertTrue(ProductVideoProcessor.isMp4FormatHint(null, "DEMO.MP4"))
        assertFalse(ProductVideoProcessor.isMp4FormatHint("image/jpeg", "photo.jpg"))
    }

    @Test
    fun cloudinaryBuildsOptimizedSilent720pWebmUrlAndAvoidsDuplicatingTransform() {
        val rawMp4Url = "https://res.cloudinary.com/ccakyi0e/video/upload/v1711112233/kobalt_clip.mp4"
        val expected = "https://res.cloudinary.com/ccakyi0e/video/upload/$CLOUDINARY_WEBM_TRANSFORM/v1711112233/kobalt_clip.webm"

        assertEquals(expected, CloudinaryVideoUploader.buildOptimizedWebmUrl(rawMp4Url))
        assertEquals(expected, CloudinaryVideoUploader.buildOptimizedWebmUrl(expected))
        assertEquals(
            "https://res.cloudinary.com/ccakyi0e/video/upload/$CLOUDINARY_WEBM_TRANSFORM/folder/clip.webm",
            CloudinaryVideoUploader.buildOptimizedWebmUrl("https://res.cloudinary.com/ccakyi0e/video/upload/folder/clip"),
        )
        assertEquals(
            "https://example.com/other/clip.mp4",
            CloudinaryVideoUploader.buildOptimizedWebmUrl("https://example.com/other/clip.mp4"),
        )
    }

    @Test
    fun cloudinaryThumbnailUrlDerivesOptimizedPosterJpgFromMp4OrTransformedWebm() {
        val mp4Url = "https://res.cloudinary.com/demo/video/upload/v1711112233/kobalt_clip.mp4"
        val expected = "https://res.cloudinary.com/demo/video/upload/$CLOUDINARY_THUMB_TRANSFORM/v1711112233/kobalt_clip.jpg"
        assertEquals(expected, CloudinaryVideoUploader.buildThumbnailUrl(mp4Url))

        val transformedWebmUrl = CloudinaryVideoUploader.buildOptimizedWebmUrl(mp4Url)
        assertEquals(expected, CloudinaryVideoUploader.buildThumbnailUrl(transformedWebmUrl))

        assertEquals(
            "",
            CloudinaryVideoUploader.buildThumbnailUrl("https://example.com/other/clip.webm"),
        )
    }

    @Test
    fun resolveUploadMetadataPreservesMp4AndWebmMimeTypes() {
        assertEquals("video/mp4" to "vid_abc.mp4", CloudinaryVideoUploader.resolveUploadMetadata(File("vid_abc.mp4")))
        assertEquals("video/webm" to "vid_abc.webm", CloudinaryVideoUploader.resolveUploadMetadata(File("vid_abc.webm")))
        assertEquals("video/webm" to "vid_abc.webm", CloudinaryVideoUploader.resolveUploadMetadata(File("vid_abc")))
    }

    @Test
    fun parseUploadResponseReturnsOptimizedWebmUrlForMp4Source() {
        val uploader = CloudinaryVideoUploader()
        val response = Response.success(
            CloudinaryUploadResponse(
                secureUrl = "https://res.cloudinary.com/ccakyi0e/video/upload/v123/product.mp4",
                format = "mp4",
                bytes = 4_500_000L,
                duration = 12.4,
            ),
        )
        val outcome = uploader.parseUploadResponse(response) as CloudinaryUploadOutcome.Success
        assertEquals(
            "https://res.cloudinary.com/ccakyi0e/video/upload/$CLOUDINARY_WEBM_TRANSFORM/v123/product.webm",
            outcome.secureUrl,
        )
        assertEquals(
            "https://res.cloudinary.com/ccakyi0e/video/upload/$CLOUDINARY_THUMB_TRANSFORM/v123/product.jpg",
            outcome.thumbnailUrl,
        )
        assertEquals("webm", outcome.format)
        assertEquals(12_400L, outcome.durationMs)
    }

    @Test
    fun durationAndSizeFormattingAreReadable() {
        assertEquals("0:14", ProductVideoProcessor.formatDurationMs(14_500L))
        assertEquals("0:30", ProductVideoProcessor.formatDurationMs(30_000L))
        assertEquals("4.2 MB", ProductVideoProcessor.formatFileSize((4.2 * 1024 * 1024).toLong()))
        assertEquals("512 KB", ProductVideoProcessor.formatFileSize(512 * 1024L))
    }

    @Test
    fun productResolvedVideosDeduplicatesAndCapsAtFive() {
        val videos = (1..7).map { idx ->
            ProductVideo(
                url = "https://res.cloudinary.com/demo/video/upload/v1/vid_$idx.webm",
                thumbnailUrl = "https://res.cloudinary.com/demo/video/upload/so_0/v1/vid_$idx.jpg",
                durationMs = 10_000L,
                sizeBytes = 2_000_000L,
            )
        } + ProductVideo(
            url = "https://res.cloudinary.com/demo/video/upload/v1/vid_1.webm",
            durationMs = 10_000L,
            sizeBytes = 2_000_000L,
        )

        val resolved = Product(videos = videos).resolvedVideos()
        assertEquals(ProductVideo.MAX_VIDEOS_PER_PRODUCT, resolved.size)
        assertEquals("https://res.cloudinary.com/demo/video/upload/v1/vid_1.webm", resolved.first().url)
        assertEquals("https://res.cloudinary.com/demo/video/upload/v1/vid_5.webm", resolved.last().url)
    }
}
