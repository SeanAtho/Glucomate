package com.eveningoutpost.dexdrip;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

import androidx.activity.ComponentActivity;

import com.eveningoutpost.dexdrip.models.ActiveBgAlert;
import com.eveningoutpost.dexdrip.models.AlertType;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.modernhome.alerts.SnoozeHost;
import com.eveningoutpost.dexdrip.services.MissedReadingService;
import com.eveningoutpost.dexdrip.utilitymodels.Notifications;

import java.util.Date;

import static com.eveningoutpost.dexdrip.xdrip.gs;

/**
 * Snooze the sounding alert, or turn all, low or high alerts off for a while.
 * <p>
 * Fork: the screen is drawn in the new home screen's style by {@link SnoozeHost}; the snooze
 * logic and the statics other parts of xDrip use are unchanged and stay here.
 */
public class SnoozeActivity extends ComponentActivity {

    // Snooze types supported by this class
    public enum SnoozeType {
        ALL_ALERTS("alerts_disabled_until"),
        LOW_ALERTS("low_alerts_disabled_until"),
        HIGH_ALERTS("high_alerts_disabled_until")
        ;

        private final String prefKey;
        SnoozeType(String prefKey) {
            this.prefKey = prefKey;
        }

        public String getPrefKey() {
            return prefKey;
        }
    }

    /**
     * Snoozes a given type for the specified number of minutes.
     */
    public static void snoozeForType(long minutes, SnoozeType disableType, SharedPreferences prefs) {
        if (minutes == -1) {
            minutes = infiniteSnoozeValueInMinutes;
        }
        long disableUntil = new Date().getTime() + minutes * 1000 * 60;

        prefs.edit().putLong(disableType.getPrefKey(), disableUntil).apply();

        //check if active bg alert exists and delete it depending on type of alert
        ActiveBgAlert aba = ActiveBgAlert.getOnly();
        if (aba != null) {
            AlertType activeBgAlert = ActiveBgAlert.alertTypegetOnly();
            if (disableType == SnoozeType.ALL_ALERTS
                    || (activeBgAlert != null && activeBgAlert.above && disableType == SnoozeType.HIGH_ALERTS)
                    || (activeBgAlert != null && !activeBgAlert.above && disableType == SnoozeType.LOW_ALERTS)
            ) {
                //active bg alert exists which is a type that is being disabled so let's remove it completely from the database
                ActiveBgAlert.ClearData();
            }
        }

        if (disableType == SnoozeType.ALL_ALERTS) {
            //disabling all , after the Snooze time set, all alarms will be re-enabled, inclusive low and high bg alarms
            prefs.edit().putLong(SnoozeType.HIGH_ALERTS.getPrefKey(), 0).apply();
            prefs.edit().putLong(SnoozeType.LOW_ALERTS.getPrefKey(), 0).apply();
        }
        recheckAlerts();
    }

    public static final long infiniteSnoozeValueInMinutes = 5256000;//10 years
    public static final int[] snoozeValues = new int[]{10, 15, 20, 30, 40, 50, 60, 75, 90, 120, 150, 180, 240, 300, 360, 420, 480, 540, 600, 720};

    /** Position in {@link #snoozeValues} of the given minutes, or of the next shorter value. */
    public static int getSnoozeLocation(int time) {
        for (int i = 0; i < snoozeValues.length; i++) {
            if (time == snoozeValues[i]) {
                return i;
            } else if (time < snoozeValues[i]) {
                // we are in the middle of two, return the smaller
                if (i == 0) {
                    return 0;
                }
                return i - 1;
            }
        }
        return snoozeValues.length - 1;
    }

    public static String getNameFromTime(int time) {
        if (time < 120) {
            return time + " " + gs(R.string.unit_minutes);
        }
        return (time / 60.0) + " " + gs(R.string.unit_hours);
    }

    public static int getTimeFromSnoozeValue(int pickedNumber) {
        return snoozeValues[pickedNumber];
    }

    public static int getDefaultSnooze(boolean above) {
        if (above) {
            return 120;
        }
        return 35;
    }

    public static void recheckAlerts() {
        Notifications.start();
        JoH.startService(MissedReadingService.class); // TODO this should be rate limited or similar as it is polled in various locations leading to excessive cpu
    }

    private SnoozeHost host;

    @Override
    protected void attachBaseContext(final Context baseContext) {
        super.attachBaseContext(xdrip.getLangContext(baseContext));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        host = new SnoozeHost(this);
        host.attach();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && host != null) {
            host.reload();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (host != null) host.reload();
    }
}
