package com.example.inco

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil

private data class LinkTestCase(
    val url: String,
    val expected: String
)

private data class LinkTrial(
    val url: String,
    val expected: String,
    val localVerdict: String,
    val cloudVerdict: String,
    val localLatencyMs: Double,
    val cloudLatencyMs: Double,
    val requestPayloadBytes: Int,
    val responsePayloadBytes: Int
)

private data class LinkEvaluationReport(
    val trials: List<LinkTrial>,
    val localMeanMs: Double,
    val localP95Ms: Double,
    val cloudMeanMs: Double,
    val cloudP95Ms: Double,
    val localAccuracyPercent: Double,
    val cloudAccuracyPercent: Double,
    val agreementPercent: Double,
    val meanRequestBytes: Double,
    val meanResponseBytes: Double
)

@Composable
fun LinkEvaluationScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var report by remember { mutableStateOf<LinkEvaluationReport?>(null) }

    suspend fun callCloud(url: String): Pair<LinkRiskAssessment, Int> {
        val result = FirebaseFunctions.getInstance("us-central1")
            .getHttpsCallable("checkLinkRisk")
            .call(mapOf("url" to url))
            .await()
        val response = result.getData() as? Map<*, *>
            ?: error("Cloud endpoint returned an invalid response.")
        val verdict = response["verdict"] as? String
            ?: error("Cloud response did not include a verdict.")
        val domain = response["domain"] as? String
        val reasons = (response["reasons"] as? List<*>)
            ?.mapNotNull { it as? String }
            .orEmpty()
        val assessment = LinkRiskAssessment(
            suspicious = verdict == "suspicious",
            domain = domain,
            reasons = reasons
        )
        val responseBytes = JSONObject()
            .put("suspicious", assessment.suspicious)
            .put("domain", domain)
            .put("reasons", JSONArray(reasons))
            .toString()
            .toByteArray(Charsets.UTF_8)
            .size
        return assessment to responseBytes
    }

    suspend fun runEvaluation(): LinkEvaluationReport {
        val json = context.assets.open("test_urls.json").bufferedReader().use { it.readText() }
        val jsonArray = JSONArray(json)
        require(jsonArray.length() >= 30) {
            "The evaluation dataset needs at least 30 labeled URLs."
        }
        val samples = (0 until jsonArray.length()).map { index ->
            val item = jsonArray.getJSONObject(index)
            val expected = item.getString("expected").trim().lowercase()
            require(expected == "suspicious" || expected == "not suspicious") {
                "Dataset row ${index + 1} has an unsupported expected label."
            }
            LinkTestCase(item.getString("url"), expected)
        }

        status = "Warming up local and cloud paths…"
        assessLinkRisk(samples.first().url)
        callCloud(samples.first().url)

        val trials = mutableListOf<LinkTrial>()
        samples.forEachIndexed { index, sample ->
            status = "Running paired test ${index + 1} of ${samples.size}…"
            val requestBytes = JSONObject()
                .put("url", sample.url)
                .toString()
                .toByteArray(Charsets.UTF_8)
                .size

            var localAssessment: LinkRiskAssessment? = null
            var cloudAssessment: LinkRiskAssessment? = null
            var localDuration = 0L
            var cloudDuration = 0L
            var responseBytes = 0

            suspend fun measureLocal() {
                val start = SystemClock.elapsedRealtimeNanos()
                localAssessment = assessLinkRisk(sample.url)
                localDuration = SystemClock.elapsedRealtimeNanos() - start
            }

            suspend fun measureCloud() {
                val start = SystemClock.elapsedRealtimeNanos()
                val (assessment, bytes) = callCloud(sample.url)
                cloudDuration = SystemClock.elapsedRealtimeNanos() - start
                cloudAssessment = assessment
                responseBytes = bytes
            }

            if (index % 2 == 0) {
                measureLocal()
                measureCloud()
            } else {
                measureCloud()
                measureLocal()
            }

            val local = requireNotNull(localAssessment)
            val cloud = requireNotNull(cloudAssessment)
            trials += LinkTrial(
                url = sample.url,
                expected = sample.expected,
                localVerdict = local.verdict,
                cloudVerdict = cloud.verdict,
                localLatencyMs = localDuration / 1_000_000.0,
                cloudLatencyMs = cloudDuration / 1_000_000.0,
                requestPayloadBytes = requestBytes,
                responsePayloadBytes = responseBytes
            )
        }

        val expectedCorrect = trials.size.toDouble()
        val localTimes = trials.map { it.localLatencyMs }
        val cloudTimes = trials.map { it.cloudLatencyMs }
        return LinkEvaluationReport(
            trials = trials,
            localMeanMs = localTimes.average(),
            localP95Ms = percentile95(localTimes),
            cloudMeanMs = cloudTimes.average(),
            cloudP95Ms = percentile95(cloudTimes),
            localAccuracyPercent = trials.count { it.localVerdict == it.expected } / expectedCorrect * 100,
            cloudAccuracyPercent = trials.count { it.cloudVerdict == it.expected } / expectedCorrect * 100,
            agreementPercent = trials.count { it.localVerdict == it.cloudVerdict } / expectedCorrect * 100,
            meanRequestBytes = trials.map { it.requestPayloadBytes }.average(),
            meanResponseBytes = trials.map { it.responsePayloadBytes }.average()
        )
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .background(Color(0xFF081321))
            .padding(20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        FeatureHeader("2-tier Evaluation", onBack)
        Spacer(Modifier.height(14.dp))
        Text(
            "Compare the same URL-risk heuristic on the phone (on-device edge) and Firebase Cloud Functions.",
            color = Color(0xFFA8B8CD)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "The test URLs are analyzed as text; neither path opens them. Cloud time includes network and function round-trip. Payload bytes are serialized app-level JSON estimates, excluding TLS and callable transport overhead.",
            color = Color(0xFFA8B8CD),
            fontSize = 12.sp
        )
        Text(
            "The starter labels check agreement with the app’s heuristic rules; they are not verified threat-intelligence ground truth.",
            color = Color(0xFFFFC08A),
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 6.dp)
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                running = true
                report = null
                status = null
                scope.launch {
                    try {
                        report = runEvaluation()
                        status = "Evaluation completed: ${report?.trials?.size} paired trials."
                    } catch (error: Exception) {
                        status = "Evaluation stopped: ${error.localizedMessage ?: "Unknown error"}. " +
                            "Make sure you are signed in and the checkLinkRisk function is deployed."
                    } finally {
                        running = false
                    }
                }
            },
            enabled = !running,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF79BFFF),
                contentColor = Color(0xFF0A101A)
            ),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text(if (running) "Running evaluation…" else "Run 2-tier evaluation")
        }

        status?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = if (report != null) Color(0xFF7EE0C1) else Color(0xFFA8B8CD))
        }
        report?.let { result ->
            Spacer(Modifier.height(18.dp))
            Text("Summary", color = Color(0xFFF3F6FB), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            MetricCard("Trials per path", result.trials.size.toString())
            MetricCard("On-device latency", "${"%.2f".format(result.localMeanMs)} ms mean / ${"%.2f".format(result.localP95Ms)} ms p95")
            MetricCard("Cloud latency", "${"%.2f".format(result.cloudMeanMs)} ms mean / ${"%.2f".format(result.cloudP95Ms)} ms p95")
            MetricCard("Match against dataset labels", "On-device ${"%.1f".format(result.localAccuracyPercent)}% / Cloud ${"%.1f".format(result.cloudAccuracyPercent)}%")
            MetricCard("On-device / cloud agreement", "${"%.1f".format(result.agreementPercent)}%")
            MetricCard("Mean request / response payload", "${"%.1f".format(result.meanRequestBytes)} B / ${"%.1f".format(result.meanResponseBytes)} B")

            Spacer(Modifier.height(18.dp))
            Text("Per-URL results", color = Color(0xFFF3F6FB), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            result.trials.forEachIndexed { index, trial ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF172D4B)),
                    border = BorderStroke(1.dp, Color(0xFF2C4A70))
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("${index + 1}. ${trial.url}", color = Color(0xFFF3F6FB), fontSize = 13.sp)
                        Text(
                            "Expected: ${trial.expected} • Phone: ${trial.localVerdict} • Cloud: ${trial.cloudVerdict}",
                            color = Color(0xFFA8B8CD),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 5.dp)
                        )
                        Text(
                            "Phone ${"%.2f".format(trial.localLatencyMs)} ms • Cloud ${"%.2f".format(trial.cloudLatencyMs)} ms • Payload ${trial.requestPayloadBytes}/${trial.responsePayloadBytes} B",
                            color = Color(0xFF79BFFF),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF172D4B)),
        border = BorderStroke(1.dp, Color(0xFF2C4A70))
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(label, color = Color(0xFFA8B8CD), fontSize = 12.sp)
            Text(value, color = Color(0xFFF3F6FB), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun percentile95(values: List<Double>): Double {
    val sorted = values.sorted()
    val index = (ceil(sorted.size * 0.95).toInt() - 1).coerceIn(sorted.indices)
    return sorted[index]
}
