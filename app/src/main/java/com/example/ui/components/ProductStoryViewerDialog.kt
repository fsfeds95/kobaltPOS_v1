package com.example.ui.components

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.model.ProductVideo
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

sealed class ProductStoryItem {
    data class Photo(val uri: String, val isCover: Boolean = false) : ProductStoryItem()
    data class Video(val video: ProductVideo) : ProductStoryItem()
}

object ProductStoryViewerLogic {
    const val IMAGE_DURATION_MS = 5_000L
    const val VIDEO_LOOP_COUNT = 2
    const val HOLD_THRESHOLD_MS = 180L

    fun previousIndex(currentIndex: Int): Int = (currentIndex - 1).coerceAtLeast(0)

    fun nextIndex(currentIndex: Int, totalCount: Int): Int {
        if (totalCount <= 0) return 0
        return (currentIndex + 1).coerceAtMost(totalCount - 1)
    }

    fun nextIndexWithLoop(currentIndex: Int, totalCount: Int): Int {
        if (totalCount <= 0) return 0
        return (currentIndex + 1) % totalCount
    }

    fun advanceElapsedMs(
        elapsedMs: Long,
        deltaMs: Long,
        durationMs: Long = IMAGE_DURATION_MS,
        isPaused: Boolean,
    ): Long {
        if (durationMs <= 0L) return 0L
        if (isPaused || deltaMs <= 0L) return elapsedMs.coerceIn(0L, durationMs)
        return (elapsedMs + deltaMs).coerceIn(0L, durationMs)
    }

    fun shouldAdvanceImage(
        elapsedMs: Long,
        durationMs: Long = IMAGE_DURATION_MS,
    ): Boolean = durationMs > 0L && elapsedMs >= durationMs

    fun imageProgress(
        elapsedMs: Long,
        durationMs: Long = IMAGE_DURATION_MS,
    ): Float {
        if (durationMs <= 0L) return 0f
        return (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    fun shouldRestartVideoOnEnd(
        completedLoopsAfterEnd: Int,
        totalLoops: Int = VIDEO_LOOP_COUNT,
        totalItems: Int,
    ): Boolean {
        if (totalItems <= 1) return true
        return completedLoopsAfterEnd < totalLoops
    }

    fun videoTotalProgress(
        completedLoops: Int,
        singlePlayProgress: Float,
        totalLoops: Int = VIDEO_LOOP_COUNT,
    ): Float {
        val clampedSingle = singlePlayProgress.coerceIn(0f, 1f)
        if (totalLoops <= 1) return clampedSingle
        val boundedLoops = completedLoops.coerceIn(0, totalLoops - 1)
        return ((boundedLoops + clampedSingle) / totalLoops.toFloat()).coerceIn(0f, 1f)
    }

    fun segmentProgress(
        segmentIndex: Int,
        currentIndex: Int,
        currentItemProgress: Float,
    ): Float {
        return when {
            segmentIndex < currentIndex -> 1f
            segmentIndex > currentIndex -> 0f
            else -> currentItemProgress.coerceIn(0f, 1f)
        }
    }
}

private fun Modifier.storyTapOrHold(
    key: Any?,
    onTap: (() -> Unit)? = null,
    onHoldChanged: (Boolean) -> Unit,
): Modifier = pointerInput(key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var didEnterHold = false
        try {
            val upOrCancel = withTimeoutOrNull(ProductStoryViewerLogic.HOLD_THRESHOLD_MS) {
                waitForUpOrCancellation()
            }
            if (upOrCancel != null) {
                if (!upOrCancel.isConsumed && upOrCancel.id == down.id) {
                    onTap?.invoke()
                }
            } else {
                val stillPressed = currentEvent.changes.any {
                    it.id == down.id && it.pressed && !it.isConsumed
                }
                if (stillPressed) {
                    didEnterHold = true
                    onHoldChanged(true)
                    waitForUpOrCancellation()
                }
            }
        } finally {
            if (didEnterHold) {
                onHoldChanged(false)
            }
        }
    }
}

@Composable
fun ProductStoryViewerDialog(
    productName: String,
    items: List<ProductStoryItem>,
    initialIndex: Int,
    onDismiss: () -> Unit,
) {
    if (items.isEmpty()) return

    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val safeStart = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeStart,
        pageCount = { items.size },
    )

