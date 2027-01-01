package com.example.inco

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

private val accent = Color(0xFF79BFFF)
private val pageBackground = Color(0xFF081321)
private val cardBackground = Color(0xFF172D4B)
private val fieldBackground = Color(0xFF101E32)
private val mutedText = Color(0xFFA8B8CD)

private data class QrScanResult(
    val rawValue: String,
    val format: String,
    val type: String,
    val details: List<Pair<String, String>>,
    val linkUrl: String?,
    val hideRawValue: Boolean
)

internal data class LinkRiskAssessment(
    val suspicious: Boolean,
    val domain: String?,
    val reasons: List<String>
) {
    val verdict: String
        get() = if (suspicious) "suspicious" else "not suspicious"
}

@Composable
fun FeatureHeader(title: String, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IncoBrand(logoWidth = 126.dp)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onBack) { Text("Back", color = accent) }
        }
        Spacer(Modifier.height(8.dp))
        Text(title, color = Color(0xFFF3F6FB), fontWeight = FontWeight.Bold, fontSize = 24.sp)
        Text(
            "INCO SECURITY TOOL",
            color = accent,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.4.sp,
            modifier = Modifier.padding(top = 3.dp)
        )
    }
}

@Composable
fun LinkScannerScreen(onBack: () -> Unit) {
    var input by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().background(pageBackground).padding(20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        FeatureHeader("Link Scanner", onBack)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text("Paste an HTTP or HTTPS link") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { result = linkSafetyResult(input) },
            enabled = input.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF0A101A)),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Scan link") }
        result?.let {
            Spacer(Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cardBackground),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C4A70))
            ) {
                Text(it, modifier = Modifier.padding(18.dp), color = Color(0xFFF3F6FB))
            }
        }
    }
}

private fun linkSafetyResult(raw: String): String {
    val assessment = assessLinkRisk(raw)
    if (assessment.domain == null) {
        return "Unsafe or invalid link\n\n${assessment.reasons.joinToString("\n")}"
    }
    return if (assessment.suspicious) {
        "Review with caution\n\nDomain: ${assessment.domain}\n\n${assessment.reasons.joinToString("\n")}"
    } else {
        "Likely safe to open\n\nDomain: ${assessment.domain}\n\nAlways verify the destination before entering credentials."
    }
}

internal fun assessLinkRisk(raw: String): LinkRiskAssessment {
    val trimmed = raw.trim()
    val lower = trimmed.lowercase()
    val risk = mutableListOf<String>()
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) risk += "The link has no valid web protocol."
    if (lower.startsWith("http://")) risk += "The link does not use HTTPS encryption."
    if (lower.contains("@")) risk += "The address contains an unusual '@' character."
    if (Regex("\\b(login|verify|bank|password|wallet)\\b").containsMatchIn(lower)) risk += "The link uses an account or payment keyword."
    if (Regex("https?://(\\d{1,3}\\.){3}\\d{1,3}").containsMatchIn(lower)) risk += "The link uses an IP address instead of a domain name."

    return try {
        val host = URL(trimmed).host
        if (host.isBlank()) {
            LinkRiskAssessment(true, null, risk + "The link does not contain a valid domain.")
        } else {
            LinkRiskAssessment(risk.isNotEmpty(), host, risk)
        }
    } catch (_: Exception) {
        LinkRiskAssessment(
            true,
            null,
            risk + "Enter a complete URL such as https://example.com."
        )
    }
}

@Composable
fun PasswordBreachScreen(onBack: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier.fillMaxSize().background(pageBackground).padding(20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        FeatureHeader("Password Breach", onBack)
        Spacer(Modifier.height(16.dp))
        Text("Have I Been Pwned password range check", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            singleLine = true,
            visualTransformation = if (visible) androidx.compose.ui.text.input.VisualTransformation.None
            else androidx.compose.ui.text.input.PasswordVisualTransformation(),
            trailingIcon = {
                TextButton(onClick = { visible = !visible }) { Text(if (visible) "Hide" else "Show") }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                checking = true
                result = null
                scope.launch {
                    result = checkPwnedPassword(password)
                    checking = false
                }
            },
            enabled = password.isNotEmpty() && !checking,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF0A101A)),
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (checking) "Checking..." else "Check password") }

        result?.let {
            Spacer(Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cardBackground),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C4A70))
            ) { Text(it, modifier = Modifier.padding(18.dp), color = Color(0xFFF3F6FB)) }
        }
    }
}

