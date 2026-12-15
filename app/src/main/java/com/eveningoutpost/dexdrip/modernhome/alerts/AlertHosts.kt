package com.eveningoutpost.dexdrip.modernhome.alerts

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.eveningoutpost.dexdrip.EditAlertActivity
import com.eveningoutpost.dexdrip.Home
import com.eveningoutpost.dexdrip.R
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.models.JoH
import kotlinx.coroutines.delay

/*
 * Fork: SnoozeActivity, AlertList and EditAlertActivity keep their names, statics and intents
 * (notifications, widgets, Tasker and the menus all open them) and hand their screen to these
 * hosts, which draw it in the new style and call the same alert code the classic screens did.
 */

private const val TAG = "AlertHosts"

private fun ComponentActivity.edgeToEdge() {
    try { enableEdgeToEdge() } catch (_: Exception) {}
}

private fun ComponentActivity.toast(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()

/** The snooze screen. */
class SnoozeHost(private val activity: ComponentActivity) {
    private var state by mutableStateOf(SnoozeModel.load(activity))

    fun attach() {
        activity.edgeToEdge()
        activity.setContent {
            GlucoMateTheme {
                Surface(Modifier.fillMaxSize(), color = GlucoMateTheme.colors.background) {
                    LaunchedEffect(Unit) { while (true) { delay(30_000); reload() } } // minutes-left stay current
                    SnoozeScreen(
                        state = state,
                        onBack = { activity.finish() },
                        onSnooze = { minutes ->
                            // as before: if an alert is still active afterwards, go to the home screen
                            if (SnoozeModel.snoozeActive(activity, minutes)) activity.startActivity(Intent(activity, Home::class.java))
                            activity.finish()
                        },
                        onTurnOff = { type, minutes -> SnoozeModel.turnOff(activity, type, minutes); reload() },
                        onTurnOn = { type -> SnoozeModel.turnOn(activity, type); reload() },
                        onRemoteSnooze = { SnoozeModel.remoteSnooze(activity); reload() },
                    )
                }
            }
        }
    }

    fun reload() {
        state = SnoozeModel.load(activity)
    }
}

/** The glucose alert list. */
class AlertListHost(private val activity: ComponentActivity) {
    private var lows by mutableStateOf(emptyList<AlertRow>())
    private var highs by mutableStateOf(emptyList<AlertRow>())
    private var noActiveLow by mutableStateOf(false)
    private var warn by mutableStateOf(false)

    // registered in onCreate, as the result API requires
    private val editor: ActivityResultLauncher<Intent> =
        activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            reload()
            // as before: after a change, warn if no low alert is left on
            if (result.resultCode == Activity.RESULT_OK && !AlertListModel.activeLowExists()) warn = true
        }

    fun attach() {
        reload()
        activity.edgeToEdge()
        activity.setContent {
            GlucoMateTheme {
                Surface(Modifier.fillMaxSize(), color = GlucoMateTheme.colors.background) {
                    AlertListScreen(lows, highs, if (usingMgdl(activity)) "mg/dL" else "mmol/L", noActiveLow,
                        onBack = { activity.finish() },
                        onEdit = { uuid -> open(Intent(activity, EditAlertActivity::class.java).putExtra("uuid", uuid)) },
                        onAdd = { above -> open(Intent(activity, EditAlertActivity::class.java).putExtra("above", above.toString())) })
                    if (warn) {
                        ConfirmDialog(activity.getString(R.string.alert_warning), activity.getString(R.string.no_active_low_alert_warning),
                            confirmLabel = activity.getString(R.string.ok), dismissLabel = "",
                            onConfirm = { warn = false }, onDismiss = { warn = false })
                    }
                }
            }
        }
    }

    private fun open(intent: Intent) {
        com.eveningoutpost.dexdrip.xdrip.checkForcedEnglish(com.eveningoutpost.dexdrip.xdrip.getAppContext())
        editor.launch(intent)
    }

    fun reload() {
        lows = AlertListModel.rows(activity, false)
        highs = AlertListModel.rows(activity, true)
        noActiveLow = !AlertListModel.activeLowExists()
    }
}

