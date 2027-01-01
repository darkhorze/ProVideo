package com.provideo.core.network.opensubtitles

import android.content.Context
import com.provideo.domain.model.OnlineSubtitleSearchQuery
import com.provideo.domain.model.SubtitleFormat
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OpenSubtitlesIntegrationTest {
    private lateinit var server: MockWebServer
    private lateinit var dataSource: OpenSubtitlesDataSource
    private lateinit var validator: SubtitleDownloadValidator

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val mockContext = mockk<Context>(relaxed = true)
        val client = OkHttpClient()
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(OpenSubtitlesApi::class.java)
        validator = SubtitleDownloadValidator(mockContext, client)
        dataSource = OpenSubtitlesDataSource(api, validator, Dispatchers.IO)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `rejects search when neither proxy nor api key is configured`() = runTest {
        val result = dataSource.search(
            query = OnlineSubtitleSearchQuery(query = "Dune"),
            apiKey = null,
            proxyUrl = null
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("proxy") == true)
    }

    @Test
    fun `parses search results via proxy URL without requiring client key`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "total_count": 1,
                      "data": [
                        {
                          "id": "100",
                          "attributes": {
                            "language": "en",
                            "download_count": 4200,
                            "hearing_impaired": false,
                            "ratings": 9.1,
                            "release": "Sample.Movie.2160p",
                            "feature_details": { "title": "Sample Movie", "imdb_id": 123456 },
                            "files": [ { "file_id": 777, "file_name": "sample.srt" } ]
                          }
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )

        val result = dataSource.search(
            query = OnlineSubtitleSearchQuery(query = "Sample Movie", languages = listOf("en")),
            apiKey = null,
            proxyUrl = server.url("/api/v1").toString()
        )
        assertTrue(result.isSuccess)
        val items = result.getOrThrow()
        assertEquals(1, items.size)
        assertEquals(777, items[0].fileId)
        assertEquals("Sample Movie", items[0].title)
        assertEquals(SubtitleFormat.SRT, items[0].format)
        assertEquals("tt123456", items[0].imdbId)
    }

    @Test
    fun `maps 401 and 429 errors cleanly`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("{}"))
        val unauth = dataSource.search(
            query = OnlineSubtitleSearchQuery(query = "Test"),
            apiKey = "bad-key",
            proxyUrl = server.url("/api/v1").toString()
        )
        assertTrue(unauth.isFailure)
        assertTrue(unauth.exceptionOrNull()?.message?.contains("Authentication") == true)

        server.enqueue(MockResponse().setResponseCode(429).setBody("{}"))
        val rateLimited = dataSource.search(
            query = OnlineSubtitleSearchQuery(query = "Test"),
            apiKey = "user-key-placeholder",
            proxyUrl = server.url("/api/v1").toString()
        )
        assertTrue(rateLimited.isFailure)
        assertTrue(rateLimited.exceptionOrNull()?.message?.contains("rate limit") == true)
    }

    @Test
    fun `validates plain SRT and safely rejects zip-slip archives and binary payloads`() {
        val tempDir = Files.createTempDirectory("provideo_subs_test").toFile()
        try {
            val srt = "1\n00:00:01,000 --> 00:00:03,000\nHello cinema!\n".toByteArray()
            val saved = validator.saveValidatedBytesToDir(srt, "hello.srt", "en", tempDir)
            assertEquals(SubtitleFormat.SRT, saved.format)
            assertTrue(saved.sizeBytes > 0L)

            // Binary payload with null bytes should fail validation
            val binary = byteArrayOf(0x00, 0x01, 0x00, 0x02, 0x7F, 0x00)
            assertTrue(runCatching { validator.saveValidatedBytesToDir(binary, "evil.srt", "en", tempDir) }.isFailure)

            // Zip-slip archive should be rejected
            val zipOut = ByteArrayOutputStream()
            ZipOutputStream(zipOut).use { zos ->
                zos.putNextEntry(ZipEntry("../../escape.srt"))
                zos.write(srt)
                zos.closeEntry()
            }
            assertTrue(runCatching { validator.saveValidatedBytesToDir(zipOut.toByteArray(), "evil.zip", "en", tempDir) }.isFailure)

            // Valid ZIP containing an SRT should extract safely
            val goodZipOut = ByteArrayOutputStream()
            ZipOutputStream(goodZipOut).use { zos ->
                zos.putNextEntry(ZipEntry("movie.en.srt"))
                zos.write(srt)
                zos.closeEntry()
            }
            val extracted = validator.saveValidatedBytesToDir(goodZipOut.toByteArray(), "movie.zip", "en", tempDir)
            assertEquals(SubtitleFormat.SRT, extracted.format)
            assertEquals("movie.en.srt", extracted.fileName)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
