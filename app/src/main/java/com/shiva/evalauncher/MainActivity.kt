package com.shiva.evalauncher

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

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

class MainActivity : ComponentActivity() {
    private var currentPageState = mutableStateOf(LauncherPage.CENTER_HOME)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (currentPageState.value != LauncherPage.CENTER_HOME) {
                    currentPageState.value = LauncherPage.CENTER_HOME
                }
            }
        })

        setContent {
            EvaLauncherStep2(
                currentPage = currentPageState.value,
                onPageChange = { currentPageState.value = it }
            )
        }
    }
}

@Composable
fun EvaLauncherStep2(
    currentPage: LauncherPage,
    onPageChange: (LauncherPage) -> Unit
) {
    // Improved 3-Finger Swipe Detection
    val threeFingerModifier = Modifier.pointerInput(currentPage) {
        awaitEachGesture {
            var startAvgX: Float? = null
            var lastAvgX: Float? = null
            var maxFingers = 0

            while (true) {
                val event = awaitPointerEvent()
                val pressedPointers = event.changes.filter { it.pressed }

                if (pressedPointers.size > maxFingers) {
                    maxFingers = pressedPointers.size
                }

                if (pressedPointers.size >= 3) {
                    val avgX = pressedPointers.map { it.position.x }.average().toFloat()
                    if (startAvgX == null) {
                        startAvgX = avgX
                    }
                    lastAvgX = avgX
                }

                if (pressedPointers.isEmpty()) {
                    if (maxFingers >= 3 && startAvgX != null && lastAvgX != null) {
                        val deltaX = lastAvgX - startAvgX
                        val swipeThreshold = 80f // Zyada responsive threshold

                        if (deltaX < -swipeThreshold) {
                            // 3-Finger Swipe Left -> Right Page (All Apps)
                            when (currentPage) {
                                LauncherPage.LEFT_FOLDERS -> onPageChange(LauncherPage.CENTER_HOME)
                                LauncherPage.CENTER_HOME -> onPageChange(LauncherPage.RIGHT_APPS)
                                LauncherPage.RIGHT_APPS -> {}
                            }
                        } else if (deltaX > swipeThreshold) {
                            // 3-Finger Swipe Right -> Left Page (Folders)
                            when (currentPage) {
                                LauncherPage.RIGHT_APPS -> onPageChange(LauncherPage.CENTER_HOME)
                                LauncherPage.CENTER_HOME -> onPageChange(LauncherPage.LEFT_FOLDERS)
                                LauncherPage.LEFT_FOLDERS -> {}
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
            .then(threeFingerModifier)
    ) {
        when (currentPage) {
            LauncherPage.CENTER_HOME -> CenterHomeScreen()
            LauncherPage.RIGHT_APPS -> PlaceholderPage(
                title = "ALL APPS (RIGHT PAGE)",
                subtitle = "Step 3 mein yahan saare apps aur 'WH' auto-launch search aayega.\n\nWapas jaane ke liye Back dabayein ya 3 ungli Right swipe karein."
            )
            LauncherPage.LEFT_FOLDERS -> PlaceholderPage(
                title = "CUSTOM FOLDERS (LEFT PAGE)",
                subtitle = "Step 5 mein yahan aapke Study/Private app folders aur optional lock aayenge.\n\nWapas jaane ke liye Back dabayein ya 3 ungli Left swipe karein."
            )
        }
    }
}

@Composable
fun CenterHomeScreen() {
    val context = LocalContext.current
    var currentTime by remember { mutableStateOf("") }
    var currentDate by remember { mutableStateOf("") }

    var todoList by remember { mutableStateOf(loadTodos(context)) }
    var isAddingTask by remember { mutableStateOf(false) }
    var newTaskText by remember { mutableStateOf("") }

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
            .padding(horizontal = 24.dp, vertical = 24.dp)
    ) {
        Text(
            text = currentTime,
            color = Color.White,
            fontSize = 48.sp,
            fontWeight = FontWeight.Light
        )
        Text(
            text = currentDate,
            color = Color(0xFF9E9E9E),
            fontSize = 15.sp
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Top Minimal To-Do List Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "TO-DO LIST",
                color = Color(0xFFBDBDBD),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(Color(0xFF1A1A1A), RoundedCornerShape(6.dp))
                    .clickable { isAddingTask = !isAddingTask }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add Task",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isAddingTask) "Close" else "Add Task",
                    color = Color.White,
                    fontSize = 12.sp
                )
            }
        }

        if (isAddingTask) {
            Spacer(modifier = Modifier.height(10.dp))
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

        Spacer(modifier = Modifier.height(8.dp))

        if (todoList.isEmpty() && !isAddingTask) {
            Text(
                text = "Koi task nahi hai. '+ Add Task' par tap karein.",
                color = Color(0xFF555555),
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 240.dp)
        ) {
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
                        .padding(vertical = 6.dp),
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

        Spacer(modifier = Modifier.weight(1f))

        Text(
            text = "STEP 2 • 3-FINGER SWIPE & TO-DO READY",
            color = Color(0xFF555555),
            fontSize = 11.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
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
