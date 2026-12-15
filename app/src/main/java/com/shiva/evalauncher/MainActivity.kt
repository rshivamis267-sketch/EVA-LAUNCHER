package com.shiva.evalauncher

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

enum class LauncherPage {
    LEFT_FOLDERS,
    CENTER_HOME,
    RIGHT_APPS
}

data class TodoItem(
    val id: Long,
    val text: String,
    val isDone: Boolean
)

data class AppInfo(
    val label: String,
    val packageName: String
)

data class AppFolder(
    val id: Long,
    val name: String,
    val appPackages: List<String>,
    val isLocked: Boolean
)

data class DrawAction(
    val letter: String,
    val actionType: String, // "APP" or "FLASHLIGHT"
    val targetPackage: String,
    val targetLabel: String
)

class MainActivity : ComponentActivity() {
    private var currentPageState = mutableStateOf(LauncherPage.CENTER_HOME)
    private var isTodoOpenState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isTodoOpenState.value) {
                    isTodoOpenState.value = false
                } else if (currentPageState.value != LauncherPage.CENTER_HOME) {
                    currentPageState.value = LauncherPage.CENTER_HOME
                }
            }
        })

        setContent {
            EvaLauncherStep5(
                currentPage = currentPageState.value,
                onPageChange = { currentPageState.value = it },
                isTodoOpen = isTodoOpenState.value,
                onTodoOpenChange = { isTodoOpenState.value = it }
            )
        }
    }
}

@Composable
fun GoogleAiModeIcon(tint: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.09f

        drawCircle(
            color = tint,
            radius = w * 0.28f,
            center = Offset(w * 0.42f, h * 0.44f),
            style = Stroke(width = stroke)
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.62f, h * 0.64f),
            end = Offset(w * 0.84f, h * 0.86f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        val sx = w * 0.76f
        val sy = h * 0.22f
        val r = w * 0.14f
        val sparkle = Path().apply {
            moveTo(sx, sy - r)
            lineTo(sx + r * 0.3f, sy - r * 0.3f)
            lineTo(sx + r, sy)
            lineTo(sx + r * 0.3f, sy + r * 0.3f)
            lineTo(sx, sy + r)
            lineTo(sx - r * 0.3f, sy + r * 0.3f)
            lineTo(sx - r, sy)
            lineTo(sx - r * 0.3f, sy - r * 0.3f)
            close()
        }
        drawPath(sparkle, color = tint)
    }
}