private suspend fun checkPwnedPassword(password: String): String = withContext(Dispatchers.IO) {
    try {
        val hash = MessageDigest.getInstance("SHA-1")
            .digest(password.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02X".format(it) }
        val prefix = hash.take(5)
        val suffix = hash.drop(5)
        val connection = URL("https://api.pwnedpasswords.com/range/$prefix").openConnection()
        connection.setRequestProperty("User-Agent", "INCO-Android-App")
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        val matches = connection.getInputStream().bufferedReader().useLines { lines ->
            lines.map { it.trim() }
                .firstOrNull { it.startsWith("$suffix:", ignoreCase = true) }
        }
        if (matches != null) {
            val count = matches.substringAfter(':').trim().toIntOrNull() ?: 0
            "Password exposed\n\nIt appeared in $count breach records. Change it and use a unique password."
        } else {
            "No exposure found\n\nNo matching password hash was found in the Pwned Passwords range."
        }
    } catch (_: Exception) {
        "Unable to check\n\nCheck your internet connection and try again."
    }
}

@Composable
@androidx.annotation.OptIn(markerClass = [ExperimentalGetImage::class])
fun QrScannerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(false) }
    var scanResult by remember { mutableStateOf<QrScanResult?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var cameraReady by remember { mutableStateOf(false) }
    val previewView = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val onCodeScanned by rememberUpdatedState<(QrScanResult) -> Unit> { result ->
        if (scanResult == null) scanResult = result
    }
    val onCameraError by rememberUpdatedState<(String) -> Unit> { message ->
        cameraError = message
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }

    LaunchedEffect(Unit) {
        granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    DisposableEffect(granted, lifecycleOwner, previewView) {
        if (!granted) {
            cameraReady = false
            onDispose { }
        } else {
            cameraError = null
            cameraReady = false
            var cameraProvider: ProcessCameraProvider? = null
            var imageAnalysis: ImageAnalysis? = null
            val cameraExecutor = Executors.newSingleThreadExecutor()
            val barcodeScanner = BarcodeScanning.getClient()
            val providerFuture = ProcessCameraProvider.getInstance(context)

            providerFuture.addListener({
                try {
                    val provider = providerFuture.get()
                    cameraProvider = provider

                    val preview = Preview.Builder().build().apply {
                        setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    imageAnalysis = analysis
                    analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                        val mediaImage = imageProxy.image
                        if (mediaImage == null) {
                            imageProxy.close()
                        } else {
                            try {
                                val image = InputImage.fromMediaImage(
                                    mediaImage,
                                    imageProxy.imageInfo.rotationDegrees
                                )
                                barcodeScanner.process(image)
                                    .addOnSuccessListener { barcodes ->
                                    barcodes.firstOrNull()?.let { barcode ->
                                        barcode.rawValue?.let {
                                            onCodeScanned(describeQrCode(barcode))
                                        }
                                    }
                                    }
                                    .addOnFailureListener {
                                        onCameraError("QR scan failed: ${it.localizedMessage ?: "Unknown error"}")
                                    }
                                    .addOnCompleteListener { imageProxy.close() }
                            } catch (error: Exception) {
                                imageProxy.close()
                                onCameraError("QR scan failed: ${error.localizedMessage ?: "Unknown error"}")
                            }
                        }
                    }

                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                    )
                    cameraReady = true
                } catch (error: Exception) {
                    cameraError = "Could not start camera: ${error.localizedMessage ?: "Camera unavailable"}"
                }
            }, ContextCompat.getMainExecutor(context))

            onDispose {
                imageAnalysis?.clearAnalyzer()
                cameraProvider?.unbindAll()
                barcodeScanner.close()
                cameraExecutor.shutdown()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(pageBackground).padding(20.dp)
    ) {
        FeatureHeader("QR Scanner", onBack)
        Spacer(Modifier.height(12.dp))
        if (!granted) {
            Text("Camera permission is required to scan QR codes.", modifier = Modifier.padding(vertical = 12.dp))
            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                Text("Allow camera")
            }
        } else {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxWidth().height(360.dp)
            )
            Text(
                text = cameraError ?: if (cameraReady) "Point the camera at a QR code." else "Starting camera...",
                color = if (cameraError == null) mutedText else Color(0xFFFFB4A8),
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        scanResult?.let {
            Spacer(Modifier.height(12.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cardBackground),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C4A70))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(it.type, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFFF3F6FB))
                    Text("Format: ${it.format}", color = mutedText, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    it.details.forEach { (label, value) ->
                        Text(label, color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(value, color = Color(0xFFF3F6FB), modifier = Modifier.padding(bottom = 8.dp))
                    }
                    if (it.linkUrl != null) {
                        Text("Link safety check", color = accent, fontWeight = FontWeight.Bold)
                        Text(linkSafetyResult(it.linkUrl), color = Color(0xFFF3F6FB), fontSize = 13.sp)
                        val linkContext = LocalContext.current
                        TextButton(onClick = {
                            linkContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it.linkUrl)))
                        }) { Text("Open anyway", color = accent) }
                    }
                    Spacer(Modifier.height(4.dp))
                    if (it.hideRawValue) {
                        Text(
                            "Raw QR content hidden because it may contain a password or identity data.",
                            color = mutedText,
                            fontSize = 12.sp
                        )
                    } else {
                        Text("Decoded content", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(it.rawValue, color = mutedText, fontSize = 13.sp)
                    }
                    Text(
                        "QR codes can contain unsafe links or unexpected data. Review the content before acting.",
                        color = Color(0xFFFFC08A),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }
            TextButton(
                onClick = { scanResult = null },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) { Text("Scan another code", color = accent) }
        }
    }
}

