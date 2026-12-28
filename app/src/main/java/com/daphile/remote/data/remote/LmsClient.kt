package com.daphile.remote.data.remote

import com.daphile.remote.data.model.Album
import com.daphile.remote.data.model.Artist
import com.daphile.remote.data.model.BrowserItem
import com.daphile.remote.data.model.Genre
import com.daphile.remote.data.model.HostPowerAction
import com.daphile.remote.data.model.HostType
import com.daphile.remote.data.model.LmsError
import com.daphile.remote.data.model.LmsException
import com.daphile.remote.data.model.Paged
import com.daphile.remote.data.model.Player
import com.daphile.remote.data.model.PlaylistSummary
import com.daphile.remote.data.model.PluginEntry
import com.daphile.remote.data.model.ScanStatus
import com.daphile.remote.data.model.SearchResults
import com.daphile.remote.data.model.ServerConfig
import com.daphile.remote.data.model.ServerInfo
import com.daphile.remote.data.model.Track
import com.daphile.remote.data.model.YearItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class LmsClient {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val hostTypeCache = java.util.concurrent.ConcurrentHashMap<String, HostType>()

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .callTimeout(18, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun request(
        server: ServerConfig,
        playerId: String,
        command: List<String>
    ): JSONObject = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("id", 1)
            .put("method", "slim.request")
            .put("params", JSONArray().put(playerId).put(JSONArray(command)))
            .toString()
        val builder = Request.Builder()
            .url("${server.baseUrl}/jsonrpc.js")
            .post(payload.toRequestBody(jsonMedia))
        if (server.username.isNotBlank()) {
            builder.header("Authorization", Credentials.basic(server.username, server.password))
        }
        try {
            http.newCall(builder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                when {
                    response.code == 401 || response.code == 403 ->
                        throw LmsException(LmsError.Auth, "用户名或密码错误")
                    !response.isSuccessful ->
                        throw LmsException(LmsError.Network, "服务器返回 HTTP ${response.code}")
                    body.isBlank() ->
                        throw LmsException(LmsError.Network, "服务器未返回数据")
                    body.trimStart().startsWith("<") ->
                        throw LmsException(LmsError.Auth, "需要登录 Daphile")
                }
                val json = try {
                    JSONObject(body)
                } catch (error: Exception) {
                    throw LmsException(LmsError.Server, "服务器返回了无法解析的数据", error)
                }
                json.optJSONObject("error")?.let {
                    throw LmsException(
                        LmsError.Server,
                        it.optString("message").ifBlank { "服务器返回错误" }
                    )
                }
                val result = json.optJSONObject("result") ?: JSONObject()
                val resultError = result.optString("_error").ifBlank { result.optString("error") }
                if (resultError.isNotBlank()) {
                    val kind = if (resultError.contains("invalid player", true)) LmsError.Player else LmsError.Server
                    throw LmsException(kind, resultError)
                }
                result
            }
        } catch (error: LmsException) {
            throw error
        } catch (error: SocketTimeoutException) {
            throw LmsException(LmsError.Timeout, "连接超时，请重试", error)
        } catch (error: IOException) {
            throw LmsException(LmsError.Network, "无法连接服务器，请检查 IP 与端口", error)
        }
    }

    suspend fun serverStatus(server: ServerConfig): ServerInfo =
        LmsParser.parseServerInfo(request(server, "", listOf("serverstatus", "0", "999")))

    suspend fun players(server: ServerConfig): List<Player> =
        LmsParser.parsePlayers(request(server, "", listOf("players", "0", "200")))

    suspend fun quickStatus(server: ServerConfig, playerId: String): JSONObject =
        request(
            server,
            playerId,
            listOf("status", "-", "2", "tags:${LmsParser.TRACK_TAGS}")
        )

    suspend fun queueStatus(server: ServerConfig, playerId: String, limit: Int): JSONObject =
        request(
            server,
            playerId,
            listOf("status", "0", limit.coerceIn(1, 1000).toString(), "tags:${LmsParser.TRACK_TAGS}")
        )

    suspend fun playerBrief(server: ServerConfig, base: Player): Player {
        val status = quickStatus(server, base.id)
        if (status.length() == 0) throw LmsException(LmsError.Player, "播放器不可达")
        return LmsParser.parsePlayerStatus(base, status)
    }

    suspend fun albums(
        server: ServerConfig,
        start: Int,
        count: Int,
        sort: String,
        artistId: String? = null,
        genreId: String? = null,
        year: String? = null
    ): Paged<Album> {
        val command = mutableListOf(
            "albums", start.toString(), count.toString(), "tags:layjq", "sort:$sort"
        )
        artistId?.takeIf { it.isNotBlank() }?.let { command += "artist_id:$it" }
        genreId?.takeIf { it.isNotBlank() }?.let { command += "genre_id:$it" }
        year?.takeIf { it.isNotBlank() }?.let { command += "year:$it" }
        return LmsParser.parseAlbums(request(server, "", command), start, count)
    }

    suspend fun artists(server: ServerConfig, start: Int, count: Int): Paged<Artist> =
        LmsParser.parseArtists(
            request(server, "", listOf("artists", start.toString(), count.toString())),
            start,
            count
        )

    suspend fun genres(server: ServerConfig, start: Int, count: Int): Paged<Genre> =
        LmsParser.parseGenres(
            request(server, "", listOf("genres", start.toString(), count.toString())),
            start,
            count
        )

    suspend fun years(server: ServerConfig, start: Int, count: Int): Paged<YearItem> =
        LmsParser.parseYears(
            request(server, "", listOf("years", start.toString(), count.toString())),
            start,
            count
        )

    suspend fun playlists(server: ServerConfig, start: Int, count: Int): Paged<PlaylistSummary> =
        LmsParser.parsePlaylists(
            request(server, "", listOf("playlists", start.toString(), count.toString())),
            start,
            count
        )

    suspend fun albumInfo(server: ServerConfig, albumId: String): Album? =
        LmsParser.parseAlbums(
            request(server, "", listOf("albums", "0", "1", "album_id:$albumId", "tags:layjq"))
        ).items.firstOrNull()

    suspend fun albumTracks(server: ServerConfig, albumId: String): Paged<Track> =
        LmsParser.parseTracks(
            request(
                server,
                "",
                listOf(
                    "tracks", "0", "500",
                    "album_id:$albumId",
                    "tags:${LmsParser.TRACK_TAGS}",
                    "sort:tracknum"
                )
            )
        )

    suspend fun playlistTracks(server: ServerConfig, playlistId: String): Paged<Track> =
        LmsParser.parseTracks(
            request(
                server,
                "",
                listOf(
                    "playlists", "tracks", "0", "1000",
                    "playlist_id:$playlistId",
                    "tags:${LmsParser.TRACK_TAGS}"
                )
            )
        )

    suspend fun songs(server: ServerConfig, start: Int, count: Int): Paged<Track> =
        LmsParser.parseTracks(
            request(
                server,
                "",
                listOf("titles", start.toString(), count.toString(), "tags:${LmsParser.TRACK_TAGS}")
            ),
            start,
            count
        )

    /** 随机抽取 [count] 首曲目（服务端排序，不会重复）。 */
    suspend fun randomTitles(server: ServerConfig, count: Int): Paged<Track> =
        LmsParser.parseTracks(
            request(
                server,
                "",
                listOf(
                    "titles", "0", count.coerceIn(1, 500).toString(),
                    "sort:random",
                    "tags:${LmsParser.TRACK_TAGS}"
                )
            )
        )

    /**
     * 真随机抽取 [count] 首曲目。
     *
     * LMS 的 `sort:random` 在同一会话内给出的顺序是固定的，重复调用会得到相同结果；
     * 这里先读取曲库总数，再由客户端在曲库中随机选取多个起点、分段取样后去重打乱，
     * 因此每次调用结果都不同，且不会集中在某一个连续区间（同一张专辑）。
     */
    suspend fun randomTracks(server: ServerConfig, count: Int): List<Track> {
        val target = count.coerceIn(1, 500)
        val total = songs(server, 0, 0).total
        if (total <= 0) return emptyList()
        if (total <= target) return songs(server, 0, total).items.shuffled()

        val chunk = ((target + 11) / 12).coerceAtLeast(1)
        val pool = LinkedHashMap<String, Track>()
        var attempts = 0
        while (pool.size < target && attempts < 48) {
            val start = Random.nextInt(0, total - chunk + 1)
            songs(server, start, chunk).items.forEach { track ->
                pool.putIfAbsent(randomKey(track), track)
            }
            attempts++
        }
        if (pool.size < target) {
            randomTitles(server, target * 2).items.forEach { track ->
                if (pool.size < target) pool.putIfAbsent(randomKey(track), track)
            }
        }
        return pool.values.shuffled().take(target)
    }

    /** 真随机抽一张专辑（曲库总数为 0 时返回 null）。 */
    suspend fun randomAlbum(server: ServerConfig): Album? {
        val total = albums(server, 0, 0, "album").total
        if (total <= 0) return null
        return albums(server, Random.nextInt(total), 1, "album").items.firstOrNull()
    }

    private fun randomKey(track: Track): String =
        track.id.ifBlank { track.url.ifBlank { "${track.album}|${track.title}" } }

    suspend fun musicFolder(
        server: ServerConfig,
        parentId: String?,
        start: Int,
        count: Int
    ): Paged<BrowserItem> {
        val command = mutableListOf("musicfolder", start.toString(), count.toString(), "tags:ucd")
        parentId?.takeIf { it.isNotBlank() && it != "0" }?.let { command += "folder_id:$it" }
        val result = request(server, "", command)
        val items = LmsParser.parseBrowserItems(result)
        val rawCount = result.optJSONArray("item_loop")?.length()
            ?: result.optJSONArray("folder_loop")?.length()
            ?: items.size
        val (total, more) = LmsParser.pageInfo(result, rawCount, start, count)
        return Paged(total, items, more)
    }

    suspend fun songInfo(server: ServerConfig, trackId: String): JSONObject =
        LmsParser.parseSongInfo(
            request(server, "", listOf("songinfo", "0", "100", "track_id:$trackId", "tags:wa"))
        )

    suspend fun scanProgress(server: ServerConfig): ScanStatus =
        LmsParser.parseScanStatus(request(server, "", listOf("rescanprogress")))

    suspend fun startScan(server: ServerConfig, full: Boolean) {
        request(server, "", listOf(if (full) "wipecache" else "rescan"))
    }

    suspend fun search(server: ServerConfig, query: String): SearchResults {
        val meta = LmsParser.parseSearch(
            query,
            request(server, "", listOf("search", "0", "30", "term:$query"))
        )
        // search 接口不返回音质字段，再用 titles + search 过滤取带完整元数据的曲目
        val richSongs = runCatching {
            LmsParser.parseTracks(
                request(
                    server,
                    "",
                    listOf("titles", "0", "30", "search:$query", "tags:${LmsParser.TRACK_TAGS}")
                )
            ).items
        }.getOrNull()
        return if (!richSongs.isNullOrEmpty()) meta.copy(songs = richSongs) else meta
    }

    suspend fun favorites(server: ServerConfig, parentId: String? = null, playerId: String = ""): List<BrowserItem> {
        val command = mutableListOf("favorites", "items", "0", "200", "want_url:1")
        parentId?.takeIf { it.isNotBlank() && it != "0" }?.let { command += "item_id:$it" }
        return LmsParser.parseBrowserItems(request(server, playerId, command))
    }

    suspend fun radios(server: ServerConfig): List<PluginEntry> =
        LmsParser.parsePlugins(request(server, "", listOf("radios", "0", "100")))

    suspend fun apps(server: ServerConfig): List<PluginEntry> =
        LmsParser.parsePlugins(request(server, "", listOf("apps", "0", "100")))

    suspend fun pluginItems(
        server: ServerConfig,
        playerId: String,
        pluginCmd: String,
        parentId: String
    ): List<BrowserItem> = LmsParser.parseBrowserItems(
        request(
            server,
            playerId,
            listOf(pluginCmd, "items", "0", "100", "item_id:$parentId", "want_url:1")
        )
    )

    suspend fun command(server: ServerConfig, playerId: String, vararg command: String) {
        request(server, playerId, command.toList())
    }

    /** 读取当前已知主机类型；auto 且尚未探测时返回 AUTO。 */
    fun resolveHostType(server: ServerConfig): HostType {
        val configured = HostType.fromKey(server.hostType)
        if (configured != HostType.AUTO) return configured
        return hostTypeCache[hostCacheKey(server)] ?: HostType.AUTO
    }

    /** 手动修改服务器配置后清空自动探测缓存。 */
    fun clearHostTypeCache() {
        hostTypeCache.clear()
    }

    /** 自动探测主机类型并缓存；手动指定时直接返回配置值。 */
    suspend fun ensureHostType(server: ServerConfig): HostType {
        val configured = HostType.fromKey(server.hostType)
        if (configured != HostType.AUTO) return configured
        val key = hostCacheKey(server)
        hostTypeCache[key]?.let { return it }
        val detected = detectHostType(server)
        hostTypeCache[key] = detected
        return detected
    }

    private fun hostCacheKey(server: ServerConfig): String = "${server.host}:${server.daphilePort}"

    /**
     * piCorePlayer 的主页面位于 /cgi-bin/main.cgi，页面包含 piCorePlayer 版本行；
     * 达菲管理页不含该关键字。探测失败时维持达菲默认行为，由后续请求给出网络错误。
     */
    private suspend fun detectHostType(server: ServerConfig): HostType = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(server.daphileBaseUrl + "/cgi-bin/main.cgi")
            .get()
        if (server.username.isNotBlank()) {
            builder.header("Authorization", Credentials.basic(server.username, server.password))
        }
        try {
            http.newCall(builder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (body.contains("piCorePlayer", ignoreCase = true)) {
                    HostType.PICOREPLAYER
                } else {
                    HostType.DAPHILE
                }
            }
        } catch (_: IOException) {
            HostType.DAPHILE
        }
    }

    suspend fun hostAction(server: ServerConfig, action: HostPowerAction) {
        val hostType = ensureHostType(server)
        val path = action.pathFor(hostType)
            ?: throw LmsException(LmsError.Unsupported, "当前主机不支持${action.title}")
        withContext(Dispatchers.IO) {
            val builder = Request.Builder()
                .url(server.daphileBaseUrl + path)
                .get()
            if (server.username.isNotBlank()) {
                builder.header("Authorization", Credentials.basic(server.username, server.password))
            }
            try {
                http.newCall(builder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw LmsException(LmsError.Server, "主机接口返回 HTTP ${response.code}")
                    }
                }
            } catch (error: LmsException) {
                throw error
            } catch (error: IOException) {
                throw LmsException(LmsError.Network, "主机电源接口不可达（${server.daphileBaseUrl}）", error)
            }
        }
    }
}
