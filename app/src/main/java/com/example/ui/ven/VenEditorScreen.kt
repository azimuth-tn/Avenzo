package com.example.ui.ven

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.domain.Formatters
import com.example.domain.VenBrandSignature
import com.example.domain.VenBrandStyle
import com.example.domain.VenEditMode
import com.example.domain.VenElement
import com.example.domain.VenElementAlign
import com.example.domain.VenElementKind
import com.example.domain.VenElementTone
import com.example.domain.VenLayoutFactory
import com.example.domain.VenMetricResolver
import com.example.domain.VenPhotoConstraints
import com.example.domain.VenPhotoFitMode
import com.example.domain.VenProject
import com.example.domain.VenProjectSummary
import com.example.domain.VenTypographyStyle
import com.example.domain.WorkoutRecapData
import com.example.recap.AvenzoRecapExporter
import com.example.recap.LocalPhotoDecoder
import com.example.recap.SaveRecapResult
import com.example.recap.VenProjectStore
import com.example.recap.VenRenderer
import com.example.ui.components.AvenzoLogoMark
import com.example.ui.components.CadenceNotificationHost
import com.example.ui.components.CadencePrimaryButton
import com.example.ui.components.CadenceSecondaryButton
import com.example.ui.components.NoticeTone
import com.example.ui.components.cadenceSystemBarAndCutoutInsets
import com.example.ui.components.rememberCadenceNotificationHostState
import com.example.ui.theme.InterFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

private val VenCanvasBacking = Color(0xFF0D0F13)
private val VenLightInk = Color(0xFFF8F9FB)
private val VenDarkInk = Color(0xFF0E1116)
private val VenBrandBlue = Color(0xFF4B8DFF)
private val VenAccentInk = Color(0xFF5B96FF)

private const val BRAND_SELECTION_ID = "__avenzo_brand_signature__"

/**
 * Shown immediately after a workout is saved cleanly.
 * Offers to open Ven (photo-based story recap) without ever requesting camera permission early.
 */
