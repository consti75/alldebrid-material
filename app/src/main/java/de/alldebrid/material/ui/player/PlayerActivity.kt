@file:androidx.annotation.OptIn(UnstableApi::class)

package de.alldebrid.material.ui.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon as AndroidIcon
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import de.alldebrid.material.R
import de.alldebrid.material.data.local.PlaybackProgressStore
import de.alldebrid.material.ui.theme.AllDebridMaterialTheme
import de.alldebrid.material.util.Formatters
import de.alldebrid.material.util.MediaActions
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private const val SEEK_STEP_MS = 10_000L
private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
private val SLEEP_MINUTES = listOf(15, 30, 45, 60)

private val RESIZE_MODES = listOf(
    AspectRatioFrameLayout.RESIZE_MODE_FIT to R.string.video_fit,
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM to R.string.video_zoom,
    AspectRatioFrameLayout.RESIZE_MODE_FILL to R.string.video_stretch,
)

private enum class SleepMode { OFF, END_OF_TRACK, TIME }

/**
 * Fullscreen Media3 + NextLib (FFmpeg) video player modeled after Fichier M3:
 * gestures (tap, double-tap ±10s, hold 2×, vertical drag brightness/volume),
 * Picture-in-Picture, screen lock, aspect ratio toggle, rotation, audio/subtitle tracks,
 * speed, sleep timer, and A-B loop.
 */
class PlayerActivity : ComponentActivity() {

    private var exoPlayer: ExoPlayer? = null
    private var inPip by mutableStateOf(false)
    private var isPlayingState by mutableStateOf(false)
    private var streamUrlState by mutableStateOf("")
    private var streamTitleState by mutableStateOf("")

