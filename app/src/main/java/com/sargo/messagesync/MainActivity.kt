package com.sargo.messagesync

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.security.SecureRandom

private fun generatePairingCode(): String {
    return (SecureRandom().nextInt(900000) + 100000).toString()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                PairingApp()
            }
        }
    }
}

@Composable
fun PairingApp() {
    var mode by remember { mutableStateOf("") }
    var sourceCode by remember { mutableStateOf(generatePairingCode()) }
    var viewerCode by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "MessageSync",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(24.dp))

            if (mode.isEmpty()) {
                Text("নিজের ডিভাইসগুলো নিরাপদে যুক্ত করুন")
                Spacer(Modifier.height(30.dp))

                Button(
                    onClick = {
                        mode = "source"
                        status = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Source Mode")
                }

                Spacer(Modifier.height(16.dp))

                Button(
                    onClick = {
                        mode = "viewer"
                        status = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Viewer Mode")
                }
            }

            if (mode == "source") {
                Text("Source Device", fontSize = 23.sp)
                Spacer(Modifier.height(20.dp))

                Text("অস্থায়ী Pairing Code")
                Spacer(Modifier.height(12.dp))

                Card {
                    Text(
                        sourceCode,
                        modifier = Modifier.padding(24.dp),
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.height(20.dp))

                Button(onClick = {
                    sourceCode = generatePairingCode()
                    status = "নতুন ডেমো কোড তৈরি হয়েছে"
                }) {
                    Text("নতুন কোড তৈরি")
                }

                Text(
                    "এই কোডটি আপাতত পরীক্ষামূলক। সার্ভার যুক্ত না হওয়া পর্যন্ত অন্য ফোনের সঙ্গে সংযোগ হবে না।",
                    modifier = Modifier.padding(top = 20.dp)
                )
            }

            if (mode == "viewer") {
                Text("Viewer Device", fontSize = 23.sp)
                Spacer(Modifier.height(20.dp))

                Text("Source ফোনের ৬ সংখ্যার কোড লিখুন")

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = viewerCode,
                    onValueChange = {
                        if (it.length <= 6 && it.all { c -> c.isDigit() }) {
                            viewerCode = it
                            status = ""
                        }
                    },
                    label = { Text("Pairing Code") },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number
                    ),
                    singleLine = true
                )

                Spacer(Modifier.height(16.dp))

                Button(
                    onClick = {
                        status = "কোডের ফরম্যাট ঠিক আছে। প্রকৃত Pairing-এর জন্য সার্ভার সংযোগ এখনো বাকি।"
                    },
                    enabled = viewerCode.length == 6
                ) {
                    Text("কোড পরীক্ষা")
                }
            }

            if (status.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text(status)
            }

            Spacer(Modifier.height(30.dp))

            OutlinedButton(onClick = {
                mode = ""
                viewerCode = ""
                status = ""
            }) {
                Text("Mode পরিবর্তন")
            }
        }
    }
}
