@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package uk.leaf.reader

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import org.readium.r2.shared.publication.*
import org.readium.r2.shared.publication.services.*
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser

val Context.settings by preferencesDataStore("reader")
private val active = stringPreferencesKey("active")
val appearance = stringPreferencesKey("appearance")
fun bookmark(id: String) = stringPreferencesKey("location-$id")

data class Book(
    val file: File, val publication: Publication, val start: Locator?,
    val positions: List<Locator>, val chapters: List<Link>
)

class Books(private val context: Context) {
    private val store = context.settings
    private val http = DefaultHttpClient()
    private val assets = AssetRetriever(context.contentResolver, http)
    private val opener = PublicationOpener(DefaultPublicationParser(context, http, assets, null))

    private fun copy(uri: Uri): File {
        val temp = File.createTempFile("import", ".part", context.filesDir)
        try {
            val hash = MessageDigest.getInstance("SHA-256")
            requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        hash.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                }
            }
            val id = hash.digest().joinToString("") { "%02x".format(it) }
            val target = File(context.filesDir, "$id.epub")
            if (!target.exists()) check(temp.renameTo(target))
            return target
        } finally {
            temp.delete()
        }
    }

    suspend fun load(uri: Uri?): Book? = withContext(Dispatchers.IO) {
        val prefs = store.data.first()
        val previous = prefs[active]?.let { File(context.filesDir, it) }
        val file = if (uri != null) copy(uri) else previous ?: return@withContext null
        var opened: Publication? = null
        try {
            ZipFile(file).use { require(it.getEntry("META-INF/container.xml") != null) }
            val asset = requireNotNull(assets.retrieve(file).getOrNull())
            val pub = opener.open(asset, allowUserInteraction = false).getOrNull()
                ?: run { asset.close(); error("Cannot parse EPUB") }
            opened = pub
            require(!pub.isRestricted && pub.readingOrder.isNotEmpty())
            val start = prefs[bookmark(file.name)]?.let {
                runCatching { Locator.fromJSON(JSONObject(it)) }.getOrNull()
            }
            fun flatten(links: List<Link>): List<Link> =
                links.flatMap { listOf(it) + flatten(it.children) }
            val chapters = flatten(pub.tableOfContents).filter { pub.locatorFromLink(it) != null }
            Book(file, pub, start, pub.positions(), chapters.ifEmpty { pub.readingOrder })
        } catch (e: Exception) {
            opened?.close()
            if (file != previous) file.delete()
            throw e
        }
    }

    suspend fun select(book: Book) {
        store.edit { it[active] = book.file.name }
        withContext(Dispatchers.IO) {
            context.filesDir.listFiles()?.filter {
                it.extension == "epub" && it != book.file
            }?.forEach { it.delete() }
        }
    }
}