    private val pipSupported by lazy {
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val player = exoPlayer ?: return
            if (player.isPlaying) player.pause() else player.play()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        hideSystemBars()

        val initialUrl = intent.getStringExtra(EXTRA_URL).orEmpty()
        val initialTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        if (initialUrl.isBlank()) {
            finish()
            return
        }
        streamUrlState = initialUrl
        streamTitleState = initialTitle

        val renderersFactory = NextRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                setMediaItem(MediaItem.fromUri(initialUrl))
                prepare()
                playWhenReady = true
            }
        exoPlayer = player

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isPlayingState = isPlaying
                if (isPlaying) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                updatePipParams()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                updatePipParams()
            }
        })

        ContextCompat.registerReceiver(
            this,
            pipReceiver,
            IntentFilter(ACTION_PIP_TOGGLE),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        setContent {
            AllDebridMaterialTheme(darkTheme = true, dynamicColor = false) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    FichierStyleVideoScreen(
                        player = player,
                        title = streamTitleState.ifBlank { stringResource(R.string.player_title_default) },
                        inPip = inPip,
                        pipSupported = pipSupported,
                        onBack = { finish() },
                        onPip = ::enterPip,
                        onRotate = ::toggleOrientation,
                        onOpenExternal = {
                            player.pause()
                            MediaActions.openExternalPlayerChooser(this, streamUrlState, streamTitleState)
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newUrl = intent.getStringExtra(EXTRA_URL).orEmpty()
        val newTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        if (newUrl.isNotBlank() && newUrl != streamUrlState) {
            persistCurrentPosition()
            streamUrlState = newUrl
            streamTitleState = newTitle
            exoPlayer?.apply {
                setMediaItem(MediaItem.fromUri(newUrl))
                prepare()
                playWhenReady = true
            }
        }
    }

    private fun persistCurrentPosition() {
        val player = exoPlayer ?: return
        val key = streamTitleState.ifBlank { return }
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.coerceAtLeast(0L)
        if (dur > 0L) {
            PlaybackProgressStore.get(this).savePosition(key, pos, dur)
        }
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun toggleOrientation() {
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun buildPipParams(): PictureInPictureParams {
        val player = exoPlayer
        val playing = player?.isPlaying == true
        val size = player?.videoSize
        val ratio = if (size != null && size.width > 0 && size.height > 0) {
            (size.width * size.pixelWidthHeightRatio / size.height).coerceIn(0.42f, 2.38f)
        } else {
            16f / 9f
        }
        val toggleIntent = PendingIntent.getBroadcast(
            this,
            2,
            Intent(ACTION_PIP_TOGGLE).setPackage(packageName),
            PendingIntent.FLAG_IMMUTABLE
        )
        val label = getString(if (playing) R.string.player_pause else R.string.player_play)
        val icon = AndroidIcon.createWithResource(
            this,
            if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        )
        return PictureInPictureParams.Builder()
            .setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
            .setActions(listOf(RemoteAction(icon, label, label, toggleIntent)))
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setAutoEnterEnabled(playing)
                }
            }
            .build()
    }

    private fun updatePipParams() {
        if (pipSupported && !isFinishing) {
            runCatching { setPictureInPictureParams(buildPipParams()) }
        }
    }

    private fun enterPip() {
        if (pipSupported) {
            runCatching { enterPictureInPictureMode(buildPipParams()) }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && isPlayingState && !isFinishing) {
            enterPip()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
        if (!isInPictureInPictureMode) {
            hideSystemBars()
        }
    }

    override fun onStop() {
        super.onStop()
        persistCurrentPosition()
        if (!inPip) {
            exoPlayer?.pause()
        }
    }

    override fun onDestroy() {
        persistCurrentPosition()
        runCatching { unregisterReceiver(pipReceiver) }
        exoPlayer?.release()
        exoPlayer = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_URL = "extra_url"
        private const val EXTRA_TITLE = "extra_title"
        private const val ACTION_PIP_TOGGLE = "de.alldebrid.material.PIP_TOGGLE"

        fun createIntent(context: Context, url: String, title: String): Intent {
            return Intent(context, PlayerActivity::class.java).apply {
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_TITLE, title)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }
}

@Composable
private fun FichierStyleVideoScreen(
    player: ExoPlayer,
    title: String,
    inPip: Boolean,
    pipSupported: Boolean,
    onBack: () -> Unit,
    onPip: () -> Unit,
    onRotate: () -> Unit,
    onOpenExternal: () -> Unit
) {
    val context = LocalContext.current

    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var isBuffering by remember { mutableStateOf(player.playbackState == Player.STATE_BUFFERING) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var speed by remember { mutableFloatStateOf(1f) }
    var skipSilence by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(player.currentTracks) }

    var controlsVisible by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var resizeIndex by remember { mutableIntStateOf(0) }
    var showMenu by remember { mutableStateOf(false) }
    var showTracksMenu by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }
    var touchCounter by remember { mutableLongStateOf(0L) }

    // Sleep timer & A-B loop state
    var sleepMode by remember { mutableStateOf(SleepMode.OFF) }
    var sleepAtMs by remember { mutableLongStateOf(0L) }
    var loopStartMs by remember { mutableStateOf<Long?>(null) }
    var loopEndMs by remember { mutableStateOf<Long?>(null) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    errorMessage = null
                    durationMs = player.duration.coerceAtLeast(0L)
                } else if (playbackState == Player.STATE_ENDED && sleepMode == SleepMode.END_OF_TRACK) {
                    player.pause()
                    sleepMode = SleepMode.OFF
                }
            }

            override fun onTracksChanged(newTracks: Tracks) {
                tracks = newTracks
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                speed = playbackParameters.speed
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                errorMessage = error.localizedMessage ?: context.getString(R.string.player_error_generic)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    val progressStore = remember(context) { PlaybackProgressStore.get(context) }
    var resumePromptMs by remember(title) {
        mutableStateOf(progressStore.getPosition(title)?.positionMs)
    }

    // Auto-dismiss resume prompt after 12 seconds if ignored
    LaunchedEffect(resumePromptMs) {
        if (resumePromptMs != null) {
            delay(12_000L)
            resumePromptMs = null
        }
    }

    // Poll playback position, sleep timer, A-B loop, and persist progress every ~5s
    LaunchedEffect(player, title, sleepMode, sleepAtMs, loopStartMs, loopEndMs) {
        var ticksSinceSave = 0
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            val d = player.duration
            if (d > 0L) durationMs = d

            ticksSinceSave++
            if (ticksSinceSave >= 20) { // ~5 seconds
                ticksSinceSave = 0
                if (resumePromptMs == null && durationMs > 0L) {
                    progressStore.savePosition(title, positionMs, durationMs)
                }
            }

            val start = loopStartMs
            val end = loopEndMs
            if (start != null && end != null && end > start && positionMs >= end) {
                player.seekTo(start)
            }

            if (sleepMode == SleepMode.TIME && sleepAtMs > 0L && System.currentTimeMillis() >= sleepAtMs) {
                player.pause()
                sleepMode = SleepMode.OFF
                sleepAtMs = 0L
            }
            delay(250L)
        }
    }

    // Auto-hide controls after 3.5 seconds while playing
    LaunchedEffect(controlsVisible, touchCounter, isPlaying, showMenu, showTracksMenu) {
        if (controlsVisible && isPlaying && !showMenu && !showTracksMenu) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    LaunchedEffect(hint) {
        if (hint != null) {
            delay(900L)
            hint = null
        }
    }

    fun togglePlayPause() {
        if (errorMessage != null) {
            errorMessage = null
            player.prepare()
            player.play()
        } else if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.play()
        }
    }

    fun skipBy(deltaMs: Long) {
        val target = (player.currentPosition + deltaMs).coerceAtLeast(0L)
        val clamped = if (durationMs > 0L) target.coerceAtMost(durationMs) else target
        player.seekTo(clamped)
        positionMs = clamped
    }

    fun setPlaybackSpeed(newSpeed: Float) {
        player.setPlaybackParameters(PlaybackParameters(newSpeed))
        speed = newSpeed
    }

    fun selectTrack(override: TrackSelectionOverride?, trackType: Int) {
        val builder = player.trackSelectionParameters.buildUpon()
        if (override == null) {
            builder.clearOverridesOfType(trackType)
            if (trackType == C.TRACK_TYPE_TEXT) {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            }
        } else {
            if (trackType == C.TRACK_TYPE_TEXT) {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            }
            builder.setOverrideForType(override)
        }
        player.trackSelectionParameters = builder.build()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
                view.resizeMode = RESIZE_MODES[resizeIndex].first
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize()
        )

        if (inPip) return@Box

        VideoGesturesLayer(
            locked = locked,
            isPlayingProvider = { player.isPlaying },
            currentSpeedProvider = { speed },
            onTap = {
                controlsVisible = !controlsVisible
                touchCounter++
            },
            onSkip = { delta ->
                skipBy(delta)
                touchCounter++
            },
            onTogglePlay = {
                togglePlayPause()
                touchCounter++
            },
            onSpeedChange = { setPlaybackSpeed(it) },
            onHint = { hint = it }
        )

        if (isBuffering && errorMessage == null) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(64.dp),
                color = Color.White
            )
        }

        hint?.let { hintText ->
            Text(
                text = hintText,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 64.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
        }

        AnimatedVisibility(
            visible = resumePromptMs != null && errorMessage == null && !locked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(top = 64.dp, start = 16.dp, end = 16.dp)
        ) {
            val savedMs = resumePromptMs ?: 0L
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xE61C2422),
                contentColor = Color.White,
                tonalElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(
                            R.string.player_resume_prompt,
                            Formatters.formatDuration(savedMs)
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Button(
                        onClick = {
                            player.seekTo(savedMs)
                            positionMs = savedMs
                            resumePromptMs = null
                            touchCounter++
                        }
                    ) {
                        Text(stringResource(R.string.player_resume_action))
                    }
                    TextButton(
                        onClick = {
                            progressStore.clearPosition(title)
                            resumePromptMs = null
                        }
                    ) {
                        Text(stringResource(R.string.player_start_over), color = Color.White.copy(alpha = 0.85f))
                    }
                }
            }
        }

        errorMessage?.let { err ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp)
                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(20.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(text = err, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { togglePlayPause() }) {
                        Text(stringResource(R.string.player_retry), color = Color.White)
                    }
                    TextButton(onClick = onOpenExternal) {
                        Text(stringResource(R.string.player_open_external), color = Color.White)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            if (locked) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(16.dp)
                ) {
                    VideoControlButton(
                        icon = Icons.Outlined.Lock,
                        contentDescriptionRes = R.string.video_unlock,
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        locked = false
                        touchCounter++
                    }
                }
                return@AnimatedVisibility
            }

            Box(modifier = Modifier.fillMaxSize()) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Color.Black.copy(alpha = 0.48f))
                        .safeDrawingPadding()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VideoControlButton(
                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescriptionRes = R.string.action_back,
                        onClick = onBack
                    )
                    Text(
                        text = title,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    if (pipSupported) {
                        VideoControlButton(
                            icon = Icons.Outlined.PictureInPictureAlt,
                            contentDescriptionRes = R.string.video_pip,
                            onClick = onPip
                        )
                    }
                    VideoControlButton(
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescriptionRes = R.string.player_open_external,
                        onClick = onOpenExternal
                    )
                    VideoControlButton(
                        icon = Icons.Outlined.MoreVert,
                        contentDescriptionRes = R.string.player_more
                    ) {
                        showMenu = true
                    }
                }

                // Center playback controls
                if (errorMessage == null) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VideoControlButton(
                            icon = Icons.Outlined.Replay10,
                            contentDescriptionRes = R.string.video_back10
                        ) {
                            skipBy(-SEEK_STEP_MS)
                            touchCounter++
                        }
                        IconButton(
                            onClick = {
                                togglePlayPause()
                                touchCounter++
                            },
                            modifier = Modifier
                                .size(72.dp)
                                .background(Color.Black.copy(alpha = 0.48f), RoundedCornerShape(36.dp))
                        ) {
                            if (!isBuffering) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(
                                        if (isPlaying) R.string.player_pause else R.string.player_play
                                    ),
                                    modifier = Modifier.size(44.dp),
                                    tint = Color.White
                                )
                            }
                        }
                        VideoControlButton(
                            icon = Icons.Outlined.Forward10,
                            contentDescriptionRes = R.string.video_forward10
                        ) {
                            skipBy(SEEK_STEP_MS)
                            touchCounter++
                        }
                    }
                }

                // Bottom bar (SeekBar + utility buttons)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.48f))
                        .safeDrawingPadding()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    PlayerSeekBar(
                        positionMs = positionMs,
                        durationMs = durationMs,
                        onSeek = { target ->
                            player.seekTo(target)
                            positionMs = target
                            touchCounter++
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VideoControlButton(
                            icon = Icons.Outlined.LockOpen,
                            contentDescriptionRes = R.string.video_lock
                        ) {
                            locked = true
                        }
                        VideoControlButton(
                            icon = Icons.Outlined.Subtitles,
                            contentDescriptionRes = R.string.video_tracks
                        ) {
                            showTracksMenu = true
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            if (speed != 1f) {
                                Text(
                                    text = formatSpeedLabel(speed),
                                    modifier = Modifier.padding(start = 8.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                            }
                        }
                        VideoControlButton(
                            icon = Icons.Outlined.AspectRatio,
                            contentDescriptionRes = R.string.video_size
                        ) {
                            resizeIndex = (resizeIndex + 1) % RESIZE_MODES.size
                            hint = context.getString(RESIZE_MODES[resizeIndex].second)
                            touchCounter++
                        }
                        VideoControlButton(
                            icon = Icons.Outlined.ScreenRotation,
                            contentDescriptionRes = R.string.video_rotate,
                            onClick = onRotate
                        )
                    }
                }
            }
        }
    }

    if (showTracksMenu) {
        TracksSelectionDialog(
            tracks = tracks,
            onSelectTrack = { override, type -> selectTrack(override, type) },
            onDismiss = { showTracksMenu = false }
        )
    }

    if (showMenu) {
        PlayerOptionsDialog(
            speed = speed,
            sleepMode = sleepMode,
            sleepAtMs = sleepAtMs,
            loopStartMs = loopStartMs,
            loopEndMs = loopEndMs,
            skipSilence = skipSilence,
            onSpeedSelected = { setPlaybackSpeed(it) },
            onSleepSelected = { minutes ->
                when {
                    minutes == 0 -> {
                        sleepMode = SleepMode.OFF
                        sleepAtMs = 0L
                    }
                    minutes < 0 -> {
                        sleepMode = SleepMode.END_OF_TRACK
                        sleepAtMs = 0L
                    }
                    else -> {
                        sleepMode = SleepMode.TIME
                        sleepAtMs = System.currentTimeMillis() + minutes * 60_000L
                    }
                }
            },
            onMarkLoop = {
                when {
                    loopStartMs == null -> loopStartMs = player.currentPosition.coerceAtLeast(0L)
                    loopEndMs == null -> {
                        val current = player.currentPosition.coerceAtLeast(0L)
                        if (current > loopStartMs!!) {
                            loopEndMs = current
                        } else {
                            loopStartMs = null
                        }
                    }
                    else -> {
                        loopStartMs = null
                        loopEndMs = null
                    }
                }
            },
            onSkipSilenceChanged = { enabled ->
                skipSilence = enabled
                player.skipSilenceEnabled = enabled
            },
            onDismiss = { showMenu = false }
        )
    }
}

