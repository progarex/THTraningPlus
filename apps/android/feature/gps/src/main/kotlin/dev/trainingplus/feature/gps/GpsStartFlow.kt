package dev.trainingplus.feature.gps

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.model.LibraryWorkout
import kotlinx.coroutines.delay
import java.util.Locale
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

private tailrec fun Context.activity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> if (baseContext === this) null else baseContext.activity()
        else -> null
    }

@SuppressLint("MissingPermission")
@Composable
internal fun GpsStartFlow(
    workout: LibraryWorkout,
    spanish: Boolean,
    model: TrackingViewModel,
    onCancel: () -> Unit,
    onManual: () -> Unit,
    onReady: (acceptedStartAnyway: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val activity = requireNotNull(context.activity()) { "GPS permission flow requires an Activity" }
    val resources = gpsResources(spanish)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val client = remember(context) { LocationServices.getFusedLocationProviderClient(context.applicationContext) }
    val settingsClient = remember(context) { LocationServices.getSettingsClient(context.applicationContext) }
    var stage by rememberSaveable(workout.id) { mutableStateOf("EXPLANATION") }
    var permissionMessage by rememberSaveable { mutableStateOf(R.string.gps_denied) }
    var notificationDenied by rememberSaveable { mutableStateOf(false) }
    var foreground by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var accuracy by remember { mutableStateOf<Float?>(null) }
    var fixAt by remember { mutableStateOf(0L) }
    var waited by remember { mutableStateOf(0) }
    var tick by remember { mutableStateOf(0L) }
    var checking by remember { mutableStateOf(false) }
    val preferences by model.settings.collectAsStateWithLifecycle()
    val failure by model.error.collectAsStateWithLifecycle()
    val request =
        remember {
            LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000)
                .setMinUpdateIntervalMillis(1000).setMinUpdateDistanceMeters(0f).setMaxUpdateDelayMillis(0).build()
        }
    val settingsRequest =
        remember(request) {
            LocationSettingsRequest.Builder().addLocationRequest(request).setAlwaysShow(true).build()
        }
    val resolution =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            checking = false
            if (it.resultCode == Activity.RESULT_OK) {
                checking = true
                settingsClient.checkLocationSettings(settingsRequest)
                    .addOnSuccessListener {
                        checking = false
                        stage = "WARMUP"
                    }
                    .addOnFailureListener { failure ->
                        checking = false
                        stage = "SETTINGS"
                        model.report(failure)
                    }
            } else {
                stage = "SETTINGS"
            }
        }

    fun checkSettings() {
        stage = "SETTINGS"
        checking = true
        settingsClient.checkLocationSettings(settingsRequest)
            .addOnSuccessListener {
                checking = false
                stage = "WARMUP"
            }
            .addOnFailureListener { error ->
                checking = false
                if (error is ResolvableApiException) {
                    try {
                        resolution.launch(IntentSenderRequest.Builder(error.resolution.intentSender).build())
                    } catch (failure: RuntimeException) {
                        model.report(failure)
                    }
                } else {
                    model.report(error)
                }
            }
    }

    fun afterLocation() {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            stage = "NOTIFICATIONS"
        } else {
            checkSettings()
        }
    }
    val notification =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notificationDenied = !granted
            checkSettings()
        }
    val permissions =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                afterLocation()
            } else {
                permissionMessage =
                    when {
                        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ->
                            R.string.gps_approximate
                        !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION) ->
                            R.string.gps_permanent
                        else -> R.string.gps_denied
                    }
                stage = "LOCATION"
            }
        }

    fun requestLocation() {
        model.clearError()
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            afterLocation()
        } else {
            permissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ -> foreground = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(stage, foreground) {
        if (stage == "WARMUP" && foreground) {
            val began = SystemClock.elapsedRealtime()
            waited = 0
            while (true) {
                tick = SystemClock.elapsedRealtime()
                waited = ((tick - began) / 1000).toInt()
                delay(1000)
            }
        }
    }
    DisposableEffect(stage, foreground, client) {
        var callback: LocationCallback? = null
        if (stage == "WARMUP" && foreground) {
            accuracy = null
            fixAt = 0
            if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                val listener =
                    object : LocationCallback() {
                        override fun onLocationResult(result: LocationResult) {
                            result.lastLocation?.let { fix ->
                                val age = SystemClock.elapsedRealtimeNanos() - fix.elapsedRealtimeNanos
                                if (fix.hasAccuracy() && fix.accuracy.isFinite() && fix.accuracy > 0 && age in 0..10_000_000_000L) {
                                    accuracy = fix.accuracy
                                    fixAt = SystemClock.elapsedRealtime()
                                }
                            }
                        }
                    }
                callback = listener
                try {
                    client.requestLocationUpdates(request, listener, Looper.getMainLooper()).addOnFailureListener { model.report(it) }
                } catch (failure: SecurityException) {
                    permissionMessage = R.string.gps_denied
                    stage = "LOCATION"
                    model.report(failure)
                }
            } else {
                permissionMessage = R.string.gps_denied
                stage = "LOCATION"
                model.report(SecurityException("Precise location permission was revoked during warm-up"))
            }
        }
        onDispose {
            callback?.let { listener -> client.removeLocationUpdates(listener).addOnFailureListener { model.report(it) } }
        }
    }
    val reliable = accuracy?.let { it <= 20 && tick - fixAt <= 10_000 } == true
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp).testTag("gps-start-flow"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        when (stage) {
            "EXPLANATION" -> {
                Text(resources.getString(R.string.gps_explanation_title), style = MaterialTheme.typography.headlineMedium)
                Text(resources.getString(R.string.gps_explanation))
                Button(onClick = ::requestLocation, modifier = Modifier.testTag("gps-explanation-continue")) {
                    Text(resources.getString(R.string.gps_continue))
                }
            }
            "LOCATION" -> {
                Text(resources.getString(R.string.gps_precise_title), style = MaterialTheme.typography.headlineSmall)
                Text(resources.getString(permissionMessage))
                if (permissionMessage != R.string.gps_permanent) {
                    Button(onClick = ::requestLocation) { Text(resources.getString(R.string.gps_retry)) }
                }
                OpenTrainingOutlinedButton(onClick = {
                    try {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")),
                        )
                    } catch (failure: RuntimeException) {
                        model.report(failure)
                    }
                }) { Text(resources.getString(R.string.gps_app_settings)) }
                Button(onClick = ::requestLocation) { Text(resources.getString(R.string.gps_continue)) }
            }
            "NOTIFICATIONS" -> {
                Text(resources.getString(R.string.gps_notifications_title), style = MaterialTheme.typography.headlineSmall)
                Text(resources.getString(R.string.gps_notifications_body))
                Button(onClick = { notification.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                    Text(resources.getString(R.string.gps_notifications_request))
                }
                OpenTrainingOutlinedButton(onClick = {
                    notificationDenied = true
                    checkSettings()
                }) {
                    Text(resources.getString(R.string.gps_continue))
                }
            }
            "SETTINGS" -> {
                Text(resources.getString(R.string.gps_location_off))
                if (checking) LinearProgressIndicator()
                Button(onClick = ::checkSettings, enabled = !checking) {
                    Text(resources.getString(R.string.gps_location_settings))
                }
            }
            "WARMUP" -> {
                Text(resources.getString(R.string.gps_waiting), style = MaterialTheme.typography.headlineMedium)
                Text(
                    accuracy?.let { resources.getString(R.string.gps_accuracy, it.toInt()) }
                        ?: resources.getString(R.string.gps_accuracy_unknown),
                    Modifier.testTag("gps-accuracy"),
                )
                Text(resources.getString(R.string.gps_wait_seconds, waited))
                LinearProgressIndicator(progress = { (waited / 30f).coerceIn(0f, 1f) })
                if (notificationDenied) Text(resources.getString(R.string.gps_notifications_denied))
                Button(
                    onClick = { onReady(false) },
                    enabled = foreground && reliable,
                    modifier = Modifier.testTag("gps-ready-start"),
                ) { Text(resources.getString(R.string.gps_start)) }
                if (waited >= 30 && !reliable) {
                    Text(resources.getString(R.string.gps_anyway_warning))
                    OpenTrainingOutlinedButton(
                        onClick = { onReady(true) },
                        enabled = foreground,
                        modifier = Modifier.testTag("gps-start-anyway"),
                    ) {
                        Text(resources.getString(R.string.gps_start_anyway))
                    }
                }
                val power = context.getSystemService(PowerManager::class.java)
                if (!power.isIgnoringBatteryOptimizations(context.packageName) && !preferences.optBoolean("gpsBatteryTipSeen", false)) {
                    Card {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(resources.getString(R.string.gps_battery_title), style = MaterialTheme.typography.titleMedium)
                            Text(resources.getString(R.string.gps_battery_body))
                            val manufacturer = Build.MANUFACTURER.lowercase(Locale.ROOT)
                            val advice =
                                when {
                                    manufacturer in setOf("xiaomi", "redmi", "poco") -> R.string.gps_oem_xiaomi
                                    manufacturer in setOf("huawei", "honor") -> R.string.gps_oem_huawei
                                    manufacturer == "oneplus" -> R.string.gps_oem_oneplus
                                    manufacturer == "samsung" -> R.string.gps_oem_samsung
                                    else -> null
                                }
                            advice?.let { Text(resources.getString(it)) }
                            OpenTrainingOutlinedButton(onClick = {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                } catch (
                                    failure: RuntimeException,
                                ) {
                                    model.report(failure)
                                }
                            }) { Text(resources.getString(R.string.gps_battery_settings)) }
                            OpenTrainingOutlinedButton(onClick = model::batteryTipSeen) { Text(resources.getString(R.string.gps_got_it)) }
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OpenTrainingOutlinedButton(onClick = onCancel) { Text(resources.getString(R.string.gps_cancel)) }
            OpenTrainingOutlinedButton(onClick = onManual) { Text(resources.getString(R.string.gps_manual)) }
        }
    }
}
