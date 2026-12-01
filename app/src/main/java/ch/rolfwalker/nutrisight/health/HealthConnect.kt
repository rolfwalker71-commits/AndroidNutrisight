package ch.rolfwalker.nutrisight.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Health Connect client, availability and permissions (the HKHealthStore part of HealthKitManager.swift). */
object HealthConnect {
    const val PROVIDER = "com.google.android.apps.healthdata"

    val writePermissions: Set<String> = setOf(
        HealthPermission.getWritePermission(NutritionRecord::class),
        HealthPermission.getWritePermission(HydrationRecord::class),
        HealthPermission.getWritePermission(WeightRecord::class),
    )

    val readPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(HeightRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(BasalMetabolicRateRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class),
        HealthPermission.getReadPermission(BodyFatRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
    )

    fun sdkStatus(context: Context): Int = runCatching { HealthConnectClient.getSdkStatus(context, PROVIDER) }
        .getOrDefault(HealthConnectClient.SDK_UNAVAILABLE)

    fun isAvailable(context: Context): Boolean = sdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    /** Health Connect is missing or outdated, but can be installed from the Play Store (Android 13 and older). */
    fun needsInstall(context: Context): Boolean = sdkStatus(context) == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED

    fun client(context: Context): HealthConnectClient? =
        if (isAvailable(context)) runCatching { HealthConnectClient.getOrCreate(context, PROVIDER) }.getOrNull() else null

    /** All permissions the app asks for, including background and history reading when the device supports them. */
    fun requestedPermissions(context: Context): Set<String> {
        val client = client(context) ?: return readPermissions + writePermissions
        val extra = mutableSetOf<String>()
        runCatching {
            if (client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE)
                extra += HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND
            if (client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE)
                extra += HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY
        }
        return readPermissions + writePermissions + extra
    }

    suspend fun granted(context: Context): Set<String> {
        val client = client(context) ?: return emptySet()
        return runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
    }

    private val requestLock = Mutex()
    internal var pendingRequest: Set<String> = emptySet()
    internal var pendingResult: CompletableDeferred<Set<String>>? = null

    /**
     * Shows the Health Connect permission screen (through [HealthPermissionActivity], works from any context)
     * and returns the granted permissions afterwards.
     */
    suspend fun requestPermissions(context: Context): Set<String> = requestLock.withLock {
        if (!isAvailable(context)) return emptySet()
        val wanted = requestedPermissions(context)
        val already = granted(context)
        if (already.containsAll(wanted)) return already
        val deferred = CompletableDeferred<Set<String>>()
        pendingRequest = wanted
        pendingResult = deferred
        context.startActivity(Intent(context, HealthPermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        deferred.await()
        pendingResult = null
        granted(context)
    }

    /** Opens the Health Connect settings (permissions of this app). */
    fun openSettings(context: Context) {
        val intents = listOf(
            Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS").putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName),
            Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS),
        )
        for (i in intents) {
            if (runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
    }

    /** Play Store page of Health Connect (install/update on Android 13 and older). */
    fun openInstall(context: Context) {
        val uri = Uri.parse("market://details?id=$PROVIDER&url=healthconnect%3A%2F%2Fonboarding")
        val ok = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.android.vending").putExtra("overlay", true)
                .putExtra("callerId", context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!ok) runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$PROVIDER")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/** Invisible activity that runs the Health Connect permission contract and reports back to [HealthConnect.requestPermissions]. */
class HealthPermissionActivity : ComponentActivity() {
    private lateinit var launcher: ActivityResultLauncher<Set<String>>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        launcher = registerForActivityResult(PermissionController.createRequestPermissionResultContract(HealthConnect.PROVIDER)) { granted ->
            HealthConnect.pendingResult?.complete(granted)
            finish()
        }
        if (savedInstanceState == null) {
            val wanted = HealthConnect.pendingRequest
            if (wanted.isEmpty() || HealthConnect.pendingResult == null) { finish(); return }
            runCatching { launcher.launch(wanted) }.onFailure {
                HealthConnect.pendingResult?.complete(emptySet())
                finish()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Closed without a result (e.g. back pressed before the contract returned).
        if (isFinishing) HealthConnect.pendingResult?.let { if (!it.isCompleted) it.complete(emptySet()) }
    }
}
