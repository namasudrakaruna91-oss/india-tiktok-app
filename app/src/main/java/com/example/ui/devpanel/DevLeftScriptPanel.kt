package com.example.ui.devpanel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.screens.NoirInputField
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.CrimsonSoft
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.NoirBackground
import com.example.ui.theme.NoirBorder
import com.example.ui.theme.NoirSurfaceElevated
import com.example.ui.theme.NoirTextMuted
import com.example.ui.theme.NoirTextPrimary
import com.example.ui.theme.NoirTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber

private fun taskStatusColor(status: DevTaskStatus): Color = when (status) {
    DevTaskStatus.DONE -> SuccessGreen
    DevTaskStatus.INCOMPLETE -> WarningAmber
    DevTaskStatus.NOT_BUILT -> CrimsonPrimary
}

@Composable
fun DevLeftScriptPanel(
    tasks: List<DevTaskEntry>,
    draftScript: String,
    progress: DevTaskProgress,
    selectedFixScript: String,
    onDraftChange: (String) -> Unit,
    onAddTask: (title: String, instruction: String, category: DevTaskCategory, status: DevTaskStatus) -> Unit,
    onUpdateTaskStatus: (id: String, newStatus: DevTaskStatus) -> Unit,
    onDeleteTask: (id: String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    var newTitle by remember { mutableStateOf("") }
    var newCategory by remember { mutableStateOf(DevTaskCategory.BUILD) }
    var listFilter by remember { mutableStateOf("ALL") }

    val doneTasks = tasks.filter { it.status == DevTaskStatus.DONE }
    val incompleteTasks = tasks.filter { it.status == DevTaskStatus.INCOMPLETE }
    val notBuiltTasks = tasks.filter { it.status == DevTaskStatus.NOT_BUILT }

    fun buildFullScript(): String = buildString {
        appendLine("INDIA TIKTOK — NEXT TASK & FIX SCRIPT")
        appendLine("NEXT TASK: ${progress.nextTaskTitle}")
        appendLine("FIX / INSTRUCTION: ${progress.nextTaskInstruction}")
        if (draftScript.isNotBlank()) {
            appendLine()
            appendLine("OWNER INSTRUCTION:")
            appendLine(draftScript.trim())
        }
        if (selectedFixScript.isNotBlank()) {
            appendLine()
            appendLine("SYSTEM FIX SCRIPT:")
            appendLine(selectedFixScript)
        }
    }

    LazyColumn(
        modifier = modifier
            .background(NoirBackground)
            .testTag("dev_left_script_panel"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Section Header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "SCRIPT & TASK PANEL",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = NoirTextPrimary,
                )
                Text(
                    "Copy Script · Paste Instruction · Build / Fix Tasks (Saved locally)",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirTextSecondary,
                )
            }
        }

        // Next Task & Fix Instructions Card
        item {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, InfoBlue),
                modifier = Modifier.fillMaxWidth().testTag("next_task_card"),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "NEXT TASK & FIX INSTRUCTIONS",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = InfoBlue,
                    )
                    Text(progress.nextTaskTitle, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                    Text(progress.nextTaskInstruction, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val text = buildFullScript()
                                clipboard.setText(AnnotatedString(text))
                                onNotify("Script copied to clipboard.")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("copy_script_button"),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Script", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy Script", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text.orEmpty()
                                if (pasted.isNotBlank()) {
                                    onDraftChange(pasted)
                                    onNotify("Instruction pasted from clipboard.")
                                } else {
                                    onNotify("Clipboard is empty.")
                                }
                            },
                            border = BorderStroke(1.dp, NoirBorder),
                            modifier = Modifier.height(48.dp).testTag("paste_instruction_button"),
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = "Paste Instruction", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste", maxLines = 1)
                        }
                    }
                }
            }
        }

        // Paste Instruction & New Task Input Box
        item {
            Surface(
                color = NoirSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, NoirBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("NEW TASK / INSTRUCTION", style = MaterialTheme.typography.labelLarge, color = NoirTextPrimary)

                    // Category selector: Build vs Fix vs Task
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            DevTaskCategory.BUILD to "Build New",
                            DevTaskCategory.FIX to "Fix Issue",
                            DevTaskCategory.GENERAL to "Task",
                        ).forEach { (cat, label) ->
                            val sel = newCategory == cat
                            Surface(
                                onClick = { newCategory = cat },
                                color = if (sel) CrimsonPrimary else NoirBackground,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (sel) CrimsonPrimary else NoirBorder),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("task_cat_${cat.name}"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(label, style = MaterialTheme.typography.labelMedium, color = NoirTextPrimary, maxLines = 1)
                                }
                            }
                        }
                    }

                    NoirInputField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        labelText = "Task Title (short name)",
                        placeholderText = "e.g., Fix Video Upload",
                        singleLine = true,
                        textSizeSp = 18,
                        modifier = Modifier.fillMaxWidth().testTag("new_task_title_input"),
                    )

                    NoirInputField(
                        value = draftScript,
                        onValueChange = onDraftChange,
                        labelText = "Paste Instruction (Build / Fix details)",
                        placeholderText = "Type or paste what to build or fix…",
                        singleLine = false,
                        textSizeSp = 18,
                        modifier = Modifier.fillMaxWidth().testTag("paste_instruction_input"),
                    )

                    Button(
                        onClick = {
                            val title = newTitle.trim().ifBlank {
                                draftScript.trim().lineSequence().firstOrNull().orEmpty().take(48)
                            }
                            val body = draftScript.trim()
                            if (title.isBlank() && body.isBlank()) {
                                onNotify("Write a task title or paste an instruction first.")
                            } else {
                                val targetStatus = if (newCategory == DevTaskCategory.FIX) {
                                    DevTaskStatus.INCOMPLETE
                                } else {
                                    DevTaskStatus.NOT_BUILT
                                }
                                onAddTask(
                                    title.ifBlank { "Owner Task" },
                                    body.ifBlank { title },
                                    newCategory,
                                    targetStatus,
                                )
                                newTitle = ""
                                onDraftChange("")
                                onNotify("Task saved to Task List.")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_task_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add Task", tint = NoirBackground, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Task to List", color = NoirBackground, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Feature List Filter Pills
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "ALL" to "All (${tasks.size})",
                    "DONE" to "Done (${doneTasks.size})",
                    "INCOMPLETE" to "Incomplete (${incompleteTasks.size})",
                    "NOT_BUILT" to "Not Built (${notBuiltTasks.size})",
                ).forEach { (key, label) ->
                    val sel = listFilter == key
                    Surface(
                        onClick = { listFilter = key },
                        color = if (sel) CrimsonSoft else NoirSurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (sel) CrimsonPrimary else NoirBorder),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (sel) CrimsonPrimary else NoirTextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }

        // Built / Completed List
        if (listFilter == "ALL" || listFilter == "DONE") {
            item {
                BucketHeader("Built / Completed (${doneTasks.size})", SuccessGreen)
            }
            if (doneTasks.isEmpty()) {
                item { EmptyBucketNote("No completed tasks yet.") }
            } else {
                items(doneTasks, key = { it.id }) { task ->
                    TaskCard(
                        task = task,
                        onCopy = {
                            clipboard.setText(AnnotatedString("${task.title}\n${task.instruction}"))
                            onNotify("Task instruction copied.")
                        },
                        onCycleStatus = { onUpdateTaskStatus(task.id, DevTaskStatus.INCOMPLETE) },
                        onDelete = { onDeleteTask(task.id) },
                    )
                }
            }
        }

        // Incomplete List
        if (listFilter == "ALL" || listFilter == "INCOMPLETE") {
            item {
                BucketHeader("Incomplete / Partial (${incompleteTasks.size})", WarningAmber)
            }
            if (incompleteTasks.isEmpty()) {
                item { EmptyBucketNote("No incomplete tasks.") }
            } else {
                items(incompleteTasks, key = { it.id }) { task ->
                    TaskCard(
                        task = task,
                        onCopy = {
                            clipboard.setText(AnnotatedString("${task.title}\n${task.instruction}\nFIX: ${task.fixNote}"))
                            onNotify("Fix instruction copied.")
                        },
                        onCycleStatus = { onUpdateTaskStatus(task.id, DevTaskStatus.DONE) },
                        onDelete = { onDeleteTask(task.id) },
                    )
                }
            }
        }

        // Not Built Yet List
        if (listFilter == "ALL" || listFilter == "NOT_BUILT") {
            item {
                BucketHeader("Not Built Yet (${notBuiltTasks.size})", CrimsonPrimary)
            }
            if (notBuiltTasks.isEmpty()) {
                item { EmptyBucketNote("No pending features.") }
            } else {
                items(notBuiltTasks, key = { it.id }) { task ->
                    TaskCard(
                        task = task,
                        onCopy = {
                            clipboard.setText(AnnotatedString("BUILD: ${task.title}\n${task.instruction}"))
                            onNotify("Build instruction copied.")
                        },
                        onCycleStatus = { onUpdateTaskStatus(task.id, DevTaskStatus.INCOMPLETE) },
                        onDelete = { onDeleteTask(task.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BucketHeader(title: String, color: Color) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = color,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun EmptyBucketNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = NoirTextMuted)
}

@Composable
private fun TaskCard(
    task: DevTaskEntry,
    onCopy: () -> Unit,
    onCycleStatus: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = taskStatusColor(task.status)
    val nextLabel = when (task.status) {
        DevTaskStatus.DONE -> "Mark Incomplete"
        DevTaskStatus.INCOMPLETE -> "Mark Done"
        DevTaskStatus.NOT_BUILT -> "Start"
    }
    Surface(
        color = NoirSurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, c.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth().testTag("dev_task_${task.id}"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(color = c.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = task.category.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = c,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Text(task.title, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                }
                if (task.isCustom) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete task", tint = NoirTextMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (task.instruction.isNotBlank()) {
                Text(task.instruction, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
            }
            if (task.fixNote.isNotBlank()) {
                Text("Note: ${task.fixNote}", style = MaterialTheme.typography.labelSmall, color = InfoBlue)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onCycleStatus,
                    border = BorderStroke(1.dp, c),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(nextLabel, color = c, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onCopy,
                    border = BorderStroke(1.dp, NoirBorder),
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy instruction", modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy", maxLines = 1)
                }
            }
        }
    }
}