@Composable
fun VenPostWorkoutPrompt(
    recap: WorkoutRecapData,
    weightUnit: String,
    onCreateVen: () -> Unit,
    onNotNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onNotNow() }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("ven_post_workout_prompt"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = cadenceSystemBarAndCutoutInsets()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Create a Ven?",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Turn this workout into a photo recap.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DURATION",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatDurationVerbose(recap.durationSeconds),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "TOTAL VOLUME",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = recap.totalVolume?.takeIf { it > 0.0 }
                                    ?.let { Formatters.formatWeight(it, weightUnit) }
                                    ?: "Unavailable",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CadencePrimaryButton(
                        onClick = onCreateVen,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 54.dp)
                            .testTag("ven_prompt_create_button")
                    ) {
                        Text(
                            text = "Create Ven",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    CadenceSecondaryButton(
                        onClick = onNotNow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("ven_prompt_not_now_button")
                    ) {
                        Text(
                            text = "Not now",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

private enum class VenSheetMode {
    NONE,
    TEMPLATES,
    PHOTO,
    ADD_ELEMENT,
    FORMAT,
    DESIGNS
}

/**
 * Full-screen Instagram-Stories-style photo recap editor (Ven).
 * - Refined floating pill controls adhering to Avenzo's Light & Dark Quiet Precision themes.
 * - 6 ready-made templates that preserve photo & data without erasing elements.
 * - Strict blue highlight for already-added elements vs. neutral for unadded elements.
 * - Distinct Element vs. Photo editing modes preventing gesture conflicts.
 * - Mandatory subtle official AVENZO brand signature on every exported Ven.
 * - Supports multiple saved designs per workout session offline.
 */
@Composable
fun VenEditorScreen(
    recap: WorkoutRecapData,
    weightUnit: String,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notificationHostState = rememberCadenceNotificationHostState()

    var project by remember(recap.sessionId) {
        mutableStateOf(VenLayoutFactory.createInitialLayout(recap.sessionId))
    }
    var originalLayoutSnapshot by remember(recap.sessionId) {
        mutableStateOf(project)
    }
    var savedDesigns by remember(recap.sessionId) { mutableStateOf<List<VenProjectSummary>>(emptyList()) }
    var loadedFromStore by remember(recap.sessionId) { mutableStateOf(false) }

    val undoStack = remember(recap.sessionId) { mutableStateListOf<VenProject>() }
    val redoStack = remember(recap.sessionId) { mutableStateListOf<VenProject>() }

    var selectedId by remember { mutableStateOf<String?>(null) }
    var editMode by remember { mutableStateOf(VenEditMode.ELEMENT) }
    var isPreviewMode by remember { mutableStateOf(false) }
    var showSafeGuides by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(VenSheetMode.NONE) }
    var showInitialPhotoPrompt by remember { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }
    var pendingCameraUriString by remember { mutableStateOf<String?>(null) }

    fun refreshDesignsList() {
        scope.launch {
            savedDesigns = VenProjectStore.listProjectsForSession(context, recap.sessionId)
        }
    }

    LaunchedEffect(recap.sessionId) {
        val designs = VenProjectStore.listProjectsForSession(context, recap.sessionId)
        savedDesigns = designs
        val saved = VenProjectStore.loadProject(context, recap.sessionId)
        if (saved != null) {
            project = saved
            originalLayoutSnapshot = saved
            showInitialPhotoPrompt = saved.photoUriString == null
        } else {
            val initial = VenLayoutFactory.createInitialLayout(recap.sessionId)
            project = initial
            originalLayoutSnapshot = initial
            showInitialPhotoPrompt = true
        }
        loadedFromStore = true
    }

    fun commitProject(next: VenProject, recordUndo: Boolean = true) {
        if (recordUndo && next != project) {
            undoStack.add(project)
            if (undoStack.size > 30) undoStack.removeAt(0)
            redoStack.clear()
        }
        val stamped = next.copy(updatedAtMillis = System.currentTimeMillis())
        project = stamped
        scope.launch {
            VenProjectStore.saveProject(context, stamped)
            savedDesigns = VenProjectStore.listProjectsForSession(context, recap.sessionId)
        }
    }

    // Debounced auto-save for continuous photo pinch/pan gestures
    LaunchedEffect(project.photoScale, project.photoOffsetX, project.photoOffsetY, loadedFromStore) {
        if (!loadedFromStore) return@LaunchedEffect
        delay(280L)
        VenProjectStore.saveProject(context, project)
    }

    fun performUndo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.add(project)
        project = prev
        selectedId = selectedId?.takeIf { id ->
            id == BRAND_SELECTION_ID || prev.elements.any { it.id == id }
        }
        scope.launch { VenProjectStore.saveProject(context, prev) }
    }

    fun performRedo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.add(project)
        project = next
        selectedId = selectedId?.takeIf { id ->
            id == BRAND_SELECTION_ID || next.elements.any { it.id == id }
        }
        scope.launch { VenProjectStore.saveProject(context, next) }
    }

    BackHandler {
        when {
            isPreviewMode -> isPreviewMode = false
            activeSheet != VenSheetMode.NONE -> activeSheet = VenSheetMode.NONE
            selectedId != null -> selectedId = null
            else -> onExit()
        }
    }

    val decodedPhotoState by produceState<Pair<Bitmap?, Pair<Float, Float>>>(
        initialValue = null to (0f to 0f),
        project.photoUriString
    ) {
        val raw = project.photoUriString
        if (raw.isNullOrBlank()) {
            value = null to (0f to 0f)
        } else {
            val loaded = withContext(Dispatchers.IO) {
                LocalPhotoDecoder.decodeOrientedBitmap(context, Uri.parse(raw), maxDimensionPx = 2160)
            }
            if (loaded != null) {
                val lum = withContext(Dispatchers.Default) {
                    LocalPhotoDecoder.estimateTopBottomLuminance(loaded)
                }
                value = loaded to lum
            } else {
                value = null to (0f to 0f)
            }
        }
    }
    val photoBitmap = decodedPhotoState.first
    val (topLuminance, bottomLuminance) = decodedPhotoState.second
    val latestProject by rememberUpdatedState(project)
    val hasPhoto = !project.photoUriString.isNullOrBlank()

    val attachPickedPhoto: (Uri) -> Unit = { uri ->
        scope.launch {
            val baseProject = latestProject
            val localUri = VenProjectStore.persistLocalPhoto(
                context = context,
                sessionId = recap.sessionId,
                sourceUri = uri,
                projectId = baseProject.projectId,
                previousPhotoUriString = baseProject.photoUriString
            )
            if (localUri == null) {
                notificationHostState.show(
                    "Couldn't load that photo. Your previous photo was kept.",
                    NoticeTone.ERROR
                )
                return@launch
            }
            val current = latestProject
            commitProject(
                current.copy(
                    photoUriString = localUri.toString(),
                    photoScale = 1f,
                    photoOffsetX = 0f,
                    photoOffsetY = 0f
                )
            )
            showInitialPhotoPrompt = false
            activeSheet = VenSheetMode.NONE
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) attachPickedPhoto(uri)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { captured ->
        val rawUri = pendingCameraUriString
        pendingCameraUriString = null
        if (captured && rawUri != null) {
            attachPickedPhoto(Uri.parse(rawUri))
        }
    }

    val launchCameraCapture: () -> Unit = {
        try {
            val captureUri = LocalPhotoDecoder.createCameraCaptureUri(context)
            pendingCameraUriString = captureUri.toString()
            cameraLauncher.launch(captureUri)
        } catch (_: Throwable) {
            pendingCameraUriString = null
            notificationHostState.show("Camera is unavailable on this device.", NoticeTone.ERROR)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            notificationHostState.show(
                "Camera permission is needed to take a workout photo. You can still choose from Gallery.",
                NoticeTone.INFO
            )
        }
    }

    val onTakePhotoClick: () -> Unit = {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) launchCameraCapture() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val onChooseGalleryClick: () -> Unit = {
        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isExporting = true
            try {
                val bmp = withContext(Dispatchers.Default) {
                    VenRenderer.renderToBitmap(project, recap, weightUnit, photoBitmap)
                }
                val result = AvenzoRecapExporter.writeBitmapToUri(context, bmp, uri)
                if (result.isSuccess) {
                    notificationHostState.show("Ven saved.", NoticeTone.SUCCESS)
                } else {
                    notificationHostState.show(
                        result.exceptionOrNull()?.message ?: "Could not save Ven.",
                        NoticeTone.ERROR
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
                    VenProjectStore.saveProject(context, project)
                    val bmp = withContext(Dispatchers.Default) {
                        VenRenderer.renderToBitmap(project, recap, weightUnit, photoBitmap)
                    }
                    when (val result = AvenzoRecapExporter.saveBitmapToGallery(
                        context = context,
                        bitmap = bmp,
                        recap = recap,
                        format = project.format.recapFormat
                    )) {
                        is SaveRecapResult.SavedToGallery -> {
                            notificationHostState.show("Saved Ven to ${result.displayLocation}", NoticeTone.SUCCESS)
                        }
                        SaveRecapResult.RequiresDocumentPicker -> {
                            createDocumentLauncher.launch(
                                AvenzoRecapExporter.suggestedFileName(recap, project.format.recapFormat)
                            )
                        }
                        is SaveRecapResult.Failure -> {
                            notificationHostState.show(result.message, NoticeTone.ERROR)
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
                    VenProjectStore.saveProject(context, project)
                    val bmp = withContext(Dispatchers.Default) {
                        VenRenderer.renderToBitmap(project, recap, weightUnit, photoBitmap)
                    }
                    val shareUri = AvenzoRecapExporter.exportCacheFileUri(
                        context = context,
                        bitmap = bmp,
                        recap = recap,
                        format = project.format.recapFormat
                    )
                    val intent = AvenzoRecapExporter.buildNativeShareIntent(context, shareUri, recap.programName)
                    context.startActivity(intent)
                } catch (t: Throwable) {
                    notificationHostState.show(t.message ?: "Unable to open share sheet.", NoticeTone.ERROR)
                } finally {
                    isExporting = false
                }
            }
        }
    }

    val selectedElement = project.elements.firstOrNull { it.id == selectedId }
    val isBrandSelected = selectedId == BRAND_SELECTION_ID

    val surfaceChrome = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
    val borderChrome = MaterialTheme.colorScheme.outlineVariant

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("ven_editor_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = cadenceSystemBarAndCutoutInsets(),
        snackbarHost = {
            CadenceNotificationHost(hostState = notificationHostState)
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (!loadedFromStore) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else if (showInitialPhotoPrompt && project.photoUriString == null) {
                VenPhotoOnboardingCard(
                    onTakePhoto = onTakePhotoClick,
                    onChooseGallery = onChooseGalleryClick,
                    onSkipPhoto = { showInitialPhotoPrompt = false },
                    onBack = onExit,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Refined floating top toolbar capsules
                    AnimatedVisibility(
                        visible = !isPreviewMode,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                color = surfaceChrome,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, borderChrome),
                                tonalElevation = 2.dp
                            ) {
                                IconButton(
                                    onClick = onExit,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("ven_close_button")
                                ) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = "Close Ven",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            // Designs pill (lets users keep multiple Vens for one historical workout)
                            Surface(
                                color = surfaceChrome,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, borderChrome),
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .padding(horizontal = 6.dp)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        refreshDesignsList()
                                        activeSheet = VenSheetMode.DESIGNS
                                    }
                                    .testTag("ven_designs_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Layers,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (savedDesigns.size > 1) "${savedDesigns.size} designs" else project.designName,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Compact action capsule: Undo, Redo, Guides, Preview
                            Surface(
                                color = surfaceChrome,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, borderChrome),
                                tonalElevation = 2.dp
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = ::performUndo,
                                        enabled = undoStack.isNotEmpty(),
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("ven_undo_button")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.Undo,
                                            contentDescription = "Undo",
                                            tint = if (undoStack.isNotEmpty()) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = ::performRedo,
                                        enabled = redoStack.isNotEmpty(),
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("ven_redo_button")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.Redo,
                                            contentDescription = "Redo",
                                            tint = if (redoStack.isNotEmpty()) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { showSafeGuides = !showSafeGuides },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("ven_guides_button")
                                    ) {
                                        Icon(
                                            Icons.Outlined.GridOn,
                                            contentDescription = "Toggle safe-area guides",
                                            tint = if (showSafeGuides) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            selectedId = null
                                            isPreviewMode = true
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("ven_preview_button")
                                    ) {
                                        Icon(
                                            Icons.Outlined.Visibility,
                                            contentDescription = "Preview",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Main full-bleed Photo Canvas stage
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = if (isPreviewMode) 0.dp else 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        VenCanvasStage(
                            project = project,
                            recap = recap,
                            weightUnit = weightUnit,
                            photoBitmap = photoBitmap,
                            topLuminance = topLuminance,
                            bottomLuminance = bottomLuminance,
                            selectedId = if (isPreviewMode) null else selectedId,
                            showSafeGuides = !isPreviewMode && showSafeGuides,
                            editMode = editMode,
                            isPreviewMode = isPreviewMode,
                            onBackgroundTap = {
                                if (isPreviewMode) isPreviewMode = false
                                else selectedId = null
                            },
                            onPhotoGestureStart = {
                                undoStack.add(project)
                                if (undoStack.size > 30) undoStack.removeAt(0)
                                redoStack.clear()
                            },
                            onPhotoTransform = { scaleDelta, panX, panY ->
                                val nextScale = (project.photoScale * scaleDelta).coerceIn(
                                    VenPhotoConstraints.MIN_SCALE,
                                    VenPhotoConstraints.MAX_SCALE
                                )
                                val nextX = (project.photoOffsetX + panX).coerceIn(
                                    -VenPhotoConstraints.MAX_OFFSET,
                                    VenPhotoConstraints.MAX_OFFSET
                                )
                                val nextY = (project.photoOffsetY + panY).coerceIn(
                                    -VenPhotoConstraints.MAX_OFFSET,
                                    VenPhotoConstraints.MAX_OFFSET
                                )
                                project = project.copy(
                                    photoScale = nextScale,
                                    photoOffsetX = nextX,
                                    photoOffsetY = nextY
                                )
                            },
                            onPhotoTransformEnd = {
                                scope.launch { VenProjectStore.saveProject(context, project) }
                            },
                            onSelectElement = { id ->
                                editMode = VenEditMode.ELEMENT
                                selectedId = id
                            },
                            onDragElementStart = {
                                undoStack.add(project)
                                if (undoStack.size > 30) undoStack.removeAt(0)
                                redoStack.clear()
                            },
                            onDragElement = { id, dxFraction, dyFraction ->
                                project = project.copy(
                                    elements = project.elements.map { el ->
                                        if (el.id == id) {
                                            el.copy(
                                                xFraction = el.xFraction + dxFraction,
                                                yFraction = el.yFraction + dyFraction
                                            ).normalized()
                                        } else el
                                    }
                                )
                            },
                            onDragElementEnd = {
                                scope.launch { VenProjectStore.saveProject(context, project) }
                            },
                            onDeleteElement = { id ->
                                selectedId = null
                                commitProject(project.copy(elements = project.elements.filterNot { it.id == id }))
                            },
                            onSelectBrand = {
                                editMode = VenEditMode.ELEMENT
                                selectedId = BRAND_SELECTION_ID
                            },
                            onDragBrand = { dxFraction, dyFraction ->
                                project = project.copy(
                                    brandSignature = project.brandSignature.copy(
                                        xFraction = project.brandSignature.xFraction + dxFraction,
                                        yFraction = project.brandSignature.yFraction + dyFraction
                                    ).normalized()
                                )
                            }
                        )

                        // Preview exit pill
                        if (isPreviewMode) {
                            Surface(
                                color = Color(0xBF0E1117),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, Color(0x44FFFFFF)),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(14.dp)
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .clickable { isPreviewMode = false }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.VisibilityOff,
                                        contentDescription = "Exit preview",
                                        tint = VenLightInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Edit",
                                        color = VenLightInk,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    // Contextual Mode Switcher + Photo/Element Controls
                    AnimatedVisibility(
                        visible = !isPreviewMode,
                        enter = fadeIn() + slideInVertically(
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        ) { it / 3 },
                        exit = fadeOut() + slideOutVertically { it / 3 }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Clear Editing Mode Segmented Pill: Element vs Photo
                            VenEditModeToggle(
                                activeMode = editMode,
                                onSelectMode = { mode ->
                                    editMode = mode
                                    if (mode == VenEditMode.PHOTO) selectedId = null
                                }
                            )

                            // Contextual strip for Photo mode OR Selected Element OR Selected Brand
                            when {
                                editMode == VenEditMode.PHOTO -> {
                                    val isAdjusted = kotlin.math.abs(project.photoScale - 1f) > 0.01f ||
                                        kotlin.math.abs(project.photoOffsetX) > 0.005f ||
                                        kotlin.math.abs(project.photoOffsetY) > 0.005f
                                    VenPhotoControlsStrip(
                                        fitMode = project.fitMode,
                                        photoScale = project.photoScale,
                                        hasPhoto = hasPhoto,
                                        canReset = isAdjusted,
                                        onScaleLive = { newScale ->
                                            project = project.copy(
                                                photoScale = newScale.coerceIn(
                                                    VenPhotoConstraints.MIN_SCALE,
                                                    VenPhotoConstraints.MAX_SCALE
                                                )
                                            )
                                        },
                                        onScaleCommit = {
                                            scope.launch { VenProjectStore.saveProject(context, project) }
                                        },
                                        onToggleFit = {
                                            commitProject(
                                                project.copy(
                                                    fitMode = if (project.fitMode == VenPhotoFitMode.COVER) {
                                                        VenPhotoFitMode.CONTAIN
                                                    } else {
                                                        VenPhotoFitMode.COVER
                                                    },
                                                    photoScale = 1f,
                                                    photoOffsetX = 0f,
                                                    photoOffsetY = 0f
                                                )
                                            )
                                        },
                                        onResetCrop = {
                                            commitProject(
                                                project.copy(
                                                    photoScale = 1f,
                                                    photoOffsetX = 0f,
                                                    photoOffsetY = 0f
                                                )
                                            )
                                        },
                                        onChangePhoto = { activeSheet = VenSheetMode.PHOTO }
                                    )
                                }

                                isBrandSelected -> {
                                    VenBrandStyleStrip(
                                        brand = project.brandSignature,
                                        onUpdate = { next ->
                                            commitProject(project.copy(brandSignature = next.normalized()))
                                        },
                                        onScaleLive = { nextScale ->
                                            project = project.copy(
                                                brandSignature = project.brandSignature.copy(scale = nextScale).normalized()
                                            )
                                        },
                                        onScaleCommit = {
                                            scope.launch { VenProjectStore.saveProject(context, project) }
                                        }
                                    )
                                }

                                selectedElement != null -> {
                                    VenElementStyleBar(
                                        element = selectedElement,
                                        onUpdate = { updated ->
                                            commitProject(
                                                project.copy(
                                                    elements = project.elements.map {
                                                        if (it.id == selectedElement.id) updated.normalized() else it
                                                    }
                                                ),
                                                recordUndo = true
                                            )
                                        },
                                        onScaleLive = { newScale ->
                                            project = project.copy(
                                                elements = project.elements.map {
                                                    if (it.id == selectedElement.id) it.copy(scale = newScale).normalized() else it
                                                }
                                            )
                                        },
                                        onScaleCommit = {
                                            scope.launch { VenProjectStore.saveProject(context, project) }
                                        },
                                        onDelete = {
                                            selectedId = null
                                            commitProject(
                                                project.copy(
                                                    elements = project.elements.filterNot { it.id == selectedElement.id }
                                                )
                                            )
                                        }
                                    )
                                }
                            }

                            // Floating Bottom Capsule Dock (hidden in Photo mode so photo framing stays clean & spacious)
                            if (editMode == VenEditMode.ELEMENT) {
                                Surface(
                                    color = surfaceChrome,
                                    shape = RoundedCornerShape(24.dp),
                                    border = BorderStroke(1.dp, borderChrome),
                                    tonalElevation = 3.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 600.dp)
                                        .windowInsetsPadding(
                                            cadenceSystemBarAndCutoutInsets().only(WindowInsetsSides.Horizontal)
                                        )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .horizontalScroll(rememberScrollState()),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            VenDockAction(
                                                icon = Icons.Outlined.Dashboard,
                                                label = "Templates",
                                                active = activeSheet == VenSheetMode.TEMPLATES,
                                                onClick = { activeSheet = VenSheetMode.TEMPLATES },
                                                testTag = "ven_templates_button"
                                            )
                                            VenDockAction(
                                                icon = Icons.Rounded.Add,
                                                label = "Elements",
                                                active = activeSheet == VenSheetMode.ADD_ELEMENT,
                                                onClick = { activeSheet = VenSheetMode.ADD_ELEMENT },
                                                testTag = "ven_add_element_button"
                                            )
                                            VenDockAction(
                                                icon = Icons.Outlined.AddPhotoAlternate,
                                                label = "Photo",
                                                active = activeSheet == VenSheetMode.PHOTO,
                                                onClick = { activeSheet = VenSheetMode.PHOTO },
                                                testTag = "ven_photo_tool_button"
                                            )
                                            VenDockAction(
                                                icon = Icons.Outlined.AspectRatio,
                                                label = project.format.aspectLabel,
                                                active = activeSheet == VenSheetMode.FORMAT,
                                                onClick = { activeSheet = VenSheetMode.FORMAT },
                                                testTag = "ven_format_button"
                                            )
                                            VenDockAction(
                                                icon = Icons.Outlined.Download,
                                                label = "Save",
                                                enabled = !isExporting,
                                                onClick = handleSave,
                                                testTag = "ven_save_button"
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(28.dp)
                                                .background(borderChrome)
                                        )

                                        Button(
                                            onClick = handleShare,
                                            enabled = !isExporting,
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ),
                                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .widthIn(min = 96.dp)
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("ven_share_button")
                                        ) {
                                            if (isExporting) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Rounded.Share,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "Share",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Clip
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    when (activeSheet) {
        VenSheetMode.TEMPLATES -> {
            VenTemplatesModal(
                selectedTemplateId = project.templateId,
                onSelectTemplate = { template ->
                    selectedId = null
                    commitProject(
                        VenLayoutFactory.applyTemplate(
                            current = project,
                            templateId = template,
                            recap = recap
                        )
                    )
                    activeSheet = VenSheetMode.NONE
                },
                onRestoreOriginal = {
                    selectedId = null
                    commitProject(
                        originalLayoutSnapshot.copy(
                            projectId = project.projectId,
                            designName = project.designName,
                            photoUriString = project.photoUriString,
                            photoScale = project.photoScale,
                            photoOffsetX = project.photoOffsetX,
                            photoOffsetY = project.photoOffsetY,
                            fitMode = project.fitMode,
                            format = project.format
                        )
                    )
                    activeSheet = VenSheetMode.NONE
                },
                onDismiss = { activeSheet = VenSheetMode.NONE }
            )
        }

        VenSheetMode.PHOTO -> {
            VenPhotoSourceModal(
                hasPhoto = hasPhoto,
                fitMode = project.fitMode,
                showAdjustAction = editMode != VenEditMode.PHOTO,
                onTakePhoto = {
                    activeSheet = VenSheetMode.NONE
                    onTakePhotoClick()
                },
                onChooseGallery = {
                    activeSheet = VenSheetMode.NONE
                    onChooseGalleryClick()
                },
                onAdjustPhoto = {
                    activeSheet = VenSheetMode.NONE
                    selectedId = null
                    editMode = VenEditMode.PHOTO
                },
                onRemovePhoto = {
                    activeSheet = VenSheetMode.NONE
                    editMode = VenEditMode.ELEMENT
                    commitProject(
                        project.copy(
                            photoUriString = null,
                            photoScale = 1f,
                            photoOffsetX = 0f,
                            photoOffsetY = 0f
                        )
                    )
                },
                onDismiss = { activeSheet = VenSheetMode.NONE }
            )
        }

        VenSheetMode.ADD_ELEMENT -> {
            VenAddElementsModal(
                project = project,
                recap = recap,
                weightUnit = weightUnit,
                onToggleKind = { kind ->
                    val existing = project.elements.filter { it.kind == kind }
                    if (existing.isNotEmpty()) {
                        if (selectedId in existing.map { it.id }) selectedId = null
                        commitProject(project.copy(elements = project.elements.filterNot { it.kind == kind }))
                    } else {
                        val newId = "ven_${kind.name.lowercase()}_${UUID.randomUUID().toString().take(6)}"
                        val offsetY = (0.30f + (project.elements.size % 4) * 0.14f).coerceIn(0.16f, 0.82f)
                        val el = VenElement(
                            id = newId,
                            kind = kind,
                            xFraction = 0.5f,
                            yFraction = offsetY,
                            scale = 1.0f,
                            align = VenElementAlign.CENTER,
                            style = if (kind == VenElementKind.TITLE) {
                                VenTypographyStyle.EDITORIAL
                            } else {
                                VenTypographyStyle.MONOLITH
                            },
                            tone = VenElementTone.LIGHT
                        )
                        commitProject(project.copy(elements = project.elements + el))
                        selectedId = newId
                        editMode = VenEditMode.ELEMENT
                    }
                },
                onDismiss = { activeSheet = VenSheetMode.NONE }
            )
        }

        VenSheetMode.FORMAT -> {
            VenFormatModal(
                selectedFormat = project.format,
                onSelectFormat = { fmt ->
                    commitProject(project.copy(format = fmt))
                    activeSheet = VenSheetMode.NONE
                },
                onDismiss = { activeSheet = VenSheetMode.NONE }
            )
        }

        VenSheetMode.DESIGNS -> {
            VenDesignsModal(
                designs = savedDesigns.ifEmpty {
                    listOf(
                        VenProjectSummary(
                            sessionId = project.sessionId,
                            projectId = project.projectId,
                            designName = project.designName,
                            templateId = project.templateId,
                            format = project.format,
                            hasPhoto = !project.photoUriString.isNullOrBlank(),
                            updatedAtMillis = project.updatedAtMillis
                        )
                    )
                },
                currentProjectId = project.projectId,
                onSelectDesign = { targetId ->
                    activeSheet = VenSheetMode.NONE
                    if (targetId != project.projectId) {
                        scope.launch {
                            VenProjectStore.saveProject(context, project)
                            val loaded = VenProjectStore.loadProject(context, recap.sessionId, targetId)
                            if (loaded != null) {
                                project = loaded
                                originalLayoutSnapshot = loaded
                                selectedId = null
                                undoStack.clear()
                                redoStack.clear()
                                showInitialPhotoPrompt = loaded.photoUriString == null
                            }
                        }
                    }
                },
                onCreateNewDesign = {
                    activeSheet = VenSheetMode.NONE
                    scope.launch {
                        VenProjectStore.saveProject(context, project)
                        val nextIdx = (savedDesigns.size + 1)
                        val newProjectId = "design_${UUID.randomUUID().toString().take(8)}"
                        val fresh = VenLayoutFactory.createInitialLayout(
                            sessionId = recap.sessionId,
                            projectId = newProjectId,
                            designName = "Design $nextIdx",
                            photoUriString = null,
                            format = project.format
                        )
                        VenProjectStore.saveProject(context, fresh)
                        project = fresh
                        originalLayoutSnapshot = fresh
                        selectedId = null
                        undoStack.clear()
                        redoStack.clear()
                        showInitialPhotoPrompt = true
                        refreshDesignsList()
                    }
                },
                onDismiss = { activeSheet = VenSheetMode.NONE }
            )
        }

        VenSheetMode.NONE -> Unit
    }
}

@Composable
private fun VenEditModeToggle(
    activeMode: VenEditMode,
    onSelectMode: (VenEditMode) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VenModePill(
                icon = Icons.Outlined.OpenWith,
                label = "Element",
                selected = activeMode == VenEditMode.ELEMENT,
                onClick = { onSelectMode(VenEditMode.ELEMENT) },
                testTag = "ven_mode_element_button"
            )
            VenModePill(
                icon = Icons.Rounded.Crop,
                label = "Photo",
                selected = activeMode == VenEditMode.PHOTO,
                onClick = { onSelectMode(VenEditMode.PHOTO) },
                testTag = "ven_mode_photo_button"
            )
        }
    }
}

@Composable
private fun VenModePill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        color = bg,
        shape = CircleShape,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minWidth = 88.dp, minHeight = 40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun VenPhotoControlsStrip(
    fitMode: VenPhotoFitMode,
    photoScale: Float,
    hasPhoto: Boolean,
    canReset: Boolean,
    onScaleLive: (Float) -> Unit,
    onScaleCommit: () -> Unit,
    onToggleFit: () -> Unit,
    onResetCrop: () -> Unit,
    onChangePhoto: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("ven_photo_controls_strip")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hasPhoto) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Drag to move · Pinch to zoom",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${(photoScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Slider(
                    value = photoScale,
                    onValueChange = onScaleLive,
                    onValueChangeFinished = onScaleCommit,
                    valueRange = VenPhotoConstraints.MIN_SCALE..VenPhotoConstraints.MAX_SCALE,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .testTag("ven_photo_zoom_slider")
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isNarrow = maxWidth < 320.dp
                    val changePhotoButton: @Composable (Modifier) -> Unit = { btnModifier ->
                        Button(
                            onClick = onChangePhoto,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = btnModifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("ven_photo_replace_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Change Photo",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                        }
                    }
                    val fitButton: @Composable (Modifier) -> Unit = { btnModifier ->
                        OutlinedButton(
                            onClick = onToggleFit,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = btnModifier
                                .defaultMinSize(minWidth = 68.dp, minHeight = 48.dp)
                                .testTag("ven_photo_fit_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Crop,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = fitMode.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    val resetButton: @Composable (Modifier) -> Unit = { btnModifier ->
                        OutlinedButton(
                            onClick = onResetCrop,
                            enabled = canReset,
                            shape = CircleShape,
                            border = BorderStroke(
                                1.dp,
                                if (canReset) MaterialTheme.colorScheme.outlineVariant
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = btnModifier
                                .defaultMinSize(minWidth = 72.dp, minHeight = 48.dp)
                                .testTag("ven_reset_crop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = if (canReset) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Reset",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = if (canReset) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (isNarrow) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            changePhotoButton(Modifier.fillMaxWidth())
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                fitButton(Modifier.weight(1f))
                                resetButton(Modifier.weight(1f))
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            changePhotoButton(Modifier.weight(1f))
                            fitButton(Modifier)
                            resetButton(Modifier)
                        }
                    }
                }
            } else {
                Text(
                    text = "Select a photo to adjust framing, zoom, and crop.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = onChangePhoto,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("ven_photo_replace_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Add Photo",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun VenPhotoOnboardingCard(
    onTakePhoto: () -> Unit,
    onChooseGallery: () -> Unit,
    onSkipPhoto: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.CameraAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Start with your photo",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Photos stay on your device. Choose a template, reposition your shot, and style your stats.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onTakePhoto,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 54.dp)
                    .testTag("ven_take_photo_button")
            ) {
                Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Take Photo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onChooseGallery,
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 54.dp)
                    .testTag("ven_choose_gallery_button")
            ) {
                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Choose from Gallery", style = MaterialTheme.typography.titleSmall)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(
                    onClick = onSkipPhoto,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("ven_skip_photo_button")
                ) {
                    Text("Use dark canvas", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun VenCanvasStage(
    project: VenProject,
    recap: WorkoutRecapData,
    weightUnit: String,
    photoBitmap: Bitmap?,
    topLuminance: Float,
    bottomLuminance: Float,
    selectedId: String?,
    showSafeGuides: Boolean,
    editMode: VenEditMode,
    isPreviewMode: Boolean,
    onBackgroundTap: () -> Unit,
    onPhotoGestureStart: () -> Unit,
    onPhotoTransform: (scaleDelta: Float, panXFraction: Float, panYFraction: Float) -> Unit,
    onPhotoTransformEnd: () -> Unit,
    onSelectElement: (String) -> Unit,
    onDragElementStart: () -> Unit,
    onDragElement: (id: String, dxFraction: Float, dyFraction: Float) -> Unit,
    onDragElementEnd: () -> Unit,
    onDeleteElement: (String) -> Unit,
    onSelectBrand: () -> Unit,
    onDragBrand: (dxFraction: Float, dyFraction: Float) -> Unit
) {
    val density = LocalDensity.current
    val currentTransformEnd by rememberUpdatedState(onPhotoTransformEnd)
    val isPhotoInteractive = !isPreviewMode && editMode == VenEditMode.PHOTO && photoBitmap != null

    val frameShape = RoundedCornerShape(if (isPreviewMode) 0.dp else 18.dp)
    val borderColor = when {
        isPreviewMode -> Color.Transparent
        editMode == VenEditMode.PHOTO -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .aspectRatio(project.format.aspectRatio, matchHeightConstraintsFirst = true)
            .clip(frameShape)
            .background(VenCanvasBacking)
            .border(
                width = when {
                    isPreviewMode -> 0.dp
                    editMode == VenEditMode.PHOTO -> 2.dp
                    else -> 1.dp
                },
                color = borderColor,
                shape = frameShape
            )
            // Record undo snapshot + commit transform save when finger lifts in Photo Mode
            .pointerInput(isPhotoInteractive) {
                if (!isPhotoInteractive) return@pointerInput
                awaitPointerEventScope {
                    var active = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val anyDown = event.changes.any { it.pressed }
                        if (anyDown && !active) {
                            active = true
                            onPhotoGestureStart()
                        } else if (!anyDown && active) {
                            active = false
                            currentTransformEnd()
                        }
                    }
                }
            }
            .pointerInput(isPhotoInteractive) {
                if (!isPhotoInteractive) return@pointerInput
                detectTransformGestures { _, pan, zoom, _ ->
                    val panX = if (size.width > 0) pan.x / size.width.toFloat() else 0f
                    val panY = if (size.height > 0) pan.y / size.height.toFloat() else 0f
                    onPhotoTransform(zoom, panX, panY)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { onBackgroundTap() }
            }
            .testTag("ven_canvas")
    ) {
        val canvasWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val canvasHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val unitScale = canvasWidthPx / 1080f

        // Background Photo + Luminance-Adaptive Scrim (EXACT same matrix as VenRenderer export)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (photoBitmap != null && !photoBitmap.isRecycled) {
                val matrix = VenRenderer.computePhotoDrawMatrix(
                    photoWidth = photoBitmap.width.toFloat().coerceAtLeast(1f),
                    photoHeight = photoBitmap.height.toFloat().coerceAtLeast(1f),
                    targetWidth = w,
                    targetHeight = h,
                    fitMode = project.fitMode,
                    photoScale = project.photoScale,
                    photoOffsetX = project.photoOffsetX,
                    photoOffsetY = project.photoOffsetY
                )
                drawIntoCanvas { canvas ->
                    val paint = android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG
                    )
                    canvas.nativeCanvas.drawBitmap(photoBitmap, matrix, paint)
                }

                val topAlpha = ((topLuminance - 0.18f).coerceAtLeast(0f) * 0.56f).coerceIn(0f, 0.45f)
                val bottomAlpha = ((bottomLuminance - 0.16f).coerceAtLeast(0f) * 0.68f).coerceIn(0f, 0.56f)
                if (topAlpha > 0.02f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF0A0C10).copy(alpha = topAlpha), Color.Transparent),
                            startY = 0f,
                            endY = h * 0.28f
                        )
                    )
                }
                if (bottomAlpha > 0.02f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xFF0A0C10).copy(alpha = bottomAlpha)),
                            startY = h * 0.62f,
                            endY = h
                        )
                    )
                }
            } else {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF161A21), Color(0xFF0B0D11))
                    )
                )
            }

            if (showSafeGuides) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                val guideColor = Color.White.copy(alpha = 0.42f)
                val topY = h * 0.12f
                val bottomY = h * 0.86f
                drawLine(guideColor, Offset(0f, topY), Offset(w, topY), strokeWidth = 1.5f, pathEffect = dash)
                drawLine(guideColor, Offset(0f, bottomY), Offset(w, bottomY), strokeWidth = 1.5f, pathEffect = dash)
                drawRect(
                    color = guideColor.copy(alpha = 0.25f),
                    topLeft = Offset(w * 0.06f, topY),
                    size = Size(w * 0.88f, bottomY - topY),
                    style = Stroke(width = 1.2f, pathEffect = dash)
                )
            }
        }

        // Independent Draggable Overlay Elements (interactive ONLY in Element Mode)
        val elementsInteractive = !isPreviewMode && editMode == VenEditMode.ELEMENT
        project.elements.forEach { element ->
            androidx.compose.runtime.key(element.id) {
                VenDraggableElementNode(
                    element = element,
                    recap = recap,
                    weightUnit = weightUnit,
                    canvasWidthPx = canvasWidthPx,
                    canvasHeightPx = canvasHeightPx,
                    unitScale = unitScale,
                    isSelected = selectedId == element.id,
                    interactive = elementsInteractive,
                    onSelect = { onSelectElement(element.id) },
                    onDragStart = onDragElementStart,
                    onDrag = { dxPx, dyPx ->
                        onDragElement(element.id, dxPx / canvasWidthPx, dyPx / canvasHeightPx)
                    },
                    onDragEnd = onDragElementEnd,
                    onDelete = { onDeleteElement(element.id) }
                )
            }
        }

        // Mandatory Official AVENZO Brand Signature (repositionable & scalable, never removable)
        val normalizedBrand = project.brandSignature.normalized()
        val brandBackdropLum = remember(
            photoBitmap,
            project.format,
            project.fitMode,
            project.photoScale,
            project.photoOffsetX,
            project.photoOffsetY,
            normalizedBrand.xFraction,
            normalizedBrand.yFraction,
            normalizedBrand.align,
            normalizedBrand.autoContrast
        ) {
            VenRenderer.estimateBrandBackdropLuminance(photoBitmap, project, normalizedBrand)
        }
        val brandPalette = remember(normalizedBrand, brandBackdropLum) {
            VenRenderer.resolveBrandPalette(normalizedBrand, brandBackdropLum)
        }
        val resolvedBrandStyle = remember(normalizedBrand, project.templateId) {
            normalizedBrand.resolvedStyle(project.templateId)
        }

        VenBrandSignatureNode(
            brand = normalizedBrand,
            style = resolvedBrandStyle,
            palette = brandPalette,
            canvasWidthPx = canvasWidthPx,
            canvasHeightPx = canvasHeightPx,
            unitScale = unitScale,
            isSelected = selectedId == BRAND_SELECTION_ID,
            interactive = elementsInteractive,
            onSelect = onSelectBrand,
            onDragStart = onDragElementStart,
            onDrag = { dxPx, dyPx ->
                onDragBrand(dxPx / canvasWidthPx, dyPx / canvasHeightPx)
            },
            onDragEnd = onDragElementEnd
        )
    }
}