@Composable
fun EvaLauncherStep5(
    currentPage: LauncherPage,
    onPageChange: (LauncherPage) -> Unit,
    isTodoOpen: Boolean,
    onTodoOpenChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var installedApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var drawGesturesEnabled by remember { mutableStateOf(loadDrawGesturesEnabled(context)) }
    var drawActions by remember { mutableStateOf(loadDrawActions(context)) }

    LaunchedEffect(Unit) {
        val loaded = loadInstalledApps(context)
        installedApps = loaded
        // First time default mappings auto-bind to installed packages if empty
        if (drawActions.isEmpty() && loaded.isNotEmpty()) {
            val defaults = buildDefaultDrawActions(loaded)
            drawActions = defaults
            saveDrawActions(context, defaults)
        }
    }

    // Multi-finger (2-finger To-Do & 3-finger Page Switch) Detector
    val multiFingerModifier = Modifier.pointerInput(currentPage, isTodoOpen) {
        awaitEachGesture {
            var startX: Float? = null
            var lastX: Float? = null
            var startY: Float? = null
            var lastY: Float? = null
            var maxFingers = 0

            while (true) {
                val event = awaitPointerEvent()
                val pressedPointers = event.changes.filter { it.pressed }

                if (pressedPointers.size > maxFingers) {
                    maxFingers = pressedPointers.size
                }

                if (pressedPointers.size >= 2) {
                    val avgX = pressedPointers.map { it.position.x }.average().toFloat()
                    val avgY = pressedPointers.map { it.position.y }.average().toFloat()
                    if (startX == null) {
                        startX = avgX
                        startY = avgY
                    }
                    lastX = avgX
                    lastY = avgY
                }

                if (pressedPointers.isEmpty()) {
                    if (startX != null && lastX != null && startY != null && lastY != null) {
                        val deltaX = lastX - startX
                        val deltaY = lastY - startY
                        val threshold = 80f

                        if (maxFingers >= 3 && abs(deltaX) > abs(deltaY)) {
                            if (deltaX < -threshold && !isTodoOpen) {
                                when (currentPage) {
                                    LauncherPage.LEFT_FOLDERS -> onPageChange(LauncherPage.CENTER_HOME)
                                    LauncherPage.CENTER_HOME -> onPageChange(LauncherPage.RIGHT_APPS)
                                    LauncherPage.RIGHT_APPS -> {}
                                }
                            } else if (deltaX > threshold && !isTodoOpen) {
                                when (currentPage) {
                                    LauncherPage.RIGHT_APPS -> onPageChange(LauncherPage.CENTER_HOME)
                                    LauncherPage.CENTER_HOME -> onPageChange(LauncherPage.LEFT_FOLDERS)
                                    LauncherPage.LEFT_FOLDERS -> {}
                                }
                            }
                        } else if (maxFingers == 2 && abs(deltaY) > abs(deltaX)) {
                            if (deltaY < -threshold && currentPage == LauncherPage.CENTER_HOME) {
                                onTodoOpenChange(true)
                            } else if (deltaY > threshold && isTodoOpen) {
                                onTodoOpenChange(false)
                            }
                        }
                    }
                    break
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .statusBarsPadding()
            .navigationBarsPadding()
            .then(multiFingerModifier)
    ) {
        when (currentPage) {
            LauncherPage.CENTER_HOME -> CenterHomeScreen(
                installedApps = installedApps,
                drawGesturesEnabled = drawGesturesEnabled,
                drawActions = drawActions
            )
            LauncherPage.RIGHT_APPS -> AllAppsDrawerScreen(
                apps = installedApps,
                onAppLaunched = { onPageChange(LauncherPage.CENTER_HOME) }
            )
            LauncherPage.LEFT_FOLDERS -> LeftFoldersAndGesturesScreen(
                installedApps = installedApps,
                drawGesturesEnabled = drawGesturesEnabled,
                onToggleDrawGestures = { enabled ->
                    drawGesturesEnabled = enabled
                    saveDrawGesturesEnabled(context, enabled)
                },
                drawActions = drawActions,
                onUpdateDrawActions = { updated ->
                    drawActions = updated
                    saveDrawActions(context, updated)
                }
            )
        }

        AnimatedVisibility(
            visible = isTodoOpen && currentPage == LauncherPage.CENTER_HOME,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            TodoDrawerSheet(onClose = { onTodoOpenChange(false) })
        }
    }
}

// ==========================================
// CENTER HOME SCREEN + SCREEN DRAW GESTURES
// ==========================================
@Composable
fun CenterHomeScreen(
    installedApps: List<AppInfo>,
    drawGesturesEnabled: Boolean,
    drawActions: List<DrawAction>
) {
    val context = LocalContext.current
    var currentTime by remember { mutableStateOf("") }
    var currentDate by remember { mutableStateOf("") }

    var isEvaActive by remember { mutableStateOf(loadEvaActiveState(context)) }
    var isListening by remember { mutableStateOf(false) }
    var evaStatusText by remember { mutableStateOf("") }

    // Screen Draw Gesture Canvas State
    var strokePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var detectedBadge by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.RECORD_AUDIO] == true) {
            startEvaListening(
                context = context,
                installedApps = installedApps,
                onListeningStateChange = { isListening = it },
                onStatusChange = { evaStatusText = it },
                onEvaActiveChange = { active ->
                    isEvaActive = active
                    saveEvaActiveState(context, active)
                }
            )
        } else {
            evaStatusText = "Mic permission required"
        }
    }

    LaunchedEffect(Unit) {
        val timeFormat = SimpleDateFormat("hh:mm", Locale.getDefault())
        val dateFormat = SimpleDateFormat("EEE, dd MMM", Locale.getDefault())
        while (true) {
            val now = Date()
            currentTime = timeFormat.format(now)
            currentDate = dateFormat.format(now)
            delay(1000L)
        }
    }

    LaunchedEffect(detectedBadge) {
        if (detectedBadge.isNotEmpty()) {
            delay(1400L)
            detectedBadge = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // 1. Top Clock + Date + Stealth Eva Dot
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = currentTime,
                    color = Color.White,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Light
                )
                Spacer(modifier = Modifier.width(10.dp))
                if (isEvaActive) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(Color(0xFF9E9E9E), CircleShape)
                    )
                }
            }
            Text(
                text = currentDate,
                color = Color(0xFF9E9E9E),
                fontSize = 15.sp
            )
        }

        // 2. Center Interactive Screen Draw Canvas (Single-finger letter drawing: G, W, Y, L, S, etc.)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(drawGesturesEnabled, drawActions, installedApps) {
                    if (!drawGesturesEnabled) return@pointerInput
                    awaitEachGesture {
                        val currentStroke = mutableListOf<Offset>()
                        var isSingleFinger = true

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }

                            if (pressed.size > 1) {
                                isSingleFinger = false
                                strokePoints = emptyList()
                            } else if (pressed.size == 1 && isSingleFinger) {
                                val pos = pressed.first().position
                                currentStroke.add(pos)
                                strokePoints = currentStroke.toList()
                            }

                            if (pressed.isEmpty()) {
                                if (isSingleFinger && currentStroke.size >= 8) {
                                    val recognized = recognizeDrawnLetter(currentStroke)
                                    if (recognized != null) {
                                        val matched = drawActions.firstOrNull {
                                            it.letter.equals(recognized, ignoreCase = true)
                                        }
                                        if (matched != null) {
                                            if (matched.actionType == "FLASHLIGHT") {
                                                val isOn = toggleFlashlight(context)
                                                detectedBadge = if (isOn) "L • Flashlight ON" else "L • Flashlight OFF"
                                            } else {
                                                detectedBadge = "${matched.letter} • ${matched.targetLabel}"
                                                launchAppByPackage(context, matched.targetPackage)
                                            }
                                        } else {
                                            detectedBadge = "Drawn: $recognized (Not assigned)"
                                        }
                                    }
                                }
                                strokePoints = emptyList()
                                break
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (strokePoints.size >= 2) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val path = Path().apply {
                        moveTo(strokePoints.first().x, strokePoints.first().y)
                        for (i in 1 until strokePoints.size) {
                            lineTo(strokePoints[i].x, strokePoints[i].y)
                        }
                    }
                    drawPath(
                        path = path,
                        color = Color.White,
                        style = Stroke(
                            width = 6.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }

            if (detectedBadge.isNotEmpty()) {
                Text(
                    text = detectedBadge,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .background(Color(0xFF1A1A1A), CircleShape)
                        .border(1.dp, Color(0xFF333333), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // 3. Clean Bottom Capsule Bar: [G Search | EVA | AI] (Google Mic & Lens removed)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (isListening || evaStatusText.isNotEmpty()) {
                Text(
                    text = if (isListening) "Eva listening (English)..." else evaStatusText,
                    color = if (isListening) Color.White else Color(0xFF888888),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .background(Color(0xFF1F1F1F), CircleShape)
                    .border(
                        width = 1.dp,
                        color = if (isListening) Color.White else Color(0xFF2E2E2E),
                        shape = CircleShape
                    )
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { openGoogleSearch(context) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "G",
                        color = Color(0xFF4285F4),
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Search",
                        color = Color(0xFF9E9E9E),
                        fontSize = 15.sp
                    )
                }

                // Eva Voice Button
                Box(
                    modifier = Modifier
                        .background(
                            color = if (isListening) Color.White else Color(0xFF2B2B2B),
                            shape = CircleShape
                        )
                        .clickable {
                            val hasAudio = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            val hasContacts = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.READ_CONTACTS
                            ) == PackageManager.PERMISSION_GRANTED
                            val hasCall = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.CALL_PHONE
                            ) == PackageManager.PERMISSION_GRANTED

                            if (hasAudio && hasContacts && hasCall) {
                                startEvaListening(
                                    context = context,
                                    installedApps = installedApps,
                                    onListeningStateChange = { isListening = it },
                                    onStatusChange = { evaStatusText = it },
                                    onEvaActiveChange = { active ->
                                        isEvaActive = active
                                        saveEvaActiveState(context, active)
                                    }
                                )
                            } else {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.RECORD_AUDIO,
                                        Manifest.permission.READ_CONTACTS,
                                        Manifest.permission.CALL_PHONE
                                    )
                                )
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "EVA",
                        color = if (isListening) Color.Black else Color(0xFFE0E0E0),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Google AI Mode Button
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clickable { openGoogleAiMode(context) },
                    contentAlignment = Alignment.Center
                ) {
                    GoogleAiModeIcon(tint = Color(0xFFE0E0E0), size = 20.dp)
                }
            }
        }
    }
}

