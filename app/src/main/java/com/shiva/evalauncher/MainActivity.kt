package com.shiva.evalauncher

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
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
            EvaLauncherStep4(
                currentPage = currentPageState.value,
                onPageChange = { currentPageState.value = it },
                isTodoOpen = isTodoOpenState.value,
                onTodoOpenChange = { isTodoOpenState.value = it }
            )
        }
    }
}

// ==========================================
// CUSTOM VECTOR ICONS (MIC, AI MODE, LENS)
// ==========================================
@Composable
fun EvaMicIcon(tint: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeWidth = w * 0.09f

        val capsuleW = w * 0.34f
        val capsuleH = h * 0.50f
        drawRoundRect(
            color = tint,
            topLeft = Offset((w - capsuleW) / 2f, h * 0.08f),
            size = Size(capsuleW, capsuleH),
            cornerRadius = CornerRadius(capsuleW / 2f, capsuleW / 2f)
        )

        val arcW = w * 0.62f
        val arcH = h * 0.56f
        drawArc(
            color = tint,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset((w - arcW) / 2f, h * 0.16f),
            size = Size(arcW, arcH),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )

        drawLine(
            color = tint,
            start = Offset(w / 2f, h * 0.72f),
            end = Offset(w / 2f, h * 0.90f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )

        drawLine(
            color = tint,
            start = Offset(w * 0.32f, h * 0.90f),
            end = Offset(w * 0.68f, h * 0.90f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun GoogleAiModeIcon(tint: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.09f

        // Magnifying glass circle
        drawCircle(
            color = tint,
            radius = w * 0.28f,
            center = Offset(w * 0.42f, h * 0.44f),
            style = Stroke(width = stroke)
        )
        // Handle
        drawLine(
            color = tint,
            start = Offset(w * 0.62f, h * 0.64f),
            end = Offset(w * 0.84f, h * 0.86f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        // Sparkle star at top right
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
fun GoogleLensIcon(tint: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.09f

        // Outer camera rounded frame
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.14f, h * 0.20f),
            size = Size(w * 0.72f, h * 0.62f),
            cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
            style = Stroke(width = stroke)
        )
        // Center lens dot
        drawCircle(
            color = tint,
            radius = w * 0.13f,
            center = Offset(w * 0.50f, h * 0.51f)
        )
        // Bottom-right Lens dot
        drawCircle(
            color = tint,
            radius = w * 0.06f,
            center = Offset(w * 0.72f, h * 0.68f)
        )
    }
}

@Composable
fun EvaLauncherStep4(
    currentPage: LauncherPage,
    onPageChange: (LauncherPage) -> Unit,
    isTodoOpen: Boolean,
    onTodoOpenChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var installedApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }

    LaunchedEffect(Unit) {
        installedApps = loadInstalledApps(context)
    }

    val gestureModifier = Modifier.pointerInput(currentPage, isTodoOpen) {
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
            .then(gestureModifier)
    ) {
        when (currentPage) {
            LauncherPage.CENTER_HOME -> CenterHomeScreen(installedApps = installedApps)
            LauncherPage.RIGHT_APPS -> AllAppsDrawerScreen(
                apps = installedApps,
                onAppLaunched = { onPageChange(LauncherPage.CENTER_HOME) }
            )
            LauncherPage.LEFT_FOLDERS -> PlaceholderPage(
                title = "CUSTOM FOLDERS & DRAW GESTURES (LEFT PAGE)",
                subtitle = "Step 5 mein yahan aapke Study/Private app folders (optional lock ke saath) aur Screen Draw Gestures (G, W, Y, L, S) ki settings aayengi.\n\nWapas jaane ke liye Back dabayein ya 3 ungli Left swipe karein."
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CenterHomeScreen(installedApps: List<AppInfo>) {
    val context = LocalContext.current
    var currentTime by remember { mutableStateOf("") }
    var currentDate by remember { mutableStateOf("") }

    var isEvaActive by remember { mutableStateOf(loadEvaActiveState(context)) }
    var isListening by remember { mutableStateOf(false) }
    var evaStatusText by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.RECORD_AUDIO] == true) {
            startEvaListening(
                context = context,
                installedApps = installedApps,
                isEvaActive = isEvaActive,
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

        // 2. Clean Empty AMOLED Center Space (Ready for Step 5 Screen Draw Gestures)
        Spacer(modifier = Modifier.weight(1f))

        // 3. Bottom Real Google Capsule Bar (G + Search + AI Mode + Eva/Google Mic + Lens)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Subtle listening feedback just above the search bar when Eva listens
            if (isListening || evaStatusText.isNotEmpty()) {
                Text(
                    text = if (isListening) "Eva listening..." else evaStatusText,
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
                // Left: Google 'G' + Search touch area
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
                        text = if (isListening) "Listening..." else "Search",
                        color = Color(0xFF9E9E9E),
                        fontSize = 15.sp
                    )
                }

                // Icon 1: Google AI Mode (Search + Sparkle)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clickable { openGoogleAiMode(context) },
                    contentAlignment = Alignment.Center
                ) {
                    GoogleAiModeIcon(tint = Color(0xFFE0E0E0), size = 20.dp)
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Icon 2: Mic (Tap = Eva Voice Assistant | Long Press = Google Voice Search)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(
                            color = if (isListening) Color(0xFF333333) else Color.Transparent,
                            shape = CircleShape
                        )
                        .combinedClickable(
                            onClick = {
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
                                        isEvaActive = isEvaActive,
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
                            },
                            onLongClick = {
                                openGoogleVoiceSearch(context)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    EvaMicIcon(
                        tint = if (isListening) Color.White else Color(0xFFE0E0E0),
                        size = 20.dp
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Icon 3: Google Lens
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clickable { openGoogleLens(context) },
                    contentAlignment = Alignment.Center
                ) {
                    GoogleLensIcon(tint = Color(0xFFE0E0E0), size = 20.dp)
                }
            }
        }
    }
}

// ==========================================
// EVA VOICE ENGINE (ONLINE + OFFLINE + STEALTH)
// ==========================================
private fun startEvaListening(
    context: Context,
    installedApps: List<AppInfo>,
    isEvaActive: Boolean,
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
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
        putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("en-IN", "en-US"))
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
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val spokenRaw = matches?.firstOrNull() ?: ""
            recognizer.destroy()

            if (spokenRaw.isBlank()) {
                onStatusChange("")
                return
            }

            processEvaCommand(
                context = context,
                rawCommand = spokenRaw,
                installedApps = installedApps,
                isEvaActive = isEvaActive,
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
    rawCommand: String,
    installedApps: List<AppInfo>,
    isEvaActive: Boolean,
    onStatusChange: (String) -> Unit,
    onEvaActiveChange: (Boolean) -> Unit
) {
    val cmd = rawCommand.lowercase(Locale.getDefault()).trim()

    val isWakeCommand = (cmd.contains("open eva") || cmd.contains("ओपन इवा") ||
            cmd.contains("eva chalu") || cmd.contains("इवा चालू") ||
            cmd.contains("turn on eva") || cmd.contains("eva turn on"))

    if (isWakeCommand) {
        onEvaActiveChange(true)
        onStatusChange("")
        return
    }

    if (!isEvaActive) {
        onStatusChange("")
        return
    }

    val isSleepCommand = (cmd.contains("turn off") || cmd.contains("टर्न ऑफ") ||
            cmd.contains("eva off") || cmd.contains("इवा ऑफ") ||
            cmd.contains("इवा बंद"))

    if (isSleepCommand) {
        onEvaActiveChange(false)
        onStatusChange("")
        return
    }

    val cleaned = cmd
        .replace("इवा", "")
        .replace("eva", "")
        .replace("please", "")
        .replace("प्लीज", "")
        .trim()

    val callKeywords = listOf("call", "कॉल", "फोन मिला", "फोन लगा", "मिला दो", "लगा दो", "phone mila", "phone laga")
    val isCallRequest = callKeywords.any { cleaned.contains(it) }

    if (isCallRequest) {
        var contactQuery = cleaned
        val removeWords = listOf("call", "कॉल", "को", "का", "फोन", "phone", "मिला", "दो", "लगा", "mila", "laga", "do", "karo", "करो")
        removeWords.forEach { word ->
            contactQuery = contactQuery.replace(word, " ")
        }
        contactQuery = contactQuery.replace("\\s+".toRegex(), " ").trim()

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

    var appQuery = cleaned
    val openRemoveWords = listOf("open", "ओपन", "खोलो", "खोल", "दो", "चालू", "करो", "chalu", "karo", "kholo", "start", "launch")
    openRemoveWords.forEach { word ->
        appQuery = appQuery.replace(word, " ")
    }
    appQuery = appQuery.replace("\\s+".toRegex(), " ").trim()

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
        "व्हाट्सएप", "व्हाट्सऐप", "what's up", "whats up" -> "whatsapp"
        "जीमेल", "जिमेल" -> "gmail"
        "जेमिनी", "जेमिनाई", "jemini" -> "gemini"
        "यूट्यूब" -> "youtube"
        "क्रोम" -> "chrome"
        "कैमरा" -> "camera"
        "गैलरी" -> "gallery"
        "सेटिंग", "सेटिंग्स" -> "settings"
        "स्लाइस" -> "slice"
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
    val normalized = when (nameQuery.lowercase(Locale.getDefault())) {
        "पापा", "पिताजी" -> "papa"
        "मम्मी", "माँ" -> "mammi"
        else -> nameQuery.lowercase(Locale.getDefault())
    }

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

                if (contactName == normalized || contactName == nameQuery.lowercase(Locale.getDefault())) {
                    return number
                }
                if (partialMatchNumber == null && (contactName.contains(normalized) || contactName.contains(nameQuery, ignoreCase = true))) {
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

// ==========================================
// REAL GOOGLE SEARCH, AI MODE, VOICE & LENS
// ==========================================
private fun openGoogleSearch(context: Context) {
    try {
        val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            setPackage("com.google.android.googlequicksearchbox")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val googleApp = context.packageManager.getLaunchIntentForPackage("com.google.android.googlequicksearchbox")
            if (googleApp != null) {
                googleApp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(googleApp)
                return
            }
        } catch (_: Exception) {
        }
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

private fun openGoogleVoiceSearch(context: Context) {
    try {
        val intent = Intent(RecognizerIntent.ACTION_WEB_SEARCH).apply {
            setPackage("com.google.android.googlequicksearchbox")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val genericVoice = Intent(RecognizerIntent.ACTION_WEB_SEARCH).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(genericVoice)
        } catch (_: Exception) {
            openGoogleSearch(context)
        }
    }
}

private fun openGoogleLens(context: Context) {
    val lensIntents = listOf(
        Intent(Intent.ACTION_VIEW, Uri.parse("google://lens")).apply {
            setPackage("com.google.android.googlequicksearchbox")
        },
        Intent().apply {
            component = ComponentName(
                "com.google.android.googlequicksearchbox",
                "com.google.android.apps.search.lens.LensExportedActivity"
            )
        },
        Intent().apply {
            component = ComponentName(
                "com.google.ar.lens",
                "com.google.vr.apps.ornament.app.lens.LensLauncherActivity"
            )
        },
        Intent(Intent.ACTION_VIEW, Uri.parse("https://lens.google.com/"))
    )

    for (intent in lensIntents) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return
        } catch (_: Exception) {
        }
    }
}

// ==========================================
// STEP 3: ALL APPS DRAWER SCREEN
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

// ==========================================
// STEP 2: 2-FINGER TO-DO DRAWER & HELPERS
// ==========================================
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

@Composable
fun PlaceholderPage(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = subtitle,
            color = Color(0xFF9E9E9E),
            fontSize = 14.sp
        )
    }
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
        .edit()
        .putBoolean("eva_active", isActive)
        .apply()
}

private fun loadEvaActiveState(context: Context): Boolean {
    return context.getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
        .getBoolean("eva_active", true)
}

private fun saveTodos(context: Context, list: List<TodoItem>) {
    val prefs = context.getSharedPreferences("eva_prefs", Context.MODE_PRIVATE)
    val jsonArray = JSONArray()
    list.forEach { item ->
        val obj = JSONObject().apply {
            put("id", item.id)
            put("text", item.text)
            put("isDone", item.isDone)
        }
        jsonArray.put(obj)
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