@Composable
private fun VideoControlButton(
    icon: ImageVector,
    @StringRes contentDescriptionRes: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(contentDescriptionRes),
            modifier = Modifier.size(28.dp),
            tint = Color.White
        )
    }
}

@Composable
private fun PlayerSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val shown = dragValue ?: positionMs.toFloat()
    val max = durationMs.coerceAtLeast(1L).toFloat()

    Column(modifier = modifier.fillMaxWidth()) {
        Slider(
            value = shown.coerceIn(0f, max),
            onValueChange = { dragValue = it },
            onValueChangeFinished = {
                dragValue?.let { onSeek(it.toLong()) }
                dragValue = null
            },
            valueRange = 0f..max,
            enabled = durationMs > 0L,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                disabledThumbColor = Color.White.copy(alpha = 0.5f),
                disabledInactiveTrackColor = Color.White.copy(alpha = 0.2f)
            )
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Text(
                text = Formatters.formatDuration(shown.toLong()),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.8f)
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = Formatters.formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.8f)
            )
        }
    }
}

/**
 * Tap: toggle bars. Double-tap left/right/center: -10s / +10s / play-pause.
 * Long press (500ms): temporary 2x speed. Vertical drag left: brightness, right: volume.
 */
@Composable
private fun VideoGesturesLayer(
    locked: Boolean,
    isPlayingProvider: () -> Boolean,
    currentSpeedProvider: () -> Float,
    onTap: () -> Unit,
    onSkip: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onHint: (String) -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) { context.getSystemService(AudioManager::class.java) }
    val brightnessLabel = stringResource(R.string.video_brightness)
    val volumeLabel = stringResource(R.string.video_volume)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(locked) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { offset ->
                        if (locked) return@detectTapGestures
                        when {
                            offset.x < size.width / 3f -> {
                                onSkip(-SEEK_STEP_MS)
                                onHint("−10 s")
                            }
                            offset.x > size.width * 2f / 3f -> {
                                onSkip(SEEK_STEP_MS)
                                onHint("+10 s")
                            }
                            else -> onTogglePlay()
                        }
                    },
                    onPress = {
                        if (locked) return@detectTapGestures
                        val previousSpeed = currentSpeedProvider()
                        val boosted = coroutineScope {
                            var activated = false
                            val job = launch {
                                delay(500L)
                                if (isPlayingProvider()) {
                                    activated = true
                                    onSpeedChange(2f)
                                    onHint("2×")
                                }
                            }
                            tryAwaitRelease()
                            job.cancel()
                            activated
                        }
                        if (boosted) {
                            onSpeedChange(previousSpeed)
                        }
                    }
                )
            }
            .pointerInput(locked) {
                if (locked || activity == null || audioManager == null) return@pointerInput
                var isLeftSide = false
                var currentLevel = 0f
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        isLeftSide = offset.x < size.width / 2f
                        currentLevel = if (isLeftSide) {
                            activity.window.attributes.screenBrightness.takeIf { it >= 0f }
                                ?: (Settings.System.getInt(
                                    activity.contentResolver,
                                    Settings.System.SCREEN_BRIGHTNESS,
                                    128
                                ) / 255f).coerceIn(0f, 1f)
                        } else {
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol
                        }
                    }
                ) { change, dragAmount ->
                    change.consume()
                    currentLevel = (currentLevel - dragAmount / (size.height * 0.7f)).coerceIn(0f, 1f)
                    val percent = "${(currentLevel * 100).toInt()} %"
                    if (isLeftSide) {
                        activity.window.attributes = activity.window.attributes.apply {
                            screenBrightness = currentLevel.coerceAtLeast(0.01f)
                        }
                        onHint("$brightnessLabel $percent")
                    } else {
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        runCatching {
                            audioManager.setStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                (currentLevel * maxVol).roundToInt(),
                                0
                            )
                        }
                        onHint("$volumeLabel $percent")
                    }
                }
            }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TracksSelectionDialog(
    tracks: Tracks,
    onSelectTrack: (TrackSelectionOverride?, Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.video_tracks)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                listOf(
                    C.TRACK_TYPE_TEXT to R.string.video_subtitles,
                    C.TRACK_TYPE_AUDIO to R.string.video_audio
                ).forEach { (type, titleRes) ->
                    val groups = tracks.groups.filter { it.type == type }
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (groups.isEmpty() && type == C.TRACK_TYPE_AUDIO) {
                        Text(
                            text = stringResource(R.string.player_no_tracks),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (type == C.TRACK_TYPE_TEXT) {
                                FilterChip(
                                    selected = groups.none { it.isSelected },
                                    onClick = { onSelectTrack(null, type) },
                                    label = { Text(stringResource(R.string.player_off)) }
                                )
                            }
                            var index = 0
                            groups.forEach { group ->
                                for (i in 0 until group.length) {
                                    index++
                                    val format = group.getTrackFormat(i)
                                    val lang = format.language
                                        ?.takeIf { it != "und" }
                                        ?.let { Locale.forLanguageTag(it).displayLanguage }
                                    val label = listOfNotNull(
                                        lang?.takeIf { it.isNotBlank() },
                                        format.label?.takeIf { it.isNotBlank() && it != lang }
                                    ).joinToString(" · ").ifEmpty { "#$index" }

                                    FilterChip(
                                        selected = group.isTrackSelected(i),
                                        onClick = {
                                            onSelectTrack(TrackSelectionOverride(group.mediaTrackGroup, i), type)
                                        },
                                        enabled = group.isTrackSupported(i),
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerOptionsDialog(
    speed: Float,
    sleepMode: SleepMode,
    sleepAtMs: Long,
    loopStartMs: Long?,
    loopEndMs: Long?,
    skipSilence: Boolean,
    onSpeedSelected: (Float) -> Unit,
    onSleepSelected: (Int) -> Unit,
    onMarkLoop: () -> Unit,
    onSkipSilenceChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.player_more)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Playback speed
                Text(
                    text = stringResource(R.string.player_speed),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SPEEDS.forEach { s ->
                        FilterChip(
                            selected = speed == s,
                            onClick = { onSpeedSelected(s) },
                            label = { Text(formatSpeedLabel(s)) }
                        )
                    }
                }

                HorizontalDivider()

                // Sleep timer
                val remainingMin = if (sleepMode == SleepMode.TIME && sleepAtMs > 0L) {
                    (((sleepAtMs - System.currentTimeMillis()) / 60_000L) + 1L).coerceAtLeast(1L).toInt()
                } else 0
                val sleepHeader = if (remainingMin > 0) {
                    "${stringResource(R.string.player_sleep)} · ${stringResource(R.string.player_n_minutes, remainingMin)}"
                } else {
                    stringResource(R.string.player_sleep)
                }
                Text(
                    text = sleepHeader,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = sleepMode == SleepMode.OFF,
                        onClick = { onSleepSelected(0) },
                        label = { Text(stringResource(R.string.player_off)) }
                    )
                    FilterChip(
                        selected = sleepMode == SleepMode.END_OF_TRACK,
                        onClick = { onSleepSelected(-1) },
                        label = { Text(stringResource(R.string.player_sleep_end)) }
                    )
                    SLEEP_MINUTES.forEach { mins ->
                        FilterChip(
                            selected = false,
                            onClick = { onSleepSelected(mins) },
                            label = { Text(stringResource(R.string.player_n_minutes, mins)) }
                        )
                    }
                }

                HorizontalDivider()

                // A-B Loop
                Text(
                    text = stringResource(R.string.player_loop),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                FilterChip(
                    selected = loopStartMs != null,
                    onClick = onMarkLoop,
                    label = {
                        Text(
                            text = when {
                                loopStartMs == null -> stringResource(R.string.player_loop_start)
                                loopEndMs == null -> "A ${Formatters.formatDuration(loopStartMs)} · ${stringResource(R.string.player_loop_end)}"
                                else -> "A ${Formatters.formatDuration(loopStartMs)} – B ${Formatters.formatDuration(loopEndMs)} · ${stringResource(R.string.player_off)}"
                            }
                        )
                    }
                )

                HorizontalDivider()

                // Skip silence
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.player_skip_silence),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = stringResource(R.string.player_skip_silence_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = skipSilence,
                        onCheckedChange = onSkipSilenceChanged
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

private fun formatSpeedLabel(speed: Float): String {
    val text = if (speed % 1f == 0f) "${speed.toInt()}" else String.format(Locale.getDefault(), "%.2g", speed)
    return "${text}×"
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
