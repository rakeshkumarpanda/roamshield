package com.roamshield.data

import com.roamshield.engine.CommunityList
import com.roamshield.engine.RuleType
import com.roamshield.engine.SpamCategory
import com.roamshield.engine.SpamEntry
import com.roamshield.engine.SpamListFeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads the shared spam list when the phone is online and keeps an offline copy.
 * Call screening only ever reads the offline copy, so no network is used at ring time.
 */
class SpamListRepository(
    private val dao: CommunityDao,
    private val settings: SettingsRepository,
    private val download: suspend (String) -> String = ::httpGet,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    @Volatile
    private var cache: CommunityList? = null
    private val mutex = Mutex()

    suspend fun list(): CommunityList {
        cache?.let { return it }
        val loaded = CommunityList(dao.getAll().map { it.toEntry() })
        cache = loaded
        return loaded
    }

    sealed interface Result {
        data class Updated(val entries: Int, val updatedAt: String) : Result
        data class Failed(val message: String) : Result
    }

    suspend fun update(): Result = mutex.withLock {
        val s = settings.current()
        val result = try {
            val feed = SpamListFeed.decode(download(s.spamListUrl))
            val entities = feed.entries.map {
                CommunityEntryEntity(type = it.type.name, value = it.value, category = it.category.name, label = it.label)
            }
            dao.replaceAll(entities)
            cache = CommunityList(feed.entries)
            Result.Updated(cache!!.size, feed.updatedAt)
        } catch (e: Exception) {
            Result.Failed(e.message ?: e.javaClass.simpleName)
        }
        settings.update { cur ->
            cur.copy(
                spamList = when (result) {
                    is Result.Updated -> SpamListState(clock(), result.updatedAt, result.entries, "")
                    is Result.Failed -> cur.spamList.copy(lastChecked = clock(), lastError = result.message)
                },
            )
        }
        result
    }

    private fun CommunityEntryEntity.toEntry() = SpamEntry(
        type = RuleType.entries.firstOrNull { it.name == type } ?: RuleType.EXACT,
        value = value,
        category = SpamCategory.entries.firstOrNull { it.name == category } ?: SpamCategory.OTHER,
        label = label,
    )

    companion object {
        private const val MAX_BYTES = 8 * 1024 * 1024

        suspend fun httpGet(url: String): String = withContext(Dispatchers.IO) {
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 15_000
                conn.readTimeout = 30_000
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("User-Agent", "RoamShield")
                val code = conn.responseCode
                if (code != 200) throw IllegalStateException("Server answered $code")
                val bytes = conn.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > MAX_BYTES) throw IllegalStateException("Spam list is too large")
                    }
                    out.toByteArray()
                }
                bytes.decodeToString()
            } finally {
                conn.disconnect()
            }
        }
    }
}