@Composable
private fun VenBrandSignatureNode(
    brand: VenBrandSignature,
    style: VenBrandStyle,
    palette: VenRenderer.BrandContrastPalette,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    unitScale: Float,
    isSelected: Boolean,
    interactive: Boolean,
    onSelect: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (dxPx: Float, dyPx: Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val density = LocalDensity.current
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    val wordInk = Color(palette.inkColor)
    val secondaryInk = Color(palette.secondaryInkColor)
    val accentInk = Color(palette.accentColor)
    val pillBg = Color(palette.pillBackgroundColor)
    val pillBorder = Color(palette.pillBorderColor)
    val shadowColor = Color(palette.shadowColor)
    val emblemBg = Color(palette.emblemBoxColor)
    val emblemChevron = Color(palette.emblemChevronColor)

    val usePillFrame = style == VenBrandStyle.BADGE_PILL ||
        style == VenBrandStyle.GLASS_TAG ||
        style == VenBrandStyle.TELEMETRY_BAR
    val useBoxedEmblem = style == VenBrandStyle.BADGE_PILL || style == VenBrandStyle.EDITORIAL_SEAL

    val s = unitScale * brand.scale.coerceIn(0.75f, 1.45f)
    val pxToDp = { px: Float -> with(density) { px.coerceAtLeast(0f).toDp() } }
    val pxToSp = { px: Float -> with(density) { px.coerceAtLeast(6f).toSp() } }

    val markPx = when (style) {
        VenBrandStyle.BADGE_PILL -> 44f * s
        VenBrandStyle.TELEMETRY_BAR -> 40f * s
        VenBrandStyle.EDITORIAL_SEAL -> 42f * s
        VenBrandStyle.LOCKUP_CENTER -> 42f * s
        VenBrandStyle.INLINE_RULE -> 38f * s
        VenBrandStyle.GLASS_TAG -> 36f * s
    }
    val wordPx = when (style) {
        VenBrandStyle.BADGE_PILL -> 36f * s
        VenBrandStyle.TELEMETRY_BAR -> 34f * s
        VenBrandStyle.EDITORIAL_SEAL -> 34f * s
        VenBrandStyle.LOCKUP_CENTER -> 36f * s
        VenBrandStyle.INLINE_RULE -> 32f * s
        VenBrandStyle.GLASS_TAG -> 30f * s
    }
    val gapDp = pxToDp(14f * s)
    val markSizeDp = pxToDp(markPx)
    val fontSizeSp = pxToSp(wordPx)
    val kickerSp = pxToSp(15f * s)

    val anchorX = brand.xFraction.coerceIn(0.10f, 0.90f) * canvasWidthPx
    val anchorY = brand.yFraction.coerceIn(0.055f, 0.945f) * canvasHeightPx
    val topLeftX = when (brand.align) {
        VenElementAlign.LEFT -> anchorX
        VenElementAlign.CENTER -> anchorX - boxSize.width / 2f
        VenElementAlign.RIGHT -> anchorX - boxSize.width
    }.roundToInt()
    val topLeftY = (anchorY - boxSize.height / 2f).roundToInt()

    val frameShape = when (style) {
        VenBrandStyle.TELEMETRY_BAR -> RoundedCornerShape(pxToDp(18f * s))
        VenBrandStyle.BADGE_PILL, VenBrandStyle.GLASS_TAG -> CircleShape
        else -> RoundedCornerShape(pxToDp(16f * s))
    }

    val openHaloColor = if (palette.isDarkBackdrop) {
        Color(0xFF0A0E16).copy(alpha = 0.36f)
    } else {
        Color(0xFFF8FAFC).copy(alpha = 0.46f)
    }

    val padH = pxToDp(
        when (style) {
            VenBrandStyle.BADGE_PILL -> 22f * s
            VenBrandStyle.TELEMETRY_BAR -> 28f * s
            VenBrandStyle.GLASS_TAG -> 22f * s
            else -> 14f * s
        }
    )
    val padV = pxToDp(
        when (style) {
            VenBrandStyle.BADGE_PILL -> 13f * s
            VenBrandStyle.TELEMETRY_BAR -> 14f * s
            VenBrandStyle.GLASS_TAG -> 11f * s
            else -> 8f * s
        }
    )

    val contentHorizontalAlign = when (brand.align) {
        VenElementAlign.LEFT -> Alignment.Start
        VenElementAlign.RIGHT -> Alignment.End
        VenElementAlign.CENTER -> Alignment.CenterHorizontally
    }

    val containerModifier = Modifier
        .offset { IntOffset(topLeftX, topLeftY) }
        .onSizeChanged { boxSize = it }
        .clip(frameShape)
        .background(if (usePillFrame) pillBg else openHaloColor)
        .then(
            if (isSelected) {
                Modifier.border(1.5.dp, VenAccentInk, frameShape)
            } else if (usePillFrame) {
                Modifier.border(1.dp, pillBorder, frameShape)
            } else {
                Modifier
            }
        )
        .then(
            if (interactive) {
                Modifier
                    .pointerInput(BRAND_SELECTION_ID) {
                        detectTapGestures { onSelect() }
                    }
                    .pointerInput(BRAND_SELECTION_ID) {
                        detectDragGestures(
                            onDragStart = {
                                onSelect()
                                onDragStart()
                            },
                            onDragEnd = onDragEnd,
                            onDragCancel = onDragEnd
                        ) { change, dragAmount ->
                            change.consume()
                            onDrag(dragAmount.x, dragAmount.y)
                        }
                    }
            } else Modifier
        )
        .testTag("ven_brand_signature")

    Box(modifier = containerModifier) {
        // Architectural top accent bar for Stats Focus telemetry bar
        if (style == VenBrandStyle.TELEMETRY_BAR) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = pxToDp(2f * unitScale))
                    .width(pxToDp(116f * s))
                    .height(pxToDp(3.5f * unitScale))
                    .clip(CircleShape)
                    .background(accentInk)
            )
        }

        Column(
            horizontalAlignment = if (style == VenBrandStyle.EDITORIAL_SEAL || style == VenBrandStyle.INLINE_RULE) {
                contentHorizontalAlign
            } else {
                Alignment.CenterHorizontally
            },
            modifier = Modifier.padding(horizontal = padH, vertical = padV)
        ) {
            if (style == VenBrandStyle.EDITORIAL_SEAL) {
                Text(
                    text = "TRACKED WITH",
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = kickerSp,
                        letterSpacing = kickerSp * 0.22f,
                        color = secondaryInk,
                        shadow = Shadow(color = shadowColor, offset = Offset(0f, 1.5f), blurRadius = 4f)
                    ),
                    maxLines = 1
                )
                Spacer(Modifier.height(pxToDp(5f * s)))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (style == VenBrandStyle.BADGE_PILL) {
                    Box(
                        modifier = Modifier
                            .width(pxToDp(5f * s))
                            .height(pxToDp(28f * s))
                            .clip(CircleShape)
                            .background(accentInk)
                    )
                    Spacer(Modifier.width(pxToDp(12f * s)))
                }

                if (style == VenBrandStyle.LOCKUP_CENTER) {
                    Box(
                        modifier = Modifier
                            .width(pxToDp(36f * s))
                            .height(pxToDp(2.6f * unitScale))
                            .clip(CircleShape)
                            .background(accentInk.copy(alpha = 0.85f))
                    )
                    Spacer(Modifier.width(pxToDp(16f * s)))
                }

                if (useBoxedEmblem) {
                    Box(
                        modifier = Modifier
                            .size(markSizeDp)
                            .clip(RoundedCornerShape(markSizeDp * 0.26f))
                            .background(emblemBg)
                            .border(
                                width = 0.8.dp,
                                color = Color.White.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(markSizeDp * 0.26f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        AvenzoLogoMark(
                            size = markSizeDp * 0.76f,
                            chevronColor = emblemChevron,
                            accentColor = VenBrandBlue,
                            contentDescription = "AVENZO signature"
                        )
                    }
                } else {
                    AvenzoLogoMark(
                        size = markSizeDp,
                        chevronColor = wordInk,
                        accentColor = accentInk,
                        contentDescription = "AVENZO signature"
                    )
                }

                Spacer(Modifier.width(gapDp))

                Text(
                    text = "AVENZO",
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = fontSizeSp,
                        letterSpacing = fontSizeSp * 0.24f,
                        color = wordInk,
                        shadow = if (usePillFrame) {
                            null
                        } else {
                            Shadow(color = shadowColor, offset = Offset(0f, 2f), blurRadius = 6f)
                        }
                    ),
                    maxLines = 1
                )

                if (style == VenBrandStyle.LOCKUP_CENTER) {
                    Spacer(Modifier.width(pxToDp(16f * s)))
                    Box(
                        modifier = Modifier
                            .width(pxToDp(36f * s))
                            .height(pxToDp(2.6f * unitScale))
                            .clip(CircleShape)
                            .background(accentInk.copy(alpha = 0.85f))
                    )
                }
            }

            if (style == VenBrandStyle.INLINE_RULE) {
                Spacer(Modifier.height(pxToDp(6f * s)))
                Box(
                    modifier = Modifier
                        .width(pxToDp(108f * s))
                        .height(pxToDp(3.5f * unitScale))
                        .clip(CircleShape)
                        .background(accentInk)
                )
            }
        }
    }
}

