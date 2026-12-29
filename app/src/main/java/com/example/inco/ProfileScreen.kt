package com.example.inco

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest

private val profileAccent = Color(0xFF79BFFF)
private val profileMuted = Color(0xFFA8B8CD)
private val profileBackground = Color(0xFF081321)
private val profileCard = Color(0xFF172D4B)

@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onSupport: () -> Unit,
    onSignOut: () -> Unit
) {
    val user = FirebaseAuth.getInstance().currentUser
    var displayName by remember(user?.uid) { mutableStateOf(user?.displayName.orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize()
            .background(profileBackground)
            .padding(20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        FeatureHeader("Personal Space", onBack)
        Spacer(Modifier.height(24.dp))

        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = profileCard),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C4A70))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF203D5E),
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = displayName.trim().split(Regex("\\s+"))
                                .mapNotNull { it.firstOrNull() }
                                .take(2)
                                .joinToString("")
                                .uppercase()
                                .ifBlank { user?.email?.firstOrNull()?.uppercase() ?: "?" },
                            color = profileAccent,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(
                        displayName.ifBlank { "INCO user" },
                        color = Color(0xFFF3F6FB),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(user?.email.orEmpty(), color = profileMuted, fontSize = 14.sp)
                }
            }
        }

        Spacer(Modifier.height(28.dp))
        Text("Your account", color = Color(0xFFF3F6FB), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = displayName,
            onValueChange = {
                displayName = it
                status = null
            },
            label = { Text("Display name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = user?.email.orEmpty(),
            onValueChange = {},
            label = { Text("Email") },
            enabled = false,
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = profileCard,
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C4A70)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("User ID", color = profileMuted, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Text(user?.uid.orEmpty(), color = Color(0xFFF3F6FB), fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                val currentUser = user
                if (currentUser == null) {
                    status = "You are signed out. Sign in again to update your profile."
                } else {
                    saving = true
                    status = null
                    val request = UserProfileChangeRequest.Builder()
                        .setDisplayName(displayName.trim())
                        .build()
                    currentUser.updateProfile(request)
                        .addOnSuccessListener {
                            saving = false
                            status = "Profile updated."
                        }
                        .addOnFailureListener { error ->
                            saving = false
                            status = "Could not update profile: ${error.localizedMessage ?: "Unknown error"}"
                        }
                }
            },
            enabled = !saving && user != null,
            colors = ButtonDefaults.buttonColors(
                containerColor = profileAccent,
                contentColor = Color(0xFF0A101A)
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text(if (saving) "Saving..." else "Save profile")
        }

        status?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = profileMuted, fontSize = 14.sp)
        }

        Spacer(Modifier.height(24.dp))
        HorizontalDivider(color = Color(0xFF2C4A70))
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = onSupport,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = profileAccent),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C4A70)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Help & Support")
        }
        Spacer(Modifier.height(8.dp))
        TextButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Sign out", color = Color(0xFFFFB4A8))
        }
    }
}
