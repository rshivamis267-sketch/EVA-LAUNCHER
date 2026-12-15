package com.shiva.evalauncher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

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
            EvaLauncherStep3(
                currentPage = currentPageState.value,
                onPageChange = { currentPageState.value = it },
                isTodoOpen = isTodoOpenState.value,
                onTodoOpenChange = { isTodoOpenState.value = it }
            )
        }
    }
}

@Composable
fun EvaLauncherStep3(
    currentPage: LauncherPage,
    onPageChange: (LauncherPage) -> Unit,
    isTodoOpen: Boolean,
    onTodoOpenChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var installedApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }

    // Background mein installed apps load karein taaki UI bilkul smooth rahe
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
            LauncherPage.CENTER_HOME -> CenterHomeScreen()
            LauncherPage.RIGHT_APPS -> AllAppsDrawerScreen(
                apps = installedApps,
                onAppLaunched = { onPageChange(LauncherPage.CENTER_HOME) }
            )
            LauncherPage.LEFT_FOLDERS -> PlaceholderPage(
                title = "CUSTOM FOLDERS (LEFT PAGE)",
                subtitle = "Step 5 mein yahan aapke Study/Private app folders aur optional lock aayenge.\n\nWapas jaane ke liye Back dabayein ya 3 ungli Left swipe karein."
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

@Composable
fun AllAppsDrawerScreen(
    apps: List<AppInfo>,
    onAppLaunched: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var autoLaunchEnabled by remember { mutableStateOf(true) }
    val focusRequester = remember { FocusRequester() }

    // Page khulte hi search bar mein focus aur keyboard lao
    LaunchedEffect(Unit) {
        delay(120)
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {
        }
    }

    // Filter apps: pehle woh apps jo query se start hote hain, phir jo query contain karte hain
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

    // Instant Auto-Launch Logic: jab query likhi ho aur sirf 1 app match bache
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
        // Top Header + Auto-Launch Toggle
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

        // Search Bar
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

        // Minimalist Apps List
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
fun CenterHomeScreen() {
    var currentTime by remember { mutableStateOf("") }
    var currentDate by remember { mutableStateOf("") }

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 28.dp)
    ) {
        Column(modifier = Modifier.align(Alignment.TopStart)) {
            Text(
                text = currentTime,
                color = Color.White,
                fontSize = 52.sp,
                fontWeight = FontWeight.Light
            )
            Text(
                text = currentDate,
                color = Color(0xFF9E9E9E),
                fontSize = 15.sp
            )
        }

        Text(
            text = "STEP 3 • ALL APPS & AUTO-LAUNCH READY",
            color = Color(0xFF424242),
            fontSize = 11.sp,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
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
