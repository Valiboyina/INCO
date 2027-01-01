package com.example.inco

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.inco.ui.theme.IncoTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FirebaseApp.initializeApp(this)

        setContent {
            IncoTheme {
                val navController = rememberNavController()
                val auth = remember { FirebaseAuth.getInstance() }
                var signedIn by remember { mutableStateOf(auth.currentUser != null) }

                DisposableEffect(auth) {
                    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                        signedIn = firebaseAuth.currentUser != null
                        if (!signedIn) {
                            ShakeLocationService.stop(this@MainActivity)
                            TrustedGeofenceManager.removeAll(this@MainActivity)
                        }
                    }
                    auth.addAuthStateListener(listener)
                    onDispose { auth.removeAuthStateListener(listener) }
                }

                if (signedIn) {
                    AppNavigation(navController)
                } else {
                    AuthNavigation(
                        navController = navController,
                        onAuthenticated = { signedIn = true }
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthNavigation(navController: NavHostController, onAuthenticated: () -> Unit) {
    var authError by remember { mutableStateOf<String?>(null) }
    val auth = remember { FirebaseAuth.getInstance() }

    NavHost(navController = navController, startDestination = "login") {
        composable("login") {
            LoginScreen(
                error = authError,
                onLogin = { email, password ->
                    authError = null
                    auth.signInWithEmailAndPassword(email, password)
                        .addOnSuccessListener { onAuthenticated() }
                        .addOnFailureListener { error ->
                            authError = friendlyAuthError(error)
                        }
                },
                onRegister = { navController.navigate("register") },
                onForgot = { navController.navigate("forgot") }
            )
        }
        composable("register") {
            RegisterScreen(
                error = authError,
                onCreate = { email, password ->
                    authError = null
                    auth.createUserWithEmailAndPassword(email, password)
                        .addOnSuccessListener { onAuthenticated() }
                        .addOnFailureListener { error ->
                            authError = friendlyAuthError(error)
                        }
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable("forgot") {
            ForgotPasswordScreen(
                onSend = { email, done ->
                    auth.sendPasswordResetEmail(email)
                        .addOnSuccessListener { done("Password reset email sent.") }
                        .addOnFailureListener { done(friendlyAuthError(it)) }
                },
                onBack = { navController.popBackStack() }
            )
        }
    }
}

@Composable
private fun AppNavigation(navController: NavHostController) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: "dashboard"
    val tabRoutes = setOf("dashboard", "tools", "activity", "profile")

    Scaffold(
        containerColor = Color(0xFF081321),
        bottomBar = {
            if (currentRoute in tabRoutes) {
                NavigationBar(
                    containerColor = Color(0xFF091525),
                    tonalElevation = 0.dp
                ) {
                    val tabs = listOf(
                        BottomTab("dashboard", "Home", "⌂"),
                        BottomTab("tools", "Security", "◇"),
                        BottomTab("activity", "Activity", "◷"),
                        BottomTab("profile", "Profile", "○")
                    )
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                if (currentRoute != tab.route) {
                                    navController.navigate(tab.route) {
                                        popUpTo("dashboard") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Text(
                                    tab.glyph,
                                    fontSize = 21.sp,
                                    color = if (currentRoute == tab.route) {
                                        Color(0xFF79BFFF)
                                    } else {
                                        Color(0xFF9AAEC5)
                                    }
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color(0xFF79BFFF),
                                selectedTextColor = Color(0xFF79BFFF),
                                indicatorColor = Color(0xFF17304D),
                                unselectedIconColor = Color(0xFF9AAEC5),
                                unselectedTextColor = Color(0xFF9AAEC5)
                            )
                        )
                    }
                }
            }
        }
    ) { contentPadding ->
        NavHost(
            navController = navController,
            startDestination = "dashboard",
            modifier = Modifier.padding(contentPadding)
        ) {
            composable("dashboard") { DashboardScreen(navController) }
            composable("tools") { SecurityToolsScreen(navController) }
            composable("activity") { ActivityScreen(onBack = { navController.popBackStack() }) }
            composable("evaluation") { LinkEvaluationScreen(onBack = { navController.popBackStack() }) }
            composable("qr") { QrScannerScreen(onBack = { navController.popBackStack() }) }
            composable("link") { LinkScannerScreen(onBack = { navController.popBackStack() }) }
            composable("password") { PasswordBreachScreen(onBack = { navController.popBackStack() }) }
            composable("gps") { GpsTrackerScreen(onBack = { navController.popBackStack() }) }
            composable("support") { SupportScreen(onBack = { navController.popBackStack() }) }
            composable("profile") {
                ProfileScreen(
                    onBack = { navController.popBackStack() },
                    onSupport = { navController.navigate("support") },
                    onSignOut = { FirebaseAuth.getInstance().signOut() }
                )
            }
        }
    }
}

@Composable
private fun DashboardScreen(navController: NavHostController) {
    val context = LocalContext.current
    val connectivity = remember(context) { context.networkStatusText() }
    val auth = remember { FirebaseAuth.getInstance() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF081321))
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IncoBrand(logoWidth = 142.dp)
            Spacer(Modifier.weight(1f))
            val user = auth.currentUser
            val profileInitial = user?.displayName
                ?.trim()
                ?.split(Regex("\\s+"))
                ?.mapNotNull { it.firstOrNull() }
                ?.take(2)
                ?.joinToString("")
                ?.uppercase()
                ?.takeIf { it.isNotBlank() }
                ?: user?.email?.firstOrNull()?.uppercase()
                ?: "?"
            Surface(
                onClick = { navController.navigate("profile") },
                shape = RoundedCornerShape(50),
                color = Color(0xFF18304B),
                border = BorderStroke(1.dp, Color(0xFF355477)),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(profileInitial, color = Color(0xFF79BFFF), fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(26.dp))
        Text(
            "Welcome back!",
            color = Color(0xFFF3F6FB),
            fontWeight = FontWeight.Bold,
            fontSize = 32.sp
        )
        Text(
            "Your digital safety starts here.",
            color = Color(0xFFA8B8CD),
            fontSize = 17.sp,
            modifier = Modifier.padding(top = 4.dp, bottom = 22.dp)
        )

        val isConnected = connectivity.contains("Connected")
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF173B3D)),
            border = BorderStroke(1.dp, Color(0xFF397875)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = Color(0xFF245A55),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("✓", color = Color(0xFF7EE0C1), fontSize = 27.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Device security", color = Color(0xFFF3F6FB), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(
                            connectivity,
                            color = if (isConnected) Color(0xFF82DCC0) else Color(0xFFFFB4A8),
                            fontSize = 14.sp
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isConnected) Color(0xFF205A48) else Color(0xFF5A3538)
                    ) {
                        Text(
                            if (isConnected) "Active" else "Offline",
                            color = if (isConnected) Color(0xFF8FE5B0) else Color(0xFFFFB4A8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
                Text(
                    "Your security tools are ready to use.",
                    color = Color(0xFFB4D2CF),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 14.dp)
                )
            }
        }

        Spacer(Modifier.height(28.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Security tools", color = Color(0xFFF3F6FB), fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("4 FEATURES", color = Color(0xFF79BFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(14.dp))
        val features = listOf(
            Feature("QR Scanner", "Verify QR codes", "qr", "▦"),
            Feature("Link Scanner", "Check suspicious links", "link", "↗"),
            Feature("Password Breach", "Check password exposure", "password", "!"),
            Feature("GPS Theft Control", "Location protection", "gps", "⌖")
        )

        features.chunked(2).forEach { rowFeatures ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowFeatures.forEach { feature ->
                    FeatureCard(
                        feature = feature,
                        modifier = Modifier.weight(1f)
                    ) { navController.navigate(feature.route) }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(10.dp))
    }
}

private data class BottomTab(val route: String, val label: String, val glyph: String)
private data class Feature(val title: String, val description: String, val route: String, val badge: String)

@Composable
private fun FeatureCard(feature: Feature, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF172D4B)),
        border = BorderStroke(1.dp, Color(0xFF2C4A70)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.height(174.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp)
        ) {
            Text(feature.badge, color = Color(0xFF79BFFF), fontSize = 28.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(10.dp))
            Text(feature.title, color = Color(0xFFF3F6FB), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Text(
                feature.description,
                color = Color(0xFFA8B8CD),
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 5.dp)
            )
            Spacer(Modifier.weight(1f))
            Text(
                "↗",
                color = Color(0xFF79BFFF),
                fontSize = 21.sp,
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}

@Composable
private fun SecurityToolsScreen(navController: NavHostController) {
    val features = listOf(
        Feature("QR Scanner", "Inspect links, contacts, Wi-Fi and more", "qr", "▦"),
        Feature("Link Scanner", "Review suspicious URLs", "link", "↗"),
        Feature("Password Breach", "Check exposure using HIBP", "password", "!"),
        Feature("GPS Theft Control", "Manage shake and trusted-place alerts", "gps", "⌖")
    )
    Column(
        modifier = Modifier.fillMaxSize()
            .background(Color(0xFF081321))
            .padding(20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        FeatureHeader("Security tools", onBack = { navController.popBackStack() })
        Spacer(Modifier.height(12.dp))
        features.forEach { feature ->
            FeatureCard(feature, modifier = Modifier.fillMaxWidth()) {
                navController.navigate(feature.route)
            }
            Spacer(Modifier.height(12.dp))
        }
        OutlinedButton(
            onClick = { navController.navigate("evaluation") },
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFF2C4A70)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF79BFFF)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Run 2-tier evaluation")
        }
    }
}

private data class RecentCapture(
    val capturedAt: String,
    val coordinates: String,
    val accuracy: String
)

@Composable
private fun ActivityScreen(onBack: () -> Unit) {
    val userId = FirebaseAuth.getInstance().currentUser?.uid
    var captures by remember(userId) { mutableStateOf<List<RecentCapture>?>(null) }
    var error by remember(userId) { mutableStateOf<String?>(null) }

    LaunchedEffect(userId) {
        if (userId == null) {
            error = "Sign in to see your location activity."
        } else {
            FirebaseFirestore.getInstance().collection("location_captures")
                .whereEqualTo("uid", userId)
                .limit(25)
                .get()
                .addOnSuccessListener { snapshot ->
                    val dateFormatter = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
                    captures = snapshot.documents
                        .sortedByDescending { it.getTimestamp("capturedAt")?.seconds ?: 0L }
                        .map { document ->
                            val latitude = document.getDouble("latitude") ?: 0.0
                            val longitude = document.getDouble("longitude") ?: 0.0
                            val accuracy = document.getDouble("accuracyMeters") ?: 0.0
                            val date = document.getTimestamp("capturedAt")?.toDate()
                                ?.let(dateFormatter::format)
                                ?: "Time unavailable"
                            RecentCapture(
                                capturedAt = date,
                                coordinates = "%.5f, %.5f".format(latitude, longitude),
                                accuracy = "±%.0f m".format(accuracy)
                            )
                        }
                }
                .addOnFailureListener { failure ->
                    error = "Could not load activity: ${failure.localizedMessage ?: "Unknown error"}"
                    captures = emptyList()
                }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .background(Color(0xFF081321))
            .padding(20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        FeatureHeader("Recent activity", onBack)
        Spacer(Modifier.height(16.dp))
        Text(
            "Recent GPS location captures",
            color = Color(0xFFA8B8CD),
            modifier = Modifier.padding(bottom = 14.dp)
        )
        when {
            error != null -> Text(error!!, color = Color(0xFFFFB4A8))
            captures == null -> LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFF79BFFF)
            )
            captures!!.isEmpty() -> Text("No saved location captures yet.", color = Color(0xFFA8B8CD))
            else -> captures!!.forEach { capture ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF172D4B)),
                    border = BorderStroke(1.dp, Color(0xFF2C4A70))
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Location captured", color = Color(0xFFF3F6FB), fontWeight = FontWeight.SemiBold)
                        Text(capture.capturedAt, color = Color(0xFF79BFFF), fontSize = 13.sp)
                        Text(capture.coordinates, color = Color(0xFFA8B8CD), modifier = Modifier.padding(top = 8.dp))
                        Text(capture.accuracy, color = Color(0xFFA8B8CD), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
