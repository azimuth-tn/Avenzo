package com.example.ui.recap

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Paint as AndroidPaint
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.domain.RecapCustomization
import com.example.domain.RecapFormat
import com.example.domain.RecapPhotoLayout
import com.example.domain.RecapPhotoTransform
import com.example.domain.RecapThemeFinish
import com.example.domain.WorkoutRecapData
import com.example.recap.AvenzoRecapExporter
import com.example.recap.AvenzoRecapRenderer
import com.example.recap.LocalPhotoDecoder
import com.example.recap.SaveRecapResult
import com.example.ui.components.CadenceNotificationHost
import com.example.ui.components.CadencePrimaryButton
import com.example.ui.components.CadenceSecondaryButton
import com.example.ui.components.CadenceSelectableOptionChip
import com.example.ui.components.NoticeTone
import com.example.ui.components.cadenceSystemBarAndCutoutInsets
import com.example.ui.components.rememberCadenceNotificationHostState
import com.example.ui.theme.LocalCadenceSemanticColors
import com.example.ui.theme.NumericTextStyles
import com.example.ui.theme.rememberReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.max

private val RecapCustomizationSaver = Saver<RecapCustomization, List<Any>>(
    save = { c ->
        listOf(
            c.includeDuration,
            c.includeVolume,
            c.includePersonalRecords,
            c.includeExercises,
            c.includeDate,
            c.finish.name,
            c.photoLayout.name
        )
    },
    restore = { raw ->
        RecapCustomization(
            includeDuration = raw.getOrNull(0) as? Boolean ?: true,
            includeVolume = raw.getOrNull(1) as? Boolean ?: true,
            includePersonalRecords = raw.getOrNull(2) as? Boolean ?: true,
            includeExercises = raw.getOrNull(3) as? Boolean ?: true,
            includeDate = raw.getOrNull(4) as? Boolean ?: true,
            finish = RecapThemeFinish.entries.firstOrNull {
                it.name == (raw.getOrNull(5) as? String)
            } ?: RecapThemeFinish.OBSIDIAN,
            photoLayout = RecapPhotoLayout.entries.firstOrNull {
                it.name == (raw.getOrNull(6) as? String)
            } ?: RecapPhotoLayout.LOWER_EDITORIAL
        )
    }
)

