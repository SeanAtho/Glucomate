package com.eveningoutpost.dexdrip.modernhome.alerts

import android.content.Intent
import androidx.preference.PreferenceManager
import com.eveningoutpost.dexdrip.AlertList
import com.eveningoutpost.dexdrip.EditAlertActivity
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig
import com.eveningoutpost.dexdrip.SnoozeActivity
import com.eveningoutpost.dexdrip.models.AlertType
import com.eveningoutpost.dexdrip.xdrip
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment

/**
 * Fork: the three alert screens open in their new form, and the editor saves through the same
 * AlertType calls, with the same checks, as the classic one.
 */
class AlertScreensTest : RobolectricTestWithConfig() {

    private val ctx get() = xdrip.getAppContext()

    @Before
    override fun setUp() {
        super.setUp()
        xdrip.setContextAlways(RuntimeEnvironment.application)
        PreferenceManager.getDefaultSharedPreferences(ctx).edit().clear().commit()
        AlertType.remove_all()
    }

    @After
    fun tearDown() {
        AlertType.remove_all()
    }

    private fun units(u: String) = PreferenceManager.getDefaultSharedPreferences(ctx).edit().putString("units", u).commit()

    // ----- the screens open -----

    /** Opens the screen, checks it stayed open, then closes it so it doesn't linger in memory. */
    private fun <T : android.app.Activity> opens(type: Class<T>, intent: Intent? = null) {
        val controller = if (intent == null) Robolectric.buildActivity(type) else Robolectric.buildActivity(type, intent)
        controller.setup()
        assertThat(controller.get().isFinishing).isFalse()
        controller.pause().stop().destroy()
    }

    @Test fun `snooze screen opens`() {
        opens(SnoozeActivity::class.java)
    }

    @Test fun `alert list opens`() {
        AlertType.add_alert("t-low", "Low", false, 72.0, true, 1, null, 0, 0, true, true, 20, true, true)
        opens(AlertList::class.java)
    }

    @Test fun `editor opens for a new alert and for an existing one`() {
        opens(EditAlertActivity::class.java, Intent(ctx, EditAlertActivity::class.java).putExtra("above", "true"))

        AlertType.add_alert("t-high", "High", true, 200.0, true, 1, "", 0, 0, true, true, 0, true, true)
        opens(EditAlertActivity::class.java, Intent(ctx, EditAlertActivity::class.java).putExtra("uuid", "t-high"))
    }

    @Test fun `editor closes if the alert is gone, as before`() {
        val a = Robolectric.buildActivity(EditAlertActivity::class.java,
            Intent(ctx, EditAlertActivity::class.java).putExtra("uuid", "missing")).create().get()
        assertThat(a.isFinishing).isTrue()
    }

    // ----- editor model -----

    @Test fun `a new low alert starts with the classic defaults`() {
        val f = AlertEditorModel.load(ctx, null, "false")!!
        assertThat(f.above).isFalse()
        assertThat(f.allDay).isTrue()
        assertThat(f.reraise).isEqualTo("1")
        assertThat(f.defaultSnooze).isEqualTo(SnoozeActivity.getDefaultSnooze(false))
        assertThat(f.overrideSilent).isTrue()
        assertThat(f.forceSpeaker).isTrue()
        assertThat(f.vibrate).isTrue()
        assertThat(f.audioPath).isEmpty()
    }

    @Test fun `a stored snooze of 0 shows the default instead`() {
        AlertType.add_alert("t-high", "High", true, 200.0, true, 1, "", 0, 0, true, true, 0, true, true)
        assertThat(AlertEditorModel.load(ctx, "t-high", null)!!.defaultSnooze).isEqualTo(120)
    }

    @Test fun `saving in mmol stores mg per dL`() {
        units("mmol")
        val f = AlertEditorModel.load(ctx, null, "false")!!.copy(name = "Low", threshold = "4.0", reraise = "5")
        assertThat(AlertEditorModel.save(ctx, f)).isNull()
        val saved = AlertType.getAll(false).single()
        assertThat(saved.threshold).isWithin(0.6).of(72.0)
        assertThat(saved.minutes_between).isEqualTo(5)
        assertThat(saved.default_snooze).isEqualTo(35)
        assertThat(saved.all_day).isTrue()
        assertThat(saved.active).isTrue()
    }

