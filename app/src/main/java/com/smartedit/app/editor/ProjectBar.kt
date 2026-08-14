package com.smartedit.app.editor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectBar(
    projectName: String,
    availableProjects: List<String>,
    onSave: (String) -> Unit,
    onLoad: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var name by remember(projectName) { mutableStateOf(projectName) }

    Column(modifier = modifier.padding(horizontal = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Project name") },
                modifier = Modifier.weight(1f)
            )
            Button(onClick = { if (name.isNotBlank()) onSave(name) }) { Text("Save") }
            Button(onClick = { if (name.isNotBlank()) onLoad(name) }) { Text("Load") }
        }
        if (availableProjects.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                items(availableProjects) { saved ->
                    AssistChip(
                        onClick = { name = saved; onLoad(saved) },
                        label = { Text(saved) }
                    )
                }
            }
        }
    }
}