    val pageLoadStates = remember(items) { mutableStateMapOf<Int, KobaltImageLoadState>() }
    val pageVideoErrors = remember(items) { mutableStateMapOf<Int, Boolean>() }

    var activeVideoProgress by remember { mutableFloatStateOf(0f) }
    var imageElapsedMs by remember { mutableLongStateOf(0L) }
    var isHoldPaused by remember { mutableStateOf(false) }
    var isUserVideoPaused by remember { mutableStateOf(false) }
    var isLifecyclePaused by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isLifecyclePaused = true
                Lifecycle.Event.ON_RESUME -> isLifecyclePaused = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        activeVideoProgress = 0f
        imageElapsedMs = 0L
        isHoldPaused = false
        isUserVideoPaused = false
    }

    val currentPage = pagerState.currentPage
    val currentItem = items.getOrNull(currentPage)
    val isCurrentVideo = currentItem is ProductStoryItem.Video
    val currentPhotoState = pageLoadStates[currentPage] ?: KobaltImageLoadState.LOADING
    val isCurrentPhotoReady = !isCurrentVideo && currentPhotoState == KobaltImageLoadState.SUCCESS
    val isCurrentPhotoError = !isCurrentVideo && currentPhotoState == KobaltImageLoadState.ERROR
    val isCurrentVideoError = isCurrentVideo && (pageVideoErrors[currentPage] == true)

    fun goToPrevious() {
        val target = ProductStoryViewerLogic.previousIndex(pagerState.currentPage)
        if (target != pagerState.currentPage) {
            coroutineScope.launch {
                pagerState.animateScrollToPage(target)
            }
        } else {
            imageElapsedMs = 0L
            activeVideoProgress = 0f
        }
    }

    fun goToNextWithLoop() {
        val target = ProductStoryViewerLogic.nextIndexWithLoop(pagerState.currentPage, items.size)
        if (target != pagerState.currentPage) {
            coroutineScope.launch {
                pagerState.animateScrollToPage(target)
            }
        } else {
            imageElapsedMs = 0L
        }
    }

    val isImageTimerPaused = isHoldPaused || isLifecyclePaused || !isCurrentPhotoReady || isCurrentPhotoError

    // 5-second auto-advance countdown for photos (starts only once image has finished loading)
    LaunchedEffect(currentPage, isCurrentVideo, isImageTimerPaused) {
        if (isCurrentVideo || isImageTimerPaused) return@LaunchedEffect
        var lastTickNanos = System.nanoTime()
        while (true) {
            delay(50L)
            val nowNanos = System.nanoTime()
            val deltaMs = ((nowNanos - lastTickNanos) / 1_000_000L).coerceAtLeast(0L)
            lastTickNanos = nowNanos
            val updated = ProductStoryViewerLogic.advanceElapsedMs(
                elapsedMs = imageElapsedMs,
                deltaMs = deltaMs,
                durationMs = ProductStoryViewerLogic.IMAGE_DURATION_MS,
                isPaused = false,
            )
            imageElapsedMs = updated
            if (ProductStoryViewerLogic.shouldAdvanceImage(updated, ProductStoryViewerLogic.IMAGE_DURATION_MS)) {
                goToNextWithLoop()
                if (items.size > 1) break
                lastTickNanos = System.nanoTime()
            }
        }
    }

    val activeItemProgress = if (isCurrentVideo) {
        activeVideoProgress
    } else {
        ProductStoryViewerLogic.imageProgress(imageElapsedMs, ProductStoryViewerLogic.IMAGE_DURATION_MS)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("story_viewer_dialog"),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val item = items[page]
                val isPageActive = pagerState.currentPage == page
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                    contentAlignment = Alignment.Center,
                ) {
                    when (item) {
                        is ProductStoryItem.Photo -> {
                            KobaltProductImage(
                                photoUri = item.uri,
                                contentDescription = "$productName ${page + 1}",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 68.dp, bottom = 16.dp),
                                cornerRadius = 16.dp,
                                placeholderIcon = Icons.Default.PhotoLibrary,
                                placeholderIconSize = 48.dp,
                                showErrorDetails = true,
                                onLoadStateChanged = { state ->
                                    val previous = pageLoadStates[page]
                                    pageLoadStates[page] = state
                                    if (isPageActive && previous == KobaltImageLoadState.ERROR && state == KobaltImageLoadState.LOADING) {
                                        imageElapsedMs = 0L
                                    }
                                },
                            )
                        }
                        is ProductStoryItem.Video -> {
                            StoryVideoSurface(
                                video = item.video,
                                isActive = isPageActive,
                                totalItems = items.size,
                                isHoldPaused = isPageActive && isHoldPaused,
                                isUserPaused = isPageActive && isUserVideoPaused,
                                isLifecyclePaused = isLifecyclePaused,
                                onProgressChanged = { progress ->
                                    if (isPageActive) {
                                        activeVideoProgress = progress
                                    }
                                },
                                onErrorStateChanged = { hasError ->
                                    pageVideoErrors[page] = hasError
                                },
                                onUserResumeFromRetry = {
                                    if (isPageActive) {
                                        isUserVideoPaused = false
                                    }
                                },
                                onVideoSequenceCompleted = {
                                    if (isPageActive) {
                                        goToNextWithLoop()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 68.dp, bottom = 16.dp),
                            )
                        }
                    }
                }
            }

            // Gesture zones: left 28% = previous / hold pause, center 44% = hold pause (or video play/pause), right 28% = next (loop) / hold pause
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 80.dp, bottom = 24.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(0.28f)
                        .semantics {
                            contentDescription = "Anterior"
                            role = Role.Button
                            onClick(label = "Anterior") {
                                goToPrevious()
                                true
                            }
                        }
                        .storyTapOrHold(
                            key = "prev_${currentPage}_${items.size}",
                            onTap = { goToPrevious() },
                            onHoldChanged = { held -> isHoldPaused = held },
                        )
                        .testTag("story_tap_previous"),
                )
                if (isCurrentPhotoError || isCurrentVideoError) {
                    // Keep center clear so Retry button works without gesture interception
                    Spacer(modifier = Modifier.weight(0.44f))
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(0.44f)
                            .storyTapOrHold(
                                key = "center_${currentPage}_$isCurrentVideo",
                                onTap = if (isCurrentVideo) {
                                    { isUserVideoPaused = !isUserVideoPaused }
                                } else {
                                    null
                                },
                                onHoldChanged = { held -> isHoldPaused = held },
                            )
                            .testTag("story_hold_center"),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(0.28f)
                        .semantics {
                            contentDescription = "Siguiente"
                            role = Role.Button
                            onClick(label = "Siguiente") {
                                goToNextWithLoop()
                                true
                            }
                        }
                        .storyTapOrHold(
                            key = "next_${currentPage}_${items.size}",
                            onTap = { goToNextWithLoop() },
                            onHoldChanged = { held -> isHoldPaused = held },
                        )
                        .testTag("story_tap_next"),
                )
            }

            // Top gradient scrim + segmented progress bars + product name + close button ONLY
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Black.copy(alpha = 0.28f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("story_progress_bar"),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.indices.forEach { index ->
                        val progress = ProductStoryViewerLogic.segmentProgress(
                            segmentIndex = index,
                            currentIndex = currentPage,
                            currentItemProgress = activeItemProgress,
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.30f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(progress)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = productName.ifBlank { "Producto" },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 4.dp, end = 8.dp)
                            .testTag("story_product_name"),
                    )

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("product_detail_close_lightbox"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar visor",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun StoryVideoSurface(
    video: ProductVideo,
    isActive: Boolean,
    totalItems: Int,
    isHoldPaused: Boolean,
    isUserPaused: Boolean,
    isLifecyclePaused: Boolean,
    onProgressChanged: (Float) -> Unit,
    onErrorStateChanged: (Boolean) -> Unit,
    onUserResumeFromRetry: () -> Unit,
    onVideoSequenceCompleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val kobaltColors = LocalKobaltColors.current

    if (!isActive) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            KobaltVideoThumbnail(
                video = video,
                contentDescription = "Vista previa de video",
                cornerRadius = 16.dp,
                showPlayIcon = false,
                showDurationBadge = false,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    var isBuffering by remember(video.url) { mutableStateOf(true) }
    var errorMessage by remember(video.url) { mutableStateOf<String?>(null) }
    var retryCounter by remember(video.url) { mutableLongStateOf(0L) }
    var completedLoops by remember(video.url, retryCounter) { mutableIntStateOf(0) }

    LaunchedEffect(errorMessage) {
        onErrorStateChanged(errorMessage != null)
    }

    val exoPlayer = remember(video.url, retryCounter) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(video.url))
            repeatMode = Player.REPEAT_MODE_OFF
            playWhenReady = true
            prepare()
        }
    }

    val shouldPlay = !isHoldPaused && !isUserPaused && !isLifecyclePaused && errorMessage == null

    LaunchedEffect(exoPlayer, shouldPlay) {
        exoPlayer.playWhenReady = shouldPlay
    }

    DisposableEffect(exoPlayer, totalItems) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    errorMessage = null
                } else if (playbackState == Player.STATE_ENDED) {
                    val nextCompleted = completedLoops + 1
                    val restart = ProductStoryViewerLogic.shouldRestartVideoOnEnd(
                        completedLoopsAfterEnd = nextCompleted,
                        totalLoops = ProductStoryViewerLogic.VIDEO_LOOP_COUNT,
                        totalItems = totalItems,
                    )
                    if (restart) {
                        completedLoops = if (totalItems <= 1) {
                            nextCompleted % ProductStoryViewerLogic.VIDEO_LOOP_COUNT
                        } else {
                            nextCompleted
                        }
                        exoPlayer.seekTo(0L)
                        exoPlayer.playWhenReady = !isHoldPaused && !isUserPaused && !isLifecyclePaused
                    } else {
                        onProgressChanged(1f)
                        onVideoSequenceCompleted()
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                errorMessage = "No se pudo reproducir el video."
                onProgressChanged(0f)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, errorMessage, isBuffering, completedLoops) {
        while (errorMessage == null) {
            val duration = exoPlayer.duration
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (duration > 0L && !isBuffering) {
                val singlePlayProgress = (pos.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                onProgressChanged(
                    ProductStoryViewerLogic.videoTotalProgress(
                        completedLoops = completedLoops,
                        singlePlayProgress = singlePlayProgress,
                        totalLoops = ProductStoryViewerLogic.VIDEO_LOOP_COUNT,
                    ),
                )
            }
            delay(50L)
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
            .testTag("story_video_surface"),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    player = exoPlayer
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (isBuffering && errorMessage == null) {
            CircularProgressIndicator(
                color = kobaltColors.cyanHighlight,
                strokeWidth = 3.dp,
                modifier = Modifier.size(36.dp),
            )
        }

        AnimatedVisibility(
            visible = isUserPaused && errorMessage == null && !isBuffering,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.56f),
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Pause,
                        contentDescription = "Video en pausa",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
        }

        if (errorMessage != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(36.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                )
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        errorMessage = null
                        onUserResumeFromRetry()
                        isBuffering = true
                        onProgressChanged(0f)
                        retryCounter += 1L
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = kobaltColors.cyanHighlight,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("story_video_retry_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reintentar")
                }
            }
        }
    }
}
