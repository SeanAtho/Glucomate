package com.eveningoutpost.dexdrip;

import android.content.Context;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.format.DateFormat;

import androidx.activity.ComponentActivity;

import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.UserError.Log;
import com.eveningoutpost.dexdrip.modernhome.alerts.AlertEditorHost;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;

import java.text.DecimalFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Create or change a glucose alert. Extras: "uuid" to edit an alert, or "above" ("true" /
 * "false") for a new high or low alert.
 * <p>
 * Fork: drawn in the new home screen's style by {@link AlertEditorHost}; the save, test and
 * delete rules moved unchanged to modernhome.alerts (AlertRules, AlertEditorModel). The
 * formatting statics other parts of xDrip use stay here.
 */
public class EditAlertActivity extends ComponentActivity {

    private static final String TAG = "EditAlertActivity";

    @Override
    protected void attachBaseContext(final Context baseContext) {
        super.attachBaseContext(xdrip.getLangContext(baseContext));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        xdrip.checkForcedEnglish(xdrip.getAppContext());
        super.onCreate(savedInstanceState);
        new AlertEditorHost(this).attach();
    }

    @Override
    protected void onResume() {
        xdrip.checkForcedEnglish(xdrip.getAppContext());
        super.onResume();
    }

    public static DecimalFormat getNumberFormatter(boolean doMgdl) {
        DecimalFormat df = new DecimalFormat("#");
        if (doMgdl) {
            df.setMaximumFractionDigits(0);
            df.setMinimumFractionDigits(0);
        } else {
            df.setMaximumFractionDigits(1);
            df.setMinimumFractionDigits(1);
        }

        return df;
    }

    public static String unitsConvert2Disp(boolean doMgdl, double threshold) {
        DecimalFormat df = getNumberFormatter(doMgdl);
        if (doMgdl)
            return df.format(threshold);

        return df.format(threshold / Constants.MMOLL_TO_MGDL);
    }

    public static String timeFormatString(Context context, int hour, int minute) {
        SimpleDateFormat timeFormat24 = new SimpleDateFormat("HH:mm");
        String selected = hour + ":" + ((minute < 10) ? "0" : "") + minute;
        if (!DateFormat.is24HourFormat(context)) {
            try {
                Date date = timeFormat24.parse(selected);
                SimpleDateFormat timeFormat12 = new SimpleDateFormat("hh:mm aa");
                return timeFormat12.format(date);
            } catch (final ParseException e) {
                e.printStackTrace();
            }
        }
        return selected;
    }

    public static boolean isPathRingtone(Context context, String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        Ringtone ringtone = RingtoneManager.getRingtone(context, Uri.parse(path));
        return ringtone != null;
    }

    /** A short name for an alert's sound: "GlucoMate default", a ringtone's title or a file name. */
    public static String shortPath(final String path) {
        if (path == null) {
            return "";
        }
        if (path.length() == 0) {
            return "GlucoMate default";
        }
        if (path.startsWith("content:")) {
            final String result = getDisplayNameFromURI(Uri.parse(path));
            if (result != null) return result;
        }
        // This may not actually be used anymore
        if (isPathRingtone(xdrip.getAppContext(), path)) {
            final Ringtone ringtone = RingtoneManager.getRingtone(xdrip.getAppContext(), Uri.parse(path));
            // Just verified that the ringtone exists... not checking for null
            final String result = ringtone.getTitle(xdrip.getAppContext());
            Log.d(TAG, "Ringtone title: " + result);
            return result;
        }

        String[] segments = path.split("/");
        if (segments.length > 1) {
            return segments[segments.length - 1];
        }
        return path;
    }

    private static String getDisplayNameFromURI(final Uri contentUri) {
        final String title = JoH.getFieldFromURI(MediaStore.Audio.Media.TITLE, contentUri);
        if (title == null || contentUri.toString().endsWith(title)) {
            return JoH.getFieldFromURI(MediaStore.Audio.Media.DISPLAY_NAME, contentUri);
        }
        return title;
    }
}
