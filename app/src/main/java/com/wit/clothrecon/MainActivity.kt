package com.wit.clothrecon

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.util.Patterns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import com.wit.clothrecon.ui.theme.ClothReconTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

// ============================================================
// Activity
// ============================================================

// Must match the total of the animators in res/animator (and windowSplashScreenAnimationDuration)
private const val SPLASH_ANIMATION_MS = 1200L

class MainActivity : ComponentActivity() {

    private val photoViewModel: PhotoViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen() // must come before super.onCreate
        super.onCreate(savedInstanceState)
        holdSplashForAnimation(splash)
        enableEdgeToEdge()
        requestHighRefreshRate()
        if (savedInstanceState == null) handleShareIntent(intent) // app was launched by the share
        setContent {
            ClothReconTheme {
                UploadScreen(photoViewModel)
            }
        }
    }

    /**
     * Android 12+ plays the animated icon from res/drawable-v31/splash_icon.xml, but removes the splash
     * as soon as the app is ready. This keeps it up until the 900 ms animation has finished (cold starts only,
     * after that the time has already passed). The animation ends back where it began, so if the app is
     * slower than the animation, the splash just rests on the first frame.
     */
    private fun holdSplashForAnimation(splash: SplashScreen) {
        if (Build.VERSION.SDK_INT < 31) return
        val holdUntil = Process.getStartUptimeMillis() + SPLASH_ANIMATION_MS + 100
        splash.setKeepOnScreenCondition { SystemClock.uptimeMillis() < holdUntil }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent) // app was already open
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        // Shared text can contain a caption around the link, so pull out just the link
        val matcher = Patterns.WEB_URL.matcher(text)
        if (matcher.find()) photoViewModel.onLinkChanged(matcher.group())
    }

    /** Asks the system for the display's highest refresh rate. It's a hint, the system may still decide otherwise. */
    @Suppress("DEPRECATION")
    private fun requestHighRefreshRate() {
        val best = windowManager.defaultDisplay.supportedModes.maxOfOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.also { it.preferredRefreshRate = best }
    }
}

// ============================================================
// State of the bottom button. Its animated value is only ever read while drawing,
// so the hold animation never recomposes anything.
// ============================================================

@Stable
private class ActionState {
    var holdMode by mutableStateOf(false)
    var analyzing by mutableStateOf(false)
    var releasing by mutableStateOf(false)
    var cameraMode by mutableStateOf(false)
    var pressing by mutableStateOf(false) // a finger is on the main button

    /** The button is held, filling or analyzing: nothing it could analyze may change underneath it. */
    val locked: Boolean get() = pressing || holdMode || analyzing || releasing

    val progress = Animatable(1f) // 1 = button fully filled
    var releaseJob: Job? = null
    var holdJob: Job? = null
}

/**
 * From Android 17 (API 37) reaching a local address, like the backend at 10.0.2.2, needs this
 * runtime permission. Written as a string because older SDKs have no constant for it.
 */
private const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

private fun hasLocalNetworkPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < 37 ||
        ContextCompat.checkSelfPermission(context, LOCAL_NETWORK_PERMISSION) == PackageManager.PERMISSION_GRANTED

// Outer corners fully round, inner corners small
private val LeftShape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 6.dp, bottomEnd = 6.dp)
private val RightShape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 28.dp, bottomEnd = 28.dp)
private val FullShape = RoundedCornerShape(28.dp)

