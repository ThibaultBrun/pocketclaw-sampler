package com.pocketclaw.sampler

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pocketclaw.sampler.ui.PocketClawTheme
import com.pocketclaw.sampler.ui.SamplerScreen
import com.pocketclaw.sampler.ui.SamplerViewModel

class MainActivity : ComponentActivity() {

    private val micPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* no-op */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }

        setContent {
            PocketClawTheme {
                Surface(Modifier.fillMaxSize()) {
                    val vm: SamplerViewModel = viewModel()
                    // remember which pad (or keyboard) the import targets
                    var importTarget by remember { mutableStateOf(-999) }
                    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
                        ActivityResultContracts.GetContent()
                    ) { uri ->
                        if (uri != null && importTarget != -999) vm.importSample(importTarget, uri)
                    }
                    SamplerScreen(vm) { target ->
                        importTarget = target
                        picker.launch("audio/*")
                    }
                }
            }
        }
    }
}