private fun describeQrCode(barcode: Barcode): QrScanResult {
    val raw = barcode.rawValue.orEmpty()
    val details = mutableListOf<Pair<String, String>>()
    var type = when (barcode.valueType) {
        Barcode.TYPE_URL -> "Web link"
        Barcode.TYPE_WIFI -> "Wi-Fi network"
        Barcode.TYPE_EMAIL -> "Email"
        Barcode.TYPE_PHONE -> "Phone number"
        Barcode.TYPE_SMS -> "Text message"
        Barcode.TYPE_GEO -> "Map location"
        Barcode.TYPE_CONTACT_INFO -> "Contact card"
        Barcode.TYPE_CALENDAR_EVENT -> "Calendar event"
        Barcode.TYPE_DRIVER_LICENSE -> "Driver license"
        Barcode.TYPE_TEXT -> "Text"
        else -> "Unrecognized QR content"
    }

    var linkUrl: String? = null
    val hideRawValue = barcode.valueType == Barcode.TYPE_WIFI ||
        barcode.valueType == Barcode.TYPE_DRIVER_LICENSE
    when (barcode.valueType) {
        Barcode.TYPE_URL -> {
            val url = barcode.url?.url ?: raw
            barcode.url?.title?.takeIf { it.isNotBlank() }?.let { details += "Title" to it }
            details += "Address" to url
            linkUrl = url.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
        }
        Barcode.TYPE_WIFI -> {
            barcode.wifi?.ssid?.takeIf { it.isNotBlank() }?.let { details += "Network name" to it }
            val security = when (barcode.wifi?.encryptionType) {
                Barcode.WiFi.TYPE_OPEN -> "Open"
                Barcode.WiFi.TYPE_WPA -> "WPA"
                Barcode.WiFi.TYPE_WEP -> "WEP"
                else -> "Not specified"
            }
            details += "Security" to security
            if (!barcode.wifi?.password.isNullOrBlank()) {
                details += "Network password" to "Present in QR (hidden)"
            }
        }
        Barcode.TYPE_EMAIL -> {
            val email = barcode.email
            email?.address?.takeIf { it.isNotBlank() }?.let { details += "Recipient" to it }
            email?.subject?.takeIf { it.isNotBlank() }?.let { details += "Subject" to it }
            email?.body?.takeIf { it.isNotBlank() }?.let { details += "Message" to it }
        }
        Barcode.TYPE_PHONE -> {
            barcode.phone?.number?.takeIf { it.isNotBlank() }?.let { details += "Number" to it }
        }
        Barcode.TYPE_SMS -> {
            barcode.sms?.phoneNumber?.takeIf { it.isNotBlank() }?.let { details += "Number" to it }
            barcode.sms?.message?.takeIf { it.isNotBlank() }?.let { details += "Message" to it }
        }
        Barcode.TYPE_GEO -> {
            barcode.geoPoint?.let {
                details += "Latitude" to it.lat.toString()
                details += "Longitude" to it.lng.toString()
                details += "Coordinates" to "${it.lat},${it.lng}"
            }
        }
        Barcode.TYPE_CONTACT_INFO -> {
            val contact = barcode.contactInfo
            contact?.name?.formattedName?.takeIf { it.isNotBlank() }?.let { details += "Name" to it }
            contact?.organization?.takeIf { it.isNotBlank() }?.let { details += "Organization" to it }
            contact?.title?.takeIf { it.isNotBlank() }?.let { details += "Title" to it }
            contact?.phones?.mapNotNull { it.number?.takeIf(String::isNotBlank) }
                ?.takeIf { it.isNotEmpty() }?.let { details += "Phone numbers" to it.joinToString("\n") }
            contact?.emails?.mapNotNull { it.address?.takeIf(String::isNotBlank) }
                ?.takeIf { it.isNotEmpty() }?.let { details += "Email addresses" to it.joinToString("\n") }
            contact?.urls?.filter(String::isNotBlank)
                ?.takeIf { it.isNotEmpty() }?.let { details += "Websites" to it.joinToString("\n") }
        }
        Barcode.TYPE_CALENDAR_EVENT -> {
            val event = barcode.calendarEvent
            event?.summary?.takeIf { it.isNotBlank() }?.let { details += "Event" to it }
            event?.start?.rawValue?.takeIf { it.isNotBlank() }?.let { details += "Starts" to it }
            event?.end?.rawValue?.takeIf { it.isNotBlank() }?.let { details += "Ends" to it }
            event?.location?.takeIf { it.isNotBlank() }?.let { details += "Location" to it }
            event?.description?.takeIf { it.isNotBlank() }?.let { details += "Description" to it }
        }
        Barcode.TYPE_DRIVER_LICENSE -> {
            val license = barcode.driverLicense
            license?.documentType?.takeIf { it.isNotBlank() }?.let { details += "Document type" to it }
            val name = listOfNotNull(license?.firstName, license?.middleName, license?.lastName)
                .filter(String::isNotBlank)
                .joinToString(" ")
            if (name.isNotBlank()) details += "Name" to name
            license?.issuingCountry?.takeIf { it.isNotBlank() }?.let { details += "Issuing country" to it }
            if (!license?.licenseNumber.isNullOrBlank()) {
                details += "License number" to "Present in QR (hidden)"
            }
        }
        else -> {
            val maybeUrl = raw.trim()
            if (maybeUrl.startsWith("https://", true) || maybeUrl.startsWith("http://", true)) {
                type = "Web link"
                details += "Address" to maybeUrl
                linkUrl = maybeUrl
            } else {
                details += "Content" to raw
            }
        }
    }

    val format = when (barcode.format) {
        Barcode.FORMAT_QR_CODE -> "QR code"
        Barcode.FORMAT_AZTEC -> "Aztec"
        Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
        Barcode.FORMAT_PDF417 -> "PDF417"
        else -> "Barcode"
    }
    return QrScanResult(raw, format, type, details, linkUrl, hideRawValue)
}

