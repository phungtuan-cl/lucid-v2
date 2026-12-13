package com.lucid.player

import android.Manifest
import android.accounts.Account
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.ServiceConnection
import android.content.res.ColorStateList
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaScannerConnection
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.ArrayAdapter
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

class MainActivity : Activity() {

    private companion object {
        const val REQ_PERMS = 1
        const val REQ_LYRICS_FILE = 2
        const val REQ_YOUTUBE_SIGN_IN = 3
        const val REQ_YOUTUBE_AUTH = 4
        const val REQ_APPEARANCE_BACKGROUND = 5
        const val REQ_APPEARANCE_LOGO = 6
        const val YOUTUBE_MENU_ID = 4
        const val APPEARANCE_MENU_ID = 5
        const val DISCORD_MENU_ID = 6
        const val CUSTOM_SHORTCUT_ID = "lucid-player-custom-logo"
        const val TAB_LISTS = 0
        const val TAB_SONGS = 1
        const val TAB_ARTISTS = 2
        const val TAB_ALBUMS = 3
        val AUDIO_EXT = arrayOf(".mp3", ".m4a", ".aac", ".flac", ".wav", ".ogg", ".opus", ".wma", ".amr", ".mid")
    }

    // ---------------------------------------------------------------- trạng thái
    private var service: PlayerService? = null
    private var songs: List<Song> = emptyList()
    private lateinit var store: LibraryStore
    private lateinit var appearanceStore: AppearanceStore
    private lateinit var discordSettingsStore: DiscordSettingsStore
    private lateinit var youtubeStore: YouTubeMusicStore
    private lateinit var audio: AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private val youtubeExecutor = Executors.newSingleThreadExecutor()
    private val youtubeRepository = YouTubeMusicRepository()
    private val lyricsRepository by lazy { LyricsRepository(contentResolver, filesDir) }
    private var pendingYouTubeAccount: GoogleSignInAccount? = null
    private var youtubeTracksInDetail: List<YouTubeTrack> = emptyList()

    private var tabIndex = TAB_LISTS
    private var searching = false
    private var detailOpen = false
    private var scanOpen = false
    private var nowOpen = false
    private var scanning = false
    private var detailSongs: List<Song> = emptyList()
    private var backCallback: Any? = null

    private var seeking = false
    private var volumeTouching = false
    private var shownArt: Bitmap? = null
    private var lastPlayingId = -1L
    private var lastLyricsSongId = -1L
    private var lastLyricsLine = Int.MIN_VALUE
    private var lastLyricsStatus = PlayerService.LyricsStatus.NONE
    private var pendingLyricsSongId = -1L
    private var pendingLyricsUri: Uri? = null

    // ---------------------------------------------------------------- views: gốc + trang chủ
    private lateinit var root: FrameLayout
    private lateinit var customBackground: ImageView
    private lateinit var backgroundScrim: View
    private lateinit var homeRoot: View
    private lateinit var titleBar: View
    private lateinit var customLogo: ImageView
    private lateinit var searchBar: View
    private lateinit var searchInput: EditText
    private lateinit var btnSearch: ImageButton
    private lateinit var btnMenu: ImageButton
    private lateinit var btnSearchCancel: TextView
    private lateinit var tabs: LinearLayout
    private lateinit var tabIndicator: View
    private lateinit var tabViews: List<TextView>
    private lateinit var listLists: ListView
    private lateinit var listSongs: ListView
    private lateinit var listArtists: ListView
    private lateinit var listAlbums: ListView
    private lateinit var listSearch: ListView
    private lateinit var emptyText: TextView
    private lateinit var songsCount: TextView
    private lateinit var artistsCount: TextView
    private lateinit var albumsCount: TextView

    private lateinit var adLists: SongAdapter
    private lateinit var adSongs: SongAdapter
    private lateinit var adArtists: SongAdapter
    private lateinit var adAlbums: SongAdapter
    private lateinit var adSearch: SongAdapter
    private lateinit var adDetail: SongAdapter

    // ---------------------------------------------------------------- views: mini player
    private lateinit var miniPlayer: View
    private lateinit var miniProgress: ProgressBar
    private lateinit var miniArt: ImageView
    private lateinit var miniTitle: TextView
    private lateinit var miniArtist: TextView
    private lateinit var miniPlay: ImageButton
    private lateinit var miniNext: ImageButton
    private lateinit var miniQueue: ImageButton

    // ---------------------------------------------------------------- views: chi tiết
    private lateinit var detailRoot: View
    private lateinit var detailBack: ImageButton
    private lateinit var detailTitle: TextView
    private lateinit var detailInfo: View
    private lateinit var detailCover: ImageView
    private lateinit var detailName: TextView
    private lateinit var detailSub: TextView
    private lateinit var detailCount: TextView
    private lateinit var btnPlayAll: TextView
    private lateinit var detailList: ListView
    private lateinit var detailEmpty: TextView

    // ---------------------------------------------------------------- views: quét nhạc
    private lateinit var scanRoot: View
    private lateinit var scanHeader: View
    private lateinit var scanBack: ImageButton
    private lateinit var scanNote: ImageView
    private lateinit var scanSpinner: ProgressBar
    private lateinit var scanStatus: TextView
    private lateinit var scanFilter: Switch
    private lateinit var scanSkipRow: View
    private lateinit var scanButton: TextView

    // ---------------------------------------------------------------- views: đang phát (bản đầu)
    private lateinit var nowRoot: View
    private lateinit var nowTopBar: View
    private lateinit var btnCollapse: ImageButton
    private lateinit var glow: GlowBackground
    private lateinit var cover: ImageView
    private lateinit var avatar: ImageView
    private lateinit var tvTitle: TextView
    private lateinit var tvArtist: TextView
    private lateinit var seek: SeekBar
    private lateinit var timeNow: TextView
    private lateinit var timeTotal: TextView
    private lateinit var btnShuffle: ImageButton
    private lateinit var btnPrev: ImageButton
    private lateinit var btnPlay: ImageButton
    private lateinit var btnNext: ImageButton
    private lateinit var btnRepeat: ImageButton
    private lateinit var btnAdd: ImageButton
    private lateinit var volume: SeekBar
    private lateinit var btnLyricsOnline: TextView
    private lateinit var btnLyricsImport: TextView
    private lateinit var lyricsStatusText: TextView
    private lateinit var lyricsText: TextView
    private lateinit var lyricsScroll: ScrollView

    private fun <T : View> v(id: Int): T = findViewById(id)

