package com.example

import coil.network.HttpException
import com.example.util.KobaltImageLoader
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class KobaltImageLoaderTest {

    @Test
    fun normalizeImageUrlUpgradesImgBbHttpToHttpsAndTrims() {
        assertEquals(
            "https://i.ibb.co/abc123/product.jpg",
            KobaltImageLoader.normalizeImageUrl("  http://i.ibb.co/abc123/product.jpg  "),
        )
        assertEquals(
            "https://i.ibb.co/abc123/product.jpg",
            KobaltImageLoader.normalizeImageUrl("https://i.ibb.co/abc123/product.jpg"),
        )
        assertEquals(
            "https://res.cloudinary.com/demo/video/upload/so_0/clip.jpg",
            KobaltImageLoader.normalizeImageUrl("http://res.cloudinary.com/demo/video/upload/so_0/clip.jpg"),
        )
        assertEquals(
            "file:///data/user/0/app/files/product_photos/a.jpg",
            KobaltImageLoader.normalizeImageUrl("file:///data/user/0/app/files/product_photos/a.jpg"),
        )
        assertNull(KobaltImageLoader.normalizeImageUrl("   "))
    }

    @Test
    fun isImgBbHostMatchesExpectedDomainsOnly() {
        assertTrue(KobaltImageLoader.isImgBbHost("i.ibb.co"))
        assertTrue(KobaltImageLoader.isImgBbHost("ibb.co"))
        assertTrue(KobaltImageLoader.isImgBbHost("fsfeds.imgbb.com"))
        assertFalse(KobaltImageLoader.isImgBbHost("res.cloudinary.com"))
        assertFalse(KobaltImageLoader.isImgBbHost("evil-ibb.co"))
    }

    @Test
    fun formatImageLoadErrorProducesReadableSpanishDiagnostic() {
        val fakeResponse = Response.Builder()
            .request(Request.Builder().url("https://i.ibb.co/abc/test.jpg").build())
            .protocol(Protocol.HTTP_1_1)
            .code(403)
            .message("Forbidden")
            .body("".toResponseBody("text/plain".toMediaType()))
            .build()

        assertEquals(
            "Error HTTP 403 (i.ibb.co)",
            KobaltImageLoader.formatImageLoadError(HttpException(fakeResponse), "https://i.ibb.co/abc/test.jpg"),
        )
        assertEquals(
            "Sin DNS / conexión (i.ibb.co)",
            KobaltImageLoader.formatImageLoadError(UnknownHostException("i.ibb.co"), "https://i.ibb.co/abc/test.jpg"),
        )
        assertEquals(
            "Tiempo agotado (i.ibb.co)",
            KobaltImageLoader.formatImageLoadError(SocketTimeoutException("timeout"), "https://i.ibb.co/abc/test.jpg"),
        )
        assertEquals(
            "Conexión agotada (i.ibb.co)",
            KobaltImageLoader.formatImageLoadError(
                SocketTimeoutException("failed to connect to i.ibb.co/207.174.26.219"),
                "https://i.ibb.co/abc/test.jpg",
            ),
        )
        assertEquals(
            "Lectura agotada (i.ibb.co)",
            KobaltImageLoader.formatImageLoadError(
                SocketTimeoutException("Read timed out"),
                "https://i.ibb.co/abc/test.jpg",
            ),
        )
        assertEquals(
            "Error SSL/TLS (i.ibb.co)",
            KobaltImageLoader.formatImageLoadError(SSLHandshakeException("ssl"), "https://i.ibb.co/abc/test.jpg"),
        )
        assertEquals(
            "Archivo no encontrado (archivo local)",
            KobaltImageLoader.formatImageLoadError(FileNotFoundException("missing"), "file:///tmp/a.jpg"),
        )
    }

    @Test
    fun buildCloudinaryFetchUrlBuildsValidFallbackForImgBbOnly() {
        assertEquals(
            "https://res.cloudinary.com/ccakyi0e/image/fetch/https://i.ibb.co/abc123/product.jpg",
            KobaltImageLoader.buildCloudinaryFetchUrl(
                sourceUrl = "http://i.ibb.co/abc123/product.jpg",
                cloudName = "ccakyi0e",
            ),
        )
        assertEquals(
            "https://res.cloudinary.com/ccakyi0e/image/fetch/https://i.ibb.co/abc123/my%20photo.jpg%3Fv=1",
            KobaltImageLoader.buildCloudinaryFetchUrl(
                sourceUrl = "https://i.ibb.co/abc123/my photo.jpg?v=1",
                cloudName = "ccakyi0e",
            ),
        )
        assertNull(
            KobaltImageLoader.buildCloudinaryFetchUrl(
                sourceUrl = "https://i.ibb.co/abc123/product.jpg",
                cloudName = "MY_CLOUDINARY_CLOUD_NAME",
            ),
        )
        assertNull(
            KobaltImageLoader.buildCloudinaryFetchUrl(
                sourceUrl = "https://res.cloudinary.com/ccakyi0e/image/upload/v1/demo.jpg",
                cloudName = "ccakyi0e",
            ),
        )
        assertNull(
            KobaltImageLoader.buildCloudinaryFetchUrl(
                sourceUrl = "file:///data/user/0/app/files/local.jpg",
                cloudName = "ccakyi0e",
            ),
        )
    }

    @Test
    fun formatImageLoadErrorUsesActualResponseHostOnProxyHttpFailure() {
        val proxyResponse = Response.Builder()
            .request(
                Request.Builder()
                    .url("https://res.cloudinary.com/ccakyi0e/image/fetch/https://i.ibb.co/abc/test.jpg")
                    .build(),
            )
            .protocol(Protocol.HTTP_2)
            .code(400)
            .message("Bad Request")
            .body("".toResponseBody("application/json".toMediaType()))
            .build()

        assertEquals(
            "Error HTTP 400 (res.cloudinary.com)",
            KobaltImageLoader.formatImageLoadError(HttpException(proxyResponse), "https://i.ibb.co/abc/test.jpg"),
        )
    }
}
