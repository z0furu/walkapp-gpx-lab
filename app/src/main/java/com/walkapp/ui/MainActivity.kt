package com.walkapp.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.walkapp.AppGraph
import com.walkapp.geo.FusedLocationSource
import kotlinx.coroutines.flow.update
import org.osmdroid.config.Configuration

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private var locationGranted by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.init(applicationContext)
        if (savedInstanceState == null && (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) {
            handleIntent(intent)
        }
        Configuration.getInstance().load(
            applicationContext,
            getSharedPreferences("osmdroid", MODE_PRIVATE),
        )
        Configuration.getInstance().apply {
            osmdroidBasePath = filesDir.resolve("osmdroid").apply { mkdirs() }
            osmdroidTileCache = cacheDir.resolve("tiles").apply { mkdirs() }
        }
        Configuration.getInstance().userAgentValue = "com.walkapp"
        locationGranted = hasLocationPermission()

        setContent {
            MaterialTheme {
                val locationSource = remember { FusedLocationSource(this@MainActivity) }
                val launcher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions(),
                ) { locationGranted = hasLocationPermission() }

                LaunchedEffect(Unit) {
                    val perms = mutableListOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    )
                    if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
                    launcher.launch(perms.toTypedArray())
                }
                LaunchedEffect(locationGranted) {
                    if (locationGranted) vm.locate(locationSource::last, locationSource::current, addAsFirstPoint = true)
                }
                LaunchedEffect(Unit) {
                    vm.favorites.collect { ShortcutPublisher.publish(applicationContext, it) }
                }

                MapScreen(
                    vm,
                    permissionGranted = locationGranted,
                    onLocate = { vm.locate(locationSource::last, locationSource::current, addAsFirstPoint = false) },
                )

                val walkState by vm.repository.state.collectAsState()
                if (walkState.error == "MOCK_NOT_ALLOWED") {
                    MockSetupDialog(onDismiss = {
                        vm.repository.state.update { it.copy(error = null) }
                    })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        AppGraph.dailySteps.refresh()
        locationGranted = hasLocationPermission()
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val lat = if (intent.hasExtra(FavoriteShortcuts.EXTRA_LAT)) {
            intent.getDoubleExtra(FavoriteShortcuts.EXTRA_LAT, Double.NaN)
        } else {
            null
        }
        val lon = if (intent.hasExtra(FavoriteShortcuts.EXTRA_LON)) {
            intent.getDoubleExtra(FavoriteShortcuts.EXTRA_LON, Double.NaN)
        } else {
            null
        }
        val name = intent.getStringExtra(FavoriteShortcuts.EXTRA_NAME)
        FavoriteShortcuts.parse(intent.action, lat, lon, name)?.let(vm::onShortcutJump)

        when (
            val r = SharedIntent.parse(
                intent.action,
                intent.dataString,
                intent.type,
                intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
                intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString(),
            )
        ) {
            is SharedIntentResult.Location -> vm.onSharedLocation(r.value)
            SharedIntentResult.Failed -> vm.onSharedLocationFailed()
            SharedIntentResult.NotShare -> Unit
        }
    }

    private fun hasLocationPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
}
