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
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val SERVER = "https://messagesync-pairing.onrender.com"

private fun api(
    method: String,
    path: String,
    body: JSONObject? = null,
    sourceKey: String? = null
): JSONObject {
    val connection = (URL(SERVER + path).openConnection() as HttpURLConnection)
    connection.requestMethod = method
    connection.connectTimeout = 15000
    connection.readTimeout = 15000
    connection.setRequestProperty("Accept", "application/json")
    if (body != null) {
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.outputStream.use {
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }
    }
    if (sourceKey != null) {
        connection.setRequestProperty("X-Source-Key", sourceKey)
    }
    val code = connection.responseCode
    val stream = if (code in 200..299) connection.inputStream
                 else connection.errorStream
    val response = stream.bufferedReader().use { it.readText() }
    connection.disconnect()
    if (code !in 200..299) {
        throw Exception("Server error $code: $response")
    }
    return JSONObject(response)
}

private fun runApi(
    activity: ComponentActivity,
    task: () -> JSONObject,
    done: (JSONObject?, String?) -> Unit
) {
    Thread {
        try {
            val result = task()
            activity.runOnUiThread { done(result, null) }
        } catch (e: Exception) {
            activity.runOnUiThread {
                done(null, e.message ?: "Connection failed")
            }
        }
    }.start()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                PairingApp(this)
            }
        }
    }
}

@Composable
fun PairingApp(activity: ComponentActivity) {
    var mode by remember { mutableStateOf("") }
    var sourceCode by remember { mutableStateOf("") }
    var sourceKey by remember { mutableStateOf("") }
    var viewerCode by remember { mutableStateOf("") }
    var requestId by remember { mutableStateOf("") }
    var pendingId by remember { mutableStateOf("") }
    var pendingDevice by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var connected by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "MessageSync",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(12.dp))
        Text("নিজের দুইটি ডিভাইস নিরাপদে যুক্ত করুন")
        Spacer(Modifier.height(28.dp))

        if (mode.isEmpty()) {
            Button(
                onClick = { mode = "source"; message = "" },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Source Device") }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = { mode = "viewer"; message = "" },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Viewer Device") }
        }

        if (mode == "source") {
            Text("Source Device", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))

            if (sourceCode.isEmpty()) {
                Button(
                    onClick = {
                        message = ""
                        runApi(activity, {
                            api("POST", "/pair/create",
                                JSONObject().put("device_name", "Source Android"))
                        }) { result, error ->
                            if (error != null) message = error
                            else {
                                sourceCode = result!!.getString("code")
                                sourceKey = result.getString("source_key")
                            }
                        }
                    }
                ) { Text("Pairing Code তৈরি করুন") }
            } else {
                Text("আপনার Pairing Code", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    sourceCode,
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold
                )
                Text("এই কোডটি নিজের Viewer ফোনে লিখুন।")
                Spacer(Modifier.height(20.dp))

                Button(
                    onClick = {
                        runApi(activity, {
                            api("GET", "/pair/requests", sourceKey = sourceKey)
                        }) { result, error ->
                            if (error != null) message = error
                            else {
                                val list = result!!.getJSONArray("requests")
                                if (list.length() > 0) {
                                    val item = list.getJSONObject(0)
                                    pendingId = item.getString("request_id")
                                    pendingDevice = item.getString("device")
                                    message = ""
                                } else {
                                    message = "এখনো কোনো Pairing অনুরোধ আসেনি।"
                                }
                            }
                        }
                    }
                ) { Text("Pairing অনুরোধ দেখুন") }

                if (pendingId.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text("অনুরোধকারী ডিভাইস: $pendingDevice")
                    Text("এটি আপনার নিজের ফোন হলে অনুমোদন করুন।")
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            runApi(activity, {
                                api(
                                    "POST", "/pair/approve",
                                    JSONObject().put("request_id", pendingId),
                                    sourceKey
                                )
                            }) { result, error ->
                                if (error != null) message = error
                                else {
                                    connected = true
                                    message = "দুইটি ফোন Pair হয়েছে।"
                                    pendingId = ""
                                }
                            }
                        }
                    ) { Text("অনুমোদন করুন") }
                }
            }
        }

        if (mode == "viewer") {
            Text("Viewer Device", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = viewerCode,
                onValueChange = {
                    if (it.length <= 6 && it.all(Char::isDigit)) {
                        viewerCode = it
                    }
                },
                label = { Text("৬ সংখ্যার Pairing Code") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true
            )

            Spacer(Modifier.height(12.dp))

            Button(
                enabled = viewerCode.length == 6 && requestId.isEmpty(),
                onClick = {
                    runApi(activity, {
                        api(
                            "POST", "/pair/request",
                            JSONObject()
                                .put("code", viewerCode)
                                .put("device_name", "Viewer Android")
                        )
                    }) { result, error ->
                        if (error != null) message = error
                        else {
                            requestId = result!!.getString("request_id")
                            message = "Source ফোনে অনুমোদন দিন।"
                        }
                    }
                }
            ) { Text("কানেক্টের অনুরোধ পাঠান") }

            if (requestId.isNotEmpty() && !connected) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        runApi(activity, {
                            api("GET", "/pair/result/$requestId")
                        }) { result, error ->
                            if (error != null) message = error
                            else if (result!!.getBoolean("approved")) {
                                connected = true
                                message = "দুইটি ফোন Pair হয়েছে।"
                            } else {
                                message = "Source ফোনের অনুমোদনের অপেক্ষায়।"
                            }
                        }
                    }
                ) { Text("অনুমোদন যাচাই করুন") }
            }
        }

        if (connected) {
            Spacer(Modifier.height(20.dp))
            Text(
                "ফোন দুটি সফলভাবে যুক্ত হয়েছে।",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }

        if (message.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text(message)
        }

        if (mode.isNotEmpty()) {
            Spacer(Modifier.height(28.dp))
            OutlinedButton(onClick = {
                mode = ""
                sourceCode = ""
                sourceKey = ""
                viewerCode = ""
                requestId = ""
                pendingId = ""
                pendingDevice = ""
                message = ""
                connected = false
            }) { Text("ফিরে যান") }
        }
    }
}
