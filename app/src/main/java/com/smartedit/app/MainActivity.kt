package com.smartedit.app

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.smartedit.app.editor.EditorScreen
import com.smartedit.app.editor.EditorViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: EditorViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* if denied, import button will simply fail to launch the picker again */ }

    private lateinit var videoPickerLauncher: androidx.activity.result.ActivityResultLauncher<Array<String>>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val readPermission = if (Build.VERSION.SDK_INT >= 33)
            Manifest.permission.READ_MEDIA_VIDEO
        else
            Manifest.permission.READ_EXTERNAL_STORAGE
        permissionLauncher.launch(readPermission)

        videoPickerLauncher = registerForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            uri?.let {
                contentResolver.takePersistableUriPermission(
                    it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                viewModel.importVideo(it)
            }
        }

        setContent {
            AppRoot(
                viewModel = viewModel,
                onImportClicked = {
                    videoPickerLauncher.launch(arrayOf("video/*"))
                }
            )
        }
    }
}

@Composable
private fun AppRoot(viewModel: EditorViewModel, onImportClicked: () -> Unit) {
    MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme()) {
        Surface(modifier = Modifier.fillMaxSize()) {
            EditorScreen(viewModel = viewModel, onImportClicked = onImportClicked)
        }
    }
}
