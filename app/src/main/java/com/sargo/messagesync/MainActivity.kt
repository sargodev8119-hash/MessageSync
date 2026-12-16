package com.sargo.messagesync

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

data class SmsItem(val address: String, val body: String, val date: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PermissionTestScreen() }
    }

    @Composable
    private fun PermissionTestScreen() {
        var granted by remember {
            mutableStateOf(
                checkSelfPermission(Manifest.permission.READ_SMS) ==
                    PackageManager.PERMISSION_GRANTED
            )
        }
        var messages by remember { mutableStateOf<List<SmsItem>>(emptyList()) }
        var status by remember { mutableStateOf("SMS permission এখনো পরীক্ষা করা হয়নি।") }

        val launcher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { allowed ->
            granted = allowed
            if (allowed) {
                status = "Permission granted. Inbox পরীক্ষা করা হচ্ছে..."
                messages = readRecentSms()
                status = "Permission granted. ${messages.size} টি SMS পাওয়া গেছে।"
            } else {
                status = "Permission denied. SMS পড়া যাবে না।"
                messages = emptyList()
            }
        }

        MaterialTheme {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                ) {
                    Text("MESSAGESYNC", style = MaterialTheme.typography.headlineMedium)
                    Text("SMS Permission Test", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(16.dp))

                    Text(
                        if (granted) "Permission: GRANTED" else "Permission: NOT GRANTED",
                        color = if (granted) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(12.dp))

                    Button(onClick = {
                        if (checkSelfPermission(Manifest.permission.READ_SMS) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            granted = true
                            messages = readRecentSms()
                            status = "Inbox থেকে ${messages.size} টি SMS পাওয়া গেছে।"
                        } else {
                            launcher.launch(Manifest.permission.READ_SMS)
                        }
                    }) {
                        Text(if (granted) "Read Recent SMS" else "Request SMS Permission")
                    }

                    OutlinedButton(onClick = {
                        if (checkSelfPermission(Manifest.permission.READ_SMS) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            granted = true
                            messages = readRecentSms()
                            status = "আবার পরীক্ষা সম্পন্ন: ${messages.size} টি SMS।"
                        } else {
                            granted = false
                            messages = emptyList()
                            status = "Permission এখনো দেওয়া হয়নি।"
                        }
                    }) {
                        Text("Check Permission Again")
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(status, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Privacy: এই পরীক্ষায় SMS শুধু এই ফোনের স্ক্রিনে দেখানো হয়। " +
                        "কোনো SMS পাঠানো বা সার্ভারে আপলোড করা হয় না।",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider()
                    Text("Recent Inbox Messages", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))

                    LazyColumn {
                        items(messages) { sms ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 5.dp)
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(sms.address, style = MaterialTheme.typography.titleSmall)
                                    Text(sms.date, style = MaterialTheme.typography.labelSmall)
                                    Spacer(Modifier.height(5.dp))
                                    Text(sms.body)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun readRecentSms(): List<SmsItem> {
        if (checkSelfPermission(Manifest.permission.READ_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) return emptyList()

        val result = mutableListOf<SmsItem>()
        val projection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )

        try {
            contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val addressIndex = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIndex = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateIndex = cursor.getColumnIndex(Telephony.Sms.DATE)

                while (cursor.moveToNext() && result.size < 10) {
                    val address = if (addressIndex >= 0) cursor.getString(addressIndex) ?: "Unknown" else "Unknown"
                    val body = if (bodyIndex >= 0) cursor.getString(bodyIndex) ?: "" else ""
                    val timestamp = if (dateIndex >= 0) cursor.getLong(dateIndex) else 0L

                    result.add(
                        SmsItem(
                            address,
                            body,
                            DateFormat.getDateTimeInstance().format(Date(timestamp))
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            return emptyList()
        } catch (e: Exception) {
            return emptyList()
        }
        return result
    }
}
