package com.sargo.messagesync

import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private const val SERVER = "https://messagesync-pairing.onrender.com"

private val Bg = Color(0xFF070B10)
private val Panel = Color(0xFF101923)
private val Panel2 = Color(0xFF142330)
private val Green = Color(0xFF00E5A0)
private val Cyan = Color(0xFF00C8FF)
private val White = Color(0xFFEAF5FF)
private val Muted = Color(0xFF8BA2B5)
private val Red = Color(0xFFFF647C)

private fun api(
    method: String,
    path: String,
    body: JSONObject? = null,
    sourceKey: String? = null
): JSONObject {
    val connection =
        URL(SERVER + path).openConnection() as HttpURLConnection

    connection.requestMethod = method
    connection.connectTimeout = 15000
    connection.readTimeout = 15000
    connection.setRequestProperty("Accept", "application/json")

    if (sourceKey != null) {
        connection.setRequestProperty("X-Source-Key", sourceKey)
    }

    if (body != null) {
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.outputStream.use {
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }
    }

    val code = connection.responseCode
    val stream = if (code in 200..299)
        connection.inputStream else connection.errorStream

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

        if (ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_SMS
            ) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(Manifest.permission.READ_SMS), 7001
            )
        }


        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Green,
                    secondary = Cyan,
                    background = Bg,
                    surface = Panel,
                    onPrimary = Bg,
                    onBackground = White,
                    onSurface = White
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Bg
                ) {
                    PairingApp(this)
                }
            }
        }
    }
}

