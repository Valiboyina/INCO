package com.example.inco

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException

private val primaryBlue = Color(0xFF79BFFF)
private val pageBackground = Color(0xFF081321)
private val fieldBackground = Color(0xFF101E32)
private val mutedText = Color(0xFFA8B8CD)

@Composable
fun LoginScreen(
    error: String?,
    onLogin: (String, String) -> Unit,
    onRegister: () -> Unit,
    onForgot: () -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    AuthPage(title = "Welcome") {
        Text(
            "Log in to INCO",
            color = Color(0xFFF3F6FB),
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp
        )
        Spacer(Modifier.height(24.dp))
        AuthEmailField(email) { email = it }
        Spacer(Modifier.height(12.dp))
        AuthPasswordField(password, visible, { password = it }) { visible = !visible }

        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = Color(0xFFB3261E), fontSize = 13.sp)
        }

        TextButton(onClick = onForgot, modifier = Modifier.align(Alignment.End)) {
            Text("Forgot password?", color = primaryBlue)
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { onLogin(email.trim(), password) },
            enabled = email.isNotBlank() && password.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = Color(0xFF0A101A)),
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp)
        ) { Text("Log in") }

        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("New to INCO?", color = mutedText)
            TextButton(onClick = onRegister) { Text("Create account", color = primaryBlue) }
        }
    }
}

@Composable
fun RegisterScreen(error: String?, onCreate: (String, String) -> Unit, onBack: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    AuthPage(title = "Create account") {
        Text("Registration", fontWeight = FontWeight.Bold, fontSize = 24.sp)
        Spacer(Modifier.height(24.dp))
        AuthEmailField(email) { email = it }
        Spacer(Modifier.height(12.dp))
        AuthPasswordField(password, visible, { password = it }) { visible = !visible }
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = Color(0xFFB3261E), fontSize = 13.sp)
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { onCreate(email.trim(), password) },
            enabled = email.isNotBlank() && password.length >= 6,
            colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = Color(0xFF0A101A)),
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp)
        ) { Text("Create account") }
        TextButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Back to login")
        }
    }
}

@Composable
fun ForgotPasswordScreen(onSend: (String, (String) -> Unit) -> Unit, onBack: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    AuthPage(title = "Account recovery") {
        Text("Forgot password", fontWeight = FontWeight.Bold, fontSize = 24.sp)
        Spacer(Modifier.height(24.dp))
        AuthEmailField(email) { email = it }
        message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = if (it.startsWith("Password")) Color(0xFF197A46) else Color(0xFFB3261E))
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { onSend(email.trim()) { message = it } },
            enabled = email.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = primaryBlue, contentColor = Color(0xFF0A101A)),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text("Send reset email") }
        TextButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Back to login")
        }
    }
}

@Composable
private fun AuthPage(title: String, content: @Composable ColumnScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBackground)
            .padding(horizontal = 22.dp, vertical = 28.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center)
                .widthIn(max = 480.dp)
        ) {
            IncoBrand(logoWidth = 160.dp)
            Spacer(Modifier.height(30.dp))
            Text(title, color = primaryBlue, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(
                "Your digital safety starts here.",
                color = mutedText,
                fontSize = 15.sp,
                modifier = Modifier.padding(top = 5.dp, bottom = 18.dp)
            )
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF101E32)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C4A70))
            ) {
                Column(Modifier.padding(22.dp), content = content)
            }
        }
    }
}

@Composable
private fun AuthEmailField(value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text("Email") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = fieldBackground,
            unfocusedContainerColor = fieldBackground,
            focusedBorderColor = primaryBlue,
            unfocusedBorderColor = Color(0xFF31415A),
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedLabelColor = primaryBlue,
            unfocusedLabelColor = mutedText
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun AuthPasswordField(
    value: String,
    visible: Boolean,
    onValueChange: (String) -> Unit,
    onVisibilityChange: () -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text("Password") },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            TextButton(onClick = onVisibilityChange) { Text(if (visible) "Hide" else "Show") }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = fieldBackground,
            unfocusedContainerColor = fieldBackground,
            focusedBorderColor = primaryBlue,
            unfocusedBorderColor = Color(0xFF31415A),
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedLabelColor = primaryBlue,
            unfocusedLabelColor = mutedText
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

fun friendlyAuthError(error: Exception): String =
    when (error) {
        is FirebaseAuthWeakPasswordException -> "Use a password with at least 6 characters."
        is FirebaseAuthInvalidCredentialsException -> "The email or password is incorrect."
        is FirebaseAuthInvalidUserException -> "No account exists for this email."
        is FirebaseAuthUserCollisionException -> "An account already exists for this email."
        else -> error.localizedMessage ?: "Authentication failed."
    }