@Composable
private fun VenDraggableElementNode(
    element: VenElement,
    recap: WorkoutRecapData,
    weightUnit: String,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    unitScale: Float,
    isSelected: Boolean,
    interactive: Boolean,
    onSelect: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (dxPx: Float, dyPx: Float) -> Unit,
    onDragEnd: () -> Unit,
    onDelete: () -> Unit
) {
    val density = LocalDensity.current
    val metric = remember(element.kind, recap, weightUnit) {
        VenMetricResolver.resolve(element.kind, recap, weightUnit)
    }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    val baseInk = when (element.tone) {
        VenElementTone.LIGHT -> VenLightInk
        VenElementTone.DARK -> VenDarkInk
        VenElementTone.ACCENT -> VenAccentInk
    }
    val captionInk = if (element.tone == VenElementTone.DARK) {
        VenDarkInk.copy(alpha = 0.72f)
    } else {
        VenLightInk.copy(alpha = 0.78f)
    }
    val shadowColor = if (element.tone == VenElementTone.DARK) {
        Color.White.copy(alpha = 0.35f)
    } else {
        Color.Black.copy(alpha = 0.55f)
    }

    val horizontalAlign = when (element.align) {
        VenElementAlign.LEFT -> Alignment.Start
        VenElementAlign.CENTER -> Alignment.CenterHorizontally
        VenElementAlign.RIGHT -> Alignment.End
    }
    val textAlign = when (element.align) {
        VenElementAlign.LEFT -> TextAlign.Start
        VenElementAlign.CENTER -> TextAlign.Center
        VenElementAlign.RIGHT -> TextAlign.End
    }

    val pxToSp = { px: Float -> with(density) { (px * unitScale * element.scale).coerceAtLeast(8f).toSp() } }
    val primaryPx = when (element.kind) {
        VenElementKind.TITLE -> 44f
        VenElementKind.PR -> 42f
        else -> 64f
    }
    val fontFamily = when (element.style) {
        VenTypographyStyle.EDITORIAL -> FontFamily.Serif
        VenTypographyStyle.MONOLITH, VenTypographyStyle.MINIMAL -> FontFamily.SansSerif
    }
    val fontWeight = when (element.style) {
        VenTypographyStyle.EDITORIAL -> FontWeight.Bold
        VenTypographyStyle.MONOLITH -> FontWeight.Bold
        VenTypographyStyle.MINIMAL -> FontWeight.Light
    }
    val fontStyle = FontStyle.Normal

    val displayPrimary = if (element.style == VenTypographyStyle.MONOLITH && element.kind == VenElementKind.TITLE) {
        metric.primaryValue.uppercase()
    } else metric.primaryValue

    val anchorX = element.xFraction.coerceIn(0.08f, 0.92f) * canvasWidthPx
    val anchorY = element.yFraction.coerceIn(0.06f, 0.94f) * canvasHeightPx
    val topLeftX = when (element.align) {
        VenElementAlign.LEFT -> anchorX
        VenElementAlign.CENTER -> anchorX - boxSize.width / 2f
        VenElementAlign.RIGHT -> anchorX - boxSize.width
    }.roundToInt()
    val topLeftY = (anchorY - boxSize.height / 2f).roundToInt()

    val maxBoxWidthDp = with(density) { (canvasWidthPx * 0.78f).toDp() }

    Box(
        modifier = Modifier
            .offset { IntOffset(topLeftX, topLeftY) }
            .onSizeChanged { boxSize = it }
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 1.dp,
                        color = VenAccentInk,
                        shape = RoundedCornerShape(10.dp)
                    )
                } else Modifier
            )
            .then(
                if (interactive) {
                    Modifier
                        .pointerInput(element.id) {
                            detectTapGestures { onSelect() }
                        }
                        .pointerInput(element.id) {
                            detectDragGestures(
                                onDragStart = {
                                    onSelect()
                                    onDragStart()
                                },
                                onDragEnd = onDragEnd,
                                onDragCancel = onDragEnd
                            ) { change, dragAmount ->
                                change.consume()
                                onDrag(dragAmount.x, dragAmount.y)
                            }
                        }
                } else Modifier
            )
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("ven_element_${element.kind.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier.widthIn(max = maxBoxWidthDp),
            horizontalAlignment = horizontalAlign
        ) {
            Text(
                text = metric.caption.uppercase(),
                style = TextStyle(
                    color = captionInk,
                    fontSize = pxToSp(22f),
                    fontFamily = fontFamily,
                    fontWeight = if (element.style == VenTypographyStyle.MONOLITH) FontWeight.Bold else FontWeight.Normal,
                    letterSpacing = 1.4.sp,
                    shadow = Shadow(color = shadowColor, offset = Offset(0f, 2f), blurRadius = 6f)
                ),
                textAlign = textAlign,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = displayPrimary,
                style = TextStyle(
                    color = if (metric.isUnavailable) baseInk.copy(alpha = 0.65f) else baseInk,
                    fontSize = pxToSp(primaryPx),
                    fontFamily = fontFamily,
                    fontWeight = fontWeight,
                    fontStyle = fontStyle,
                    shadow = Shadow(color = shadowColor, offset = Offset(0f, 3f), blurRadius = 10f)
                ),
                textAlign = textAlign,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            metric.secondaryText?.takeIf { it.isNotBlank() }?.let { sec ->
                Spacer(Modifier.height(2.dp))
                Text(
                    text = sec,
                    style = TextStyle(
                        color = captionInk,
                        fontSize = pxToSp(24f),
                        fontFamily = FontFamily.SansSerif,
                        shadow = Shadow(color = shadowColor, offset = Offset(0f, 2f), blurRadius = 6f)
                    ),
                    textAlign = textAlign,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isSelected) {
            Surface(
                color = MaterialTheme.colorScheme.error,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 12.dp, y = (-12).dp)
                    .minimumInteractiveComponentSize()
                    .size(28.dp)
                    .clickable(onClick = onDelete)
                    .testTag("ven_delete_selected_element_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Remove element",
                        tint = MaterialTheme.colorScheme.onError,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VenBrandStyleStrip(
    brand: VenBrandSignature,
    onUpdate: (VenBrandSignature) -> Unit,
    onScaleLive: (Float) -> Unit,
    onScaleCommit: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ven_brand_style_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "AVENZO",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Slider(
                value = brand.scale,
                onValueChange = onScaleLive,
                onValueChangeFinished = onScaleCommit,
                valueRange = 0.75f..1.45f,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.weight(1f)
            )
            VenElementTone.entries.forEach { tone ->
                val selected = brand.tone == tone
                val swatch = when (tone) {
                    VenElementTone.LIGHT -> VenLightInk
                    VenElementTone.DARK -> Color(0xFF1A1E24)
                    VenElementTone.ACCENT -> VenBrandBlue
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .clickable { onUpdate(brand.copy(tone = tone)) }
                )
            }
        }
    }
}

@Composable
private fun VenElementStyleBar(
    element: VenElement,
    onUpdate: (VenElement) -> Unit,
    onScaleLive: (Float) -> Unit,
    onScaleCommit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ven_element_style_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Size",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = element.scale,
                    onValueChange = onScaleLive,
                    onValueChangeFinished = onScaleCommit,
                    valueRange = 0.6f..2.2f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ven_element_scale_slider")
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "Remove element",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VenTypographyStyle.entries.forEach { st ->
                    val selected = element.style == st
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = CircleShape,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minHeight = 38.dp)
                            .clip(CircleShape)
                            .clickable { onUpdate(element.copy(style = st)) }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = st.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(Modifier.width(4.dp))

                VenElementAlign.entries.forEach { al ->
                    val selected = element.align == al
                    val icon = when (al) {
                        VenElementAlign.LEFT -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                        VenElementAlign.CENTER -> Icons.Rounded.FormatAlignCenter
                        VenElementAlign.RIGHT -> Icons.AutoMirrored.Rounded.FormatAlignRight
                    }
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = CircleShape,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable { onUpdate(element.copy(align = al)) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                icon,
                                contentDescription = al.label,
                                tint = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.width(4.dp))

                VenElementTone.entries.forEach { tone ->
                    val selected = element.tone == tone
                    val swatch = when (tone) {
                        VenElementTone.LIGHT -> VenLightInk
                        VenElementTone.DARK -> Color(0xFF1A1E24)
                        VenElementTone.ACCENT -> VenBrandBlue
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable { onUpdate(element.copy(tone = tone)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VenDockAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    active: Boolean = false,
    enabled: Boolean = true
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (active) MaterialTheme.colorScheme.primaryContainer
                else Color.Transparent
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (!enabled) tint
            else if (active) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false
        )
    }
}
