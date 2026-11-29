package com.daphile.remote.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.daphile.remote.data.model.Track
import com.daphile.remote.data.model.friendlyErrorMessage
import com.daphile.remote.ui.common.EmptyState
import com.daphile.remote.ui.common.PageHeader
import com.daphile.remote.ui.i18n.strings
import com.daphile.remote.ui.common.TrackRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val SONG_PAGE_SIZE = 100

@Composable
fun SongsScreen(navController: NavController, modifier: Modifier = Modifier) {
    val viewModel: LibraryViewModel = viewModel()
    val server by viewModel.server.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val serverInfo by viewModel.serverInfo.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var items by remember { mutableStateOf<List<Track>>(emptyList()) }
    var total by remember { mutableIntStateOf(0) }
    var hasMore by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var trackForPlaylist by remember { mutableStateOf<Track?>(null) }
    val t = strings
    val playlists by viewModel.customPlaylists.collectAsStateWithLifecycle()
    val lastVisible by remember {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
    }

    fun runCommand(successMessage: String? = null, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                if (successMessage != null) snackbar.showSnackbar(successMessage)
            } catch (error: Throwable) {
                snackbar.showSnackbar(friendlyErrorMessage(error))
            }
        }
    }

    suspend fun loadMore() {
        if (loading || !hasMore) return
        loading = true
        try {
            val page = viewModel.fetchSongs(items.size, SONG_PAGE_SIZE)
            val known = items.map { it.id to it.index }.toSet()
            val fresh = page.items.filterNot { it.id to it.index in known }
            if (fresh.isEmpty()) {
                hasMore = false
                total = items.size
            } else {
                items = items + fresh
                total = page.total
                hasMore = page.hasMore
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            errorText = friendlyErrorMessage(error)
        } finally {
            loading = false
        }
    }

    LaunchedEffect(reloadKey) {
        loading = true
        errorText = null
        items = emptyList()
        total = 0
        hasMore = false
        try {
            val page = viewModel.fetchSongs(0, SONG_PAGE_SIZE)
            items = page.items
            total = page.total
            hasMore = page.hasMore
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            errorText = friendlyErrorMessage(error)
        } finally {
            loading = false
        }
    }

    // loading 不能作为 key：loadMore() 一进入就置 loading=true，
    // 若 key 含 loading，effect 会在请求返回前重启并取消在途协程，
    // 翻页结果被丢弃，列表永远停在第一个 SONG_PAGE_SIZE。
    // 在独立 scope 启动，避免滚动改变 lastVisible 时打断在途请求；
    // 防重入交给 loadMore() 内的 `if (loading || !hasMore) return`。
    LaunchedEffect(lastVisible, items.size, hasMore) {
        if (!loading && hasMore && lastVisible >= items.size - 6) {
            scope.launch { loadMore() }
        }
    }

    // 进入全部歌曲页即把当前在播曲目滚动到可见区（无头部，直接是曲目）
    val currentTrackId = nowPlaying?.track?.id
    LaunchedEffect(items, currentTrackId) {
        if (items.isEmpty() || currentTrackId.isNullOrBlank()) return@LaunchedEffect
        val target = items.indexOfFirst { it.id == currentTrackId }
        if (target >= 0) listState.scrollToItem(target)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageHeader(
                title = t.songsTitle,
                onBack = { navController.popBackStack() },
                actions = {
                    Text(
                        t.queueTracks.format(serverInfo?.songCount?.takeIf { it > 0 } ?: items.size),
                        style = MaterialTheme.typography.labelMedium
                    )
                    IconButton(
                        onClick = { runCommand(t.queueAddedCount) { viewModel.queueAllSongs(play = false) } }
                    ) {
                        Icon(
                            Icons.Rounded.PlaylistAdd,
                            contentDescription = t.allSongsToQueue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { runCommand { viewModel.queueAllSongs(play = true) } }
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = t.allSongsPlayAll,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            )
            when {
                errorText != null && items.isEmpty() -> Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = errorText.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                    TextButton(onClick = { reloadKey++ }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(t.retry)
                    }
                }
                items.isEmpty() && !loading -> EmptyState(
                    icon = Icons.Rounded.MusicNote,
                    title = t.noSongsTitle,
                    body = t.noSongsBody
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    itemsIndexed(items = items, key = { index, track -> "$index:${track.id}:${track.index}" }) { _, track ->
                        val isCurrent = nowPlaying?.track?.id == track.id && track.id.isNotBlank()
                        TrackRow(
                            track = track,
                            coverUrl = server?.coverUrl(track.coverId, nowPlaying?.playerId),
                            showCover = true,
                            isCurrent = isCurrent,
                            trailing = {
                                IconButton(onClick = {
                                    runCommand(t.queueAddedCount) { viewModel.queueTrack(track.id) }
                                }) {
                                    Icon(
                                        Icons.Rounded.PlaylistAdd,
                                        contentDescription = t.addToQueue,
                                        modifier = Modifier.size(19.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onLongClick = { trackForPlaylist = track },
                            onClick = { runCommand { viewModel.playTrack(track.id) } }
                        )
                    }
                    if (loading) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        }
                    } else if (hasMore) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                TextButton(onClick = { scope.launch { loadMore() } }) {
                                    Text(t.loadMoreShort.format(items.size))
                                }
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }

    trackForPlaylist?.let { track ->
        AddToPlaylistDialog(
            playlists = playlists,
            onDismiss = { trackForPlaylist = null },
            onPick = { playlist ->
                trackForPlaylist = null
                runCommand(t.addedToPlaylist) { viewModel.addTrackToPlaylist(playlist.id, track) }
            },
            onCreateAndAdd = { name ->
                trackForPlaylist = null
                runCommand(t.addedToPlaylist) {
                    val playlist = viewModel.createCustomPlaylist(name)
                    viewModel.addTrackToPlaylist(playlist.id, track)
                }
            }
        )
    }
}
