package com.sargo.messagesync

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                var mode by remember { mutableStateOf("কোনো Mode নির্বাচন করা হয়নি") }

                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("MessageSync", style = MaterialTheme.typography.headlineLarge)
                        Spacer(Modifier.height(12.dp))
                        Text("নিজের ডিভাইসগুলোর মধ্যে নিরাপদ Message Sync")
                        Spacer(Modifier.height(32.dp))

                        Button(
                            onClick = { mode = "Source Mode নির্বাচিত" },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Source Mode")
                        }

                        Spacer(Modifier.height(12.dp))

                        Button(
                            onClick = { mode = "Viewer Mode নির্বাচিত" },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Viewer Mode")
                        }

                        Spacer(Modifier.height(24.dp))
                        Text(mode, style = MaterialTheme.typography.bodyLarge)

                        Spacer(Modifier.height(20.dp))
                        Text(
                            "পরবর্তী ধাপে নিরাপদ Pairing ও অনুমতি ব্যবস্থাপনা যুক্ত হবে।",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
