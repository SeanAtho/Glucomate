package com.eveningoutpost.dexdrip;

import android.content.Context;
import android.os.Bundle;

import androidx.activity.ComponentActivity;

import com.eveningoutpost.dexdrip.modernhome.alerts.AlertListHost;

/**
 * The glucose alert list: low and high alerts, tap one to change it, or add one.
 * <p>
 * Fork: drawn in the new home screen's style by {@link AlertListHost}, which opens
 * {@link EditAlertActivity} with the same "uuid" / "above" extras as before.
 */
public class AlertList extends ComponentActivity {

    private AlertListHost host;

    @Override
    protected void attachBaseContext(final Context baseContext) {
        super.attachBaseContext(xdrip.getLangContext(baseContext));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        xdrip.checkForcedEnglish(xdrip.getAppContext());
        super.onCreate(savedInstanceState);
        host = new AlertListHost(this);
        host.attach();
    }

    @Override
    protected void onResume() {
        xdrip.checkForcedEnglish(xdrip.getAppContext());
        super.onResume();
        if (host != null) host.reload();
    }
}
