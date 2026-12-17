package com.eveningoutpost.dexdrip.modernhome

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.eveningoutpost.dexdrip.Home
import com.eveningoutpost.dexdrip.PhoneKeypadInputActivity
import com.eveningoutpost.dexdrip.SnoozeActivity
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.viewmodel.GlucoMateViewModel
import com.eveningoutpost.dexdrip.nfc.NFControl
import com.eveningoutpost.dexdrip.utilitymodels.CollectionServiceStarter
import com.eveningoutpost.dexdrip.utilitymodels.Pref
import com.eveningoutpost.dexdrip.wearintegration.WatchUpdaterService

/**
 * Fork: the new home screen.
 *
 * It sits on top of xDrip's classic Home rather than replacing it. Home is still the launcher
 * entry and still does its start-up work (licence check, sync service, permission and battery
 * prompts, NFC, first-run guidance); once that's done it hands over to this screen. Back leaves
 * the app instead of revealing Home underneath, and More > Open the classic xDrip screen brings
 * Home back with every original feature.
 */
class ModernHomeActivity : ComponentActivity() {

    private val homeVm: HomeViewModel by viewModels()
    private val gmVm: GlucoMateViewModel by viewModels()

    // Location lets Bluetooth find the sensor here (as LocationHelper asks for). Once answered,
    // restart collection so it can use it, as xDrip does after its own request.
    private val bluetoothPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            try { CollectionServiceStarter.restartCollectionServiceBackground() } catch (e: Exception) { android.util.Log.e(TAG, "Restart collection", e) }
        }
        homeVm.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try { enableEdgeToEdge() } catch (_: Exception) {}
        val actions = HomeActions(
            open = ::open,
            snooze = { open(Intent(this, SnoozeActivity::class.java)) },
            quickEntry = { open(Intent(this, PhoneKeypadInputActivity::class.java)) },
            classicOnce = { showClassic(this) },
            classicAlways = { Pref.setBoolean(PREF_ENABLED, false); showClassic(this) },
            leave = { moveTaskToBack(true) },
            allowBackground = ::askToRunInBackground,
            allowBluetoothPermission = { bluetoothPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION) },
        )
        setContent {
            GlucoMateTheme {
                Surface(Modifier.fillMaxSize(), color = GlucoMateTheme.colors.background) {
                    HomeShell(homeVm, gmVm, actions)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        homeVm.start()
        try { NFControl.initNFC(this, false) } catch (e: Exception) { android.util.Log.e(TAG, "NFC set-up", e) } // as Home does, for Libre scans
    }

    override fun onPause() {
        homeVm.stop()
        try { NFControl.initNFC(this, true) } catch (e: Exception) { android.util.Log.e(TAG, "NFC stop", e) }
        super.onPause()
    }

    /** Android's own "stop optimising battery usage?" prompt, as classic xDrip asks for. */
    @SuppressLint("BatteryLife")
    private fun askToRunInBackground() {
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            // some phones don't offer the prompt: open the list instead
            open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "That screen isn't available", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val TAG = "ModernHome"

        /** Setting: open the new home screen instead of the classic one (default on). */
        const val PREF_ENABLED = "modern_home_enabled"

        /** Extra on an intent to Home: show the classic screen this time. */
        const val EXTRA_CLASSIC = "fork_show_classic_home"

        /** Requests that need the classic screen's own dialogs, from Home.processIncomingBundle. */
        private val CLASSIC_REQUESTS = setOf(
            Home.START_SPEECH_RECOGNITION, Home.START_TEXT_RECOGNITION, Home.CREATE_TREATMENT_NOTE,
            Home.BLOOD_TEST_ACTION, Home.HOME_FULL_WAKEUP, Home.GCM_RESOLUTION_ACTIVITY,
            Home.SNOOZE_CONFIRM_DIALOG, Home.SHOW_NOTIFICATION, Home.BLUETOOTH_METER_CALIBRATION,
            "choice-intent", // Fork: CompatibleApps' and DexResetHelper's question dialogs, or they open hidden
            Home.ACTIVITY_SHOWCASE_INFO, WatchUpdaterService.WEARABLE_VOICE_PAYLOAD,
            WatchUpdaterService.WEARABLE_APPROVE_TREATMENT, WatchUpdaterService.WEARABLE_CANCEL_TREATMENT,
        )

        @JvmStatic
        fun isEnabled(): Boolean = Pref.getBoolean(PREF_ENABLED, true)

        /**
         * Called by Home once it has started (and again when it is reopened). Opens the new
         * screen, from the very first launch, unless: it is switched off, the licence hasn't
         * been accepted, the intent asks for the classic screen, or the intent carries a request
         * Home must handle itself. Before the first reading, Today shows what's left to set up.
         * @return true if the new screen was opened
         */
        @JvmStatic
        fun handOff(home: Activity, intent: Intent?, licenceAccepted: Boolean): Boolean {
            if (!licenceAccepted || !isEnabled()) return false
            if (intent?.getBooleanExtra(EXTRA_CLASSIC, false) == true) return false
            val keys = intent?.extras?.keySet().orEmpty()
            if (keys.any { it in CLASSIC_REQUESTS }) return false
            return try {
                home.startActivity(Intent(home, ModernHomeActivity::class.java))
                true
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Could not open the new home screen", e)
                false
            }
        }

        /** Bring the classic Home to the front (it is below this screen) and show it. */
        @JvmStatic
        fun showClassic(from: Activity) {
            from.startActivity(Intent(from, Home::class.java)
                .putExtra(EXTRA_CLASSIC, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            if (from is ModernHomeActivity) from.finish()
        }
    }
}
