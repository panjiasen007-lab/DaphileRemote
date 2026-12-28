package com.daphile.remote.data.model

import java.net.URLEncoder

data class ServerConfig(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 9000,
    val daphilePort: Int = 80,
    val username: String = "",
    val password: String = "",
    val useHttps: Boolean = false,
    /** 网卡 MAC 地址，用于网络唤醒（WOL），格式为 AA:BB:CC:DD:EE:FF；为空表示未配置。 */
    val macAddress: String = "",
    /** 主机类型键（见 [HostType]），auto 表示自动探测 Daphile / piCorePlayer。 */
    val hostType: String = "auto"
) {
    val baseUrl: String
        get() = "${if (useHttps) "https" else "http"}://$host:$port"

    val daphileBaseUrl: String
        get() = "http://$host:$daphilePort"

    val displayAddress: String
        get() = "$host:$port"

    fun coverUrl(coverId: String?, playerId: String? = null): String? {
        if (!coverId.isNullOrBlank()) {
            return "$baseUrl/music/${encodePath(coverId)}/cover.jpg"
        }
        if (!playerId.isNullOrBlank()) {
            return "$baseUrl/music/current/cover.jpg?player=${encodeQuery(playerId)}"
        }
        return null
    }

    private fun encodePath(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun encodeQuery(value: String): String = URLEncoder.encode(value, "UTF-8")
}

data class Player(
    val id: String,
    val name: String,
    val model: String = "",
    val connected: Boolean = true,
    val power: Boolean = true,
    val volume: Int = 0,
    val muted: Boolean = false,
    val mode: String = "stop",
    val currentTitle: String = "",
    val currentArtist: String = "",
    val canSetVolume: Boolean = true,
    val syncMaster: String? = null,
    val syncSlaves: List<String> = emptyList()
) {
    val isPlaying: Boolean get() = mode == "play"
}

data class Track(
    val index: Int = 0,
    val id: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumId: String = "",
    val duration: Double = 0.0,
    val coverId: String = "",
    val type: String = "",
    val sampleRate: String = "",
    val sampleSize: String = "",
    val bitRate: String = "",
    val trackNum: Int = 0,
    val disc: Int = 0,
    val url: String = "",
    val lossless: Boolean = false,
    val channels: Int = 0
)

data class NowPlaying(
    val playerId: String,
    val power: Boolean = true,
    val mode: String = "stop",
    val time: Double = 0.0,
    val duration: Double = 0.0,
    val volume: Int = 0,
    val muted: Boolean = false,
    val repeat: Int = 0,
    val shuffle: Int = 0,
    val currentIndex: Int = 0,
    val trackCount: Int = 0,
    val track: Track? = null,
    val queue: List<Track> = emptyList(),
    val canSeek: Boolean = true,
    val canSetVolume: Boolean = true,
    val playlistTimestamp: String = ""
) {
    val isPlaying: Boolean get() = mode == "play"
    val isPaused: Boolean get() = mode == "pause"
}

data class Album(
    val id: String,
    val title: String,
    val artist: String = "",
    val year: String = "",
    val artworkId: String = "",
    val trackCount: Int = 0
)

data class Artist(val id: String, val name: String)

data class Genre(val id: String, val name: String)

data class YearItem(val year: String)

data class PlaylistSummary(val id: String, val name: String)

/** 保存在本机的自定义歌单。服务器端歌单写入接口不可靠，故曲目元数据一并本地保存。 */
data class CustomPlaylist(
    val id: String,
    val name: String,
    val tracks: List<Track> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

/** 每日推荐：同一天复用同一批曲目，可手动重新生成。 */
data class DailyRecommendation(
    val date: String = "",
    val tracks: List<Track> = emptyList()
)

data class SearchResults(
    val query: String,
    val songs: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList()
)

/**
 * 分页结果。
 *
 * LMS 的 `count` 字段在多数命令里表示「本次返回的条数」而不是曲库总数，
 * 因此翻页是否结束由 [hasMore] 决定：[total] 只是目前已知的下界（或 count=0 全量查询时的精确值）。
 */
data class Paged<T>(
    val total: Int,
    val items: List<T>,
    val hasMore: Boolean = false
)

data class ServerInfo(
    val version: String = "",
    val ip: String = "",
    val httpPort: Int = 9000,
    val playerCount: Int = 0,
    val albumCount: Int = 0,
    val artistCount: Int = 0,
    val genreCount: Int = 0,
    val songCount: Int = 0,
    val scanning: Boolean = false,
    val lastScan: String = ""
)

data class BrowserItem(
    val id: String,
    val name: String,
    val hasItems: Boolean = false,
    val type: String = "",
    val url: String = "",
    val isAudio: Boolean = false,
    val icon: String = "",
    val description: String = "",
    val filename: String = "",
    val durationText: String = "",
    val coverId: String = ""
)

data class PluginEntry(
    val cmd: String,
    val name: String,
    val type: String = "",
    val icon: String = ""
)

data class DiscoveredServer(
    val host: String,
    val port: Int,
    val version: String = "",
    val name: String = ""
)

data class AppSettings(
    val theme: String = "dark",
    val pollSeconds: Int = 3,
    val notificationsEnabled: Boolean = true,
    val hostPowerEnabled: Boolean = true,
    val coverCacheMb: Int = 200,
    val onlineMetadataEnabled: Boolean = true,
    val lockScreenControls: Boolean = true,
    val lyricsSource: String = "auto",
    val language: String = "auto",
    /** 连接失败时是否自动发送网络唤醒包（需在服务器中配置 MAC）。 */
    val autoWake: Boolean = false,
    /** 曲名优先使用 LMS url 中的文件名（去掉扩展名），适合标签缺失或标签乱码的 NAS 曲库。 */
    val useFileNameAsTitle: Boolean = false,
    /** 自动修复 UTF-8/GBK 被 Latin-1 等编码误读产生的乱码。 */
    val fixGarbledText: Boolean = true
)

/** 界面语言。auto 跟随系统，其余为固定语言。 */
enum class AppLanguage(val key: String, val label: String) {
    AUTO("auto", "跟随系统"),
    ZH("zh", "简体中文"),
    ZH_TW("zh-TW", "繁體中文"),
    EN("en", "English"),
    JA("ja", "日本語"),
    KO("ko", "한국어"),
    KO_KP("ko-KP", "조선어"),
    RU("ru", "Русский"),
    DE("de", "Deutsch"),
    FR("fr", "Français"),
    ES("es", "Español"),
    IT("it", "Italiano"),
    PT("pt", "Português"),
    NL("nl", "Nederlands"),
    EL("el", "Ελληνικά"),
    VI("vi", "Tiếng Việt"),
    TH("th", "ไทย"),
    AR("ar", "العربية"),
    AZ("az", "Azərbaycan dili"),
    FA("fa", "فارسی");

    companion object {
        fun fromKey(key: String?): AppLanguage = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

/** 歌词匹配来源。自动模式优先网易云音乐，再回退 QQ 音乐与 LRCLIB。 */
enum class LyricsSource(val key: String, val label: String) {
    AUTO("auto", "自动（网易云优先）"),
    NETEASE("netease", "网易云音乐"),
    QQ("qq", "QQ 音乐"),
    LRCLIB("lrclib", "LRCLIB");

    companion object {
        fun fromKey(key: String?): LyricsSource =
            entries.firstOrNull { it.key == key } ?: AUTO
    }
}

/** 主机电源管理协议类型。auto 时由客户端探测管理页自动判定。 */
enum class HostType(val key: String) {
    AUTO("auto"),
    DAPHILE("daphile"),
    PICOREPLAYER("picoreplayer");

    companion object {
        fun fromKey(key: String?): HostType = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

enum class HostPowerAction(val key: String, val title: String) {
    Restart("restart", "重启主机"),
    Shutdown("shutdown", "关闭主机"),
    Suspend("suspend", "挂起主机");

    /** piCorePlayer 不提供内核级挂起，仅支持重启与关机。 */
    val supportedOnPicorePlayer: Boolean
        get() = this != Suspend

    /** 返回对应主机类型的管理接口路径；不支持时返回 null。 */
    fun pathFor(hostType: HostType): String? = when (hostType) {
        HostType.DAPHILE -> when (this) {
            Restart -> "/cgi-bin/Settings?ACTION=restart"
            Shutdown -> "/cgi-bin/Info?ACTION=shutdown"
            Suspend -> "/cgi-bin/Info?ACTION=pmsuspend"
        }
        HostType.PICOREPLAYER -> when (this) {
            Restart -> "/cgi-bin/main.cgi?ACTION=reboot"
            Shutdown -> "/cgi-bin/main.cgi?ACTION=shutdown"
            Suspend -> null
        }
        HostType.AUTO -> null
    }
}

/** 网络唤醒的进度状态。 */
enum class WakeState {
    Idle,
    Waking,
    Online,
    Failed
}

data class LyricLine(val timeMs: Long, val text: String)

data class Lyrics(
    val lines: List<LyricLine>,
    val plainText: String = "",
    val synced: Boolean = false,
    val source: String = ""
)

data class ScanStatus(
    val scanning: Boolean,
    val message: String = "",
    val percent: Int? = null
)

enum class ConnectionState { Idle, Connecting, Connected, Reconnecting, Lost }

enum class SleepAction { Pause, Stop, PowerOff }

enum class LmsError { Network, Timeout, Auth, Server, Player, Unsupported, Empty }

class LmsException(
    val kind: LmsError,
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

fun friendlyErrorMessage(error: Throwable): String = when (error) {
    is LmsException -> when (error.kind) {
        LmsError.Auth -> "用户名或密码错误"
        LmsError.Timeout -> "连接超时，请重试"
        LmsError.Player -> "播放器不可达"
        LmsError.Empty -> "队列为空，请先选择音乐"
        LmsError.Unsupported -> "当前主机不支持该功能"
        else -> error.message ?: "网络连接失败"
    }
    else -> error.message ?: "操作失败，请重试"
}
