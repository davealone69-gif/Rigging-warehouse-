package com.example.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.model.ScrapeResult
import com.example.model.ScrapedImageCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit

object ImageScraperClient {

    private const val MAX_HTML_BYTES = 2 * 1024 * 1024
    private const val MAX_IMAGE_BYTES = 6 * 1024 * 1024
    private const val MAX_REDIRECTS = 4
    private const val MAX_IMAGE_DIM_PX = 1024
    private const val MAX_CANDIDATES = 16

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36 RigForge/1.0"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val META_IMAGE_REGEX = Regex(
        pattern = """<meta\b[^>]*?(?:property|name)=["'](?:og:image|twitter:image|og:image:secure_url)["'][^>]*?content=["']([^"']+)["'][^>]*>""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val META_IMAGE_REVERSED_REGEX = Regex(
        pattern = """<meta\b[^>]*?content=["']([^"']+)["'][^>]*?(?:property|name)=["'](?:og:image|twitter:image|og:image:secure_url)["'][^>]*>""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val IMG_TAG_REGEX = Regex(
        pattern = """<img\b[^>]*>""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val ATTR_SRC_REGEX = Regex(
        pattern = """\b(?:data-src|data-original|src)=["']([^"']+)["']""",
        options = setOf(RegexOption.IGNORE_CASE)
    )
    private val ATTR_ALT_REGEX = Regex(
        pattern = """\balt=["']([^"']*)["']""",
        options = setOf(RegexOption.IGNORE_CASE)
    )
    private val BLOCKED_EXTENSIONS = listOf(".svg", ".ico", ".bmp")
    private val LIKELY_NOISE_TOKENS = listOf("avatar", "favicon", "sprite", "pixel", "1x1", "spacer", "logo-small", "badge")

    suspend fun fetchFromUrl(rawUrl: String): ScrapeResult = withContext(Dispatchers.IO) {
        val normalized = normalizeUrlInput(rawUrl)
            ?: throw IllegalArgumentException("Enter a valid http:// or https:// URL.")
        validatePublicHttpUrl(normalized)

        val (finalUrl, contentType, bytes) = executeSafeGet(normalized, MAX_IMAGE_BYTES)
        val lowerType = contentType.lowercase()

        if (lowerType.startsWith("image/") || looksLikeDirectImageUrl(finalUrl.toString())) {
            val bmp = decodeSampledBitmap(bytes)
                ?: throw IOException("Downloaded file could not be decoded as an image.")
            return@withContext ScrapeResult.DirectImage(finalUrl.toString(), bmp)
        }

        val htmlBytes = if (bytes.size > MAX_HTML_BYTES) bytes.copyOf(MAX_HTML_BYTES) else bytes
        val html = htmlBytes.toString(Charsets.UTF_8)
        val candidates = extractImageCandidatesFromHtml(html, finalUrl.toString())
        if (candidates.isEmpty()) {
            throw IOException("No usable clothing or armor images found on that page. Try pasting a direct image URL.")
        }
        ScrapeResult.WebPageImages(finalUrl.toString(), candidates)
    }

    suspend fun downloadBitmap(rawUrl: String): Bitmap = withContext(Dispatchers.IO) {
        val normalized = normalizeUrlInput(rawUrl)
            ?: throw IllegalArgumentException("Invalid image URL.")
        validatePublicHttpUrl(normalized)
        val (_, contentType, bytes) = executeSafeGet(normalized, MAX_IMAGE_BYTES)
        if (!contentType.lowercase().startsWith("image/") && contentType.isNotBlank() && contentType.lowercase().contains("html")) {
            throw IOException("URL returned a web page instead of an image.")
        }
        decodeSampledBitmap(bytes) ?: throw IOException("Unable to decode image from URL.")
    }

    fun normalizeUrlInput(raw: String): HttpUrl? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val parsed = withScheme.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "http" && parsed.scheme != "https") return null
        if (parsed.host.isBlank()) return null
        return parsed
    }

    fun isPublicAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
            address.isMulticastAddress || address.isSiteLocalAddress
        ) {
            return false
        }
        if (address is Inet4Address) {
            val b = address.address
            val first = b[0].toInt() and 0xFF
            val second = b[1].toInt() and 0xFF
            // Block 0.0.0.0/8, 100.64.0.0/10 (CGNAT), 127.0.0.0/8, 169.254.0.0/16
            if (first == 0 || first == 127) return false
            if (first == 100 && second in 64..127) return false
            if (first == 169 && second == 254) return false
        } else if (address is Inet6Address) {
            val b = address.address
            val first = b[0].toInt() and 0xFF
            // Block unique local fc00::/7
            if ((first and 0xFE) == 0xFC) return false
        }
        return true
    }

    fun extractImageCandidatesFromHtml(html: String, baseUrlStr: String): List<ScrapedImageCandidate> {
        val baseUrl = baseUrlStr.toHttpUrlOrNull() ?: return emptyList()
        val seen = LinkedHashSet<String>()
        val results = mutableListOf<ScrapedImageCandidate>()

        fun tryAdd(rawCandidate: String, altText: String?) {
            if (results.size >= MAX_CANDIDATES) return
            val cleaned = rawCandidate
                .replace("&amp;", "&")
                .trim()
            if (cleaned.isEmpty() || cleaned.startsWith("data:", true) || cleaned.startsWith("javascript:", true)) {
                return
            }
            val resolved = baseUrl.resolve(cleaned) ?: return
            if (resolved.scheme != "http" && resolved.scheme != "https") return
            val urlStr = resolved.toString()
            val lowerPath = resolved.encodedPath.lowercase()
            if (BLOCKED_EXTENSIONS.any { lowerPath.endsWith(it) }) return
            val lowerFull = urlStr.lowercase()
            if (LIKELY_NOISE_TOKENS.any { it in lowerFull }) return
            if (!seen.add(urlStr)) return

            val fallbackLabel = resolved.pathSegments.lastOrNull { it.isNotBlank() }
                ?.substringBefore('?')
                ?.replace('-', ' ')
                ?.replace('_', ' ')
                ?.take(36)
                ?: "Image ${results.size + 1}"
            val label = altText?.trim()?.takeIf { it.length in 2..48 } ?: fallbackLabel
            results.add(ScrapedImageCandidate(url = urlStr, label = label))
        }

        // Priority 1: OpenGraph / Twitter Card preview images
        META_IMAGE_REGEX.findAll(html).forEach { tryAdd(it.groupValues[1], "Featured image") }
        META_IMAGE_REVERSED_REGEX.findAll(html).forEach { tryAdd(it.groupValues[1], "Featured image") }

        // Priority 2: Standard <img> elements
        IMG_TAG_REGEX.findAll(html).forEach { tagMatch ->
            val tag = tagMatch.value
            val src = ATTR_SRC_REGEX.find(tag)?.groupValues?.get(1) ?: return@forEach
            val alt = ATTR_ALT_REGEX.find(tag)?.groupValues?.get(1)
            tryAdd(src, alt)
        }
        return results
    }

    private fun validatePublicHttpUrl(url: HttpUrl) {
        val host = url.host.lowercase()
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
            throw SecurityException("Local or private network URLs are not allowed.")
        }
        val addresses = InetAddress.getAllByName(url.host)
        if (addresses.isEmpty() || addresses.any { !isPublicAddress(it) }) {
            throw SecurityException("Private or loopback addresses cannot be scraped.")
        }
    }

    private fun executeSafeGet(startUrl: HttpUrl, maxBytes: Int): Triple<HttpUrl, String, ByteArray> {
        var current = startUrl
        repeat(MAX_REDIRECTS + 1) {
            validatePublicHttpUrl(current)
            val request = Request.Builder()
                .url(current)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "image/*,text/html;q=0.9,*/*;q=0.5")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isRedirect) {
                    val location = response.header("Location")
                        ?: throw IOException("Redirect without location header.")
                    current = current.resolve(location)
                        ?: throw IOException("Invalid redirect target.")
                    return@repeat
                }
                if (!response.isSuccessful) {
                    throw IOException("Request failed with HTTP ${response.code}.")
                }
                val body = response.body ?: throw IOException("Empty response body.")
                val contentType = response.header("Content-Type").orEmpty()
                val declaredLen = body.contentLength()
                if (declaredLen > maxBytes) {
                    throw IOException("Remote file is too large (max ${maxBytes / (1024 * 1024)} MB).")
                }
                val bytes = readLimitedBytes(body.byteStream(), maxBytes)
                return Triple(current, contentType, bytes)
            }
        }
        throw IOException("Too many redirects while fetching URL.")
    }

    private fun readLimitedBytes(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IOException("Remote file exceeded size limit.")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun looksLikeDirectImageUrl(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return path.endsWith(".jpg") || path.endsWith(".jpeg") ||
            path.endsWith(".png") || path.endsWith(".webp")
    }

    private fun decodeSampledBitmap(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > MAX_IMAGE_DIM_PX * 2 || bounds.outHeight / sample > MAX_IMAGE_DIM_PX * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val maxDim = maxOf(decoded.width, decoded.height)
        if (maxDim <= MAX_IMAGE_DIM_PX) return decoded
        val scale = MAX_IMAGE_DIM_PX.toFloat() / maxDim.toFloat()
        return Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }
}