/** The glucose alert editor. */
class AlertEditorHost(private val activity: ComponentActivity) {
    private var form by mutableStateOf<EditorForm?>(null)
    private var soundName by mutableStateOf("")

    private val ringtone: ActivityResultLauncher<Intent> =
        activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
            @Suppress("DEPRECATION")
            val uri: Uri? = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (uri != null) setSound(uri.toString(), AlertListModel.soundName(uri.toString())) // "Silent" picks nothing, as before
        }

    private val file: ActivityResultLauncher<Intent> =
        activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
            try {
                val uri = result.data?.data ?: return@registerForActivityResult
                activity.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val shown = displayName(uri) ?: uri.path
                setSound(uri.toString(), AlertListModel.soundName(shown))
            } catch (e: Exception) {
                JoH.static_toast_long(activity.getString(R.string.problem_with_sound) + " " + e.message)
            }
        }

    // The classic editor asked for storage access before opening the file chooser. The chooser
    // itself works without it, so it opens either way; the permission still helps with older
    // sound paths and ringtones stored as files.
    private val storage: ActivityResultLauncher<String> =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { chooseFile() }

    /** False if the alert asked for no longer exists (the activity then closes, as before). */
    fun attach(): Boolean {
        val loaded = AlertEditorModel.load(activity, activity.intent.getStringExtra("uuid"), activity.intent.getStringExtra("above"))
        if (loaded == null) {
            Log.wtf(TAG, "Error editing alert, when that alert does not exist...")
            activity.setResult(Activity.RESULT_CANCELED, Intent())
            activity.finish()
            return false
        }
        form = loaded
        soundName = AlertListModel.soundName(loaded.audioPath)
        activity.edgeToEdge()
        activity.setContent {
            GlucoMateTheme {
                Surface(Modifier.fillMaxSize(), color = GlucoMateTheme.colors.background) {
                    val f = form ?: return@Surface
                    AlertEditorScreen(
                        form = f,
                        unit = if (usingMgdl(activity)) "mg/dL" else "mmol/L",
                        soundName = soundName,
                        onChange = { form = it },
                        onBack = { activity.finish() },
                        onSave = {
                            val problem = AlertEditorModel.save(activity, f)
                            if (problem != null) activity.toast(problem)
                            else { activity.setResult(Activity.RESULT_OK, Intent()); activity.finish() }
                            problem == null
                        },
                        onTest = { AlertEditorModel.test(activity, f)?.let { activity.toast(it) } },
                        onDelete = {
                            f.uuid?.let { AlertEditorModel.remove(activity, it) }
                            activity.setResult(Activity.RESULT_OK, Intent())
                            activity.finish()
                        },
                        onPreSnooze = { minutes -> f.uuid?.let { AlertEditorModel.preSnooze(activity, it, minutes) } },
                        onPickSound = { source ->
                            when (source) {
                                SoundSource.SYSTEM -> ringtone.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, activity.getString(R.string.select_tone_for_alerts))
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL))
                                SoundSource.FILE ->
                                    if (ContextCompat.checkSelfPermission(activity, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) chooseFile()
                                    else storage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                SoundSource.XDRIP_DEFAULT -> setSound("", AlertListModel.soundName(""))
                            }
                        },
                    )
                }
            }
        }
        return true
    }

    private fun setSound(path: String, shown: String) {
        form = form?.copy(audioPath = path)
        soundName = shown
    }

    private fun chooseFile() {
        try {
            file.launch(Intent.createChooser(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*"),
                activity.getString(R.string.select_file_for_alert)))
        } catch (e: Exception) {
            JoH.static_toast_long(activity.getString(R.string.problem_with_sound) + " " + e.message)
        }
    }

    /** EditAlertActivity.getDisplayNameFromURI */
    private fun displayName(uri: Uri): String? {
        val title = JoH.getFieldFromURI(MediaStore.Audio.Media.TITLE, uri)
        if (title == null || uri.toString().endsWith(title)) return JoH.getFieldFromURI(MediaStore.Audio.Media.DISPLAY_NAME, uri)
        return title
    }
}
