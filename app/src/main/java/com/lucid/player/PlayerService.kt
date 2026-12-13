package com.lucid.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.session.MediaSession
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.util.Log
import java.util.concurrent.Executors

/**
 * Dịch vụ phát nhạc nền.
 * - MediaSessionCompat (AndroidX Media) là phiên media chuẩn, gắn vào thông báo MediaStyle
 *   để màn hình khóa, Samsung Now Bar, Xiaomi HyperIsland, OPPO Fluid Cloud... nhận diện được.
 * - Android 16 (API 36+): MediaStyle được giữ nguyên; Live Update tiến trình dùng notification riêng.
 */
class PlayerService : Service() {

    enum class LyricsStatus {
        NONE, LOADING, AVAILABLE, NOT_FOUND, ERROR
    }

    companion object {
        const val ACTION_TOGGLE = "com.lucid.player.TOGGLE"
        const val ACTION_NEXT = "com.lucid.player.NEXT"
        const val ACTION_PREV = "com.lucid.player.PREV"
        const val ACTION_STOP = "com.lucid.player.STOP"

        const val REPEAT_OFF = 0
        const val REPEAT_ALL = 1
        const val REPEAT_ONE = 2

        private const val CHANNEL_ID = "playback"
        private const val NOTIF_ID = 1
        private const val LIVE_UPDATE_NOTIF_ID = 2
        private const val LIVE_UPDATE_INTERVAL_MS = 1_000L
        private const val TAG = "PlayerService"
    }

    inner class LocalBinder : Binder() {
        val service: PlayerService get() = this@PlayerService
    }

    private val binder = LocalBinder()

    /** Activity đăng ký để được báo khi trạng thái đổi (luôn gọi trên luồng chính). */
    var onChange: (() -> Unit)? = null

    var queue: List<Song> = emptyList()
        private set
    var current: Song? = null
        private set
    var art: Bitmap? = null
        private set
    var shuffle = false
        private set
    var repeatMode = REPEAT_OFF
        private set
    var sleepEndsAt = 0L
        private set
    var speedLevel = 0
        private set
    var pitchLevel = 0
        private set
    var lyricsDocument: LyricsDocument? = null
        private set
    var lyricsStatus = LyricsStatus.NONE
        private set

    val isPlaying: Boolean get() = playWhenReady
    val isLoading: Boolean get() = current != null && player != null && !prepared

    private var order = ArrayList<Int>()
    private var cursor = 0
    private var player: MediaPlayer? = null
    private var prepared = false
    private var playWhenReady = false
    private var pendingSeek = 0
    private var errorCount = 0
    private var resumeOnFocus = false
    private var notifyEnabled = false
    private var artToken = 0
    private var lyricsRequestToken = 0

    private lateinit var session: MediaSessionCompat
    private lateinit var audioManager: AudioManager
    private lateinit var notifications: NotificationManager
    private lateinit var prefs: SharedPreferences
    private lateinit var store: LibraryStore
    private lateinit var lyricsRepository: LyricsRepository
    private var focusRequest: AudioFocusRequest? = null

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val lyricsIo = Executors.newSingleThreadExecutor()
    private val liveUpdateRunnable = object : Runnable {
        override fun run() {
            val song = current
            if (Build.VERSION.SDK_INT >= 36 && playWhenReady && prepared && song != null) {
                notifications.notify(LIVE_UPDATE_NOTIF_ID, buildLiveUpdate(song))
                main.postDelayed(this, LIVE_UPDATE_INTERVAL_MS)
            } else {
                notifications.cancel(LIVE_UPDATE_NOTIF_ID)
            }
        }
    }

