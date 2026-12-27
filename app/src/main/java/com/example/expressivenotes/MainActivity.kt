package com.example.expressivenotes

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

// --- DATA MODELS ---
data class ChecklistItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isDone: Boolean = false
)

data class NoteItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val body: String = "",
    val isHidden: Boolean = false
    val folder: String = "Personal",
    val isPinned: Boolean = false,
    val isChecklist: Boolean = false,
    val checklist: List<ChecklistItem> = emptyList(),
    val colorIndex: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

// --- LOCAL JSON STORAGE ---
object NoteStorage {
    private const val FILE_NAME = "mi_expressive_notes.json"
    private val gson = Gson()

    fun load(context: Context): List<NoteItem> {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return sampleNotes()
        return try {
            val type = object : TypeToken<List<NoteItem>>() {}.type
            gson.fromJson(file.readText(), type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(context: Context, notes: List<NoteItem>) {
        val file = File(context.filesDir, FILE_NAME)
        file.writeText(gson.toJson(notes))
    }
        private const val PREFS = "tal_patra_prefs"
    private const val KEY_PIN = "hidden_pin"
    private const val KEY_PATTERN = "hidden_pattern"
    private const val KEY_LOCK_MODE = "lock_mode" // "PIN" or "PATTERN"

    fun getPin(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PIN, null)

    fun setPin(context: Context, pin: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_PIN, pin)
            .putString(KEY_LOCK_MODE, "PIN")
            .apply()
    }

    fun getPattern(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PATTERN, null)

    fun setPattern(context: Context, pattern: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_PATTERN, pattern)
            .putString(KEY_LOCK_MODE, "PATTERN")
            .apply()
    }

    fun getLockMode(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LOCK_MODE, "PIN") ?: "PIN"


    private fun sampleNotes() = listOf(
        NoteItem(
            title = "Syllabus Checklist",
            folder = "Study",
            isPinned = true,
            isChecklist = true,
            colorIndex = 1,
            checklist = listOf(
                ChecklistItem(text = "Chemical Bonding & VSEPR", isDone = true),
                ChecklistItem(text = "Electromagnetic Induction PYQs", isDone = false),
                ChecklistItem(text = "Binomial Theorem Expansion", isDone = false)
            )
        ),
        NoteItem(
            title = "Homescreen Setup",
            body = "Emerald & gold Material You palette, Arcticons icons, and clean widget spacing.",
            folder = "Personal",
            colorIndex = 2
        )
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ExpressiveMiNotesTheme {
                MiNotesApp()
            }
        }
    }
}