// ============================================================
// Screen
// ============================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UploadScreen(viewModel: PhotoViewModel) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val state = remember { ActionState() }
    var hint by remember { mutableStateOf<String?>(null) }
    var hintJob by remember { mutableStateOf<Job?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var shotPending by remember { mutableStateOf(false) }   // a camera photo is being saved
    var skipEntrance by remember { mutableStateOf(false) }  // true: the next photo appears without its entrance animation

    val photo = viewModel.photo
    val link = viewModel.link
    val canAnalyze = link.isNotBlank() || photo != null

    fun dismissKeyboard() = focusManager.clearFocus()

    fun showMessage(text: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(text)
        }
    }

    fun showHint(text: String) {
        hintJob?.cancel()
        hint = text
        hintJob = scope.launch {
            delay(2000.milliseconds) // same as the snackbar's short duration
            hint = null
        }
    }

    val localNetworkPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) showMessage("Local network access is needed to reach the server")
    }

    fun requestLocalNetwork() = localNetworkPermission.launch(LOCAL_NETWORK_PERMISSION)

    // Asked once on start, so the first analysis doesn't have to stop for it
    LaunchedEffect(Unit) {
        if (!hasLocalNetworkPermission(context)) requestLocalNetwork()
    }

    /** Cancels a hold that hasn't reached the analysis yet and puts the button back to rest. */
    fun resetHold() {
        if (state.analyzing) return
        state.holdJob?.cancel()
        state.releaseJob?.cancel()
        scope.launch {
            state.progress.snapTo(1f)
            state.holdMode = false
            state.releasing = false
        }
    }

    /**
     * The real analysis, in place of the six second timer that used to stand here.
     * Sends the photo (or the link) to the backend and reports what came back.
     *
     * There is no result view yet, so the answer arrives in the snackbar.
     */
    suspend fun runAnalysis() {
        // Without the local network permission Android 17 silently blocks the request,
        // so ask for it instead of failing with "could not reach the server"
        if (!hasLocalNetworkPermission(context)) {
            requestLocalNetwork()
            showMessage("Allow local network access, then try again.")
            return
        }

        // What is being analyzed right now. A link shared from another app can replace the
        // content while the request is in flight, and an answer about content that is already
        // gone must not be shown.
        val startedOn = viewModel.photo?.uri to viewModel.link

        val result = if (viewModel.link.isNotBlank()) {
            analyzeLink(viewModel.link)
        } else {
            viewModel.loadOriginalBitmap(ANALYSIS_MAX_SIDE)
                ?.let { analyzeImage(it) }
                ?: AnalysisResult.Failure("The image could not be read.")
        }

        if (viewModel.photo?.uri to viewModel.link != startedOn) return

        showMessage(
            when (result) {
                is AnalysisResult.Failure -> result.message
                is AnalysisResult.Success -> when {
                    !result.hasClothing -> "No clothing found in this image."
                    // Vision can find the same garment twice, so each name is listed once
                    else -> result.items.distinctBy { it.name }.joinToString { it.name }
                }
            }
        )
    }

    // When the keyboard goes away by any route, the text box drops its focus
    val imeVisible = WindowInsets.isImeVisible
    var wasImeVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (wasImeVisible && !imeVisible) focusManager.clearFocus()
        wasImeVisible = imeVisible
    }

    LaunchedEffect(state.analyzing) { if (state.analyzing) dismissKeyboard() }

    // Anything that changes what could be analyzed cancels a hold in progress,
    // so an analysis can never start on something that is gone
    LaunchedEffect(link) {
        if (link.isNotBlank() && state.cameraMode) state.cameraMode = false // a link ends camera mode
        resetHold()
    }
    LaunchedEffect(canAnalyze) { if (!canAnalyze) resetHold() }       // photo deleted or link cleared
    LaunchedEffect(state.cameraMode) { if (state.cameraMode) resetHold() } // camera opened by the other button

    // The photo is ready: swap the camera for it and let the buttons return
    LaunchedEffect(photo?.uri) {
        if (shotPending) {
            shotPending = false
            state.cameraMode = false
        }
    }

    // Safety net in case saving the photo fails
    LaunchedEffect(shotPending) {
        if (shotPending) {
            delay(2000.milliseconds)
            if (shotPending) {
                shotPending = false
                state.cameraMode = false
            }
        }
    }

    // One picker at a time: true from the moment it launches until it returns a result or is canceled
    var pickerOpen by rememberSaveable { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        pickerOpen = false
        if (uri != null) {
            skipEntrance = false
            state.cameraMode = false // a picked file replaces the camera view
            viewModel.onMediaPicked(uri)
        }
    }

    fun openPicker() {
        if (pickerOpen || state.analyzing) return
        pickerOpen = true
        dismissKeyboard()
        photoPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
        )
    }

    // Back gesture leaves the camera
    BackHandler(enabled = state.cameraMode) { state.cameraMode = false }

    fun takePhoto() {
        if (shotPending) return
        val capture = imageCapture ?: return
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // remove the previous shot
        val file = File(dir, "shot_${System.currentTimeMillis()}.jpg")
        capture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    skipEntrance = true
                    shotPending = true // the camera stays up until the photo is ready, so there's no empty flash
                    viewModel.onPhotoPicked(Uri.fromFile(file))
                }

                override fun onError(exception: ImageCaptureException) {
                    showMessage("Couldn't take the photo")
                }
            }
        )
    }

    val cameraPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) state.cameraMode = true else showMessage("Camera permission is needed")
    }

    fun onCameraButton() {
        if (state.analyzing || shotPending) return
        if (state.cameraMode) {
            takePhoto()
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            state.cameraMode = true
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { dismissKeyboard() })
                }
                .pointerInput(Unit) {
                    var total = 0f
                    detectVerticalDragGestures(
                        onDragStart = { total = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            total += dragAmount
                            // Negative means the finger moved up
                            if (total < -100.dp.toPx()) {
                                total = 0f
                                if (!state.locked) openPicker()
                            }
                        }
                    )
                },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                ActionBar(
                    state = state,
                    canAnalyze = canAnalyze,
                    onUpload = ::openPicker,
                    onCamera = ::onCameraButton,
                    onAnalyze = { runAnalysis() }
                )
            }
        ) { innerPadding ->
            val barHeight = innerPadding.calculateBottomPadding()

            // Resting position: just above the button. With the keyboard open: just above the keyboard.
            // union() takes the larger of the two, and the padding follows the keyboard animation smoothly.
            val ime = WindowInsets.ime
            val fieldInsets = remember(ime, barHeight) {
                ime.add(WindowInsets(bottom = 8.dp)).union(WindowInsets(bottom = barHeight))
            }

            val video = viewModel.video
            // The slider belongs to a video on screen, never to the camera
            val showVideoUi = video != null && !state.cameraMode

            // Everything that floats above the button lives in this one Box
            Box(modifier = Modifier.fillMaxSize()) {

                PhotoArea(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(
                            start = 16.dp,
                            top = 16.dp,
                            end = 16.dp,
                            bottom = if (showVideoUi) 112.dp else 72.dp
                        ),
                    cameraMode = state.cameraMode,
                    photo = photo,
                    video = video,
                    linkMode = link.isNotBlank(),
                    locked = state.locked,
                    skipEntrance = skipEntrance,
                    scrubFraction = { viewModel.scrubFraction },
                    onDelete = viewModel::clearMedia,
                    onCameraReady = { imageCapture = it }
                )

                LinkField(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(fieldInsets)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    link = link,
                    hint = hint,
                    enabled = !state.analyzing,
                    onLinkChange = viewModel::onLinkChanged,
                    onPaste = {
                        val found = findLinkOnClipboard(context)
                        if (found != null) viewModel.onLinkChanged(found)
                        else showHint("No link found on the clipboard")
                    },
                    onDone = ::dismissKeyboard
                )

                // Slider and preview bubble, only for a video that is on screen
                if (photo != null && showVideoUi) {
                    VideoControls(viewModel, enabled = !state.locked, barHeight = barHeight)
                }
            }
        }

        // Snackbar: themed, low on the screen, just above the navigation bar
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = MaterialTheme.shapes.large,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