// ==========================================
// LEFT PAGE: CUSTOM FOLDERS (PIN LOCK) & DRAW GESTURES SETTINGS
// ==========================================
@Composable
fun LeftFoldersAndGesturesScreen(
    installedApps: List<AppInfo>,
    drawGesturesEnabled: Boolean,
    onToggleDrawGestures: (Boolean) -> Unit,
    drawActions: List<DrawAction>,
    onUpdateDrawActions: (List<DrawAction>) -> Unit
) {
    val context = LocalContext.current
    var folders by remember { mutableStateOf(loadFolders(context)) }
    var savedPin by remember { mutableStateOf(loadFolderPin(context)) }

    // Dialog States
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var activeFolderForApps by remember { mutableStateOf<AppFolder?>(null) }
    var folderAwaitingPin by remember { mutableStateOf<AppFolder?>(null) }
    var folderToToggleLock by remember { mutableStateOf<AppFolder?>(null) }
    var showAddDrawGestureDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        // SECTION 1: CUSTOM APP FOLDERS
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "APP FOLDERS",
                    color = Color(0xFF757575),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(Color(0xFF1A1A1A), RoundedCornerShape(6.dp))
                        .clickable { showCreateFolderDialog = true }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "New Folder",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New Folder", color = Color.White, fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (folders.isEmpty()) {
                Text(
                    text = "Koi folder nahi hai. '+ New Folder' par tap karke Study ya Private folder banayein.",
                    color = Color(0xFF555555),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }

        items(folders, key = { it.id }) { folder ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .background(Color(0xFF121212), RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0xFF222222), RoundedCornerShape(12.dp))
                    .clickable {
                        if (folder.isLocked && savedPin.isNotEmpty()) {
                            folderAwaitingPin = folder
                        } else {
                            activeFolderForApps = folder
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (folder.isLocked) "${folder.name}  [LOCKED]" else folder.name,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${folder.appPackages.size} apps",
                        color = Color(0xFF757575),
                        fontSize = 12.sp
                    )
                }

                // Lock / Unlock Toggle Chip
                Text(
                    text = if (folder.isLocked) "Unlock" else "Lock",
                    color = if (folder.isLocked) Color(0xFFFFB74D) else Color(0xFF888888),
                    fontSize = 12.sp,
                    modifier = Modifier
                        .background(Color(0xFF1E1E1E), RoundedCornerShape(6.dp))
                        .clickable {
                            if (savedPin.isEmpty()) {
                                folderToToggleLock = folder
                            } else {
                                val updated = folders.map {
                                    if (it.id == folder.id) it.copy(isLocked = !it.isLocked) else it
                                }
                                folders = updated
                                saveFolders(context, updated)
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = {
                        val updated = folders.filter { it.id != folder.id }
                        folders = updated
                        saveFolders(context, updated)
                    },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Delete Folder",
                        tint = Color(0xFF555555),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // SECTION 2: SCREEN DRAW GESTURES SETTINGS (G, W, Y, L, S + Custom + ON/OFF)
        item {
            Spacer(modifier = Modifier.height(28.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "SCREEN DRAW GESTURES",
                    color = Color(0xFF757575),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (drawGesturesEnabled) "ON" else "OFF",
                        color = if (drawGesturesEnabled) Color(0xFF4CAF50) else Color(0xFFEF5350),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(Color(0xFF1A1A1A), RoundedCornerShape(6.dp))
                            .clickable { onToggleDrawGestures(!drawGesturesEnabled) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(Color(0xFF1A1A1A), RoundedCornerShape(6.dp))
                            .clickable { showAddDrawGestureDialog = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add Gesture",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("Add", color = Color.White, fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }

        items(drawActions, key = { it.letter }) { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .background(Color(0xFF121212), RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(Color(0xFF222222), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.letter.uppercase(),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Text(
                    text = item.targetLabel,
                    color = Color(0xFFE0E0E0),
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = {
                        val updated = drawActions.filter { it.letter != item.letter }
                        onUpdateDrawActions(updated)
                    },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove Gesture",
                        tint = Color(0xFF555555),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }

    // DIALOG 1: Create New Folder
    if (showCreateFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showCreateFolderDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF121212), RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFF2B2B2B), RoundedCornerShape(16.dp))
                    .padding(20.dp)
            ) {
                Text("New Folder", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))
                BasicTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    cursorBrush = SolidColor(Color.White),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E1E1E), RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    decorationBox = { inner ->
                        if (folderName.isEmpty()) Text("Folder ka naam (e.g. Study)...", color = Color(0xFF666666), fontSize = 14.sp)
                        inner()
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        "Cancel",
                        color = Color(0xFF888888),
                        modifier = Modifier.clickable { showCreateFolderDialog = false }.padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        "Create",
                        color = Color(0xFF4CAF50),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            if (folderName.isNotBlank()) {
                                val updated = folders + AppFolder(
                                    id = System.currentTimeMillis(),
                                    name = folderName.trim(),
                                    appPackages = emptyList(),
                                    isLocked = false
                                )
                                folders = updated
                                saveFolders(context, updated)
                                showCreateFolderDialog = false
                            }
                        }.padding(8.dp)
                    )
                }
            }
        }
    }

    // DIALOG 2: Set PIN for First-Time Lock
    if (folderToToggleLock != null) {
        var newPin by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { folderToToggleLock = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF121212), RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFF2B2B2B), RoundedCornerShape(16.dp))
                    .padding(20.dp)
            ) {
                Text("Set 4-Digit Folder PIN", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))
                BasicTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 4) newPin = it },
                    textStyle = TextStyle(color = Color.White, fontSize = 18.sp),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E1E1E), RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    decorationBox = { inner ->
                        if (newPin.isEmpty()) Text("4-digit PIN dalein...", color = Color(0xFF666666), fontSize = 14.sp)
                        inner()
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        "Cancel",
                        color = Color(0xFF888888),
                        modifier = Modifier.clickable { folderToToggleLock = null }.padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        "Save & Lock",
                        color = Color(0xFF4CAF50),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            if (newPin.length == 4) {
                                savedPin = newPin
                                saveFolderPin(context, newPin)
                                val target = folderToToggleLock!!
                                val updated = folders.map {
                                    if (it.id == target.id) it.copy(isLocked = true) else it
                                }
                                folders = updated
                                saveFolders(context, updated)
                                folderToToggleLock = null
                            }
                        }.padding(8.dp)
                    )
                }
            }
        }
    }

    // DIALOG 3: Enter PIN to Open Locked Folder
    if (folderAwaitingPin != null) {
        var enteredPin by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf(false) }
        Dialog(onDismissRequest = { folderAwaitingPin = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF121212), RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFF2B2B2B), RoundedCornerShape(16.dp))
                    .padding(20.dp)
            ) {
                Text("Unlock ${folderAwaitingPin!!.name}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))
                BasicTextField(
                    value = enteredPin,
                    onValueChange = {
                        if (it.length <= 4) {
                            enteredPin = it
                            pinError = false
                            if (it == savedPin) {
                                val unlocked = folderAwaitingPin
                                folderAwaitingPin = null
                                activeFolderForApps = unlocked
                            } else if (it.length == 4) {
                                pinError = true
                            }
                        }
                    },
                    textStyle = TextStyle(color = Color.White, fontSize = 18.sp),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E1E1E), RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    decorationBox = { inner ->
                        if (enteredPin.isEmpty()) Text("4-digit PIN...", color = Color(0xFF666666), fontSize = 14.sp)
                        inner()
                    }
                )
                if (pinError) {
                    Text("Galat PIN", color = Color(0xFFEF5350), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }

    // DIALOG 4: Folder Inside View (Launch Apps or Add/Remove Apps)
    if (activeFolderForApps != null) {
        val currentFolder = folders.firstOrNull { it.id == activeFolderForApps!!.id } ?: activeFolderForApps!!
        var isEditingApps by remember { mutableStateOf(currentFolder.appPackages.isEmpty()) }

        Dialog(onDismissRequest = { activeFolderForApps = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.7f)
                    .background(Color(0xFF0E0E0E), RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFF2B2B2B), RoundedCornerShape(16.dp))
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(currentFolder.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (isEditingApps) "Done" else "+ Edit Apps",
                        color = Color(0xFF4CAF50),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { isEditingApps = !isEditingApps }.padding(4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (isEditingApps) {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(installedApps, key = { it.packageName }) { app ->
                            val isSelected = currentFolder.appPackages.contains(app.packageName)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val updatedPkgs = if (isSelected) {
                                            currentFolder.appPackages - app.packageName
                                        } else {
                                            currentFolder.appPackages + app.packageName
                                        }
                                        val updatedFolders = folders.map {
                                            if (it.id == currentFolder.id) it.copy(appPackages = updatedPkgs) else it
                                        }
                                        folders = updatedFolders
                                        saveFolders(context, updatedFolders)
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isSelected) "✓  ${app.label}" else "    ${app.label}",
                                    color = if (isSelected) Color(0xFF4CAF50) else Color(0xFFBDBDBD),
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                } else {
                    val folderApps = installedApps.filter { currentFolder.appPackages.contains(it.packageName) }
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(folderApps, key = { it.packageName }) { app ->
                            Text(
                                text = app.label,
                                color = Color.White,
                                fontSize = 17.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        activeFolderForApps = null
                                        launchAppByPackage(context, app.packageName)
                                    }
                                    .padding(vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // DIALOG 5: Add Custom Draw Gesture (Letter + App)
    if (showAddDrawGestureDialog) {
        var letterInput by remember { mutableStateOf("") }
        var searchApp by remember { mutableStateOf("") }
        val filtered = installedApps.filter { it.label.contains(searchApp, ignoreCase = true) }

        Dialog(onDismissRequest = { showAddDrawGestureDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.75f)
                    .background(Color(0xFF121212), RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFF2B2B2B), RoundedCornerShape(16.dp))
                    .padding(20.dp)
            ) {
                Text("Add Draw Gesture", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(10.dp))

                BasicTextField(
                    value = letterInput,
                    onValueChange = { if (it.length <= 1) letterInput = it.uppercase() },
                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    cursorBrush = SolidColor(Color.White),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E1E1E), RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    decorationBox = { inner ->
                        if (letterInput.isEmpty()) Text("1 Letter dalein (e.g. C, I, M, P)...", color = Color(0xFF666666), fontSize = 14.sp)
                        inner()
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                BasicTextField(
                    value = searchApp,
                    onValueChange = { searchApp = it },
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    cursorBrush = SolidColor(Color.White),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E1E1E), RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    decorationBox = { inner ->
                        if (searchApp.isEmpty()) Text("App search karein...", color = Color(0xFF666666), fontSize = 14.sp)
                        inner()
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(filtered, key = { it.packageName }) { app ->
                        Text(
                            text = app.label,
                            color = Color(0xFFE0E0E0),
                            fontSize = 15.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (letterInput.isNotBlank()) {
                                        val cleaned = drawActions.filter {
                                            !it.letter.equals(letterInput, ignoreCase = true)
                                        }
                                        val updated = cleaned + DrawAction(
                                            letter = letterInput.uppercase(),
                                            actionType = "APP",
                                            targetPackage = app.packageName,
                                            targetLabel = app.label
                                        )
                                        onUpdateDrawActions(updated)
                                        showAddDrawGestureDialog = false
                                    }
                                }
                                .padding(vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// GESTURE RECOGNIZER (G, W, Y, L, S, C, I, M, O, P, U, V, Z)
// ==========================================
private fun recognizeDrawnLetter(points: List<Offset>): String? {
    if (points.size < 8) return null
    val minX = points.minOf { it.x }
    val maxX = points.maxOf { it.x }
    val minY = points.minOf { it.y }
    val maxY = points.maxOf { it.y }
    val width = maxX - minX
    val height = maxY - minY

    if (width < 60f && height < 60f) return null

    // Normalize points to 0..1 box
    val norm = points.map {
        Offset(
            x = if (width > 10f) (it.x - minX) / width else 0.5f,
            y = if (height > 10f) (it.y - minY) / height else 0.5f
        )
    }

    val start = norm.first()
    val end = norm.last()

    // Count vertical direction reversals (up/down peaks & valleys)
    var verticalTurns = 0
    var lastDy = 0f
    for (i in 1 until norm.size) {
        val dy = norm[i].y - norm[i - 1].y
        if (abs(dy) > 0.03f) {
            if (lastDy != 0f && (dy > 0) != (lastDy > 0)) {
                verticalTurns++
            }
            lastDy = dy
        }
    }

    // Count horizontal direction reversals
    var horizontalTurns = 0
    var lastDx = 0f
    for (i in 1 until norm.size) {
        val dx = norm[i].x - norm[i - 1].x
        if (abs(dx) > 0.03f) {
            if (lastDx != 0f && (dx > 0) != (lastDx > 0)) {
                horizontalTurns++
            }
            lastDx = dx
        }
    }

    // 1. 'W' -> Starts top-left, goes down-up-down-up (3 vertical turns)
    if (start.y < 0.35f && end.y < 0.35f && verticalTurns >= 3) {
        return "W"
    }

    // 2. 'M' -> Starts bottom-left, goes up-down-up-down (3 vertical turns)
    if (start.y > 0.65f && end.y > 0.65f && verticalTurns >= 3) {
        return "M"
    }

    // 3. 'L' -> Starts top-left, goes down to bottom-left, then right to bottom-right
    if (start.x < 0.35f && start.y < 0.30f && end.x > 0.65f && end.y > 0.70f && verticalTurns == 0 && horizontalTurns == 0) {
        return "L"
    }

    // 4. 'S' -> Starts top-right, curves left, then right, ends bottom-left
    if (start.x > 0.45f && start.y < 0.30f && end.x < 0.55f && end.y > 0.70f && horizontalTurns >= 2) {
        return "S"
    }

    // 5. 'Z' -> Starts top-left, goes right, diagonal down-left, goes right
    if (start.x < 0.35f && start.y < 0.30f && end.x > 0.65f && end.y > 0.70f && horizontalTurns >= 2) {
        return "Z"
    }

    // 6. 'Y' -> Starts top-left, dips in middle, goes up-right, then straight down to bottom
    if (start.y < 0.30f && end.y > 0.70f && verticalTurns >= 2) {
        return "Y"
    }

    // 7. 'V' or 'U' -> Starts top-left, goes down, ends top-right
    if (start.y < 0.35f && end.y < 0.35f && verticalTurns == 1) {
        return if (width / (height + 1f) > 0.85f) "U" else "V"
    }

    // 8. 'G' vs 'C' vs 'O' -> Starts top-right, curves left and down to bottom-right
    if (start.x > 0.45f && start.y < 0.35f && end.x > 0.45f) {
        val distStartEnd = hypot(start.x - end.x, start.y - end.y)
        if (distStartEnd < 0.25f) return "O"
        // 'G' curls inward/upward at the end (end.y around 0.45..0.75)
        if (end.y in 0.38f..0.78f && verticalTurns >= 1) return "G"
        return "C"
    }

    // 9. 'I' -> Mostly vertical straight line
    if (width < height * 0.32f && abs(start.y - end.y) > 0.6f) {
        return "I"
    }

    return null
}

private var isTorchOnState = false
private fun toggleFlashlight(context: Context): Boolean {
    return try {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
            cameraManager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return false
        isTorchOnState = !isTorchOnState
        cameraManager.setTorchMode(cameraId, isTorchOnState)
        isTorchOnState
    } catch (_: Exception) {
        false
    }
}

// ==========================================
// EVA VOICE ENGINE (ENGLISH ONLY + STEALTH)
// ==========================================
private fun startEvaListening(
    context: Context,
    installedApps: List<AppInfo>,
    onListeningStateChange: (Boolean) -> Unit,
    onStatusChange: (String) -> Unit,
    onEvaActiveChange: (Boolean) -> Unit
) {
    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
        onStatusChange("Speech service unavailable")
        return
    }

    val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
        putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, "en-IN")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
    }

    recognizer.setRecognitionListener(object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            onListeningStateChange(true)
            onStatusChange("Listening...")
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            onListeningStateChange(false)
        }

        override fun onError(error: Int) {
            onListeningStateChange(false)
            onStatusChange("")
            recognizer.destroy()
        }

        override fun onResults(results: Bundle?) {
            onListeningStateChange(false)
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: arrayListOf()
            val spokenRaw = matches.firstOrNull() ?: ""
            recognizer.destroy()

            if (spokenRaw.isBlank()) {
                onStatusChange("")
                return
            }

            val currentlyActive = loadEvaActiveState(context)

            processEvaCommand(
                context = context,
                allMatches = matches,
                rawCommand = spokenRaw,
                installedApps = installedApps,
                isEvaActive = currentlyActive,
                onStatusChange = onStatusChange,
                onEvaActiveChange = onEvaActiveChange
            )
        }

        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    })

    recognizer.startListening(intent)
}

private fun processEvaCommand(
    context: Context,
    allMatches: List<String>,
    rawCommand: String,
    installedApps: List<AppInfo>,
    isEvaActive: Boolean,
    onStatusChange: (String) -> Unit,
    onEvaActiveChange: (Boolean) -> Unit
) {
    val allLower = allMatches.map { it.lowercase(Locale.getDefault()).trim() }
    val cmd = rawCommand.lowercase(Locale.getDefault()).trim()

    val isWakeCommand = allLower.any { phrase ->
        phrase.contains("open eva") ||
                phrase.contains("eva open") ||
                phrase.contains("start eva") ||
                phrase.contains("turn on eva") ||
                phrase.contains("eva turn on") ||
                phrase.contains("wake up eva") ||
                phrase == "eva"
    }

    if (isWakeCommand) {
        onEvaActiveChange(true)
        onStatusChange("")
        return
    }

    if (!isEvaActive) {
        onStatusChange("")
        return
    }

    val isSleepCommand = allLower.any { phrase ->
        phrase.contains("turn off") ||
                phrase.contains("eva off") ||
                phrase.contains("stop eva") ||
                phrase.contains("sleep eva")
    }

    if (isSleepCommand) {
        onEvaActiveChange(false)
        onStatusChange("")
        return
    }

    val cleaned = cmd
        .replace("eva", "")
        .replace("please", "")
        .trim()

    if (cleaned.startsWith("call ") || cleaned.startsWith("phone ") || cleaned.contains(" call ")) {
        val contactQuery = cleaned
            .replace("call", "")
            .replace("phone", "")
            .replace("to", "")
            .replace("\\s+".toRegex(), " ")
            .trim()

        if (contactQuery.isNotEmpty()) {
            val phoneNumber = findContactPhoneNumber(context, contactQuery)
            if (phoneNumber != null) {
                onStatusChange("")
                makeDirectCall(context, phoneNumber)
                return
            } else {
                onStatusChange("Contact '$contactQuery' not found")
                return
            }
        }
    }

    val appQuery = cleaned
        .replace("open", "")
        .replace("launch", "")
        .replace("start", "")
        .replace("\\s+".toRegex(), " ")
        .trim()

    if (appQuery.isNotEmpty()) {
        val matchedApp = findBestMatchingApp(appQuery, installedApps)
        if (matchedApp != null) {
            onStatusChange("")
            launchAppByPackage(context, matchedApp.packageName)
            return
        }
    }

    onStatusChange("\"$rawCommand\"")
}

private fun findBestMatchingApp(query: String, apps: List<AppInfo>): AppInfo? {
    val q = query.lowercase(Locale.getDefault()).trim()
    if (q.isEmpty()) return null

    val normalizedQuery = when (q) {
        "what's up", "whats up" -> "whatsapp"
        "jemini" -> "gemini"
        else -> q
    }

    apps.firstOrNull { it.label.equals(normalizedQuery, ignoreCase = true) }?.let { return it }
    apps.firstOrNull { it.label.startsWith(normalizedQuery, ignoreCase = true) }?.let { return it }
    apps.firstOrNull { it.label.contains(normalizedQuery, ignoreCase = true) }?.let { return it }

    return apps.minByOrNull { levenshtein(normalizedQuery, it.label.lowercase(Locale.getDefault())) }
        ?.takeIf { levenshtein(normalizedQuery, it.label.lowercase(Locale.getDefault())) <= 2 }
}

private fun levenshtein(a: String, b: String): Int {
    val dp = Array(a.length + 1) { IntArray(b.length + 1) }
    for (i in 0..a.length) dp[i][0] = i
    for (j in 0..b.length) dp[0][j] = j
    for (i in 1..a.length) {
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            dp[i][j] = min(min(dp[i - 1][j] + 1, dp[i][j - 1] + 1), dp[i - 1][j - 1] + cost)
        }
    }
    return dp[a.length][b.length]
}

private fun findContactPhoneNumber(context: Context, nameQuery: String): String? {
    val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
    val projection = arrayOf(
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER
    )

    try {
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            var partialMatchNumber: String? = null

            while (cursor.moveToNext()) {
                val contactName = cursor.getString(nameIdx)?.lowercase(Locale.getDefault()) ?: continue
                val number = cursor.getString(numIdx) ?: continue

                if (contactName == nameQuery.lowercase(Locale.getDefault())) {
                    return number
                }
                if (partialMatchNumber == null && contactName.contains(nameQuery, ignoreCase = true)) {
                    partialMatchNumber = number
                }
            }
            return partialMatchNumber
        }
    } catch (_: Exception) {
    }
    return null
}

private fun makeDirectCall(context: Context, phoneNumber: String) {
    try {
        val intent = Intent(Intent.ACTION_CALL).apply {
            data = Uri.parse("tel:${Uri.encode(phoneNumber)}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
    }
}

private fun openGoogleSearch(context: Context) {
    try {
        val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            setPackage("com.google.android.googlequicksearchbox")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        val fallback = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(fallback)
    }
}

private fun openGoogleAiMode(context: Context) {
    try {
        val aiIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?udm=50")).apply {
            setPackage("com.google.android.googlequicksearchbox")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(aiIntent)
    } catch (_: Exception) {
        val fallback = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?udm=50")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(fallback)
    }
}

// ==========================================
// ALL APPS DRAWER & TO-DO DRAWER
// ==========================================
@Composable
fun AllAppsDrawerScreen(
    apps: List<AppInfo>,
    onAppLaunched: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var autoLaunchEnabled by remember { mutableStateOf(true) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(120)
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {
        }
    }

    val filteredApps = remember(searchQuery, apps) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            apps
        } else {
            val startsWith = apps.filter { it.label.startsWith(q, ignoreCase = true) }
            val contains = apps.filter {
                !it.label.startsWith(q, ignoreCase = true) && it.label.contains(q, ignoreCase = true)
            }
            startsWith + contains
        }
    }

    LaunchedEffect(filteredApps, searchQuery, autoLaunchEnabled) {
        if (autoLaunchEnabled && searchQuery.isNotBlank() && filteredApps.size == 1) {
            val targetApp = filteredApps.first()
            launchAppByPackage(context, targetApp.packageName)
            searchQuery = ""
            onAppLaunched()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "ALL APPS (${apps.size})",
                color = Color(0xFF757575),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )

            Text(
                text = if (autoLaunchEnabled) "AUTO-LAUNCH: ON" else "AUTO-LAUNCH: OFF",
                color = if (autoLaunchEnabled) Color(0xFF4CAF50) else Color(0xFF757575),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(Color(0xFF121212), RoundedCornerShape(6.dp))
                    .clickable { autoLaunchEnabled = !autoLaunchEnabled }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF141414), RoundedCornerShape(12.dp))
                .border(1.dp, Color(0xFF262626), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search Apps",
                tint = Color(0xFF888888),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            BasicTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                cursorBrush = SolidColor(Color.White),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                decorationBox = { innerTextField ->
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "App naam type karein (e.g. WH)...",
                            color = Color(0xFF616161),
                            fontSize = 15.sp
                        )
                    }
                    innerTextField()
                }
            )
            if (searchQuery.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear",
                    tint = Color(0xFF888888),
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { searchQuery = "" }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(filteredApps, key = { it.packageName }) { app ->
                Text(
                    text = app.label,
                    color = Color(0xFFE0E0E0),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            launchAppByPackage(context, app.packageName)
                            searchQuery = ""
                            onAppLaunched()
                        }
                        .padding(vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
fun TodoDrawerSheet(onClose: () -> Unit) {
    val context = LocalContext.current
    var todoList by remember { mutableStateOf(loadTodos(context)) }
    var isAddingTask by remember { mutableStateOf(false) }
    var newTaskText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.65f)
            .background(Color(0xFF0A0A0A), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .border(1.dp, Color(0xFF1F1F1F), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(20.dp)
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(4.dp)
                .background(Color(0xFF333333), RoundedCornerShape(2.dp))
                .align(Alignment.CenterHorizontally)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "TO-DO LIST",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(Color(0xFF1C1C1C), RoundedCornerShape(6.dp))
                        .clickable { isAddingTask = !isAddingTask }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add Task",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isAddingTask) "Cancel" else "Add",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Drawer",
                        tint = Color(0xFF888888),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (isAddingTask) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF161616), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = newTaskText,
                    onValueChange = { newTaskText = it },
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    cursorBrush = SolidColor(Color.White),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    decorationBox = { innerTextField ->
                        if (newTaskText.isEmpty()) {
                            Text("Naya task likhein...", color = Color(0xFF757575), fontSize = 15.sp)
                        }
                        innerTextField()
                    }
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "SAVE",
                    color = Color(0xFF4CAF50),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable {
                            if (newTaskText.isNotBlank()) {
                                val updated = todoList + TodoItem(
                                    id = System.currentTimeMillis(),
                                    text = newTaskText.trim(),
                                    isDone = false
                                )
                                todoList = updated
                                saveTodos(context, updated)
                                newTaskText = ""
                                isAddingTask = false
                            }
                        }
                        .padding(4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (todoList.isEmpty() && !isAddingTask) {
            Text(
                text = "Koi task nahi hai. '+ Add' par tap karein.",
                color = Color(0xFF616161),
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(todoList, key = { it.id }) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val updated = todoList.map {
                                if (it.id == item.id) it.copy(isDone = !it.isDone) else it
                            }
                            todoList = updated
                            saveTodos(context, updated)
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (item.isDone) "✓  ${item.text}" else "•  ${item.text}",
                        color = if (item.isDone) Color(0xFF616161) else Color(0xFFE0E0E0),
                        fontSize = 15.sp,
                        textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val updated = todoList.filter { it.id != item.id }
                            todoList = updated
                            saveTodos(context, updated)
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Delete",
                            tint = Color(0xFF616161),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// STORAGE HELPERS
// ==========================================
private fun buildDefaultDrawActions(apps: List<AppInfo>): List<DrawAction> {
    val result = mutableListOf<DrawAction>()
    apps.firstOrNull { it.label.contains("Gemini", ignoreCase = true) }?.let {
        result.add(DrawAction("G", "APP", it.packageName, it.label))
    }
    apps.firstOrNull { it.label.contains("WhatsApp", ignoreCase = true) }?.let {
        result.add(DrawAction("W", "APP", it.packageName, it.label))
    }
    apps.firstOrNull { it.label.contains("YouTube", ignoreCase = true) }?.let {
        result.add(DrawAction("Y", "APP", it.packageName, it.label))
    }
    result.add(DrawAction("L", "FLASHLIGHT", "", "Flashlight"))
    apps.firstOrNull { it.label.contains("Slice", ignoreCase = true) }?.let {
        result.add(DrawAction("S", "APP", it.packageName, it.label))
    }
    return result
}

private suspend fun loadInstalledApps(context: Context): List<AppInfo> = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
    }
    val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
    val myPackage = context.packageName

    resolveInfos
        .filter { it.activityInfo.packageName != myPackage }
        .map {
            AppInfo(
                label = it.loadLabel(pm).toString(),
                packageName = it.activityInfo.packageName
            )
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase(Locale.getDefault()) }
}

private fun launchAppByPackage(context: Context, packageName: String) {
    try {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    } catch (_: Exception) {
    }
}

private fun saveEvaActiveState(context: Context, isActive: Boolean) {
    context.getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
        .edit().putBoolean("eva_active", isActive).apply()
}

private fun loadEvaActiveState(context: Context): Boolean {
    return context.getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
        .getBoolean("eva_active", true)
}

private fun saveDrawGesturesEnabled(context: Context, enabled: Boolean) {
    context.getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
        .edit().putBoolean("draw_gestures_enabled", enabled).apply()
}

private fun loadDrawGesturesEnabled(context: Context): Boolean {
    return context.getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
        .getBoolean("draw_gestures_enabled", true)
}

private fun saveDrawActions(context: Context, list: List<DrawAction>) {
    val prefs = context.getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
    val array = JSONArray()
    list.forEach { item ->
        array.put(JSONObject().apply {
            put("letter", item.letter)
            put("actionType", item.actionType)
            put("targetPackage", item.targetPackage)
            put("targetLabel", item.targetLabel)
        })
    }
    prefs.edit().putString("draw_actions", array.toString()).apply()
}

private fun loadDrawActions(context: Context): List<DrawAction> {
    val prefs = context.getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
    val raw = prefs.getString("draw_actions", null) ?: return emptyList()
    val result = mutableListOf<DrawAction>()
    try {
        val array = JSONArray(raw)
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            result.add(
                DrawAction(
                    letter = obj.getString("letter"),
                    actionType = obj.getString("actionType"),
                    targetPackage = obj.getString("targetPackage"),
                    targetLabel = obj.getString("targetLabel")
                )
            )
        }
    } catch (_: Exception) {
    }
    return result
}

private fun saveFolders(context: Context, list: List<AppFolder>) {
    val prefs = context.getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
    val array = JSONArray()
    list.forEach { folder ->
        val pkgs = JSONArray()
        folder.appPackages.forEach { pkgs.put(it) }
        array.put(JSONObject().apply {
            put("id", folder.id)
            put("name", folder.name)
            put("appPackages", pkgs)
            put("isLocked", folder.isLocked)
        })
    }
    prefs.edit().putString("app_folders", array.toString()).apply()
}

private fun loadFolders(context: Context): List<AppFolder> {
    val prefs = context.getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
    val raw = prefs.getString("app_folders", null) ?: return emptyList()
    val result = mutableListOf<AppFolder>()
    try {
        val array = JSONArray(raw)
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val pkgArr = obj.getJSONArray("appPackages")
            val pkgs = mutableListOf<String>()
            for (j in 0 until pkgArr.length()) {
                pkgs.add(pkgArr.getString(j))
            }
            result.add(
                AppFolder(
                    id = obj.getLong("id"),
                    name = obj.getString("name"),
                    appPackages = pkgs,
                    isLocked = obj.getBoolean("isLocked")
                )
            )
        }
    } catch (_: Exception) {
    }
    return result
}

private fun saveFolderPin(context: Context, pin: String) {
    context.getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
        .edit().putString("folder_pin", pin).apply()
}

private fun loadFolderPin(context: Context): String {
    return context.getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
        .getString("folder_pin", "") ?: ""
}

private fun saveTodos(context: Context, list: List<TodoItem>) {
    val prefs = context.getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
    val jsonArray = JSONArray()
    list.forEach { item ->
        jsonArray.put(JSONObject().apply {
            put("id", item.id)
            put("text", item.text)
            put("isDone", item.isDone)
        })
    }
    prefs.edit().putString("todo_list", jsonArray.toString()).apply()
}

private fun loadTodos(context: Context): List<TodoItem> {
    val prefs = context.getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
    val raw = prefs.getString("todo_list", null) ?: return emptyList()
    val result = mutableListOf<TodoItem>()
    try {
        val array = JSONArray(raw)
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            result.add(
                TodoItem(
                    id = obj.getLong("id"),
                    text = obj.getString("text"),
                    isDone = obj.getBoolean("isDone")
                )
            )
        }
    } catch (_: Exception) {
    }
    return result
}