    private val attrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val sleepRunnable = Runnable {
        sleepEndsAt = 0L
        pause()
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (playWhenReady) pause()
        }
    }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                setVol(1f)
                if (resumeOnFocus) {
                    resumeOnFocus = false
                    play()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnFocus = false
                pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (playWhenReady) {
                    resumeOnFocus = true
                    pauseInternal(false)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> setVol(0.25f)
            else -> {}
        }
    }

    // ------------------------------------------------------------ vòng đời

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        notifications = getSystemService(NotificationManager::class.java)
        prefs = getSharedPreferences("player", MODE_PRIVATE)
        store = LibraryStore(this)
        lyricsRepository = LyricsRepository(contentResolver, filesDir)
        shuffle = prefs.getBoolean("shuffle", false)
        repeatMode = prefs.getInt("repeat", REPEAT_OFF)
        speedLevel = PlaybackTuning.clampLevel(prefs.getInt("speedLevel", 0))
        pitchLevel = PlaybackTuning.clampLevel(prefs.getInt("pitchLevel", 0))

        val channel = NotificationChannel(
            CHANNEL_ID, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW
        )
        channel.setShowBadge(false)
        channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        notifications.createNotificationChannel(channel)

        session = MediaSessionCompat(this, "LucidPlayer")
        session.setFlags(
            MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS
        )
        session.setPlaybackToLocal(AudioManager.STREAM_MUSIC)
        session.setCallback(object : MediaSessionCompat.Callback() {
            override fun onPlay() {
                play()
            }

            override fun onPause() {
                pause()
            }

            override fun onSkipToNext() {
                next()
            }

            override fun onSkipToPrevious() {
                previous()
            }

            override fun onSeekTo(pos: Long) {
                seekTo(pos.toInt())
            }

            override fun onStop() {
                stopAll()
            }
        })
        session.setSessionActivity(openAppIntent())
        session.isActive = true

        registerReceiver(noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> toggle()
            ACTION_NEXT -> next()
            ACTION_PREV -> previous()
            ACTION_STOP -> stopAll()
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!playWhenReady) stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        savePosition()
        main.removeCallbacks(sleepRunnable)
        main.removeCallbacks(liveUpdateRunnable)
        notifications.cancel(LIVE_UPDATE_NOTIF_ID)
        try {
            unregisterReceiver(noisyReceiver)
        } catch (e: Exception) {
        }
        abandonFocusRequest()
        releasePlayer()
        session.isActive = false
        session.release()
        io.shutdownNow()
        lyricsIo.shutdownNow()
        super.onDestroy()
    }

    // ------------------------------------------------------------ hàng chờ

    /** Dùng khi mở app: nạp danh sách và chuẩn bị bài nghe gần nhất (chưa phát). */
    fun setQueue(songs: List<Song>) {
        queue = songs
        if (songs.isEmpty()) {
            notifyChange()
            return
        }
        val lastId = prefs.getLong("lastId", -1L)
        var idx = songs.indexOfFirst { it.id == lastId }
        if (idx < 0) idx = 0
        rebuildOrder(idx)
        load(songs[idx], false, if (songs[idx].id == lastId) prefs.getInt("pos", 0) else 0)
    }

    /** Phát bài ở vị trí index trong danh sách songs. */
    fun playFrom(songs: List<Song>, index: Int) {
        if (index < 0 || index >= songs.size) return
        queue = songs
        rebuildOrder(index)
        errorCount = 0
        load(songs[index], true)
    }

    /** Bật ngẫu nhiên và phát một bài bất kỳ trong danh sách. */
    fun playShuffled(songs: List<Song>) {
        if (songs.isEmpty()) return
        shuffle = true
        prefs.edit().putBoolean("shuffle", true).apply()
        playFrom(songs, (0 until songs.size).random())
    }

    /** Hàng chờ theo đúng thứ tự sẽ phát. */
    fun queueInPlayOrder(): List<Song> {
        val out = ArrayList<Song>()
        for (i in order) {
            if (i >= 0 && i < queue.size) out.add(queue[i])
        }
        return out
    }

    private fun rebuildOrder(currentIndex: Int) {
        if (queue.isEmpty()) {
            order = ArrayList()
            cursor = 0
            return
        }
        if (shuffle) {
            val rest = queue.indices.filter { it != currentIndex }.shuffled()
            order = ArrayList<Int>().apply {
                add(currentIndex)
                addAll(rest)
            }
            cursor = 0
        } else {
            order = ArrayList(queue.indices.toList())
            cursor = currentIndex
        }
    }

    fun toggleShuffle() {
        shuffle = !shuffle
        val cur = if (cursor in order.indices) order[cursor] else 0
        rebuildOrder(cur)
        prefs.edit().putBoolean("shuffle", shuffle).apply()
        syncSystem()
        notifyChange()
    }

    fun cycleRepeat() {
        repeatMode = (repeatMode + 1) % 3
        prefs.edit().putInt("repeat", repeatMode).apply()
        syncSystem()
        notifyChange()
    }

    fun adjustSpeed(delta: Int): Boolean {
        if (delta !in -1..1) return false
        val nextLevel = PlaybackTuning.clampLevel(speedLevel + delta)
        if (nextLevel == speedLevel) return true
        return setPlaybackTuning(nextLevel, pitchLevel)
    }

    fun adjustPitch(delta: Int): Boolean {
        if (delta !in -1..1) return false
        val nextLevel = PlaybackTuning.clampLevel(pitchLevel + delta)
        if (nextLevel == pitchLevel) return true
        return setPlaybackTuning(speedLevel, nextLevel)
    }

    private fun setPlaybackTuning(newSpeedLevel: Int, newPitchLevel: Int): Boolean {
        val activePlayer = player
        if (prepared && activePlayer != null && !applyPlaybackTuning(
                activePlayer,
                newSpeedLevel,
                newPitchLevel
            )
        ) {
            return false
        }
        speedLevel = newSpeedLevel
        pitchLevel = newPitchLevel
        prefs.edit()
            .putInt("speedLevel", speedLevel)
            .putInt("pitchLevel", pitchLevel)
            .apply()
        syncSystem()
        notifyChange()
        return true
    }

    private fun applyPlaybackTuning(
        target: MediaPlayer,
        speed: Int = speedLevel,
        pitch: Int = pitchLevel
    ): Boolean {
        return try {
            target.playbackParams = PlaybackParams()
                .setSpeed(PlaybackTuning.speedMultiplier(speed))
                .setPitch(PlaybackTuning.pitchMultiplier(pitch))
            true
        } catch (error: IllegalArgumentException) {
            Log.e(TAG, "Invalid playback speed or pitch", error)
            false
        } catch (error: IllegalStateException) {
            Log.e(TAG, "Could not apply playback speed or pitch", error)
            false
        }
    }

    // ------------------------------------------------------------ hẹn giờ + hiệu ứng

    fun startSleepTimer(minutes: Int) {
        cancelSleepTimer()
        if (minutes <= 0) return
        val ms = minutes * 60_000L
        sleepEndsAt = SystemClock.elapsedRealtime() + ms
        main.postDelayed(sleepRunnable, ms)
    }

    fun cancelSleepTimer() {
        main.removeCallbacks(sleepRunnable)
        sleepEndsAt = 0L
    }

    fun audioSessionId(): Int {
        return try {
            player?.audioSessionId ?: 0
        } catch (e: IllegalStateException) {
            0
        }
    }

    // ------------------------------------------------------------ điều khiển

    fun toggle() {
        if (playWhenReady) pause() else play()
    }

    fun play() {
        if (current == null) return
        if (!requestFocus()) return
        notifyEnabled = true
        playWhenReady = true
        if (prepared) {
            try {
                player?.start()
            } catch (e: IllegalStateException) {
            }
        }
        syncSystem()
        notifyChange()
    }

    fun pause() {
        pauseInternal(true)
    }

    private fun pauseInternal(release: Boolean) {
        playWhenReady = false
        if (prepared) {
            try {
                player?.pause()
            } catch (e: IllegalStateException) {
            }
        }
        if (release) {
            resumeOnFocus = false
            abandonFocusRequest()
        }
        savePosition()
        syncSystem()
        notifyChange()
    }

    fun next(auto: Boolean = false) {
        if (queue.isEmpty() || order.isEmpty()) return
        val p = player
        if (auto && repeatMode == REPEAT_ONE && p != null) {
            try {
                p.seekTo(0)
                p.start()
            } catch (e: IllegalStateException) {
            }
            notifyChange()
            return
        }
        var n = cursor + 1
        if (n >= order.size) {
            if (auto && repeatMode == REPEAT_OFF) {
                cursor = 0
                load(queue[order[0]], false)
                return
            }
            n = 0
        }
        cursor = n
        load(queue[order[n]], true)
    }

    fun previous() {
        if (queue.isEmpty() || order.isEmpty()) return
        if (position() > 3000) {
            seekTo(0)
            return
        }
        cursor = if (cursor - 1 < 0) order.size - 1 else cursor - 1
        load(queue[order[cursor]], true)
    }

    fun seekTo(ms: Int) {
        if (prepared) {
            try {
                player?.seekTo(ms)
            } catch (e: IllegalStateException) {
            }
        } else {
            pendingSeek = ms
        }
        updateState()
        notifyChange()
    }

    fun position(): Int {
        if (!prepared) return pendingSeek
        return try {
            player?.currentPosition ?: 0
        } catch (e: IllegalStateException) {
            0
        }
    }

    fun duration(): Int {
        if (prepared) {
            val d = try {
                player?.duration ?: 0
            } catch (e: IllegalStateException) {
                0
            }
            if (d > 0) return d
        }
        return (current?.durationMs ?: 0L).toInt()
    }

    fun savePosition() {
        val s = current ?: return
        prefs.edit().putLong("lastId", s.id).putInt("pos", position()).apply()
    }

    fun findLyricsOnline() {
        current?.let { requestLyrics(it, forceOnline = true) }
    }

    fun importLyrics(songId: Long, uri: Uri) {
        if (songId < 0L) return
        val isCurrentSong = current?.id == songId
        val token = if (isCurrentSong) ++lyricsRequestToken else -1
        if (isCurrentSong) {
            lyricsStatus = LyricsStatus.LOADING
            lyricsDocument = null
            notifyChange()
        }
        lyricsIo.execute {
            try {
                val document = lyricsRepository.importFile(songId, uri)
                main.post {
                    if (isCurrentSong && token == lyricsRequestToken && current?.id == songId) {
                        lyricsDocument = document
                        lyricsStatus = LyricsStatus.AVAILABLE
                        notifyChange()
                    }
                }
            } catch (e: Exception) {
                main.post {
                    if (isCurrentSong && token == lyricsRequestToken && current?.id == songId) {
                        lyricsStatus = LyricsStatus.ERROR
                        notifyChange()
                    }
                }
            }
        }
    }

    private fun stopAll() {
        pauseInternal(true)
        stopForeground(STOP_FOREGROUND_REMOVE)
        notifications.cancel(NOTIF_ID)
        notifyEnabled = false
        notifyChange()
        stopSelf()
    }

    // ------------------------------------------------------------ MediaPlayer

    private fun load(song: Song, play: Boolean, startPos: Int = 0) {
        releasePlayer()
        current = song
        prepared = false
        playWhenReady = play
        pendingSeek = startPos
        art = null
        if (play) {
            notifyEnabled = true
            store.pushRecent(song.id)
            if (!requestFocus()) playWhenReady = false
        } else {
            resumeOnFocus = false
            abandonFocusRequest()
        }
        savePosition()

        val p = MediaPlayer()
        player = p
        p.setAudioAttributes(attrs)
        p.setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
        p.setOnPreparedListener { mp ->
            if (player === mp) {
                prepared = true
                errorCount = 0
                if (!applyPlaybackTuning(mp)) {
                    Log.e(TAG, "Using device defaults for playback speed and pitch")
                }
                if (pendingSeek > 0) mp.seekTo(pendingSeek)
                if (playWhenReady) mp.start()
                updateMetadata()
                syncSystem()
                notifyChange()
            }
        }
        p.setOnCompletionListener { mp ->
            if (player === mp) next(true)
        }
        p.setOnErrorListener { mp, _, _ ->
            if (player === mp) handleError()
            true
        }
        try {
            p.setDataSource(applicationContext, song.uri)
            p.prepareAsync()
        } catch (e: Exception) {
            handleError()
        }

        loadArt(song)
        requestLyrics(song, forceOnline = false)
        updateMetadata()
        syncSystem()
        notifyChange()
    }

    private fun handleError() {
        errorCount++
        releasePlayer()
        if (playWhenReady && errorCount < maxOf(order.size, 1)) {
            main.post { next(true) }
        } else {
            playWhenReady = false
            syncSystem()
            notifyChange()
        }
    }

    private fun releasePlayer() {
        val p = player
        player = null
        prepared = false
        if (p != null) {
            try {
                p.release()
            } catch (e: Exception) {
            }
        }
    }

    private fun setVol(v: Float) {
        try {
            player?.setVolume(v, v)
        } catch (e: IllegalStateException) {
        }
    }

    private fun loadArt(song: Song) {
        val token = ++artToken
        io.execute {
            val bmp = ArtLoader.load(applicationContext, song)
            main.post {
                if (token == artToken) {
                    art = bmp
                    updateMetadata()
                    syncSystem()
                    notifyChange()
                }
            }
        }
    }

    private fun requestLyrics(song: Song, forceOnline: Boolean) {
        val token = ++lyricsRequestToken
        lyricsDocument = null
        lyricsStatus = LyricsStatus.LOADING
        notifyChange()
        lyricsIo.execute {
            try {
                val cached = if (forceOnline) null else lyricsRepository.read(song.id)
                val document = cached ?: lyricsRepository.fetchOnline(song)
                if (document != null && cached == null) lyricsRepository.cache(song.id, document)
                main.post {
                    if (token == lyricsRequestToken && current?.id == song.id) {
                        lyricsDocument = document
                        lyricsStatus = if (document == null) {
                            LyricsStatus.NOT_FOUND
                        } else {
                            LyricsStatus.AVAILABLE
                        }
                        notifyChange()
                    }
                }
            } catch (e: Exception) {
                main.post {
                    if (token == lyricsRequestToken && current?.id == song.id) {
                        lyricsStatus = LyricsStatus.ERROR
                        notifyChange()
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ audio focus

    private fun requestFocus(): Boolean {
        var req = focusRequest
        if (req == null) {
            req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(focusListener, main)
                .build()
            focusRequest = req
        }
        return audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocusRequest() {
        val req = focusRequest
        if (req != null) audioManager.abandonAudioFocusRequest(req)
    }

    // ------------------------------------------------------------ MediaSession + thông báo

    /** Đẩy đầy đủ MediaMetadata (tên bài, ca sĩ, album, thời lượng, ảnh bìa) cho hệ thống và OEM. */
    private fun updateMetadata() {
        val song = current
        if (song == null) {
            session.setMetadata(null)
            return
        }
        val b = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, song.id.toString())
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, song.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, song.artist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, song.album)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM_ARTIST, song.artist)
            .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, song.title)
            .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, song.artist)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, duration().toLong())
            .putLong(MediaMetadataCompat.METADATA_KEY_TRACK_NUMBER, (cursor + 1).toLong())
            .putLong(MediaMetadataCompat.METADATA_KEY_NUM_TRACKS, queue.size.toLong())
        val a = art
        if (a != null) {
            b.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, a)
            b.putBitmap(MediaMetadataCompat.METADATA_KEY_ART, a)
            b.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, a)
        }
        session.setMetadata(b.build())
    }

    private fun updateState() {
        if (current == null) {
            session.setPlaybackState(
                PlaybackStateCompat.Builder()
                    .setState(PlaybackStateCompat.STATE_NONE, 0L, 0f)
                    .build()
            )
            return
        }
        val state = when {
            playWhenReady && isLoading -> PlaybackStateCompat.STATE_BUFFERING
            playWhenReady -> PlaybackStateCompat.STATE_PLAYING
            else -> PlaybackStateCompat.STATE_PAUSED
        }
        val actions = PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or PlaybackStateCompat.ACTION_SEEK_TO or
            PlaybackStateCompat.ACTION_STOP
        val speed = if (state == PlaybackStateCompat.STATE_PLAYING) {
            PlaybackTuning.speedMultiplier(speedLevel)
        } else {
            0f
        }
        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(state, position().toLong(), speed, SystemClock.elapsedRealtime())
                .build()
        )
        session.setShuffleMode(
            if (shuffle) PlaybackStateCompat.SHUFFLE_MODE_ALL else PlaybackStateCompat.SHUFFLE_MODE_NONE
        )
        session.setRepeatMode(
            when (repeatMode) {
                REPEAT_ALL -> PlaybackStateCompat.REPEAT_MODE_ALL
                REPEAT_ONE -> PlaybackStateCompat.REPEAT_MODE_ONE
                else -> PlaybackStateCompat.REPEAT_MODE_NONE
            }
        )
    }

    private fun syncSystem() {
        updateState()
        syncLiveUpdate(current)
        val song = current ?: return
        if (!notifyEnabled) return
        val n = buildNotification(song)
        if (playWhenReady) {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                } else {
                    startForeground(NOTIF_ID, n)
                }
            } catch (e: Exception) {
                notifications.notify(NOTIF_ID, n)
            }
        } else {
            stopForeground(STOP_FOREGROUND_DETACH)
            notifications.notify(NOTIF_ID, n)
        }
    }

    private fun openAppIntent(): PendingIntent =
        PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun servicePI(action: String): PendingIntent =
        PendingIntent.getService(
            this, action.hashCode(),
            Intent(this, PlayerService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun buildNotification(song: Song): Notification {
        // Cầu nối: MediaSessionCompat.Token -> MediaSession.Token (framework) cho Notification.MediaStyle
        val frameworkToken = session.sessionToken.token as MediaSession.Token

        val b = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(song.title)
            .setContentText(song.artist)
            .setSubText(song.album)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setContentIntent(openAppIntent())
            .setDeleteIntent(servicePI(ACTION_STOP))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(playWhenReady)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_prev),
                    getString(R.string.act_prev), servicePI(ACTION_PREV)
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, if (playWhenReady) R.drawable.ic_pause else R.drawable.ic_play),
                    getString(R.string.act_toggle), servicePI(ACTION_TOGGLE)
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_next),
                    getString(R.string.act_next), servicePI(ACTION_NEXT)
                ).build()
            )
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(frameworkToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        val a = art
        if (a != null) b.setLargeIcon(a)
        return b.build()
    }

    private fun syncLiveUpdate(song: Song?) {
        main.removeCallbacks(liveUpdateRunnable)
        if (Build.VERSION.SDK_INT >= 36 && playWhenReady && prepared && song != null) {
            notifications.notify(LIVE_UPDATE_NOTIF_ID, buildLiveUpdate(song))
            main.postDelayed(liveUpdateRunnable, LIVE_UPDATE_INTERVAL_MS)
        } else {
            notifications.cancel(LIVE_UPDATE_NOTIF_ID)
        }
    }

    private fun buildLiveUpdate(song: Song): Notification {
        val durationMs = duration().coerceAtLeast(1)
        val progress = ((position().toLong() * 1_000L) / durationMs)
            .toInt()
            .coerceIn(0, 1_000)
        val style = Notification.ProgressStyle()
            .setProgress(progress)
            .setProgressTrackerIcon(Icon.createWithResource(this, R.drawable.ic_audio_wave))

        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(song.title)
            .setContentText(song.artist)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setContentIntent(openAppIntent())
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(true)
            .setLargeIcon(art)
            .setStyle(style)
            .addExtras(Bundle().apply {
                putBoolean("android.requestPromotedOngoing", true)
                putCharSequence("android.shortCriticalText", getString(R.string.chip_playing))
            })
            .build()
    }

    private fun notifyChange() {
        onChange?.invoke()
    }
}