@Composable
fun ExpressiveMiNotesTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MiNotesApp() {
    val context = LocalContext.current
    var notes by remember { mutableStateOf(NoteStorage.load(context)) }
    var activeNote by remember { mutableStateOf<NoteItem?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf("All") }
        var showHiddenVault by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }


    val folders = listOf("All", "Pinned", "Personal", "Study", "Ideas")

    fun updateNotes(updated: List<NoteItem>) {
        notes = updated
        NoteStorage.save(context, updated)
    
    }

    AnimatedContent(
        targetState = activeNote,
        transitionSpec = {
            fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) togetherWith
                fadeOut(spring(stiffness = Spring.StiffnessMediumLow))
        },
        label = "ScreenTransition"
    ) { editingNote ->
        if (editingNote != null) {
            NoteEditorScreen(
                note = editingNote,
                folders = folders.filter { it != "All" && it != "Pinned" },
                onSave = { saved ->
                    val isBlank = saved.title.isBlank() && saved.body.isBlank() && saved.checklist.isEmpty()
                    val nextList = if (isBlank) {
                        notes.filterNot { it.id == saved.id }
                    } else {
                        val exists = notes.any { it.id == saved.id }
                        if (exists) notes.map { if (it.id == saved.id) saved else it }
                        else listOf(saved) + notes
                    }
                    updateNotes(nextList)
                    activeNote = null
                },
                onDelete = { toDelete ->
                    updateNotes(notes.filterNot { it.id == toDelete.id })
                    activeNote = null
                }
            )
        } else {                       val filteredNotes = remember(notes, searchQuery, selectedFolder, showHiddenVault) {
                notes
                    .filter { note ->
                        if (showHiddenVault) note.isHidden else !note.isHidden
                    }
                    .filter { note ->
                        val matchesFolder = when (selectedFolder) {
                            "All" -> true
                            "Pinned" -> note.isPinned
                            else -> note.folder.equals(selectedFolder, ignoreCase = true)
                        }
                        val matchesQuery = searchQuery.isBlank() ||
                            note.title.contains(searchQuery, ignoreCase = true) ||
                            note.body.contains(searchQuery, ignoreCase = true) ||
                            note.checklist.any { it.text.contains(searchQuery, ignoreCase = true) }
                        matchesFolder && matchesQuery
                    }
                    .sortedWith(compareByDescending<NoteItem> { it.isPinned }.thenByDescending { it.updatedAt })
            }
 

            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                floatingActionButton = {
                    // M3 Expressive Large FAB with asymmetric pill-squircle corner
                    LargeFloatingActionButton(
                        onClick = { activeNote = NoteItem() },
                        shape = RoundedCornerShape(28.dp),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "New Note",
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp)
                ) {
                    Spacer(Modifier.height(12.dp))

                    // Expressive Bold Display Header (Mi Notes style)
                    Text(
                        text = "Notes",
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(Modifier.height(12.dp))

                    // Pill Search Bar
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search notes & tasks...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedBorderColor = Color.Transparent,
                            focusedBorderColor = MaterialTheme.colorScheme.primary
                        )
                    )

                    Spacer(Modifier.height(12.dp))

                    // Mi Notes Folder Pills (M3 Expressive FilterChips)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(folders) { folder ->
                            val selected = selectedFolder == folder
                            FilterChip(
                                selected = selected,
                                onClick = { selectedFolder = folder },
                                label = {
                                    Text(
                                        text = folder,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                shape = if (selected) RoundedCornerShape(16.dp) else CircleShape
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // 2-Column Staggered Grid (Core Mi Notes layout)
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(2),
                        verticalItemSpacing = 12.dp,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 96.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredNotes, key = { it.id }) { note ->
                            ExpressiveNoteCard(
                                note = note,
                                modifier = Modifier.animateItem(),
                                onClick = { activeNote = note },
                                onTogglePin = {
                                    updateNotes(notes.map {
                                        if (it.id == note.id) it.copy(isPinned = !it.isPinned) else it
                                    })
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExpressiveNoteCard(
    note: NoteItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onTogglePin: () -> Unit
) {
    val containerColor = when (note.colorIndex % 4) {
        1 -> MaterialTheme.colorScheme.secondaryContainer
        2 -> MaterialTheme.colorScheme.tertiaryContainer
        3 -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = when (note.colorIndex % 4) {
        1 -> MaterialTheme.colorScheme.onSecondaryContainer
        2 -> MaterialTheme.colorScheme.onTertiaryContainer
        3 -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    // Asymmetric Expressive Card Shape
    val cardShape = if (note.isPinned) {
        RoundedCornerShape(topStart = 28.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 28.dp)
    } else {
        RoundedCornerShape(24.dp)
    }

    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = cardShape,
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onTogglePin
            )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (note.title.isNotBlank()) {
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (note.isPinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (note.title.isNotBlank()) Spacer(Modifier.height(8.dp))

            if (note.isChecklist && note.checklist.isNotEmpty()) {
                note.checklist.take(4).forEach { task ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = if (task.isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = task.text,
                            style = MaterialTheme.typography.bodySmall.copy(
                                textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else if (note.body.isNotBlank()) {
                Text(
                    text = note.body,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(12.dp))

            // Folder badge + Timestamp
            val dateText = remember(note.updatedAt) {
                SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(note.updatedAt))
            }
            Text(
                text = "${note.folder} • $dateText",
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.7f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    note: NoteItem,
    folders: List<String>,
    onSave: (NoteItem) -> Unit,
    onDelete: (NoteItem) -> Unit
) {
    var title by remember { mutableStateOf(note.title) }
    var body by remember { mutableStateOf(note.body) }
    var folder by remember { mutableStateOf(note.folder) }
    var isPinned by remember { mutableStateOf(note.isPinned) }
    var isChecklist by remember { mutableStateOf(note.isChecklist) }
    var checklist by remember { mutableStateOf(note.checklist) }
    var newTaskText by remember { mutableStateOf("") }
    var colorIndex by remember { mutableIntStateOf(note.colorIndex) }

    fun saveAndExit() {
        onSave(
            note.copy(
                title = title.trim(),
                body = body.trim(),
                folder = folder,
                isPinned = isPinned,
                isChecklist = isChecklist,
                checklist = checklist,
                colorIndex = colorIndex,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    BackHandler { saveAndExit() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = { saveAndExit() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Save & Back")
                    }
                },
                actions = {
                    // Cycle Expressive Dynamic Container Tint
                    IconButton(onClick = { colorIndex = (colorIndex + 1) % 4 }) {
                        Icon(Icons.Rounded.Palette, contentDescription = "Card Color")
                    }
                    // Toggle Mi-style Checklist Mode
                    IconButton(onClick = { isChecklist = !isChecklist }) {
                        Icon(
                            imageVector = if (isChecklist) Icons.Rounded.Notes else Icons.Rounded.Checklist,
                            contentDescription = "Toggle Checklist"
                        )
                    }
                    // Pin Note
                    IconButton(onClick = { isPinned = !isPinned }) {
                        Icon(
                            imageVector = if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                            contentDescription = "Pin"
                        )
                    }
                    // Delete Note
                    IconButton(onClick = { onDelete(note) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Folder Selector Chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(folders) { item ->
                    FilterChip(
                        selected = folder == item,
                        onClick = { folder = item },
                        label = { Text(item) },
                        shape = CircleShape
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Title Input
            TextField(
                value = title,
                onValueChange = { title = it },
                placeholder = {
                    Text(
                        "Title",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                    )
                },
                textStyle = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (isChecklist) {
                checklist.forEach { task ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = task.isDone,
                            onCheckedChange = { checked ->
                                checklist = checklist.map {
                                    if (it.id == task.id) it.copy(isDone = checked) else it
                                }
                            }
                        )
                        Text(
                            text = task.text,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None
                            )
                        )
                        IconButton(onClick = {
                            checklist = checklist.filterNot { it.id == task.id }
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove task")
                        }
                    }
                }

                // Add New Checklist Task Row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = newTaskText,
                        onValueChange = { newTaskText = it },
                        placeholder = { Text("Add checklist item...") },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledIconButton(
                        onClick = {
                            if (newTaskText.isNotBlank()) {
                                checklist = checklist + ChecklistItem(text = newTaskText.trim())
                                newTaskText = ""
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add")
                    }
                }
            } else {
                // Standard Rich Body Input
                TextField(
                    value = body,
                    onValueChange = { body = it },
                    placeholder = { Text("Start typing...") },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 320.dp)
                )
            }
        }
    }
}

@Composable
fun PatternLockGrid(
    modifier: Modifier = Modifier,
    dotColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
    selectedColor: Color = MaterialTheme.colorScheme.primary,
    errorColor: Color = MaterialTheme.colorScheme.error,
    isError: Boolean = false,
    onPatternComplete: (String) -> Unit
) {
    var selectedDots by remember { mutableStateOf(listOf<Int>()) }
    var currentPointer by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }

    val activeColor = if (isError) errorColor else selectedColor

    androidx.compose.foundation.Canvas(
        modifier = modifier
            .size(240.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        selectedDots = emptyList()
                        currentPointer = offset
                        findHitDot(offset, size.width.toFloat(), size.height.toFloat())?.let {
                            selectedDots = listOf(it)
                        }
                    },
                    onDrag = { change, _ ->
                        currentPointer = change.position
                        findHitDot(change.position, size.width.toFloat(), size.height.toFloat())?.let { idx ->
                            if (idx !in selectedDots) selectedDots = selectedDots + idx
                        }
                    },
                    onDragEnd = {
                        currentPointer = null
                        if (selectedDots.size >= 4) {
                            onPatternComplete(selectedDots.joinToString("-"))
                        }
                        selectedDots = emptyList()
                    },
                    onDragCancel = {
                        currentPointer = null
                        selectedDots = emptyList()
                    }
                )
            }
    ) {
        val stepX = size.width / 3f
        val stepY = size.height / 3f
        val centers = List(9) { i ->
            val col = i % 3
            val row = i / 3
            androidx.compose.ui.geometry.Offset(col * stepX + stepX / 2f, row * stepY + stepY / 2f)
        }

        // Draw connecting lines
        for (i in 0 until selectedDots.size - 1) {
            drawLine(
                color = activeColor,
                start = centers[selectedDots[i]],
                end = centers[selectedDots[i + 1]],
                strokeWidth = 10f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        }
        // Draw trailing line to finger
        if (selectedDots.isNotEmpty() && currentPointer != null) {
            drawLine(
                color = activeColor.copy(alpha = 0.6f),
                start = centers[selectedDots.last()],
                end = currentPointer!!,
                strokeWidth = 8f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        }

        // Draw 9 dots
        centers.forEachIndexed { index, center ->
            val selected = index in selectedDots
            if (selected) {
                drawCircle(color = activeColor.copy(alpha = 0.2f), radius = 30f, center = center)
            }
            drawCircle(
                color = if (selected) activeColor else dotColor,
                radius = if (selected) 14f else 11f,
                center = center
            )
        }
    }
}

private fun findHitDot(
    pos: androidx.compose.ui.geometry.Offset,
    width: Float,
    height: Float
): Int? {
    val stepX = width / 3f
    val stepY = height / 3f
    for (i in 0 until 9) {
        val col = i % 3
        val row = i / 3
        val cx = col * stepX + stepX / 2f
        val cy = row * stepY + stepY / 2f
        val dx = pos.x - cx
        val dy = pos.y - cy
        if (dx * dx + dy * dy <= 42f * 42f) return i
    }
    return null
}

                