@SuppressLint("MissingPermission")
@Composable
fun GpsTrackerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val uid = auth.currentUser?.uid
    var status by remember { mutableStateOf("Shake protection is off.") }
    var history by remember { mutableStateOf<List<String>>(emptyList()) }
    val trustedLocations = remember { mutableStateListOf<TrustedLocation>() }
    var placeName by remember { mutableStateOf("") }
    var protectionEnabled by remember {
        mutableStateOf(
            context.getSharedPreferences(ShakeLocationService.PREFERENCES, Context.MODE_PRIVATE)
                .getBoolean(ShakeLocationService.PROTECTION_ENABLED, false)
        )
    }
    var pendingEnable by remember { mutableStateOf(false) }
    var askBackgroundPermission by remember { mutableStateOf(false) }
    var backgroundLocationGranted by remember { mutableStateOf(hasBackgroundLocationPermission(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val hasLocation = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            hasLocationPermission(context)
        if (!hasLocation) {
            pendingEnable = false
            status = "Location permission is required for shake protection."
        } else {
            backgroundLocationGranted = hasBackgroundLocationPermission(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !backgroundLocationGranted) {
                askBackgroundPermission = true
            } else {
                ShakeLocationService.start(context)
                protectionEnabled = true
                pendingEnable = false
                status = "Shake protection is active. Keep the notification visible."
            }
        }
    }

    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        backgroundLocationGranted = hasBackgroundLocationPermission(context)
        if (pendingEnable && backgroundLocationGranted) {
            ShakeLocationService.start(context)
            protectionEnabled = true
            pendingEnable = false
            status = "Shake protection is active. Keep the notification visible."
        } else if (pendingEnable) {
            pendingEnable = false
            status = "Allow location access all the time in Android settings to enable background protection."
        }
    }

    fun requestProtection() {
        pendingEnable = true
        val permissions = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                add(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }

        if (permissions.isNotEmpty()) {
            permissionLauncher.launch(permissions.toTypedArray())
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hasBackgroundLocationPermission(context)) {
            askBackgroundPermission = true
        } else {
            ShakeLocationService.start(context)
            protectionEnabled = true
            pendingEnable = false
            status = "Shake protection is active. Keep the notification visible."
        }
    }

    fun loadData() {
        val userId = uid ?: return
        val firestore = FirebaseFirestore.getInstance()
        firestore.collection("location_captures")
            .whereEqualTo("uid", userId)
            .limit(50).get()
            .addOnSuccessListener { snap ->
                history = snap.documents
                    .sortedByDescending { it.getTimestamp("capturedAt")?.seconds ?: 0L }
                    .take(10)
                    .map { document ->
                        "%.5f, %.5f  (±%.0f m)".format(
                            document.getDouble("latitude") ?: 0.0,
                            document.getDouble("longitude") ?: 0.0,
                            document.getDouble("accuracyMeters") ?: 0.0
                        )
                    }
            }
            .addOnFailureListener { status = "History failed: ${it.localizedMessage}" }

        firestore.collection("users").document(userId).collection("trusted_locations")
            .get()
            .addOnSuccessListener { snapshot ->
                val loaded = snapshot.documents.mapNotNull { document ->
                    val latitude = document.getDouble("latitude") ?: return@mapNotNull null
                    val longitude = document.getDouble("longitude") ?: return@mapNotNull null
                    val radius = document.getDouble("radiusMeters") ?: return@mapNotNull null
                    TrustedLocation(
                        id = document.id,
                        name = document.getString("name").orEmpty(),
                        latitude = latitude,
                        longitude = longitude,
                        radiusMeters = radius.toFloat()
                    )
                }
                trustedLocations.clear()
                trustedLocations.addAll(loaded)
                if (hasBackgroundLocationPermission(context)) {
                    TrustedGeofenceManager.register(context, loaded) { error ->
                        status = "Could not activate trusted locations: ${error.localizedMessage}"
                    }
                }
            }
            .addOnFailureListener { status = "Trusted locations failed to load: ${it.localizedMessage}" }
    }

    fun captureLocation(saveAsTrusted: Boolean) {
        if (!hasLocationPermission(context)) {
            status = "Allow location access first."
            return
        }
        val tokenSource = CancellationTokenSource()
        LocationServices.getFusedLocationProviderClient(context)
            .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token)
            .addOnSuccessListener { location ->
                if (location == null) {
                    status = "No location fix is available. Move outdoors and try again."
                    return@addOnSuccessListener
                }
                if (saveAsTrusted) {
                    val userId = uid
                    val name = placeName.trim()
                    if (userId == null) {
                        status = "Sign in before saving a trusted location."
                        return@addOnSuccessListener
                    }
                    if (name.isBlank()) {
                        status = "Enter a name for this trusted location."
                        return@addOnSuccessListener
                    }
                    if (!hasBackgroundLocationPermission(context)) {
                        askBackgroundPermission = true
                        status = "Allow location access all the time to monitor trusted locations."
                        return@addOnSuccessListener
                    }
                    val data = mapOf(
                        "name" to name,
                        "latitude" to location.latitude,
                        "longitude" to location.longitude,
                        "radiusMeters" to 150.0,
                        "createdAt" to com.google.firebase.Timestamp.now()
                    )
                    FirebaseFirestore.getInstance()
                        .collection("users").document(userId).collection("trusted_locations")
                        .add(data)
                        .addOnSuccessListener { document ->
                            val place = TrustedLocation(
                                document.id, name, location.latitude, location.longitude, 150f
                            )
                            trustedLocations.add(place)
                            TrustedGeofenceManager.register(context, listOf(place)) { error ->
                                status = "Location saved, but geofence registration failed: ${error.localizedMessage}"
                            }
                            placeName = ""
                            status = "$name saved as a trusted location (150 m radius)."
                        }
                        .addOnFailureListener { error ->
                            status = "Could not save trusted location: ${error.localizedMessage}"
                        }
                } else {
                    val text = "Lat: %.6f\nLon: %.6f\nAccuracy: %.1fm".format(
                        location.latitude, location.longitude, location.accuracy
                    )
                    status = text
                    val userId = uid ?: return@addOnSuccessListener
                    FirebaseFirestore.getInstance().collection("location_captures")
                        .add(
                            mapOf(
                                "uid" to userId,
                                "latitude" to location.latitude,
                                "longitude" to location.longitude,
                                "accuracyMeters" to location.accuracy,
                                "capturedAt" to com.google.firebase.Timestamp.now()
                            )
                        )
                        .addOnSuccessListener { status = "$text\n\nSaved to Firebase." }
                        .addOnFailureListener { error ->
                            status = "$text\n\nSave failed: ${error.localizedMessage}"
                        }
                }
            }
            .addOnFailureListener { error ->
                status = "Could not obtain location: ${error.localizedMessage}"
            }
    }

    LaunchedEffect(uid) {
        backgroundLocationGranted = hasBackgroundLocationPermission(context)
        loadData()
    }

    if (askBackgroundPermission) {
        AlertDialog(
            onDismissRequest = {
                askBackgroundPermission = false
                pendingEnable = false
            },
            title = { Text("Allow background location") },
            text = {
                Text("Choose “Allow all the time” in Android app permissions. INCO needs background location for shake capture and trusted-place exit alerts.")
            },
            confirmButton = {
                TextButton(onClick = {
                    askBackgroundPermission = false
                    pendingEnable = true
                    val settingsIntent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}")
                    )
                    settingsLauncher.launch(settingsIntent)
                }) { Text("Open settings", color = accent) }
            },
            dismissButton = {
                TextButton(onClick = {
                    askBackgroundPermission = false
                    pendingEnable = false
                }) { Text("Not now") }
            }
        )
    }

    fun captureLocation() {
        captureLocation(saveAsTrusted = false)
    }

    Column(
        modifier = Modifier.fillMaxSize().background(pageBackground).padding(20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        FeatureHeader("GPS Theft Control", onBack)
        Spacer(Modifier.height(16.dp))
        Text("Shake detection runs in a visible foreground service. Trusted places use Android geofencing.")
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                if (protectionEnabled) {
                    ShakeLocationService.stop(context)
                    protectionEnabled = false
                    status = "Shake protection stopped."
                } else {
                    requestProtection()
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF0A101A)),
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (protectionEnabled) "Stop shake protection" else "Enable background shake protection") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { captureLocation() }, modifier = Modifier.fillMaxWidth()) {
            Text("Capture location now")
        }
        Spacer(Modifier.height(16.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = cardBackground),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C4A70))
        ) {
            Text(status, modifier = Modifier.padding(16.dp))
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { loadData() }, modifier = Modifier.fillMaxWidth()) {
            Text("Show last captures")
        }
        history.forEach {
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 7.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardBackground)
            ) {
                Text(it, modifier = Modifier.padding(14.dp), color = mutedText)
            }
        }

        Spacer(Modifier.height(24.dp))
        HorizontalDivider(color = Color(0xFF31415A))
        Spacer(Modifier.height(16.dp))
        Text("Trusted locations", color = Color(0xFFF3F6FB), fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text(
            "Add your current location as a trusted place. INCO sends an email when the phone exits its 150 m boundary, at most once per place every 24 hours.",
            color = mutedText,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)
        )
        OutlinedTextField(
            value = placeName,
            onValueChange = { placeName = it },
            label = { Text("Place name (Home, Work, etc.)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { captureLocation(saveAsTrusted = true) },
            enabled = placeName.isNotBlank() && backgroundLocationGranted,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF0A101A)),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save current location as trusted") }
        if (!backgroundLocationGranted) {
            TextButton(onClick = { askBackgroundPermission = true }) {
                Text("Grant background location permission", color = accent)
            }
        }
        trustedLocations.forEach { location ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = cardBackground),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C4A70))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(location.name, color = Color(0xFFF3F6FB), fontWeight = FontWeight.Bold)
                        Text("Exit alert • ${location.radiusMeters.toInt()} m radius", color = mutedText, fontSize = 12.sp)
                    }
                    TextButton(onClick = {
                        val userId = uid ?: return@TextButton
                        FirebaseFirestore.getInstance()
                            .collection("users").document(userId).collection("trusted_locations")
                            .document(location.id).delete()
                            .addOnSuccessListener {
                                TrustedGeofenceManager.remove(context, location.id) { error ->
                                    status = "Place removed from cloud but geofence removal failed: ${error.localizedMessage}"
                                }
                                trustedLocations.remove(location)
                            }
                            .addOnFailureListener { error ->
                                status = "Could not remove place: ${error.localizedMessage}"
                            }
                    }) { Text("Remove", color = Color(0xFFFFB4A8)) }
                }
            }
        }
    }
}

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

