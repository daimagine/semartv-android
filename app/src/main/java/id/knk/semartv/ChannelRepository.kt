package id.knk.semartv

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object ChannelRepository {
    private const val GIST_URL =
        "https://gist.githubusercontent.com/daimagine/ba6d422f67f96ff2f71033bc454ff19b/raw"

    fun load(context: Context, onResult: (List<Channel>) -> Unit) {
        Thread {
            val remote = fetchRemote()
            val channels = remote ?: loadAsset(context) ?: fallbackChannels()
            context.mainExecutor.execute { onResult(channels) }
        }.start()
    }

    private fun fetchRemote(): List<Channel>? {
        return try {
            val conn = (URL(GIST_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
            }
            conn.inputStream.bufferedReader().use { reader ->
                parseChannels(JSONObject(reader.readText()))
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun loadAsset(context: Context): List<Channel>? {
        return try {
            context.assets.open("channels.json").bufferedReader().use { reader ->
                parseChannels(JSONObject(reader.readText()))
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseChannels(json: JSONObject): List<Channel>? {
        if (!json.has("channels")) return null
        val arr = json.getJSONArray("channels")
        val list = mutableListOf<Channel>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val name = obj.optString("name", "").trim()
            if (name.isEmpty()) continue
            val urlsArr = obj.optJSONArray("urls") ?: continue
            val urls = mutableListOf<String>()
            for (j in 0 until urlsArr.length()) {
                val url = urlsArr.optString(j, "").trim()
                if (url.isNotEmpty()) urls.add(url)
            }
            if (urls.isNotEmpty()) list.add(Channel(name, urls))
        }
        return list.ifEmpty { null }
    }

    private fun fallbackChannels(): List<Channel> = listOf(
        Channel(
            name = "Rodja TV",
            urls = listOf(
                "https://op-group1-swiftservehd-1.dens.tv/h/h233/index.m3u8",
                "https://rodjatv.com/rodjatv/live.m3u8",
                "http://vids.rodja.tv:1935/live/rodja/playlist.m3u8",
            ),
        ),
        Channel(
            name = "Makkah Live",
            urls = listOf(
                "https://media2.streambrothers.com:1936/8122/8122/playlist.m3u8",
            ),
        ),
        Channel(
            name = "Madinah Live",
            urls = listOf(
                "https://shd-gcp-live.edgenextcdn.net/live/bitmovin-saudi-tv/2ad66056b51fd8c1b624854623112e43/index.m3u8",
                "http://trn03.bozztv.com/gin-sauditv/index.m3u8",
            ),
        ),
    )
}
