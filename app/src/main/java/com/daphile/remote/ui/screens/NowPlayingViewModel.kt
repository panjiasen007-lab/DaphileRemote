package com.daphile.remote.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.daphile.remote.DaphileApp
import com.daphile.remote.data.model.HostPowerAction
import com.daphile.remote.data.model.Lyrics
import com.daphile.remote.data.model.SleepAction
import com.daphile.remote.data.model.Track
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class NowPlayingViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as DaphileApp).graph.repository

    val nowPlaying = repository.nowPlaying
    val players = repository.players
    val currentPlayerId = repository.currentPlayerId
    val server = repository.server
    val connection = repository.connection
    val sleepRemaining = repository.sleepRemaining
    val serverInfo = repository.serverInfo
    val wakeState = repository.wakeState
    val hostType = repository.hostType

    private var volumeJob: Job? = null
    private var pendingVolume: Int? = null
    private var lyricsJob: Job? = null

    private val _coverOverride = MutableStateFlow<String?>(null)
    val coverOverride = _coverOverride.asStateFlow()

    private val _lyrics = MutableStateFlow<Lyrics?>(null)
    val lyrics = _lyrics.asStateFlow()

    private val _lyricsLoading = MutableStateFlow(false)
    val lyricsLoading = _lyricsLoading.asStateFlow()

    private val _favorite = MutableStateFlow(false)
    val favorite = _favorite.asStateFlow()

    init {
        viewModelScope.launch {
            repository.nowPlaying
                .map { it?.track?.id }
                .distinctUntilChanged()
                .collect { trackId ->
                    _coverOverride.value = null
                    _favorite.value = false
                    val track = repository.nowPlaying.value?.track
                    if (track != null) {
                        loadLyrics(track)
                    } else {
                        lyricsJob?.cancel()
                        _lyrics.value = null
                        _lyricsLoading.value = false
                    }
                }
        }
    }

    private fun loadLyrics(track: Track) {
        lyricsJob?.cancel()
        _lyrics.value = null
        _lyricsLoading.value = true
        lyricsJob = viewModelScope.launch {
            val result = runCatching { repository.lyricsForTrack(track) }.getOrNull()
            _lyrics.value = result
            _lyricsLoading.value = false
        }
    }

    fun refreshLyrics() {
        repository.nowPlaying.value?.track?.let { loadLyrics(it) }
    }

    suspend fun matchCover(force: Boolean = true): Boolean {
        val track = nowPlaying.value?.track ?: return false
        val url = repository.resolveOnlineCover(track, force) ?: return false
        _coverOverride.value = url
        return true
    }

    fun selectPlayer(playerId: String) = repository.selectPlayer(playerId)

    fun onVolumeChange(value: Int) {
        pendingVolume = value
        volumeJob?.cancel()
        volumeJob = viewModelScope.launch {
            delay(200)
            sendPendingVolume()
        }
    }

    fun flushVolume() {
        volumeJob?.cancel()
        volumeJob = viewModelScope.launch { sendPendingVolume() }
    }

    private suspend fun sendPendingVolume() {
        val value = pendingVolume ?: return
        pendingVolume = null
        runCatching { repository.setVolume(value) }
    }

    suspend fun playPause() = repository.playPause()
    suspend fun play() = repository.play()
    suspend fun pause() = repository.pause()
    suspend fun stop() = repository.stop()
    suspend fun next() = repository.next()
    suspend fun previous() = repository.previous()
    suspend fun seekTo(seconds: Double) = repository.seekTo(seconds)
    suspend fun toggleMute() = repository.toggleMute()
    suspend fun setShuffle(enabled: Boolean) = repository.setShuffle(enabled)
    suspend fun setRepeat(value: Int) = repository.setRepeat(value)
    suspend fun setPlayerPower(on: Boolean) {
        val playerId = currentPlayerId.value ?: return
        repository.setPlayerPower(playerId, on)
    }

    suspend fun hostPower(action: HostPowerAction) = repository.hostPower(action)

    suspend fun wakeHost() = repository.wakeHost()

    suspend fun playQueueIndex(index: Int) = repository.playQueueIndex(index)
    suspend fun removeQueueItem(index: Int) = repository.removeQueueItem(index)
    suspend fun clearQueue() = repository.clearQueue()
    suspend fun saveQueueAsPlaylist(name: String) = repository.saveQueueAsCustomPlaylist(name)

    suspend fun addCurrentFavorite() {
        repository.addCurrentFavorite()
        _favorite.value = true
    }

    suspend fun startSleepTimer(minutes: Int, action: SleepAction) =
        repository.startSleepTimer(minutes, action)
    suspend fun cancelSleepTimer() = repository.cancelSleepTimer()
}