private sealed interface DecodedPhotoState {
    data object None : DecodedPhotoState
    data object Loading : DecodedPhotoState
    data class Ready(
        val bitmap: Bitmap,
        val topLuminance: Float,
        val bottomLuminance: Float
    ) : DecodedPhotoState
    data object Failed : DecodedPhotoState
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkoutRecapStudio(
    recap: WorkoutRecapData,
    weightUnit: String,
    isCompletedFlow: Boolean,
    onDone: () -> Unit,
    onOpenVen: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val semantic = LocalCadenceSemanticColors.current
    val reducedMotion = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    val notificationHostState = rememberCadenceNotificationHostState()

    val defaultFinish = if (semantic.isDark) RecapThemeFinish.OBSIDIAN else RecapThemeFinish.ALABASTER
    var selectedFormat by rememberSaveable { mutableStateOf(RecapFormat.STORY_9_16) }
    var customization by rememberSaveable(recap.sessionId, stateSaver = RecapCustomizationSaver) {
        mutableStateOf(RecapCustomization(finish = defaultFinish))
    }

    var photoUriString by rememberSaveable(recap.sessionId) { mutableStateOf<String?>(null) }
    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var photoScale by rememberSaveable(recap.sessionId) { mutableFloatStateOf(1f) }
    var photoOffsetX by rememberSaveable(recap.sessionId) { mutableFloatStateOf(0f) }
    var photoOffsetY by rememberSaveable(recap.sessionId) { mutableFloatStateOf(0f) }

    val photoTransform = RecapPhotoTransform(
        scale = photoScale,
        offsetXFraction = photoOffsetX,
        offsetYFraction = photoOffsetY
    )

    var isExporting by remember { mutableStateOf(false) }

    BackHandler { onDone() }

    val resetFrameTransform: () -> Unit = {
        photoScale = 1f
        photoOffsetX = 0f
        photoOffsetY = 0f
    }

    val decodedPhotoState by produceState<DecodedPhotoState>(
        initialValue = if (photoUriString != null) DecodedPhotoState.Loading else DecodedPhotoState.None,
        photoUriString
    ) {
        val rawUri = photoUriString
        if (rawUri == null) {
            value = DecodedPhotoState.None
        } else {
            value = DecodedPhotoState.Loading
            val loaded = try {
                val bmp = withContext(Dispatchers.IO) {
                    LocalPhotoDecoder.decodeOrientedBitmap(context, Uri.parse(rawUri))
                }
                if (bmp != null) {
                    val (topLum, bottomLum) = withContext(Dispatchers.Default) {
                        LocalPhotoDecoder.estimateTopBottomLuminance(bmp)
                    }
                    DecodedPhotoState.Ready(bmp, topLum, bottomLum)
                } else {
                    DecodedPhotoState.Failed
                }
            } catch (_: Throwable) {
                DecodedPhotoState.Failed
            }
            value = loaded
        }
    }

    LaunchedEffect(decodedPhotoState) {
        if (decodedPhotoState is DecodedPhotoState.Failed && photoUriString != null) {
            photoUriString = null
            resetFrameTransform()
            notificationHostState.show(
                text = "Could not load selected photo.",
                tone = NoticeTone.ERROR
            )
        }
    }

    val readyPhoto = decodedPhotoState as? DecodedPhotoState.Ready

    val editorialBitmap by produceState<Bitmap?>(
        initialValue = null,
        recap,
        selectedFormat,
        customization,
        weightUnit,
        readyPhoto == null
    ) {
        if (readyPhoto != null) {
            value = null
        } else {
            value = withContext(Dispatchers.Default) {
                AvenzoRecapRenderer.renderBitmap(
                    context = context,
                    recap = recap,
                    format = selectedFormat,
                    customization = customization,
                    weightUnit = weightUnit
                )
            }
        }
    }

    val photoOverlayBitmap by produceState<Bitmap?>(
        initialValue = null,
        recap,
        selectedFormat,
        customization,
        weightUnit,
        readyPhoto
    ) {
        if (readyPhoto == null) {
            value = null
        } else {
            value = withContext(Dispatchers.Default) {
                AvenzoRecapRenderer.renderPhotoOverlayBitmap(
                    context = context,
                    recap = recap,
                    format = selectedFormat,
                    customization = customization,
                    weightUnit = weightUnit,
                    topLuminance = readyPhoto.topLuminance,
                    bottomLuminance = readyPhoto.bottomLuminance
                )
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            photoUriString = uri.toString()
            resetFrameTransform()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { captured ->
        val uriStr = pendingCameraUriString
        if (captured && uriStr != null) {
            photoUriString = uriStr
            resetFrameTransform()
        }
        pendingCameraUriString = null
    }

    val launchCameraCapture: () -> Unit = {
        try {
            val captureUri = LocalPhotoDecoder.createCameraCaptureUri(context)
            pendingCameraUriString = captureUri.toString()
            cameraLauncher.launch(captureUri)
        } catch (_: Throwable) {
            pendingCameraUriString = null
            notificationHostState.show(
                text = "Camera is unavailable on this device.",
                tone = NoticeTone.ERROR
            )
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            notificationHostState.show(
                text = "Camera permission is required to capture a workout photo.",
                tone = NoticeTone.INFO
            )
        }
    }

    val onTakePhotoClick: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraCapture()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    suspend fun renderFinalExportBitmap(): Bitmap {
        val photo = readyPhoto?.bitmap
        return if (photo != null) {
            withContext(Dispatchers.Default) {
                AvenzoRecapRenderer.renderBitmap(
                    context = context,
                    recap = recap,
                    format = selectedFormat,
                    customization = customization,
                    weightUnit = weightUnit,
                    photoBitmap = photo,
                    photoTransform = photoTransform
                )
            }
        } else {
            editorialBitmap ?: withContext(Dispatchers.Default) {
                AvenzoRecapRenderer.renderBitmap(context, recap, selectedFormat, customization, weightUnit)
            }
        }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isExporting = true
            try {
                val bmp = renderFinalExportBitmap()
                val result = AvenzoRecapExporter.writeBitmapToUri(context, bmp, uri)
                if (result.isSuccess) {
                    notificationHostState.show(
                        text = "Recap image saved.",
                        tone = NoticeTone.SUCCESS
                    )
                } else {
                    notificationHostState.show(
                        text = result.exceptionOrNull()?.message ?: "Could not save recap image.",
                        tone = NoticeTone.ERROR
                    )
                }
            } finally {
                isExporting = false
            }
        }
    }

    val handleSave: () -> Unit = {
        if (!isExporting) {
            scope.launch {
                isExporting = true
                try {
                    val bmp = renderFinalExportBitmap()
                    when (val result = AvenzoRecapExporter.saveBitmapToGallery(context, bmp, recap, selectedFormat)) {
                        is SaveRecapResult.SavedToGallery -> {
                            notificationHostState.show(
                                text = "Saved to ${result.displayLocation}",
                                tone = NoticeTone.SUCCESS
                            )
                        }
                        SaveRecapResult.RequiresDocumentPicker -> {
                            createDocumentLauncher.launch(AvenzoRecapExporter.suggestedFileName(recap, selectedFormat))
                        }
                        is SaveRecapResult.Failure -> {
                            notificationHostState.show(
                                text = result.message,
                                tone = NoticeTone.ERROR
                            )
                        }
                    }
                } finally {
                    isExporting = false
                }
            }
        }
    }

    val handleShare: () -> Unit = {
        if (!isExporting) {
            scope.launch {
                isExporting = true
                try {
                    val bmp = renderFinalExportBitmap()
                    val shareUri = AvenzoRecapExporter.exportCacheFileUri(context, bmp, recap, selectedFormat)
                    val chooser = AvenzoRecapExporter.buildNativeShareIntent(context, shareUri, recap.programName)
                    context.startActivity(chooser)
                } catch (t: Throwable) {
                    notificationHostState.show(
                        text = t.message ?: "Unable to open share sheet.",
                        tone = NoticeTone.ERROR
                    )
                } finally {
                    isExporting = false
                }
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("workout_recap_studio"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = cadenceSystemBarAndCutoutInsets(),
        snackbarHost = {
            CadenceNotificationHost(hostState = notificationHostState)
        },
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            cadenceSystemBarAndCutoutInsets().only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isCompletedFlow) semantic.successTone.copy(alpha = 0.14f)
                                    else MaterialTheme.colorScheme.primaryContainer
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = if (isCompletedFlow) semantic.successTone else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isCompletedFlow) "Session Complete" else "Workout Recap",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = recap.achievementHeadline ?: recap.programName,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (recap.personalRecords.isNotEmpty()) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (onOpenVen != null) {
                        TextButton(
                            onClick = onOpenVen,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("recap_open_ven_button")
                        ) {
                            Text("Ven", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    if (isCompletedFlow) {
                        TextButton(
                            onClick = onDone,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("session_complete_done_button")
                        ) {
                            Text("Done", style = MaterialTheme.typography.labelLarge)
                        }
                    } else {
                        IconButton(
                            onClick = onDone,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("session_complete_done_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close recap")
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            cadenceSystemBarAndCutoutInsets().only(
                                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CadenceSecondaryButton(
                        onClick = handleSave,
                        enabled = !isExporting,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("recap_save_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Save", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }

                    CadencePrimaryButton(
                        onClick = handleShare,
                        enabled = !isExporting,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1.35f)
                            .testTag("recap_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Share Recap", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            val isWide = maxWidth >= 680.dp
            val compactPosterMaxHeight = (maxHeight * 0.48f).coerceIn(220.dp, 400.dp)

            val onTransformPhoto: (Float, Float, Float) -> Unit = { newScale, newOffX, newOffY ->
                photoScale = newScale.coerceIn(1f, 3.5f)
                photoOffsetX = newOffX.coerceIn(-1f, 1f)
                photoOffsetY = newOffY.coerceIn(-1f, 1f)
            }

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 1040.dp)
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        RecapPosterStage(
                            editorialBitmap = editorialBitmap,
                            photoBitmap = readyPhoto?.bitmap,
                            photoOverlayBitmap = photoOverlayBitmap,
                            isLoadingPhoto = decodedPhotoState is DecodedPhotoState.Loading,
                            photoTransform = photoTransform,
                            onTransformPhoto = onTransformPhoto,
                            format = selectedFormat,
                            programName = recap.programName,
                            reducedMotion = reducedMotion,
                            modifier = Modifier.heightIn(max = 560.dp)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        RecapPersonalizationControls(
                            recap = recap,
                            selectedFormat = selectedFormat,
                            customization = customization,
                            hasPhoto = readyPhoto != null,
                            photoTransform = photoTransform,
                            onSelectFormat = { selectedFormat = it },
                            onUpdateCustomization = { customization = it },
                            onTakePhoto = onTakePhotoClick,
                            onChooseGallery = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onRemovePhoto = {
                                photoUriString = null
                                resetFrameTransform()
                            },
                            onAdjustZoom = { delta ->
                                photoScale = (photoScale + delta).coerceIn(1f, 3.5f)
                            },
                            onResetFrame = resetFrameTransform
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                        .align(Alignment.TopCenter)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    RecapPosterStage(
                        editorialBitmap = editorialBitmap,
                        photoBitmap = readyPhoto?.bitmap,
                        photoOverlayBitmap = photoOverlayBitmap,
                        isLoadingPhoto = decodedPhotoState is DecodedPhotoState.Loading,
                        photoTransform = photoTransform,
                        onTransformPhoto = onTransformPhoto,
                        format = selectedFormat,
                        programName = recap.programName,
                        reducedMotion = reducedMotion,
                        modifier = Modifier.heightIn(max = compactPosterMaxHeight)
                    )

                    if (readyPhoto != null) {
                        Text(
                            text = "Drag or pinch the preview to adjust framing",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("recap_photo_gesture_hint")
                        )
                    }

                    RecapPersonalizationControls(
                        recap = recap,
                        selectedFormat = selectedFormat,
                        customization = customization,
                        hasPhoto = readyPhoto != null,
                        photoTransform = photoTransform,
                        onSelectFormat = { selectedFormat = it },
                        onUpdateCustomization = { customization = it },
                        onTakePhoto = onTakePhotoClick,
                        onChooseGallery = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRemovePhoto = {
                            photoUriString = null
                            resetFrameTransform()
                        },
                        onAdjustZoom = { delta ->
                            photoScale = (photoScale + delta).coerceIn(1f, 3.5f)
                        },
                        onResetFrame = resetFrameTransform
                    )
                }
            }
        }
    }
}

@Composable
private fun RecapPosterStage(
    editorialBitmap: Bitmap?,
    photoBitmap: Bitmap?,
    photoOverlayBitmap: Bitmap?,
    isLoadingPhoto: Boolean,
    photoTransform: RecapPhotoTransform,
    onTransformPhoto: (Float, Float, Float) -> Unit,
    format: RecapFormat,
    programName: String,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val containerModifier = modifier
        .then(
            if (reducedMotion) Modifier
            else Modifier.animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        )
        .aspectRatio(format.aspectRatio)
        .testTag("recap_poster_preview")

    Surface(
        modifier = containerModifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 4.dp
    ) {
        if (photoBitmap != null) {
            var currentTransform by remember(photoTransform) { mutableStateOf(photoTransform) }
            val photoPaint = remember {
                AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(photoBitmap, format) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val newScale = (currentTransform.scale * zoom).coerceIn(1f, 3.5f)
                            val baseScale = max(
                                w / photoBitmap.width.toFloat().coerceAtLeast(1f),
                                h / photoBitmap.height.toFloat().coerceAtLeast(1f)
                            )
                            val scaledW = photoBitmap.width * baseScale * newScale
                            val scaledH = photoBitmap.height * baseScale * newScale
                            val maxOffX = ((scaledW - w) / 2f).coerceAtLeast(0f)
                            val maxOffY = ((scaledH - h) / 2f).coerceAtLeast(0f)

                            val nextOffX = if (maxOffX > 1f) {
                                (currentTransform.offsetXFraction + pan.x / maxOffX).coerceIn(-1f, 1f)
                            } else 0f
                            val nextOffY = if (maxOffY > 1f) {
                                (currentTransform.offsetYFraction + pan.y / maxOffY).coerceIn(-1f, 1f)
                            } else 0f

                            currentTransform = RecapPhotoTransform(
                                scale = newScale,
                                offsetXFraction = nextOffX,
                                offsetYFraction = nextOffY
                            )
                            onTransformPhoto(newScale, nextOffX, nextOffY)
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawIntoCanvas { canvas ->
                        val matrix = LocalPhotoDecoder.computePhotoCropDrawMatrix(
                            photoWidth = photoBitmap.width.toFloat(),
                            photoHeight = photoBitmap.height.toFloat(),
                            targetWidth = size.width,
                            targetHeight = size.height,
                            transform = photoTransform
                        )
                        canvas.nativeCanvas.drawBitmap(photoBitmap, matrix, photoPaint)
                    }
                }
                if (photoOverlayBitmap != null) {
                    Image(
                        bitmap = remember(photoOverlayBitmap) { photoOverlayBitmap.asImageBitmap() },
                        contentDescription = "Photo workout recap preview for $programName in ${format.label} ${format.aspectLabel} format",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        } else if (isLoadingPhoto) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
            }
        } else {
            AnimatedContent(
                targetState = editorialBitmap to format,
                transitionSpec = {
                    fadeIn(tween(durationMillis = if (reducedMotion) 90 else 180)) togetherWith
                        fadeOut(tween(durationMillis = if (reducedMotion) 90 else 140))
                },
                label = "recap_poster_crossfade"
            ) { (bmp, activeFormat) ->
                if (bmp == null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                    }
                } else {
                    Image(
                        bitmap = remember(bmp) { bmp.asImageBitmap() },
                        contentDescription = "Workout recap poster preview for $programName in ${activeFormat.label} ${activeFormat.aspectLabel} format",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecapPersonalizationControls(
    recap: WorkoutRecapData,
    selectedFormat: RecapFormat,
    customization: RecapCustomization,
    hasPhoto: Boolean,
    photoTransform: RecapPhotoTransform,
    onSelectFormat: (RecapFormat) -> Unit,
    onUpdateCustomization: (RecapCustomization) -> Unit,
    onTakePhoto: () -> Unit,
    onChooseGallery: () -> Unit,
    onRemovePhoto: () -> Unit,
    onAdjustZoom: (Float) -> Unit,
    onResetFrame: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Format Selector (Story 9:16, Portrait 4:5, Square 1:1)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "FORMAT",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        RecapFormat.entries.forEach { format ->
                            val selected = selectedFormat == format
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { onSelectFormat(format) }
                                    .testTag("recap_format_${format.fileSlug}"),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(9.dp),
                                border = if (selected) {
                                    BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                                } else null
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 7.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = format.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = format.aspectLabel,
                                        style = NumericTextStyles.metricSmall,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 2. Personal Workout Photo Background (Camera or Gallery)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recap_photo_section"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Photo background",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (hasPhoto) "On-device framing & adaptive contrast"
                            else "Optional personal photo behind your recap",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (hasPhoto) {
                        TextButton(
                            onClick = onRemovePhoto,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("recap_remove_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Remove")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CadenceSecondaryButton(
                        onClick = onTakePhoto,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("recap_take_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Take photo", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }

                    CadenceSecondaryButton(
                        onClick = onChooseGallery,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("recap_gallery_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Gallery", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }

                if (hasPhoto) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "TEXT PLACEMENT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RecapPhotoLayout.entries.forEach { layout ->
                                CadenceSelectableOptionChip(
                                    text = layout.label,
                                    selected = customization.photoLayout == layout,
                                    showCheckmark = false,
                                    minHeight = 48.dp,
                                    onClick = {
                                        onUpdateCustomization(customization.copy(photoLayout = layout))
                                    },
                                    modifier = Modifier.testTag("recap_photo_layout_${layout.name.lowercase()}")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Zoom ${String.format(Locale.US, "%.1f", photoTransform.scale)}×",
                                style = NumericTextStyles.metricSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onAdjustZoom(-0.25f) },
                                    enabled = photoTransform.scale > 1.02f,
                                    modifier = Modifier.testTag("recap_photo_zoom_out")
                                ) {
                                    Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom out photo")
                                }
                                IconButton(
                                    onClick = { onAdjustZoom(0.25f) },
                                    enabled = photoTransform.scale < 3.45f,
                                    modifier = Modifier.testTag("recap_photo_zoom_in")
                                ) {
                                    Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom in photo")
                                }
                                IconButton(
                                    onClick = onResetFrame,
                                    modifier = Modifier.testTag("recap_photo_reset")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset photo framing")
                                }
                            }
                        }
                    }
                }
            }

            if (!hasPhoto) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // 3. Poster Finish (Obsidian / Alabaster) when using editorial ground
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Poster finish",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Light or dark editorial edition",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        RecapThemeFinish.entries.forEach { finish ->
                            val selected = customization.finish == finish
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceContainer
                                    )
                                    .clickable {
                                        onUpdateCustomization(customization.copy(finish = finish))
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("recap_finish_${finish.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = finish.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 4. Simple Privacy & Details Toggles (only show optional fields present in this workout)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "DETAILS ON RECAP",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (recap.durationSeconds > 0) {
                        CadenceSelectableOptionChip(
                            text = "Duration",
                            selected = customization.includeDuration,
                            showCheckmark = true,
                            minHeight = 48.dp,
                            onClick = {
                                onUpdateCustomization(
                                    customization.copy(includeDuration = !customization.includeDuration)
                                )
                            },
                            modifier = Modifier.testTag("recap_toggle_duration")
                        )
                    }

                    if (recap.totalVolume != null && recap.totalVolume > 0.0) {
                        CadenceSelectableOptionChip(
                            text = "Volume",
                            selected = customization.includeVolume,
                            showCheckmark = true,
                            minHeight = 48.dp,
                            onClick = {
                                onUpdateCustomization(
                                    customization.copy(includeVolume = !customization.includeVolume)
                                )
                            },
                            modifier = Modifier.testTag("recap_toggle_volume")
                        )
                    }

                    if (recap.personalRecords.isNotEmpty()) {
                        CadenceSelectableOptionChip(
                            text = "Personal records",
                            selected = customization.includePersonalRecords,
                            showCheckmark = true,
                            minHeight = 48.dp,
                            onClick = {
                                onUpdateCustomization(
                                    customization.copy(includePersonalRecords = !customization.includePersonalRecords)
                                )
                            },
                            modifier = Modifier.testTag("recap_toggle_prs")
                        )
                    }

                    if (recap.exerciseHighlights.isNotEmpty()) {
                        CadenceSelectableOptionChip(
                            text = "Exercises",
                            selected = customization.includeExercises,
                            showCheckmark = true,
                            minHeight = 48.dp,
                            onClick = {
                                onUpdateCustomization(
                                    customization.copy(includeExercises = !customization.includeExercises)
                                )
                            },
                            modifier = Modifier.testTag("recap_toggle_exercises")
                        )
                    }

                    CadenceSelectableOptionChip(
                        text = "Date",
                        selected = customization.includeDate,
                        showCheckmark = true,
                        minHeight = 48.dp,
                        onClick = {
                            onUpdateCustomization(
                                customization.copy(includeDate = !customization.includeDate)
                            )
                        },
                        modifier = Modifier.testTag("recap_toggle_date")
                    )

                }
            }
        }
    }
}
