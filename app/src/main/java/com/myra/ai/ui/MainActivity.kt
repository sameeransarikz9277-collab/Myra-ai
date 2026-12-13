package com.myra.ai.ui

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.myra.ai.service.MyraService
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { MyraScreen() } }
    }

    private fun startMyra() {
        startForegroundService(Intent(this, MyraService::class.java))
    }

    private fun stopMyra() {
        stopService(Intent(this, MyraService::class.java))
    }

    @Composable
    fun MyraScreen() {
        var heard by remember { mutableStateOf("") }
        var reply by remember { mutableStateOf("") }
        var on by remember { mutableStateOf(MyraService.running) }

        LaunchedEffect(Unit) {
            while (true) {
                heard = MyraService.lastHeard
                reply = MyraService.lastReply
                on = MyraService.running
                delay(500)
            }
        }

        val launcher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { result ->
            if (result[Manifest.permission.RECORD_AUDIO] == true) startMyra()
        }

        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Spacer(Modifier.height(32.dp))
            Text("Myra AI", style = MaterialTheme.typography.headlineLarge)
            Text(if (on) "मायरा चालू है" else "मायरा बंद है")
            Spacer(Modifier.height(24.dp))

            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    launcher.launch(
                        arrayOf(
                            Manifest.permission.RECORD_AUDIO,
                            Manifest.permission.POST_NOTIFICATIONS,
                            Manifest.permission.READ_CONTACTS,
                            Manifest.permission.CALL_PHONE
                        )
                    )
                }
            ) { Text("मायरा चालू करो") }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = { stopMyra() }
            ) { Text("मायरा बंद करो") }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            ) { Text("Accessibility सेटिंग खोलो") }

            Spacer(Modifier.height(24.dp))
            Text("आपने कहा: $heard")
            Spacer(Modifier.height(8.dp))
            Text("मायरा: $reply")
        }
    }
}