// ============================================================
// Bottom button bar
// ============================================================

@Composable
private fun ActionBar(
    state: ActionState,
    canAnalyze: Boolean,
    onUpload: () -> Unit,
    onCamera: () -> Unit,
    onAnalyze: suspend () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val cameraMode = state.cameraMode
    val analyzing = state.analyzing
    val holdMode = state.holdMode
    val releasing = state.releasing
    // With a photo, a video or a link, the main button takes the whole width and the camera button is hidden
    val mainShape = if (canAnalyze && !cameraMode) FullShape else LeftShape

    Surface(color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val smallWidth = 72.dp
            val bigWidth = maxWidth - 32.dp - 4.dp - smallWidth
            val fullWidth = maxWidth - 32.dp

            val leftWidth by animateDpAsState(
                when {
                    cameraMode -> smallWidth
                    canAnalyze -> fullWidth
                    else -> bigWidth
                },
                tween(350),
                label = "leftWidth"
            )
            val rightWidth by animateDpAsState(
                if (cameraMode) bigWidth else smallWidth,
                tween(350),
                label = "rightWidth"
            )

            // The camera button is hidden at rest when there is content, but it has to stay while the buttons animate
            val showCameraButton = !canAnalyze || cameraMode || leftWidth < fullWidth

            Row(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Main button (a plus icon while the camera is open)
                Surface(
                    modifier = Modifier
                        .width(leftWidth)
                        .pointerInput(canAnalyze, analyzing, releasing, cameraMode) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                state.pressing = true // locks swipe-to-delete and the slider while the button is held
                                try {
                                    if (analyzing || releasing) {
                                        waitForUpOrCancellation() // swallow the whole gesture, no tap, no hold
                                        return@awaitEachGesture
                                    }
                                    if (cameraMode) {
                                        // Plus: just leave the camera, the buttons return to normal
                                        val up = waitForUpOrCancellation()
                                        if (up != null) state.cameraMode = false
                                        return@awaitEachGesture
                                    }
                                    val start = SystemClock.uptimeMillis()
                                    state.releaseJob?.cancel()

                                    val holdJob = if (canAnalyze) scope.launch {
                                        delay(200.milliseconds) // shorter than this counts as a tap
                                        state.progress.snapTo(1f)
                                        state.holdMode = true

                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress) // the blip

                                        // 1. the fill retreats, revealing the empty bar
                                        state.progress.animateTo(0f, tween(400))

                                        // 2. the bar fills left to right
                                        state.progress.animateTo(1f, tween(1200, easing = LinearEasing))

                                        state.analyzing = true
                                        haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                                        scope.launch {
                                            // finally, not two plain lines: if the analysis throws, the flags
                                            // still have to come back or the button stays locked for good
                                            try {
                                                onAnalyze()
                                            } finally {
                                                state.holdMode = false
                                                state.analyzing = false
                                            }
                                        }
                                    } else null

                                    state.holdJob = holdJob

                                    // Wait for the finger to lift, or to travel far enough to the left (a swipe)
                                    val swipeDistance = 56.dp.toPx()
                                    var released = false
                                    var swipedLeft = false
                                    while (!released && !swipedLeft) {
                                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                        when {
                                            change.isConsumed -> break
                                            !change.pressed -> released = true
                                            down.position.x - change.position.x > swipeDistance -> swipedLeft = true
                                        }
                                    }
                                    val isTap = released && SystemClock.uptimeMillis() - start < 200

                                    holdJob?.cancel() // no effect if it already finished
                                    if (isTap) {
                                        onUpload()
                                    } else if (canAnalyze && !state.analyzing) {
                                        // Let go early or swiped: the fill completes quickly left to right
                                        state.releaseJob = scope.launch {
                                            state.releasing = true
                                            try {
                                                state.progress.animateTo(1f, tween(200))
                                                state.holdMode = false
                                            } finally {
                                                state.releasing = false
                                            }
                                        }
                                    }
                                    if (swipedLeft) onCamera() // right to left: open the camera
                                } finally {
                                    state.pressing = false
                                }
                            }
                        },
                    shape = mainShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                    ) {
                        if (cameraMode) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = "Upload",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        } else {
                            // Empty part of the bar: label in the contrasting color
                            if (holdMode && !analyzing) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        "Keep holding for analysis",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }

                            // Dots sit on the empty bar while analyzing
                            if (analyzing) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    LoadingDots(
                                        Modifier.height(24.dp),
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }

                            // Filled part: at rest it covers the whole button.
                            // The fill is cut off while drawing, so animating it doesn't recompose anything.
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .border(2.dp, MaterialTheme.colorScheme.primary, mainShape)
                                    .clip(mainShape)
                                    .drawWithContent {
                                        val p = if (state.analyzing) 0f else state.progress.value
                                        clipRect(left = 0f, top = 0f, right = size.width * p, bottom = size.height) {
                                            this@drawWithContent.drawContent()
                                        }
                                    }
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                if (holdMode) {
                                    Text(
                                        "Keep holding for analysis",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Text(
                                        if (canAnalyze) "Hold to analyze" else "Upload",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                if (showCameraButton) {
                    // Camera button (becomes "Take a photo" while the camera is open)
                    Surface(
                        modifier = Modifier
                            .width(rightWidth)
                            .height(56.dp),
                        shape = RightShape,
                        color = if (cameraMode) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (cameraMode) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        // Everything is centered by the Box, no padding on the icon
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { onCamera() },
                            contentAlignment = Alignment.Center
                        ) {
                            if (cameraMode) {
                                Text(
                                    "Take a photo",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            } else {
                                Icon(AppIcons.PhotoCamera, contentDescription = "Camera")
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================
// Photo area, link box, video controls
// ============================================================

@Composable
private fun PhotoArea(
    modifier: Modifier,
    cameraMode: Boolean,
    photo: PickedPhoto?,
    video: PickedVideo?,
    linkMode: Boolean,
    locked: Boolean,
    skipEntrance: Boolean,
    scrubFraction: () -> Float,
    onDelete: () -> Unit,
    onCameraReady: (ImageCapture) -> Unit
) {
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val areaWidth = maxWidth
        val areaHeight = maxHeight

        if (cameraMode) {
            CameraFrame(
                availableWidth = areaWidth,
                availableHeight = areaHeight,
                onReady = onCameraReady
            )
        } else if (photo != null) {
            // Room for the timestamp line under the photo
            val timeHeight = if (video != null) 28.dp else 0.dp

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Keyed by the video, so choosing a frame doesn't replay the entrance animation
                key(video?.uri ?: photo.uri) {
                    FramedPhoto(
                        photo = photo,
                        availableWidth = areaWidth,
                        availableHeight = areaHeight - timeHeight,
                        enabled = !locked,
                        animateIn = !skipEntrance,
                        onDelete = onDelete
                    )
                }

                if (video != null) TimeLabel(video, scrubFraction)
            }
        } else {
            Text(
                text = if (linkMode) "Mode: link" else "No photo selected",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Own composable, so dragging the slider recomposes only this one line of text. */
@Composable
private fun TimeLabel(video: PickedVideo, scrubFraction: () -> Float) {
    val now = (video.durationMs * scrubFraction()).toLong()
    Text(
        text = "${formatTime(now)} / ${formatTime(video.durationMs)}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun LinkField(
    modifier: Modifier,
    link: String,
    hint: String?,
    enabled: Boolean,
    onLinkChange: (String) -> Unit,
    onPaste: () -> Unit,
    onDone: () -> Unit
) {
    OutlinedTextField(
        enabled = enabled,
        value = link,
        onValueChange = onLinkChange,
        modifier = modifier,
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            disabledContainerColor = MaterialTheme.colorScheme.surface
        ),
        placeholder = { Text(hint ?: "Paste a link") },
        trailingIcon = {
            // One button: X when there is text, paste when the box is empty
            if (link.isNotEmpty()) {
                IconButton(
                    enabled = enabled,
                    onClick = { onLinkChange("") },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear link")
                }
            } else {
                IconButton(
                    enabled = enabled,
                    onClick = onPaste,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(AppIcons.ContentPaste, contentDescription = "Paste link")
                }
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() })
    )
}

/** Slider and preview bubble. They read the fast-changing values themselves, so only they recompose while dragging. */
@Composable
private fun BoxScope.VideoControls(viewModel: PhotoViewModel, enabled: Boolean, barHeight: Dp) {
    val insets = remember(barHeight) { WindowInsets(bottom = barHeight) }

    Slider(
        value = viewModel.scrubFraction,
        onValueChange = viewModel::onScrub,
        onValueChangeFinished = viewModel::onScrubFinished,
        enabled = enabled,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .windowInsetsPadding(insets)
            .padding(bottom = 70.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    )

    val preview = viewModel.scrubPreview
    if (preview != null) {
        ScrubBubble(
            bitmap = preview,
            fraction = viewModel.scrubFraction,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(insets)
                .padding(bottom = 130.dp)
        )
    }
}

// ============================================================
// Framed photo with swipe-to-delete
// ============================================================

@Composable
fun FramedPhoto(
    photo: PickedPhoto,
    availableWidth: Dp,
    availableHeight: Dp,
    enabled: Boolean = true,
    animateIn: Boolean = true,
    onDelete: () -> Unit = {}
) {
    val ratio = photo.mode.ratio

    // Frame sizing
    val portraitWidth = minOf(
        availableWidth,
        availableHeight * FrameMode.Portrait.ratio
    )
    val portraitHeight = portraitWidth / FrameMode.Portrait.ratio

    val frameWidth = when (photo.mode) {
        FrameMode.Portrait -> portraitWidth
        FrameMode.Square -> minOf(availableWidth, availableHeight)
        FrameMode.Landscape -> minOf(portraitHeight, availableWidth)
    }

    // Swipe-to-delete state
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val widthPx = with(density) { frameWidth.toPx() }
    val thresholdPx = with(density) { 56.dp.toPx() }
    val maxDragDistancePx = with(density) { 72.dp.toPx() }

    val offsetX = remember { mutableFloatStateOf(0f) }
    var dragDirection by remember { mutableIntStateOf(0) }
    var isDeleting by remember { mutableStateOf(false) }          // the slide-out can't be interrupted
    var settleJob by remember { mutableStateOf<Job?>(null) }      // the snap-back can
    val enabledNow by rememberUpdatedState(enabled)               // read at release time, not when the drag began

    // Derived, so the photo only recomposes when these flip, not on every pixel of the drag
    val pastThreshold by remember(thresholdPx) {
        derivedStateOf { abs(offsetX.floatValue) >= thresholdPx }
    }
    val draggingRight by remember { derivedStateOf { offsetX.floatValue > 0f } }

    LaunchedEffect(pastThreshold) {
        if (pastThreshold) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    // If swiping gets locked half-way (the button was pressed), the photo springs back instead of freezing
    LaunchedEffect(enabled) {
        if (!enabled && !isDeleting && offsetX.floatValue != 0f) {
            settleJob?.cancel()
            settleJob = scope.launch {
                animate(
                    initialValue = offsetX.floatValue,
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) { value, _ -> offsetX.floatValue = value }
                dragDirection = 0
            }
        }
    }

    // Starts already visible when the photo comes from the camera, so nothing plays
    val visibleState = remember {
        MutableTransitionState(!animateIn).apply {
            targetState = true
        }
    }

    AnimatedVisibility(
        visibleState = visibleState,
        enter = slideInVertically(
            animationSpec = tween(
                durationMillis = 550,
                easing = EaseOutCubic
            ),
            initialOffsetY = { it }
        ) + scaleIn(
            animationSpec = tween(
                durationMillis = 550,
                easing = EaseOutCubic
            ),
            initialScale = 0.25f,
            transformOrigin = TransformOrigin(0.5f, 1f)
        ) + fadeIn(tween(300))
    ) {
        Box(
            modifier = Modifier
                .width(frameWidth)
                .aspectRatio(ratio)
                .clip(MaterialTheme.shapes.large)
                .draggable(
                    orientation = Orientation.Horizontal,
                    enabled = enabled && !isDeleting,
                    state = rememberDraggableState { delta ->
                        val currentOffset = offsetX.floatValue

                        // Lock the allowed side when the drag first moves.
                        if (dragDirection == 0 && abs(delta) > 0.5f) {
                            dragDirection = if (delta > 0f) 1 else -1
                        }

                        if (dragDirection != 0) {
                            offsetX.floatValue = (currentOffset + delta).coerceIn(
                                if (dragDirection == 1) 0f else -maxDragDistancePx,
                                if (dragDirection == 1) maxDragDistancePx else 0f
                            )
                        }
                    },
                    onDragStarted = {
                        settleJob?.cancel() // grab the photo wherever the bounce has it
                        // The bounce can overshoot to the other side, so pick the direction again
                        dragDirection = when {
                            offsetX.floatValue > 0.5f -> 1
                            offsetX.floatValue < -0.5f -> -1
                            else -> 0
                        }
                    },
                    onDragStopped = { velocity ->
                        val currentOffset = offsetX.floatValue
                        // Never delete while the button is held or analyzing
                        val shouldDelete = abs(currentOffset) >= thresholdPx && enabledNow

                        if (shouldDelete) isDeleting = true

                        settleJob = scope.launch {
                            animate(
                                initialValue = currentOffset,
                                targetValue = if (shouldDelete) {
                                    if (currentOffset > 0f) widthPx else -widthPx
                                } else {
                                    0f
                                },
                                initialVelocity = velocity, // carries the finger's speed into the animation
                                animationSpec = if (shouldDelete) {
                                    tween(durationMillis = 180)
                                } else {
                                    spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                }
                            ) { value, _ ->
                                offsetX.floatValue = value
                            }

                            // Only reached if no new drag canceled the animation
                            if (shouldDelete) onDelete() else dragDirection = 0
                        }
                    }
                )
        ) {
            // Delete indicator behind the photo. Its fade-in happens while drawing.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        alpha = (abs(offsetX.floatValue) / (widthPx * 0.12f)).coerceIn(0f, 1f)
                    }
                    .background(MaterialTheme.colorScheme.error),
                contentAlignment = if (draggingRight) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete",
                    tint = MaterialTheme.colorScheme.onError,
                    modifier = Modifier
                        .padding(horizontal = if (pastThreshold) 21.dp else 24.dp)
                        .size(if (pastThreshold) 34.dp else 28.dp)
                )
            }

            // Photo surface, following the finger (moved while drawing, no recomposition)
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = offsetX.floatValue },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    2.dp,
                    MaterialTheme.colorScheme.outline
                )
            ) {
                AsyncImage(
                    model = photo.uri,
                    contentDescription = "Selected photo",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }
    }
}

// ============================================================
// Smaller pieces
// ============================================================

/** A small preview that floats above the slider toggle and follows it. */
@Composable
fun ScrubBubble(bitmap: Bitmap, fraction: Float, modifier: Modifier = Modifier) {
    val bubbleHeight = 140.dp
    val aspect = (bitmap.width.toFloat() / bitmap.height).coerceIn(0.5f, 1.8f)
    val bubbleWidth = bubbleHeight * aspect
    val thumbInset = 10.dp // half the width of the slider's toggle
    val image = remember(bitmap) { bitmap.asImageBitmap() }

    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val center = thumbInset + (maxWidth - thumbInset * 2) * fraction
        val x = (center - bubbleWidth / 2).coerceIn(0.dp, maxWidth - bubbleWidth)

        Surface(
            modifier = Modifier
                .offset(x = x)
                .size(bubbleWidth, bubbleHeight),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 6.dp
        ) {
            Image(
                bitmap = image,
                contentDescription = "Frame preview",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}

/** Returns the last link on the clipboard, or null if there isn't one. */
fun findLinkOnClipboard(context: Context): String? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = clipboard.primaryClip ?: return null

    for (i in clip.itemCount - 1 downTo 0) {
        val text = clip.getItemAt(i).coerceToText(context).toString()
        val matcher = Patterns.WEB_URL.matcher(text)
        var lastMatch: String? = null
        while (matcher.find()) lastMatch = matcher.group()
        if (lastMatch != null) return lastMatch
    }
    return null
}

/** Three dots that jump one after the other (res/raw/loading_dots.json). */
@Composable
fun LoadingDots(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onPrimary
) {
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.loading_dots))
    // Kept as State (no "by"): read inside the progress lambda, so each frame only redraws
    val progress = animateLottieCompositionAsState(
        composition,
        iterations = LottieConstants.IterateForever
    )
    val dots = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            LottieProperty.COLOR,
            color.toArgb(),
            "**"
        )
    )
    LottieAnimation(
        composition = composition,
        progress = { progress.value },
        dynamicProperties = dots,
        modifier = modifier
    )
}

private fun formatTime(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

/** Live camera in a 9:16 frame. Reports the ImageCapture once the camera is ready. */
@Composable
fun CameraFrame(
    availableWidth: Dp,
    availableHeight: Dp,
    onReady: (ImageCapture) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val frameWidth = minOf(availableWidth, availableHeight * FrameMode.Portrait.ratio)

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        providerFuture.addListener({
            val p = providerFuture.get()
            provider = p
            // 16:9 sensor image, shown and saved as 9:16 in portrait
            val selector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                .build()
            val preview = Preview.Builder().setResolutionSelector(selector).build()
                .also { it.surfaceProvider = previewView.surfaceProvider }
            val capture = ImageCapture.Builder().setResolutionSelector(selector).build()
            p.unbindAll()
            p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
            onReady(capture)
        }, ContextCompat.getMainExecutor(context))
        onDispose { provider?.unbindAll() }
    }

    Surface(
        modifier = Modifier
            .width(frameWidth)
            .aspectRatio(FrameMode.Portrait.ratio),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
    ) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
    }
}
