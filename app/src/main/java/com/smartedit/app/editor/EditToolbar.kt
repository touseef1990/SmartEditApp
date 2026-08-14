package com.smartedit.app.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun EditToolbar(
    hasSelection: Boolean,
    onSplit: () -> Unit,
    onDeleteSelected: () -> Unit,
    onExtractAudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        Button(onClick = onSplit) { Text("Split") }
        Button(onClick = onDeleteSelected, enabled = hasSelection) { Text("Delete") }
        Button(onClick = onExtractAudio) { Text("Extract Audio") }
    }
}