    // ---------------------------------------------------------------- kết nối service
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val s = (binder as PlayerService.LocalBinder).service
            service = s
            s.onChange = { render() }
            pendingLyricsUri?.let { uri ->
                s.importLyrics(pendingLyricsSongId, uri)
                pendingLyricsUri = null
            }
            s.refreshDiscordPresence()
            ensureQueue()
            render()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            val s = service
            if (s != null && s.current != null) {
                val pos = s.position()
                if (miniPlayer.visibility == View.VISIBLE) miniProgress.progress = pos
                if (nowOpen && !seeking) {
                    seek.progress = pos
                    timeNow.text = formatTime(pos)
                }
                updateLyrics(s, pos)
            }
            if (nowOpen && !volumeTouching) {
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                if (max > 0) volume.progress = audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max
            }
            handler.postDelayed(this, 400)
        }
    }

    // ================================================================ vòng đời

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupEdgeToEdge()
        setContentView(R.layout.activity_main)
        volumeControlStream = AudioManager.STREAM_MUSIC
        audio = getSystemService(AudioManager::class.java)
        store = LibraryStore(this)
        appearanceStore = AppearanceStore(this)
        discordSettingsStore = DiscordSettingsStore(this)
        youtubeStore = YouTubeMusicStore(this)

        bindViews()
        setupInsets()
        setupHome()
        setupDetail()
        setupScan()
        setupNowPlaying()

        showTab(TAB_LISTS)
        applyAppearance()
        renderLibrary()

        // Xin quyền ngay khi mở app: đọc nhạc + (Android 13+) POST_NOTIFICATIONS
        if (savedInstanceState == null) requestStartupPermissions()
        if (hasAudioPermission()) refreshLibrary(null)
    }

    override fun onStart() {
        super.onStart()
        startService(Intent(this, PlayerService::class.java))
        bindService(Intent(this, PlayerService::class.java), connection, Context.BIND_AUTO_CREATE)
        handler.post(tick)
        if (songs.isEmpty() && hasAudioPermission()) refreshLibrary(null)
    }

    override fun onStop() {
        handler.removeCallbacks(tick)
        service?.savePosition()
        service?.onChange = null
        service = null
        try {
            unbindService(connection)
        } catch (e: IllegalArgumentException) {
        }
        super.onStop()
    }

    override fun onDestroy() {
        unregisterBackCallback()
        youtubeExecutor.shutdownNow()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_LYRICS_FILE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val currentService = service
            if (currentService == null) {
                pendingLyricsUri = uri
            } else {
                currentService.importLyrics(pendingLyricsSongId, uri)
            }
            return
        }
        if (requestCode == REQ_APPEARANCE_BACKGROUND || requestCode == REQ_APPEARANCE_LOGO) {
            if (resultCode != RESULT_OK) return
            val uri = data?.data ?: return
            val slot = if (requestCode == REQ_APPEARANCE_BACKGROUND) {
                AppearanceImageSlot.BACKGROUND
            } else {
                AppearanceImageSlot.LOGO
            }
            try {
                val file = appearanceStore.importImage(contentResolver, uri, slot)
                applyAppearance()
                if (slot == AppearanceImageSlot.LOGO) {
                    AppearanceImage.decode(file, 512)?.let(::createOrUpdateHomeShortcut)
                }
                Toast.makeText(this, R.string.appearance_image_saved, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(
                    this,
                    e.message ?: getString(R.string.appearance_image_error),
                    Toast.LENGTH_LONG
                ).show()
            }
            return
        }
        if (requestCode == REQ_YOUTUBE_SIGN_IN) {
            if (resultCode != RESULT_OK || data == null) {
                Toast.makeText(this, R.string.youtube_sign_in_cancelled, Toast.LENGTH_LONG).show()
                return
            }
            try {
                val account = GoogleSignIn.getSignedInAccountFromIntent(data)
                    .getResult(ApiException::class.java)
                pendingYouTubeAccount = account
                Toast.makeText(this, R.string.youtube_sign_in_success, Toast.LENGTH_SHORT).show()
                requestYouTubeAuthorization(account)
            } catch (e: ApiException) {
                Toast.makeText(
                    this,
                    getString(
                        R.string.youtube_sign_in_error,
                        e.statusCode,
                        GoogleSignInStatusCodes.getStatusCodeString(e.statusCode)
                    ),
                    Toast.LENGTH_LONG
                ).show()
            }
            return
        }
        if (requestCode == REQ_YOUTUBE_AUTH) {
            if (resultCode != RESULT_OK) {
                Toast.makeText(this, R.string.youtube_permission_cancelled, Toast.LENGTH_LONG).show()
                return
            }
            val account = pendingYouTubeAccount
            if (account == null) {
                Toast.makeText(this, R.string.youtube_account_missing, Toast.LENGTH_LONG).show()
                return
            }
            try {
                val result = Identity.getAuthorizationClient(this)
                    .getAuthorizationResultFromIntent(data)
                syncYouTubePlaylists(account, result)
            } catch (e: ApiException) {
                showYouTubeAuthorizationError(e)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun setupEdgeToEdge() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    // ================================================================ quyền

    private fun audioPermission(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    private fun hasAudioPermission(): Boolean =
        checkSelfPermission(audioPermission()) == PackageManager.PERMISSION_GRANTED

    private fun requestStartupPermissions() {
        val need = ArrayList<String>()
        if (!hasAudioPermission()) need.add(audioPermission())
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            need.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), REQ_PERMS)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (hasAudioPermission()) refreshLibrary(null) else updateEmpty()
    }

    // ================================================================ khởi tạo view

    private fun bindViews() {
        root = v(R.id.root)
        customBackground = v(R.id.customBackground)
        backgroundScrim = v(R.id.backgroundScrim)
        homeRoot = v(R.id.homeRoot)
        titleBar = v(R.id.titleBar)
        customLogo = v(R.id.customLogo)
        searchBar = v(R.id.searchBar)
        searchInput = v(R.id.searchInput)
        btnSearch = v(R.id.btnSearch)
        btnMenu = v(R.id.btnMenu)
        btnSearchCancel = v(R.id.btnSearchCancel)
        tabs = v(R.id.tabs)
        tabIndicator = v(R.id.tabIndicator)
        tabViews = listOf(
            v<TextView>(R.id.tabLists), v<TextView>(R.id.tabSongs),
            v<TextView>(R.id.tabArtists), v<TextView>(R.id.tabAlbums)
        )
        listLists = v(R.id.listLists)
        listSongs = v(R.id.listSongs)
        listArtists = v(R.id.listArtists)
        listAlbums = v(R.id.listAlbums)
        listSearch = v(R.id.listSearch)
        emptyText = v(R.id.emptyText)

        miniPlayer = v(R.id.miniPlayer)
        miniProgress = v(R.id.miniProgress)
        miniArt = v(R.id.miniArt)
        miniTitle = v(R.id.miniTitle)
        miniArtist = v(R.id.miniArtist)
        miniPlay = v(R.id.miniPlay)
        miniNext = v(R.id.miniNext)
        miniQueue = v(R.id.miniQueue)

        detailRoot = v(R.id.detailRoot)
        detailBack = v(R.id.detailBack)
        detailTitle = v(R.id.detailTitle)
        detailInfo = v(R.id.detailInfo)
        detailCover = v(R.id.detailCover)
        detailName = v(R.id.detailName)
        detailSub = v(R.id.detailSub)
        detailCount = v(R.id.detailCount)
        btnPlayAll = v(R.id.btnPlayAll)
        detailList = v(R.id.detailList)
        detailEmpty = v(R.id.detailEmpty)

        scanRoot = v(R.id.scanRoot)
        scanHeader = v(R.id.scanHeader)
        scanBack = v(R.id.scanBack)
        scanNote = v(R.id.scanNote)
        scanSpinner = v(R.id.scanSpinner)
        scanStatus = v(R.id.scanStatus)
        scanFilter = v(R.id.scanFilter)
        scanSkipRow = v(R.id.scanSkipRow)
        scanButton = v(R.id.scanButton)

        nowRoot = v(R.id.nowRoot)
        nowTopBar = v(R.id.nowTopBar)
        btnCollapse = v(R.id.btnCollapse)
        glow = v(R.id.glow)
        cover = v(R.id.cover)
        avatar = v(R.id.avatar)
        tvTitle = v(R.id.title)
        tvArtist = v(R.id.artist)
        seek = v(R.id.seek)
        timeNow = v(R.id.timeNow)
        timeTotal = v(R.id.timeTotal)
        btnShuffle = v(R.id.btnShuffle)
        btnPrev = v(R.id.btnPrev)
        btnPlay = v(R.id.btnPlay)
        btnNext = v(R.id.btnNext)
        btnRepeat = v(R.id.btnRepeat)
        btnAdd = v(R.id.btnAdd)
        volume = v(R.id.volume)
        btnLyricsOnline = v(R.id.btnLyricsOnline)
        btnLyricsImport = v(R.id.btnLyricsImport)
        lyricsStatusText = v(R.id.lyricsStatus)
        lyricsText = v(R.id.lyricsText)
        lyricsScroll = v(R.id.lyricsScroll)

        adLists = SongAdapter(this)
        adSongs = SongAdapter(this)
        adArtists = SongAdapter(this)
        adAlbums = SongAdapter(this)
        adSearch = SongAdapter(this)
        adDetail = SongAdapter(this)
    }

    @Suppress("DEPRECATION")
    private fun pinInsets(view: View, withIme: Boolean, topOnly: Boolean) {
        val bl = view.paddingLeft
        val bt = view.paddingTop
        val br = view.paddingRight
        val bb = view.paddingBottom
        view.setOnApplyWindowInsetsListener { target, insets ->
            var l = 0
            var t = 0
            var r = 0
            var b = 0
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                l = i.left
                t = i.top
                r = i.right
                b = i.bottom
                if (withIme) {
                    val ime = insets.getInsets(WindowInsets.Type.ime()).bottom
                    if (ime > b) b = ime
                }
            } else {
                l = insets.systemWindowInsetLeft
                t = insets.systemWindowInsetTop
                r = insets.systemWindowInsetRight
                b = insets.systemWindowInsetBottom
            }
            if (topOnly) {
                target.setPadding(bl + l, bt + t, br + r, bb)
            } else {
                target.setPadding(bl + l, bt + t, br + r, bb + b)
            }
            insets
        }
    }

    private fun setupInsets() {
        pinInsets(homeRoot, true, false)
        pinInsets(detailRoot, false, false)
        pinInsets(scanRoot, false, false)
        pinInsets(v<View>(R.id.content), false, false)
        pinInsets(nowTopBar, false, true)
    }

    private fun clipRound(view: View, radiusDp: Float) {
        val radius = radiusDp * resources.displayMetrics.density
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(target: View, outline: Outline) {
                outline.setRoundRect(0, 0, target.width, target.height, radius)
            }
        }
        view.clipToOutline = true
    }

    private fun clipCircle(view: View) {
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(target: View, outline: Outline) {
                outline.setOval(0, 0, target.width, target.height)
            }
        }
        view.clipToOutline = true
    }

    // ================================================================ trang chủ

    private fun setupHome() {
        for (i in tabViews.indices) {
            tabViews[i].setOnClickListener { showTab(i) }
        }
        tabs.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> placeIndicator(false) }

        val inflater = LayoutInflater.from(this)

        val songsHeader = inflater.inflate(R.layout.view_list_header, listSongs, false)
        songsCount = songsHeader.findViewById(R.id.headerCount)
        val shuffleBtn = songsHeader.findViewById<View>(R.id.headerShuffle)
        shuffleBtn.visibility = View.VISIBLE
        shuffleBtn.setOnClickListener { service?.playShuffled(songs) }
        listSongs.addHeaderView(songsHeader, null, false)

        val artistsHeader = inflater.inflate(R.layout.view_list_header, listArtists, false)
        artistsCount = artistsHeader.findViewById(R.id.headerCount)
        listArtists.addHeaderView(artistsHeader, null, false)

        val albumsHeader = inflater.inflate(R.layout.view_list_header, listAlbums, false)
        albumsCount = albumsHeader.findViewById(R.id.headerCount)
        listAlbums.addHeaderView(albumsHeader, null, false)

        listLists.adapter = adLists
        listSongs.adapter = adSongs
        listArtists.adapter = adArtists
        listAlbums.adapter = adAlbums
        listSearch.adapter = adSearch

        listLists.setOnItemClickListener { parent, _, position, _ ->
            val row = parent.getItemAtPosition(position) as? Row
            if (row != null) onRowClick(row, songs)
        }
        listSongs.setOnItemClickListener { parent, _, position, _ ->
            val row = parent.getItemAtPosition(position) as? Row
            if (row != null) onRowClick(row, songs)
        }
        listArtists.setOnItemClickListener { parent, _, position, _ ->
            val row = parent.getItemAtPosition(position) as? Row
            if (row != null) onRowClick(row, songs)
        }
        listAlbums.setOnItemClickListener { parent, _, position, _ ->
            val row = parent.getItemAtPosition(position) as? Row
            if (row != null) onRowClick(row, songs)
        }
        listSearch.setOnItemClickListener { parent, _, position, _ ->
            val row = parent.getItemAtPosition(position) as? Row
            if (row != null) onRowClick(row, songs)
        }

        listSongs.setOnItemLongClickListener { parent, _, position, _ ->
            val row = parent.getItemAtPosition(position) as? Row
            onSongLongClick(row)
        }
        listSearch.setOnItemLongClickListener { parent, _, position, _ ->
            val row = parent.getItemAtPosition(position) as? Row
            onSongLongClick(row)
        }
        listLists.setOnItemLongClickListener { parent, _, position, _ ->
            val row = parent.getItemAtPosition(position) as? Row
            if (row != null && row.tag.startsWith("pl:")) {
                confirmDeletePlaylist(row.tag.substring(3).toLongOrNull() ?: -1L)
                true
            } else {
                false
            }
        }

        btnSearch.setOnClickListener { openSearch() }
        btnSearchCancel.setOnClickListener { closeSearch() }
        btnMenu.setOnClickListener { showMenu() }
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                runSearch(s?.toString() ?: "")
            }
        })
        searchInput.setOnEditorActionListener { _, _, _ ->
            hideKeyboard()
            true
        }
        emptyText.setOnClickListener {
            if (!hasAudioPermission()) requestStartupPermissions() else openScan()
        }

        miniPlayer.setOnClickListener { openNow() }
        miniPlay.setOnClickListener { service?.toggle() }
        miniNext.setOnClickListener { service?.next() }
        miniQueue.setOnClickListener { openQueue() }
        clipRound(miniArt, 10f)
    }

    private fun showTab(i: Int) {
        tabIndex = i
        val lists = listOf(listLists, listSongs, listArtists, listAlbums)
        for (k in lists.indices) {
            lists[k].visibility = if (k == i && !searching) View.VISIBLE else View.GONE
        }
        for (k in tabViews.indices) {
            tabViews[k].alpha = if (k == i) 1f else 0.55f
            tabViews[k].setTextColor(
                if (k == i) appearanceStore.accentColor ?: Palette.DEFAULT else Color.WHITE
            )
        }
        placeIndicator(true)
        updateEmpty()
    }

    private fun placeIndicator(animate: Boolean) {
        val w = tabs.width / 4f
        if (w <= 0f) return
        val indicatorWidth = 28f * resources.displayMetrics.density
        val x = tabIndex * w + (w - indicatorWidth) / 2f
        if (animate) {
            tabIndicator.animate().translationX(x).setDuration(180).start()
        } else {
            tabIndicator.translationX = x
        }
    }

    private fun updateEmpty() {
        if (searching) {
            val q = searchInput.text.toString().trim()
            val none = adSearch.getCount() == 0
            emptyText.visibility = if (none) View.VISIBLE else View.GONE
            emptyText.text = getString(if (q.isEmpty()) R.string.search_empty else R.string.no_result)
            return
        }
        val empty = songs.isEmpty() && tabIndex != TAB_LISTS
        emptyText.visibility = if (empty) View.VISIBLE else View.GONE
        emptyText.text = getString(R.string.empty_library)
    }

    // ================================================================ dữ liệu thư viện

    private fun refreshLibrary(done: (() -> Unit)?) {
        if (!hasAudioPermission()) {
            renderLibrary()
            done?.invoke()
            return
        }
        Thread {
            val list = MusicRepository.load(applicationContext)
            runOnUiThread {
                songs = list
                ensureQueue()
                renderLibrary()
                done?.invoke()
            }
        }.start()
    }

    private fun ensureQueue() {
        val s = service ?: return
        if (songs.isNotEmpty() && s.queue.isEmpty()) s.setQueue(songs)
    }

    private fun songRow(s: Song, sub: String): Row = Row("song:${s.id}", s.title, sub)

    private fun renderLibrary() {
        renderLists()
        songsCount.text = getString(R.string.n_songs, songs.size)
        adSongs.setRows(songs.map { songRow(it, it.artist) })

        val artists = Library.artists(songs)
        artistsCount.text = getString(R.string.n_artists, artists.size)
        adArtists.setRows(artists.map {
            Row(
                "artist:${it.name}", it.name,
                getString(R.string.artist_info, it.songs.size, it.albumCount),
                thumb = it.songs[0], placeholder = R.drawable.ic_person
            )
        })

        val albums = Library.albums(songs)
        albumsCount.text = getString(R.string.n_albums, albums.size)
        adAlbums.setRows(albums.map {
            Row("album:${it.albumId}", it.name, it.artist, thumb = it.songs[0], placeholder = R.drawable.ic_person)
        })
        updateEmpty()
    }

    private fun recentSongs(): List<Song> {
        val byId = songs.associateBy { it.id }
        return store.recent().mapNotNull { byId[it] }
    }

    private fun addedSongs(): List<Song> {
        val monthAgo = System.currentTimeMillis() / 1000L - 30L * 24L * 3600L
        return songs.filter { it.dateAdded >= monthAgo }.sortedByDescending { it.dateAdded }.take(100)
    }

    private fun favoriteSongs(): List<Song> {
        val byId = songs.associateBy { it.id }
        return store.favorites().mapNotNull { byId[it] }
    }

    private fun playlistSongs(id: Long): List<Song> {
        val byId = songs.associateBy { it.id }
        return store.playlistSongs(id).mapNotNull { byId[it] }
    }

    private fun renderLists() {
        val rows = ArrayList<Row>()
        rows.add(Row("recent", getString(R.string.list_recent), getString(R.string.n_songs, recentSongs().size)))
        rows.add(Row("added", getString(R.string.list_added), getString(R.string.n_songs, addedSongs().size)))
        rows.add(Row("folders", getString(R.string.list_folders), getString(R.string.n_folders, Library.folders(songs).size)))
        rows.add(Row("new", getString(R.string.list_new), "", section = true))
        rows.add(Row("fav", getString(R.string.list_fav), getString(R.string.n_songs, favoriteSongs().size)))
        for (p in store.playlists()) {
            rows.add(Row("pl:${p.id}", p.name, getString(R.string.n_songs, playlistSongs(p.id).size)))
        }
        rows.add(Row("youtube-section", getString(R.string.youtube_section), "", section = true))
        rows.add(
            Row(
                "youtube-sync",
                getString(R.string.youtube_sync),
                getString(R.string.youtube_sync_hint),
                placeholder = R.drawable.ic_music_note
            )
        )
        youtubeStore.playlists().forEach { playlist ->
            rows.add(
                Row(
                    "youtube-playlist:${playlist.id}",
                    playlist.title,
                    getString(R.string.n_songs, playlist.itemCount),
                    placeholder = R.drawable.ic_music_note
                )
            )
        }
        adLists.setRows(rows)
    }

    // ================================================================ bấm vào dòng

    private fun onRowClick(row: Row, queueSongs: List<Song>) {
        val tag = row.tag
        when {
            tag.startsWith("song:") -> {
                val id = tag.substring(5).toLongOrNull() ?: return
                val idx = queueSongs.indexOfFirst { it.id == id }
                if (idx >= 0) service?.playFrom(queueSongs, idx)
            }
            tag == "recent" -> openDetail(getString(R.string.list_recent), recentSongs(), null, "", "")
            tag == "added" -> openDetail(getString(R.string.list_added), addedSongs(), null, "", "")
            tag == "fav" -> openDetail(getString(R.string.list_fav), favoriteSongs(), null, "", "")
            tag == "folders" -> showFolderPicker()
            tag == "youtube-sync" -> connectYouTube()
            tag.startsWith("youtube-playlist:") ->
                openYouTubePlaylist(tag.removePrefix("youtube-playlist:"))
            tag == "new" -> promptNewPlaylist(null)
            tag.startsWith("pl:") -> {
                val id = tag.substring(3).toLongOrNull() ?: return
                val name = store.playlists().firstOrNull { it.id == id }?.name ?: ""
                openDetail(name, playlistSongs(id), null, "", "")
            }
            tag.startsWith("artist:") -> {
                val name = tag.substring(7)
                val list = songs.filter { it.artist == name }
                if (list.isNotEmpty()) {
                    openDetail(name, list, list[0], name, getString(R.string.artist_info, list.size, list.map { it.albumId }.distinct().size))
                }
            }
            tag.startsWith("album:") -> {
                val id = tag.substring(6).toLongOrNull() ?: return
                val list = songs.filter { it.albumId == id }
                if (list.isNotEmpty()) openDetail(list[0].album, list, list[0], list[0].album, list[0].artist)
            }
        }
    }

    private fun onSongLongClick(row: Row?): Boolean {
        if (row == null || !row.tag.startsWith("song:")) return false
        val id = row.tag.substring(5).toLongOrNull() ?: return false
        val song = songs.firstOrNull { it.id == id } ?: return false
        showSongMenu(song)
        return true
    }

    private fun showSongMenu(song: Song) {
        val fav = store.isFavorite(song.id)
        val items = arrayOf<CharSequence>(
            getString(if (fav) R.string.remove_fav else R.string.add_fav),
            getString(R.string.add_to_playlist)
        )
        AlertDialog.Builder(this)
            .setTitle(song.title)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> {
                        store.toggleFavorite(song.id)
                        renderLists()
                        render()
                    }
                    1 -> pickPlaylist(song)
                    else -> {}
                }
            }
            .show()
    }

    private fun pickPlaylist(song: Song) {
        val pls = store.playlists()
        val names = ArrayList<CharSequence>()
        for (p in pls) names.add(p.name)
        names.add(getString(R.string.list_new))
        AlertDialog.Builder(this)
            .setTitle(R.string.add_to_playlist)
            .setItems(names.toTypedArray()) { _, which ->
                if (which < pls.size) {
                    store.addToPlaylist(pls[which].id, song.id)
                    Toast.makeText(this, getString(R.string.added_to_playlist, pls[which].name), Toast.LENGTH_SHORT).show()
                    renderLists()
                } else {
                    promptNewPlaylist(song)
                }
            }
            .show()
    }

    private fun promptNewPlaylist(song: Song?) {
        val input = EditText(this)
        input.setSingleLine()
        AlertDialog.Builder(this)
            .setTitle(R.string.new_playlist_title)
            .setView(input)
            .setPositiveButton(R.string.create) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    val id = store.createPlaylist(name)
                    if (song != null) store.addToPlaylist(id, song.id)
                    renderLists()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmDeletePlaylist(id: Long) {
        if (id < 0) return
        AlertDialog.Builder(this)
            .setMessage(R.string.delete_playlist)
            .setPositiveButton(R.string.delete) { _, _ ->
                store.deletePlaylist(id)
                renderLists()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showFolderPicker() {
        val folders = Library.folders(songs)
        if (folders.isEmpty()) return
        val names = ArrayList<CharSequence>()
        for (f in folders) names.add(f.name + "  (" + f.songs.size + ")")
        AlertDialog.Builder(this)
            .setTitle(R.string.list_folders)
            .setItems(names.toTypedArray()) { _, which ->
                val f = folders[which]
                openDetail(f.name, f.songs, null, "", "")
            }
            .show()
    }

    // ================================================================ tìm kiếm

    private fun openSearch() {
        if (searching) return
        searching = true
        titleBar.visibility = View.GONE
        searchBar.visibility = View.VISIBLE
        for (lv in listOf(listLists, listSongs, listArtists, listAlbums)) lv.visibility = View.GONE
        listSearch.visibility = View.VISIBLE
        runSearch("")
        searchInput.requestFocus()
        val imm = getSystemService(InputMethodManager::class.java)
        imm.showSoftInput(searchInput, 0)
        syncBackCallback()
    }

    private fun closeSearch() {
        if (!searching) return
        searching = false
        hideKeyboard()
        searchInput.setText("")
        searchBar.visibility = View.GONE
        titleBar.visibility = View.VISIBLE
        listSearch.visibility = View.GONE
        showTab(tabIndex)
        syncBackCallback()
    }

    private fun runSearch(q: String) {
        val text = q.trim()
        val results = if (text.isEmpty()) emptyList() else songs.filter {
            it.title.contains(text, ignoreCase = true) || it.artist.contains(text, ignoreCase = true)
        }
        adSearch.setRows(results.map { songRow(it, it.artist) })
        updateEmpty()
    }

    private fun hideKeyboard() {
        val imm = getSystemService(InputMethodManager::class.java)
        imm.hideSoftInputFromWindow(searchInput.windowToken, 0)
    }

    // ================================================================ menu ba chấm

    private fun showMenu() {
        val pm = PopupMenu(this, btnMenu)
        pm.menu.add(0, 1, 0, R.string.menu_scan)
        pm.menu.add(0, 2, 1, R.string.menu_effect)
        pm.menu.add(0, 3, 2, R.string.menu_sleep)
        pm.menu.add(0, YOUTUBE_MENU_ID, 3, R.string.youtube_sync)
        pm.menu.add(0, APPEARANCE_MENU_ID, 4, R.string.menu_appearance)
        pm.menu.add(0, DISCORD_MENU_ID, 5, R.string.menu_discord_rpc)
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    openScan()
                    true
                }
                2 -> {
                    openAudioEffect()
                    true
                }
                3 -> {
                    showSleepDialog()
                    true
                }
                YOUTUBE_MENU_ID -> {
                    connectYouTube()
                    true
                }
                APPEARANCE_MENU_ID -> {
                    showAppearanceMenu()
                    true
                }
                DISCORD_MENU_ID -> {
                    showDiscordSettings()
                    true
                }
                else -> false
            }
        }
        pm.show()
    }

    private fun showDiscordSettings() {
        val saved = discordSettingsStore.read()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        val enabled = Switch(this).apply {
            text = getString(R.string.discord_rpc_enable)
            isChecked = saved.enabled
        }
        val host = EditText(this).apply {
            hint = getString(R.string.discord_rpc_server_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
            setText(saved.host)
        }
        val token = EditText(this).apply {
            hint = getString(R.string.discord_rpc_token_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            setText(saved.token)
        }
        val statusLine = Spinner(this)
        val statusAdapter = ArrayAdapter.createFromResource(
            this,
            R.array.discord_rpc_status_options,
            android.R.layout.simple_spinner_item
        ).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        statusLine.adapter = statusAdapter
        statusLine.setSelection(
            when (saved.statusLine) {
                "title" -> 1
                "album" -> 2
                else -> 0
            }
        )
        val showProgress = Switch(this).apply {
            text = getString(R.string.discord_rpc_progress)
            isChecked = saved.showProgress
        }
        val showArtwork = Switch(this).apply {
            text = getString(R.string.discord_rpc_artwork)
            isChecked = saved.showArtwork
        }
        val showArtistBadge = Switch(this).apply {
            text = getString(R.string.discord_rpc_artist_badge)
            isChecked = saved.showArtistBadge
        }
        val showWhenPaused = Switch(this).apply {
            text = getString(R.string.discord_rpc_paused)
            isChecked = saved.showWhenPaused
        }
        val helper = TextView(this).apply {
            text = getString(R.string.discord_rpc_help)
            textSize = 13f
            alpha = 0.75f
        }
        val formSettings = {
            DiscordSettings(
                enabled = enabled.isChecked,
                host = host.text.toString().trim(),
                token = token.text.toString().trim(),
                statusLine = when (statusLine.selectedItemPosition) {
                    1 -> "title"
                    2 -> "album"
                    else -> "artist"
                },
                showProgress = showProgress.isChecked,
                showArtwork = showArtwork.isChecked,
                showArtistBadge = showArtistBadge.isChecked,
                showWhenPaused = showWhenPaused.isChecked
            )
        }

        content.addView(enabled)
        content.addView(host, fieldParams())
        content.addView(token, fieldParams())
        content.addView(TextView(this).apply {
            text = getString(R.string.discord_rpc_status_line)
            setPadding(0, dp(12), 0, dp(4))
        })
        content.addView(statusLine)
        content.addView(showProgress)
        content.addView(showArtwork)
        content.addView(showArtistBadge)
        content.addView(showWhenPaused)
        content.addView(helper, fieldParams())

        val scroll = ScrollView(this).apply { addView(content) }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.discord_rpc_title)
            .setView(scroll)
            .setNeutralButton(R.string.discord_rpc_test, null)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val settings = formSettings()
                if (settings.enabled && !DiscordPresenceClient.isValidHost(settings.host)) {
                    host.error = getString(R.string.discord_rpc_invalid_host)
                    return@setOnClickListener
                }
                if (settings.enabled && settings.token.length < 32) {
                    token.error = getString(R.string.discord_rpc_invalid_token)
                    return@setOnClickListener
                }
                discordSettingsStore.save(settings)
                service?.refreshDiscordPresence()
                Toast.makeText(this, R.string.discord_rpc_saved, Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val settings = formSettings()
                DiscordPresenceClient.testConnection(settings) { connected, message ->
                    if (connected) {
                        Toast.makeText(this, R.string.discord_rpc_test_ok, Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(
                            this,
                            getString(R.string.discord_rpc_test_error, message),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun fieldParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(8)
        }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun showAppearanceMenu() {
        val options = arrayOf(
            getString(R.string.appearance_color),
            getString(R.string.appearance_background),
            getString(R.string.appearance_logo),
            getString(R.string.appearance_reset)
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.appearance_title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showAccentColorDialog()
                    1 -> openAppearanceImagePicker(AppearanceImageSlot.BACKGROUND)
                    2 -> openAppearanceImagePicker(AppearanceImageSlot.LOGO)
                    3 -> confirmAppearanceReset()
                }
            }
            .show()
    }

    private fun showAccentColorDialog() {
        val input = EditText(this).apply {
            hint = getString(R.string.appearance_color_hint)
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
            appearanceStore.accentColor?.let {
                setText("#%06X".format(0xFFFFFF and it))
            }
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.appearance_color)
            .setView(input)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = input.text.toString().trim()
                if (!value.matches(Regex("^#[0-9A-Fa-f]{6}$"))) {
                    input.error = getString(R.string.appearance_invalid_color)
                    return@setOnClickListener
                }
                appearanceStore.setAccentColor(Color.parseColor(value))
                applyAppearance()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun openAppearanceImagePicker(slot: AppearanceImageSlot) {
        val requestCode = if (slot == AppearanceImageSlot.BACKGROUND) {
            REQ_APPEARANCE_BACKGROUND
        } else {
            REQ_APPEARANCE_LOGO
        }
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/jpeg", "image/png", "image/svg+xml"))
        }
        startActivityForResult(intent, requestCode)
    }

    private fun confirmAppearanceReset() {
        AlertDialog.Builder(this)
            .setTitle(R.string.appearance_reset)
            .setMessage(R.string.appearance_reset_confirm)
            .setPositiveButton(R.string.appearance_reset) { _, _ ->
                appearanceStore.reset()
                applyAppearance()
                if (!updateCustomShortcutWithDefaultIcon()) {
                    Toast.makeText(this, R.string.appearance_shortcut_reset_failed, Toast.LENGTH_LONG).show()
                }
                Toast.makeText(this, R.string.appearance_reset_done, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun applyAppearance() {
        val backgroundFile = appearanceStore.imageFile(AppearanceImageSlot.BACKGROUND)
        if (backgroundFile != null) {
            val bitmap = AppearanceImage.decode(backgroundFile, 2048)
            customBackground.setImageBitmap(bitmap)
            customBackground.visibility = View.VISIBLE
            backgroundScrim.visibility = View.VISIBLE
            glow.visibility = View.GONE
            scanHeader.setBackgroundColor(Color.TRANSPARENT)
        } else {
            customBackground.setImageDrawable(null)
            customBackground.visibility = View.GONE
            backgroundScrim.visibility = View.GONE
            glow.visibility = View.VISIBLE
            scanHeader.setBackgroundResource(R.drawable.bg_scan_header)
        }

        val logoFile = appearanceStore.imageFile(AppearanceImageSlot.LOGO)
        if (logoFile != null) {
            customLogo.setImageBitmap(AppearanceImage.decode(logoFile, 512))
            customLogo.visibility = View.VISIBLE
        } else {
            customLogo.setImageDrawable(null)
            customLogo.visibility = View.GONE
        }

        val accent = appearanceStore.accentColor ?: Palette.DEFAULT
        val tint = ColorStateList.valueOf(accent)
        tabIndicator.backgroundTintList = tint
        tabViews.forEachIndexed { index, view ->
            view.setTextColor(if (index == tabIndex) accent else Color.WHITE)
        }
        listOf(adLists, adSongs, adArtists, adAlbums, adSearch, adDetail)
            .forEach { it.setAccentColor(accent) }
        miniProgress.progressTintList = tint
        seek.progressTintList = tint
        seek.thumbTintList = tint
        volume.progressTintList = tint
        volume.thumbTintList = tint
        btnPlayAll.backgroundTintList = tint
        scanButton.backgroundTintList = tint
        scanButton.setTextColor(if (Color.luminance(accent) > 0.5f) 0xFF1A0F3D.toInt() else Color.WHITE)
        btnLyricsOnline.backgroundTintList = tint
        btnLyricsImport.backgroundTintList = tint
        glow.setAccent(appearanceStore.accentColor ?: Palette.accent(shownArt))
    }

    private fun createOrUpdateHomeShortcut(bitmap: Bitmap) {
        val manager = getSystemService(ShortcutManager::class.java)
        if (!manager.isRequestPinShortcutSupported) {
            Toast.makeText(this, R.string.appearance_shortcut_unsupported, Toast.LENGTH_LONG).show()
            return
        }
        val shortcut = ShortcutInfo.Builder(this, CUSTOM_SHORTCUT_ID)
            .setShortLabel(getString(R.string.app_name))
            .setActivity(ComponentName(this, MainActivity::class.java))
            .setIcon(Icon.createWithBitmap(bitmap))
            .setIntent(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN))
            .build()
        val success = if (manager.pinnedShortcuts.any { it.id == CUSTOM_SHORTCUT_ID }) {
            manager.updateShortcuts(listOf(shortcut))
        } else {
            manager.requestPinShortcut(shortcut, null)
        }
        if (success) {
            Toast.makeText(this, R.string.appearance_shortcut_added, Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, R.string.appearance_shortcut_unsupported, Toast.LENGTH_LONG).show()
        }
    }

    private fun updateCustomShortcutWithDefaultIcon(): Boolean {
        val manager = getSystemService(ShortcutManager::class.java)
        if (manager.pinnedShortcuts.none { it.id == CUSTOM_SHORTCUT_ID }) return true
        val shortcut = ShortcutInfo.Builder(this, CUSTOM_SHORTCUT_ID)
            .setShortLabel(getString(R.string.app_name))
            .setActivity(ComponentName(this, MainActivity::class.java))
            .setIcon(Icon.createWithResource(this, R.mipmap.ic_launcher))
            .setIntent(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN))
            .build()
        return manager.updateShortcuts(listOf(shortcut))
    }

    private fun connectYouTube() {
        AlertDialog.Builder(this)
            .setTitle(R.string.youtube_connect_title)
            .setMessage(R.string.youtube_connect_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.youtube_connect_confirm) { _, _ ->
                beginYouTubeConnection()
            }
            .show()
    }

    private fun beginYouTubeConnection() {
        val account = GoogleSignIn.getLastSignedInAccount(this)
        if (account != null) {
            pendingYouTubeAccount = account
            requestYouTubeAuthorization(account)
            return
        }

        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .build()
        startActivityForResult(
            GoogleSignIn.getClient(this, options).signInIntent,
            REQ_YOUTUBE_SIGN_IN
        )
    }

    private fun requestYouTubeAuthorization(account: GoogleSignInAccount) {
        val androidAccount = account.account
            ?: account.email?.let { Account(it, "com.google") }
        if (androidAccount == null) {
            Toast.makeText(this, R.string.youtube_account_missing, Toast.LENGTH_LONG).show()
            return
        }
        val request = AuthorizationRequest.builder()
            .setAccount(androidAccount)
            .setRequestedScopes(
                listOf(Scope(YouTubeMusicRepository.YOUTUBE_READONLY_SCOPE))
            )
            .build()
        Identity.getAuthorizationClient(this)
            .authorize(request)
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    val pendingIntent = result.pendingIntent
                    if (pendingIntent == null) {
                        Toast.makeText(this, R.string.youtube_authorization_failed, Toast.LENGTH_LONG).show()
                    } else {
                        try {
                            startIntentSenderForResult(
                                pendingIntent.intentSender,
                                REQ_YOUTUBE_AUTH,
                                null,
                                0,
                                0,
                                0
                            )
                        } catch (e: IntentSender.SendIntentException) {
                            Toast.makeText(
                                this,
                                getString(R.string.youtube_authorization_error, e.message ?: e.javaClass.simpleName),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                } else {
                    syncYouTubePlaylists(account, result)
                }
            }
            .addOnFailureListener(::showYouTubeAuthorizationError)
    }

    private fun showYouTubeAuthorizationError(error: Exception) {
        val details = if (error is ApiException) {
            getString(
                R.string.youtube_sign_in_error,
                error.statusCode,
                GoogleSignInStatusCodes.getStatusCodeString(error.statusCode)
            )
        } else {
            getString(
                R.string.youtube_authorization_error,
                error.message ?: error.javaClass.simpleName
            )
        }
        Toast.makeText(this, details, Toast.LENGTH_LONG).show()
    }

    private fun syncYouTubePlaylists(
        account: GoogleSignInAccount,
        authorization: AuthorizationResult
    ) {
        val token = authorization.accessToken
        if (token.isNullOrBlank()) {
            Toast.makeText(this, R.string.youtube_access_token_missing, Toast.LENGTH_LONG).show()
            return
        }
        syncYouTubePlaylists(account, token)
    }

    private fun syncYouTubePlaylists(account: GoogleSignInAccount, accessToken: String) {
        pendingYouTubeAccount = account
        Toast.makeText(this, R.string.youtube_syncing, Toast.LENGTH_SHORT).show()
        youtubeExecutor.execute {
            try {
                val snapshots = youtubeRepository.syncPlaylists(accessToken)
                youtubeStore.save(snapshots)
                runOnUiThread {
                    renderLists()
                    val email = account.email?.takeIf { it.isNotBlank() }
                        ?: getString(R.string.youtube_account_unknown)
                    AlertDialog.Builder(this)
                        .setTitle(R.string.youtube_connected_title)
                        .setMessage(getString(R.string.youtube_sync_done, email, snapshots.size))
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    val detail = when (e) {
                        is YouTubeApiException -> youtubeApiErrorMessage(e)
                        else -> e.message ?: e.javaClass.simpleName
                    }
                    showYouTubeSyncError(detail)
                }
            }
        }
    }

    private fun showYouTubeSyncError(detail: String) {
        AlertDialog.Builder(this)
            .setTitle(R.string.youtube_sync_error_title)
            .setMessage(getString(R.string.youtube_sync_error, detail))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.youtube_retry) { _, _ ->
                pendingYouTubeAccount?.let(::requestYouTubeAuthorization)
                    ?: connectYouTube()
            }
            .show()
    }

    private fun youtubeApiErrorMessage(error: YouTubeApiException): String {
        val hint = when (error.reason) {
            "accessNotConfigured" -> getString(R.string.youtube_api_not_enabled)
            "insufficientPermissions", "authError" ->
                getString(R.string.youtube_api_permission_denied)
            "quotaExceeded", "dailyLimitExceeded" -> getString(R.string.youtube_api_quota_exceeded)
            else -> error.detail.ifBlank { getString(R.string.youtube_api_unknown_reason) }
        }
        return getString(
            R.string.youtube_api_error,
            error.httpStatus,
            error.reason.ifBlank { getString(R.string.youtube_api_unknown_reason) },
            hint
        )
    }

    private fun openYouTubePlaylist(playlistId: String) {
        val playlist = youtubeStore.playlists().firstOrNull { it.id == playlistId } ?: return
        val tracks = youtubeStore.tracks(playlistId)
        youtubeTracksInDetail = tracks
        detailSongs = emptyList()
        detailTitle.text = playlist.title
        detailInfo.visibility = View.GONE
        adDetail.setRows(
            tracks.map { track ->
                Row(
                    tag = "youtube-track:${track.videoId}",
                    title = track.title,
                    subtitle = track.artist,
                    placeholder = R.drawable.ic_music_note
                )
            }
        )
        detailEmpty.visibility = if (tracks.isEmpty()) View.VISIBLE else View.GONE
        btnPlayAll.visibility = View.GONE
        showDetailRoot()
    }

    private fun showYouTubeTrackActions(track: YouTubeTrack) {
        AlertDialog.Builder(this)
            .setTitle(track.title)
            .setItems(
                arrayOf(getString(R.string.youtube_play), getString(R.string.youtube_lyrics))
            ) { _, which ->
                when (which) {
                    0 -> openInYouTubeMusic(track)
                    1 -> findYouTubeLyrics(track)
                }
            }
            .show()
    }

    private fun openInYouTubeMusic(track: YouTubeTrack) {
        val uri = Uri.parse("https://music.youtube.com/watch?v=${Uri.encode(track.videoId)}")
        val musicIntent = Intent(Intent.ACTION_VIEW, uri)
            .setPackage("com.google.android.apps.youtube.music")
        try {
            startActivity(musicIntent)
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, uri))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, R.string.youtube_open_error, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun findYouTubeLyrics(track: YouTubeTrack) {
        Toast.makeText(this, R.string.lyrics_loading, Toast.LENGTH_SHORT).show()
        youtubeExecutor.execute {
            try {
                val document = lyricsRepository.searchOnline("${track.title} ${track.artist}")
                runOnUiThread {
                    if (document == null) {
                        Toast.makeText(this, R.string.lyrics_not_found, Toast.LENGTH_LONG).show()
                    } else {
                        val lyricsView = TextView(this).apply {
                            text = document.lines.joinToString("\n") { it.text }
                            textSize = 16f
                            setTextColor(0xFFFFFFFF.toInt())
                            setPadding(24, 8, 24, 8)
                        }
                        val scroll = ScrollView(this).apply { addView(lyricsView) }
                        AlertDialog.Builder(this)
                            .setTitle(track.title)
                            .setView(scroll)
                            .setPositiveButton(R.string.cancel, null)
                            .show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(
                        this,
                        getString(R.string.lyrics_error),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun openAudioEffect() {
        val i = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
        i.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
        i.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, service?.audioSessionId() ?: 0)
        i.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        try {
            startActivity(i)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_effect, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showSleepDialog() {
        val minutes = intArrayOf(0, 15, 30, 45, 60)
        val labels = ArrayList<CharSequence>()
        labels.add(getString(R.string.sleep_off))
        for (k in 1 until minutes.size) labels.add(getString(R.string.sleep_minutes, minutes[k]))
        AlertDialog.Builder(this)
            .setTitle(R.string.sleep_title)
            .setItems(labels.toTypedArray()) { _, which ->
                val m = minutes[which]
                if (m == 0) {
                    service?.cancelSleepTimer()
                    Toast.makeText(this, R.string.sleep_cancelled, Toast.LENGTH_SHORT).show()
                } else {
                    service?.startSleepTimer(m)
                    Toast.makeText(this, getString(R.string.sleep_set, m), Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    // ================================================================ chi tiết

    private fun setupDetail() {
        detailList.adapter = adDetail
        detailList.setOnItemClickListener { parent, _, position, _ ->
            val row = parent.getItemAtPosition(position) as? Row
            if (row != null && row.tag.startsWith("youtube-track:")) {
                val track = youtubeTracksInDetail.getOrNull(position)
                if (track != null) showYouTubeTrackActions(track)
            } else if (row != null) {
                onRowClick(row, detailSongs)
            }
        }
        detailList.setOnItemLongClickListener { parent, _, position, _ ->
            val row = parent.getItemAtPosition(position) as? Row
            onSongLongClick(row)
        }
        detailBack.setOnClickListener { closeDetail() }
        btnPlayAll.setOnClickListener { service?.playFrom(detailSongs, 0) }
        clipRound(detailCover, 12f)
    }

    private fun openDetail(title: String, list: List<Song>, info: Song?, name: String, sub: String) {
        youtubeTracksInDetail = emptyList()
        detailSongs = list
        detailTitle.text = title
        if (info != null) {
            detailInfo.visibility = View.VISIBLE
            detailName.text = name
            detailSub.text = sub
            detailCount.text = getString(R.string.n_songs, list.size)
            val pad = (28 * resources.displayMetrics.density).toInt()
            detailCover.scaleType = ImageView.ScaleType.CENTER_INSIDE
            detailCover.setPadding(pad, pad, pad, pad)
            detailCover.setImageResource(R.drawable.ic_music_note)
            Thread {
                val bmp = ArtLoader.load(applicationContext, info, 400)
                runOnUiThread {
                    if (bmp != null && detailOpen) {
                        detailCover.setPadding(0, 0, 0, 0)
                        detailCover.scaleType = ImageView.ScaleType.CENTER_CROP
                        detailCover.setImageBitmap(bmp)
                    }
                }
            }.start()
        } else {
            detailInfo.visibility = View.GONE
        }
        adDetail.setRows(list.map { songRow(it, formatTime(it.durationMs.toInt())) })
        detailEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        btnPlayAll.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE

        showDetailRoot()
    }

    private fun showDetailRoot() {
        if (!detailOpen) {
            detailOpen = true
            detailRoot.animate().cancel()
            detailRoot.visibility = View.VISIBLE
            detailRoot.translationX = root.width.toFloat()
            detailRoot.animate().translationX(0f).setDuration(240).start()
        }
        syncBackCallback()
    }

    private fun closeDetail() {
        if (!detailOpen) return
        detailOpen = false
        detailRoot.animate().cancel()
        detailRoot.animate().translationX(root.width.toFloat()).setDuration(200).withEndAction {
            if (!detailOpen) detailRoot.visibility = View.GONE
        }.start()
        syncBackCallback()
    }

    private fun openQueue() {
        val s = service ?: return
        openDetail(getString(R.string.queue_title), s.queueInPlayOrder(), null, "", "")
    }

    // ================================================================ quét nhạc

    private fun setupScan() {
        scanBack.setOnClickListener { closeScan() }
        scanFilter.isChecked = store.filterShort
        scanFilter.setOnCheckedChangeListener { _, checked ->
            store.filterShort = checked
            refreshLibrary(null)
        }
        scanSkipRow.setOnClickListener { showSkipFolders() }
        scanButton.setOnClickListener { runScan() }
    }

    private fun openScan() {
        if (scanOpen) return
        scanOpen = true
        if (!scanning) setScanIdle()
        scanFilter.isChecked = store.filterShort
        scanRoot.animate().cancel()
        scanRoot.visibility = View.VISIBLE
        scanRoot.translationX = root.width.toFloat()
        scanRoot.animate().translationX(0f).setDuration(240).start()
        syncBackCallback()
    }

    private fun closeScan() {
        if (!scanOpen) return
        scanOpen = false
        scanRoot.animate().cancel()
        scanRoot.animate().translationX(root.width.toFloat()).setDuration(200).withEndAction {
            if (!scanOpen) scanRoot.visibility = View.GONE
        }.start()
        syncBackCallback()
    }

    private fun setScanIdle() {
        scanNote.visibility = View.VISIBLE
        scanSpinner.visibility = View.GONE
        scanStatus.visibility = View.GONE
        scanButton.alpha = 1f
        scanSkipRow.alpha = 1f
    }

    private fun runScan() {
        if (scanning) return
        if (!hasAudioPermission()) {
            requestStartupPermissions()
            return
        }
        scanning = true
        scanNote.visibility = View.GONE
        scanStatus.visibility = View.GONE
        scanSpinner.visibility = View.VISIBLE
        scanButton.alpha = 0.5f
        scanSkipRow.alpha = 0.5f

        Thread {
            val found = ArrayList<String>()
            @Suppress("DEPRECATION")
            val rootDir = Environment.getExternalStorageDirectory()
            walkAudio(rootDir, found, 0)
            if (found.isEmpty()) {
                runOnUiThread { finishScan() }
            } else {
                val left = AtomicInteger(found.size)
                MediaScannerConnection.scanFile(applicationContext, found.toTypedArray(), null) { _, _ ->
                    if (left.decrementAndGet() == 0) runOnUiThread { finishScan() }
                }
            }
        }.start()
    }

    private fun walkAudio(dir: File, out: MutableList<String>, depth: Int) {
        if (depth > 8 || out.size >= 8000) return
        val children = dir.listFiles() ?: return
        for (f in children) {
            if (out.size >= 8000) return
            val name = f.name
            if (name.startsWith(".")) continue
            if (f.isDirectory) {
                if (depth == 0 && name == "Android") continue
                walkAudio(f, out, depth + 1)
            } else {
                val lower = name.lowercase()
                for (ext in AUDIO_EXT) {
                    if (lower.endsWith(ext)) {
                        out.add(f.absolutePath)
                        break
                    }
                }
            }
        }
    }

    private fun finishScan() {
        refreshLibrary {
            scanning = false
            scanSpinner.visibility = View.GONE
            scanNote.visibility = View.GONE
            scanStatus.visibility = View.VISIBLE
            scanStatus.text = getString(R.string.scan_done) + "\n" + getString(R.string.n_songs, songs.size)
            scanButton.alpha = 1f
            scanSkipRow.alpha = 1f
        }
    }

    private fun showSkipFolders() {
        val excluded = store.excludedFolders
        val all = ArrayList<String>()
        for (s in songs) if (!all.contains(s.folder)) all.add(s.folder)
        for (e in excluded) if (!all.contains(e)) all.add(e)
        all.sort()
        if (all.isEmpty()) return
        val labels = ArrayList<CharSequence>()
        for (p in all) labels.add(p.substringAfterLast('/') + "\n" + p)
        val checked = BooleanArray(all.size) { excluded.contains(all[it]) }
        AlertDialog.Builder(this)
            .setTitle(R.string.skip_title)
            .setMultiChoiceItems(labels.toTypedArray(), checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton(R.string.save) { _, _ ->
                val result = HashSet<String>()
                for (k in all.indices) if (checked[k]) result.add(all[k])
                store.excludedFolders = result
                refreshLibrary(null)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ================================================================ đang phát (giao diện bản đầu)

    private fun setupNowPlaying() {
        clipRound(cover, 18f)
        clipCircle(avatar)

        btnCollapse.setOnClickListener { closeNow() }
        btnPlay.setOnClickListener { service?.toggle() }
        btnNext.setOnClickListener { service?.next() }
        btnPrev.setOnClickListener { service?.previous() }
        btnShuffle.setOnClickListener { service?.toggleShuffle() }
        btnRepeat.setOnClickListener { service?.cycleRepeat() }
        btnAdd.setOnClickListener { toggleFavoriteCurrent() }
        btnLyricsOnline.setOnClickListener { service?.findLyricsOnline() }
        btnLyricsImport.setOnClickListener { openLyricsFilePicker() }

        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) timeNow.text = formatTime(progress)
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                seeking = true
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                seeking = false
                service?.seekTo(sb?.progress ?: 0)
            }
        })

        volume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                try {
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, (progress * max / 100f).roundToInt(), 0)
                } catch (e: SecurityException) {
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                volumeTouching = true
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                volumeTouching = false
            }
        })
    }

    private fun toggleFavoriteCurrent() {
        val song = service?.current ?: return
        val now = store.toggleFavorite(song.id)
        Toast.makeText(this, if (now) R.string.fav_added else R.string.fav_removed, Toast.LENGTH_SHORT).show()
        renderLists()
        render()
    }

    private fun openLyricsFilePicker() {
        val songId = service?.current?.id
        if (songId == null) {
            Toast.makeText(this, R.string.lyrics_no_song, Toast.LENGTH_SHORT).show()
            return
        }
        pendingLyricsSongId = songId
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/plain", "application/x-subrip"))
        }
        startActivityForResult(intent, REQ_LYRICS_FILE)
    }

    private fun openNow() {
        if (nowOpen || service?.current == null) return
        nowOpen = true
        nowRoot.animate().cancel()
        nowRoot.visibility = View.VISIBLE
        nowRoot.translationY = root.height.toFloat()
        nowRoot.animate().translationY(0f).setDuration(260).start()
        render()
        syncBackCallback()
    }

    private fun closeNow() {
        if (!nowOpen) return
        nowOpen = false
        nowRoot.animate().cancel()
        nowRoot.animate().translationY(root.height.toFloat()).setDuration(220).withEndAction {
            if (!nowOpen) nowRoot.visibility = View.GONE
        }.start()
        syncBackCallback()
    }

    // ================================================================ vẽ trạng thái phát

    private fun render() {
        val s = service ?: return
        val song = s.current
        updateLyrics(s, s.position(), force = true)

        // mini player
        miniPlayer.visibility = if (song != null) View.VISIBLE else View.GONE
        miniTitle.text = song?.title ?: getString(R.string.empty_title)
        miniArtist.text = song?.artist ?: getString(R.string.empty_artist)
        miniPlay.setImageResource(if (s.isPlaying) R.drawable.ic_pause else R.drawable.ic_play)

        // đang phát (bản đầu)
        tvTitle.text = song?.title ?: getString(R.string.empty_title)
        tvArtist.text = song?.artist ?: getString(R.string.empty_artist)

        val art = s.art
        if (art !== shownArt) {
            shownArt = art
            if (art != null) {
                cover.setImageBitmap(art)
                avatar.setImageBitmap(art)
                miniArt.setPadding(0, 0, 0, 0)
                miniArt.scaleType = ImageView.ScaleType.CENTER_CROP
                miniArt.setImageBitmap(art)
            } else {
                cover.setImageResource(R.drawable.cover_placeholder)
                avatar.setImageResource(R.drawable.avatar_placeholder)
                val pad = (11 * resources.displayMetrics.density).toInt()
                miniArt.setPadding(pad, pad, pad, pad)
                miniArt.scaleType = ImageView.ScaleType.CENTER_INSIDE
                miniArt.setImageResource(R.drawable.ic_music_note)
            }
            glow.setAccent(appearanceStore.accentColor ?: Palette.accent(art))
        }

        val dur = s.duration()
        seek.max = if (dur > 0) dur else 1
        miniProgress.max = if (dur > 0) dur else 1
        timeTotal.text = formatTime(dur)
        val pos = s.position()
        miniProgress.progress = pos
        if (!seeking) {
            seek.progress = pos
            timeNow.text = formatTime(pos)
        }

        btnPlay.setImageResource(if (s.isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
        btnPlay.alpha = if (s.isLoading) 0.6f else 1f
        btnShuffle.alpha = if (s.shuffle) 1f else 0.45f
        btnRepeat.setImageResource(
            if (s.repeatMode == PlayerService.REPEAT_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat
        )
        btnRepeat.alpha = if (s.repeatMode == PlayerService.REPEAT_OFF) 0.45f else 1f

        val fav = song != null && store.isFavorite(song.id)
        btnAdd.setImageResource(if (fav) R.drawable.ic_check else R.drawable.ic_add)

        // tô sáng bài đang phát trong các danh sách
        val id = song?.id ?: -1L
        if (id != lastPlayingId) {
            lastPlayingId = id
            val tag = "song:$id"
            adSongs.setPlaying(tag)
            adSearch.setPlaying(tag)
            adDetail.setPlaying(tag)
        }
    }

    private fun updateLyrics(
        playerService: PlayerService,
        positionMs: Int,
        force: Boolean = false
    ) {
        val songId = playerService.current?.id ?: -1L
        val document = playerService.lyricsDocument
        val status = playerService.lyricsStatus
        val activeLine = document?.lineAt(positionMs) ?: -1
        if (!force && songId == lastLyricsSongId && activeLine == lastLyricsLine &&
            status == lastLyricsStatus
        ) return

        lastLyricsSongId = songId
        lastLyricsLine = activeLine
        lastLyricsStatus = status
        btnLyricsOnline.isEnabled = songId >= 0
        btnLyricsImport.isEnabled = songId >= 0
        lyricsStatusText.text = when (status) {
            PlayerService.LyricsStatus.NONE -> getString(R.string.lyrics_hint)
            PlayerService.LyricsStatus.LOADING -> getString(R.string.lyrics_loading)
            PlayerService.LyricsStatus.AVAILABLE -> ""
            PlayerService.LyricsStatus.NOT_FOUND -> getString(R.string.lyrics_not_found)
            PlayerService.LyricsStatus.ERROR -> getString(R.string.lyrics_error)
        }
        if (document == null) {
            lyricsText.text = ""
            lyricsScroll.scrollTo(0, 0)
            return
        }

        if (!document.isSynced) {
            lyricsText.text = document.lines.joinToString("\n") { it.text }
            lyricsScroll.scrollTo(0, 0)
            return
        }

        val content = SpannableStringBuilder()
        document.lines.forEachIndexed { index, line ->
            if (index > 0) content.append('\n')
            val start = content.length
            content.append(line.text)
            if (index == activeLine) {
                content.setSpan(
                    ForegroundColorSpan(0xFFFFFFFF.toInt()),
                    start,
                    content.length,
                    SpannableStringBuilder.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                content.setSpan(
                    StyleSpan(Typeface.BOLD),
                    start,
                    content.length,
                    SpannableStringBuilder.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
        lyricsText.text = content
        if (activeLine >= 0) {
            val activeOffset = document.lines.take(activeLine).sumOf { it.text.length + 1 }
            lyricsText.post {
                val layout = lyricsText.layout ?: return@post
                val lineTop = layout.getLineTop(layout.getLineForOffset(activeOffset))
                lyricsScroll.smoothScrollTo(
                    0,
                    (lineTop - lyricsScroll.height / 2).coerceAtLeast(0)
                )
            }
        }
    }

    // ================================================================ nút Back (Android 16 dùng Back dự đoán)

    private fun handleBack(): Boolean {
        when {
            nowOpen -> closeNow()
            scanOpen -> closeScan()
            detailOpen -> closeDetail()
            searching -> closeSearch()
            else -> return false
        }
        return true
    }

    private fun syncBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return
        val need = nowOpen || scanOpen || detailOpen || searching
        if (need && backCallback == null) {
            val cb = OnBackInvokedCallback { handleBack() }
            backCallback = cb
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
        } else if (!need) {
            unregisterBackCallback()
        }
    }

    private fun unregisterBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return
        val cb = backCallback
        if (cb is OnBackInvokedCallback) {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(cb)
        }
        backCallback = null
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (!handleBack()) super.onBackPressed()
    }
}