@Composable
private fun ConsoleButton(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Green,
            contentColor = Bg,
            disabledContainerColor = Color(0xFF26343D),
            disabledContentColor = Muted
        )
    ) {
        Text(label, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

@Composable
private fun ConsolePanel(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF24404C), RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                title.uppercase(),
                color = Cyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            content()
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

    var pairToken by remember { mutableStateOf("") }

    // Source: automatically check incoming pairing requests.
    LaunchedEffect(mode, sourceCode, sourceKey, pendingId, connected) {
        if (mode == "source" && sourceCode.isNotEmpty() &&
            sourceKey.isNotEmpty() && pendingId.isEmpty() && !connected) {
            while (true) {
                try {
                    val result = withContext(Dispatchers.IO) {
                        api("GET", "/pair/requests", sourceKey = sourceKey)
                    }
                    val list = result.getJSONArray("requests")
                    if (list.length() > 0) {
                        val item = list.getJSONObject(0)
                        pendingId = item.getString("request_id")
                        pendingDevice = item.getString("device")
                        message = "নতুন Pairing Request এসেছে।"
                        break
                    }
                } catch (e: Exception) {
                    message = "Server: ${e.message}"
                }
                delay(2500)
            }
        }
    }

    // Viewer: automatically check approval and save the pair token.
    LaunchedEffect(mode, requestId, connected) {
        if (mode == "viewer" && requestId.isNotEmpty() && !connected) {
            while (true) {
                try {
                    val result = withContext(Dispatchers.IO) {
                        api("GET", "/pair/result/$requestId")
                    }
                    if (result.optBoolean("approved", false)) {
                        pairToken = result.optString("pair_token")
                        connected = pairToken.isNotEmpty()
                        message = if (connected)
                            "Pairing সফল হয়েছে।"
                        else
                            "Pair Token পাওয়া যায়নি।"
                        break
                    }
                    message = "Source ফোনের অনুমোদনের অপেক্ষায়..."
                } catch (e: Exception) {
                    message = "Server: ${e.message}"
                }
                delay(2500)
            }
        }
    }


    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // HEADER
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "MESSAGE//SYNC",
                color = Green,
                fontSize = 27.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 3.sp
            )
            Spacer(Modifier.height(5.dp))
            Text(
                "SECURE DEVICE CONNECTION CONSOLE",
                color = Muted,
                fontSize = 10.sp,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(15.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Panel2, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("PAIRING MODULE", color = Cyan, fontSize = 11.sp)
                Text(
                    if (connected) "● CONNECTED" else "● STANDBY",
                    color = if (connected) Green else Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (mode.isEmpty()) {
            ConsolePanel("Select device mode") {
                Text(
                    "নিজের অনুমোদিত দুটি ডিভাইস সংযুক্ত করুন।",
                    color = White
                )
                ConsoleButton("SOURCE DEVICE  >") {
                    mode = "source"
                    message = ""
                }
                OutlinedButton(
                    onClick = {
                        mode = "viewer"
                        message = ""
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Cyan
                    )
                ) {
                    Text("VIEWER DEVICE  >", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (mode == "source") {
            ConsolePanel("Source device / Control") {
                Text("এই ফোন থেকে Pairing অনুমোদন নিয়ন্ত্রণ করুন।", color = Muted)

                if (sourceCode.isEmpty()) {
                    ConsoleButton("GENERATE PAIRING CODE") {
                        message = ""
                        runApi(activity, {
                            api(
                                "POST",
                                "/pair/create",
                                JSONObject().put("device_name", "Source Android")
                            )
                        }) { result, error ->
                            if (error != null) message = error
                            else {
                                sourceCode = result!!.getString("code")
                                sourceKey = result.getString("source_key")
                            }
                        }
                    }
                } else {
                    Text("YOUR PAIRING CODE", color = Muted, fontSize = 11.sp)
                    Text(
                        sourceCode,
                        color = Green,
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 8.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    Text(
                        "এই কোডটি নিজের Viewer ফোনে লিখুন।",
                        color = White
                    )
                    ConsoleButton("CHECK PAIRING REQUEST") {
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

                    if (pendingId.isNotEmpty()) {
                        HorizontalDivider(color = Color(0xFF29404B))
                        Text("DEVICE REQUEST", color = Cyan)
                        Text("ডিভাইস: $pendingDevice", color = White)
                        Text(
                            "ডিভাইসটি আপনার নিজের হলে অনুমোদন করুন।",
                            color = Muted
                        )
                        ConsoleButton("APPROVE THIS DEVICE") {
                            runApi(activity, {
                                api(
                                    "POST",
                                    "/pair/approve",
                                    JSONObject().put("request_id", pendingId),
                                    sourceKey
                                )
                            }) { result, error ->
                                if (error != null) message = error
                                else {
                                    pairToken = result!!.optString("pair_token")
                                    connected = pairToken.isNotEmpty()
                                    message = if (connected)
                                        "দুইটি ফোন Pair হয়েছে।"
                                    else
                                        "Pair Token পাওয়া যায়নি।"
                                    pendingId = ""
                                }
                            }
                        }
                    }
                }
            }
        }

        if (mode == "viewer") {
            ConsolePanel("Viewer device / Connect") {
                Text(
                    "Source ফোন থেকে পাওয়া ৬ সংখ্যার কোড লিখুন।",
                    color = Muted
                )
                OutlinedTextField(
                    value = viewerCode,
                    onValueChange = {
                        if (it.length <= 6 && it.all(Char::isDigit)) {
                            viewerCode = it
                        }
                    },
                    label = { Text("6-DIGIT PAIRING CODE") },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Cyan,
                        unfocusedBorderColor = Muted,
                        focusedLabelColor = Cyan,
                        cursorColor = Green
                    )
                )

                ConsoleButton(
                    "SEND CONNECTION REQUEST",
                    enabled = viewerCode.length == 6 && requestId.isEmpty()
                ) {
                    runApi(activity, {
                        api(
                            "POST",
                            "/pair/request",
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

                if (requestId.isNotEmpty() && !connected) {
                    ConsoleButton("CHECK APPROVAL STATUS") {
                        runApi(activity, {
                            api("GET", "/pair/result/$requestId")
                        }) { result, error ->
                            if (error != null) message = error
                            else if (result!!.getBoolean("approved")) {
                                pairToken = result!!.optString("pair_token")
                                connected = pairToken.isNotEmpty()
                                message = if (connected)
                                    "দুইটি ফোন Pair হয়েছে।"
                                else
                                    "Pair Token পাওয়া যায়নি।"
                            } else {
                                message = "Source ফোনের অনুমোদনের অপেক্ষায়।"
                            }
                        }
                    }
                }
            }
        }

        if (connected) {
            ConsolePanel("Connection status") {
                Text("● DEVICE PAIRING SUCCESSFUL", color = Green,
                    fontWeight = FontWeight.Bold)
                Text(
                    "দুইটি ডিভাইস Pair হয়েছে।",
                    color = White
                )
            }
        }

        if (message.isNotEmpty()) {
            ConsolePanel("System message") {
                Text(
                    message,
                    color = if (message.contains("error", true)) Red else White
                )
            }
        }

        if (mode.isNotEmpty()) {
            OutlinedButton(
                onClick = {
                    mode = ""
                    sourceCode = ""
                    sourceKey = ""
                    viewerCode = ""
                    requestId = ""
                    pendingId = ""
                    pendingDevice = ""
                    message = ""
                    connected = false
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Red)
            ) {
                Text("← BACK TO MAIN CONSOLE")
            }
        }

        Text(
            "MESSAGE//SYNC  •  DEVICE OWNER CONTROL",
            color = Muted,
            fontSize = 9.sp,
            letterSpacing = 1.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}