    @Test fun `saving refuses what the classic editor refused`() {
        units("mgdl")
        val base = AlertEditorModel.load(ctx, null, "false")!!.copy(name = "Low", threshold = "70")
        assertThat(AlertEditorModel.save(ctx, base.copy(threshold = "abc"))).isNotNull()
        assertThat(AlertEditorModel.save(ctx, base.copy(threshold = "20"))).isNotNull()
        assertThat(AlertEditorModel.save(ctx, base.copy(reraise = "0"))).isNotNull()
        assertThat(AlertEditorModel.save(ctx, base.copy(reraise = "35"))).isNotNull()
        assertThat(AlertEditorModel.save(ctx, base.copy(allDay = false, startHour = 8, startMinute = 0, endHour = 8, endMinute = 0))).isNotNull()
        assertThat(AlertType.getAll(false)).isEmpty()

        assertThat(AlertEditorModel.save(ctx, base)).isNull()
        // a second active low at the same level, at the same time, is refused
        assertThat(AlertEditorModel.save(ctx, base.copy(name = "Again"))).isNotNull()
        // but allowed if it's switched off
        assertThat(AlertEditorModel.save(ctx, base.copy(name = "Spare", disabled = true))).isNull()
        assertThat(AlertType.getAll(false)).hasSize(2)
    }

    @Test fun `editing keeps the same alert`() {
        units("mgdl")
        AlertType.add_alert("t-low", "Low", false, 72.0, true, 1, "", 0, 0, true, true, 20, true, true)
        val f = AlertEditorModel.load(ctx, "t-low", null)!!
        assertThat(f.threshold).isEqualTo("72")
        assertThat(AlertEditorModel.save(ctx, f.copy(threshold = "70", name = "Lower"))).isNull()
        val saved = AlertType.getAll(false).single()
        assertThat(saved.uuid).isEqualTo("t-low")
        assertThat(saved.name).isEqualTo("Lower")
        assertThat(saved.threshold).isEqualTo(70.0)
    }

    @Test fun `deleting removes the alert`() {
        AlertType.add_alert("t-low", "Low", false, 72.0, true, 1, "", 0, 0, true, true, 20, true, true)
        AlertEditorModel.remove(ctx, "t-low")
        assertThat(AlertType.get_alert("t-low")).isNull()
    }

    // ----- list and snooze models -----

    @Test fun `list rows describe each alert`() {
        units("mgdl")
        AlertType.add_alert("t-low", "Night low", false, 72.0, false, 1, "", AlertRules.toTime(22, 0), AlertRules.toTime(7, 0), false, true, 20, true, false)
        val row = AlertListModel.rows(ctx, false).single()
        assertThat(row.name).isEqualTo("Night low")
        assertThat(row.threshold).isEqualTo("72")
        assertThat(row.active).isFalse()
        assertThat(row.sound).isEqualTo("GlucoMate default")
        assertThat(row.time).contains("–")
        assertThat(AlertListModel.activeLowExists()).isFalse()
    }

    @Test fun `turning low alerts off and on again`() {
        SnoozeModel.turnOff(ctx, SnoozeActivity.SnoozeType.LOW_ALERTS, 60)
        assertThat(SnoozeModel.load(ctx).lowOff).isTrue()
        assertThat(SnoozeModel.load(ctx).highOff).isFalse()
        SnoozeModel.turnOn(ctx, SnoozeActivity.SnoozeType.LOW_ALERTS)
        assertThat(SnoozeModel.load(ctx).lowOff).isFalse()
    }

    @Test fun `turning all alerts off clears separate low and high`() {
        SnoozeModel.turnOff(ctx, SnoozeActivity.SnoozeType.HIGH_ALERTS, 60)
        SnoozeModel.turnOff(ctx, SnoozeActivity.SnoozeType.ALL_ALERTS, SnoozeActivity.infiniteSnoozeValueInMinutes)
        val s = SnoozeModel.load(ctx)
        assertThat(s.allOff).isTrue()
        assertThat(s.highOff).isFalse()
        assertThat(SnoozeModel.isIndefinite(s.allUntil, s.now)).isTrue()
    }
}