private fun hasBackgroundLocationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

@Composable
fun SupportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().background(pageBackground).padding(20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        FeatureHeader("Help & Support", onBack)
        Spacer(Modifier.height(16.dp))
        SupportItem("QR Scanner", "Use the rear camera and keep the code centered. Never open a QR destination until it has been inspected.")
        SupportItem("Link Scanner", "Paste a full URL beginning with http:// or https://. Review warnings before opening it.")
        SupportItem("Password Breach", "INCO sends only the first five characters of a SHA-1 hash to Pwned Passwords; the password itself stays on the device.")
        SupportItem("GPS Theft Control", "With background protection enabled, shaking the phone saves a location and trusted-place exits can email the signed-in account. Android must allow location all the time; the foreground notification stays visible.")
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = {
                val intent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:")
                    putExtra(Intent.EXTRA_SUBJECT, "INCO support request")
                }
                context.startActivity(intent)
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Create support email") }
    }
}

@Composable
private fun SupportItem(title: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = cardBackground),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2C4A70))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(body, color = mutedText, fontSize = 13.sp)
        }
    }
}

fun Context.networkStatusText(): String {
    val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val network = manager.activeNetwork ?: return "Offline / No active network"
    val capabilities = manager.getNetworkCapabilities(network) ?: return "Offline / No active network"
    val type = when {
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile network"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> "Network"
    }
    val internet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    return if (internet) "Connected: $type" else "Offline / Network has no internet"
}
