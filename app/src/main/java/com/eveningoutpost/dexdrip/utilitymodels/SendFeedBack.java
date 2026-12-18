package com.eveningoutpost.dexdrip.utilitymodels;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;

import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.Toast;

import com.eveningoutpost.dexdrip.BaseAppCompatActivity;
import com.eveningoutpost.dexdrip.BuildConfig;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.watch.thinjam.BlueJayEntry;
import com.eveningoutpost.dexdrip.utils.framework.GzipRequestInterceptor;
import okhttp3.FormBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import static com.eveningoutpost.dexdrip.utils.DexCollectionType.getBestCollectorHardwareName;
import static com.eveningoutpost.dexdrip.watch.thinjam.BlueJayEntry.isNative;

import androidx.appcompat.app.AlertDialog;

public class SendFeedBack extends BaseAppCompatActivity {

    private static final String TAG = "jamorham feedback";
    private static final String FEEDBACK_CONTACT_REFERENCE = "feedback-contact-reference";

    private String type_of_message = "Unknown";

    private String log_data = "";

    RatingBar myrating;
    TextView ratingtext;
    EditText contact;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_send_feed_back);

        myrating = (RatingBar) findViewById(R.id.ratingBar);
        ratingtext = (TextView) findViewById(R.id.ratingtext);
        contact = (EditText) findViewById(R.id.contactText);
        contact.setText(PersistentStore.getString(FEEDBACK_CONTACT_REFERENCE));
        // Fork: GitHub identifies the reporter, and a star rating means nothing in an issue.
        contact.setVisibility(View.GONE);
        myrating.setVisibility(View.GONE);
        ratingtext.setVisibility(View.GONE);
        ((Button) findViewById(R.id.sendmessagebutton)).setText("Report on GitHub");

        Intent intent = getIntent();
        if (intent != null) {
            final Bundle bundle = intent.getExtras();
            if (bundle != null) {
                // TODO this probably should just use generic text method
                final String str = bundle.getString("request_translation");
                if (str != null) {
                    // don't extract string - english only
                    ((EditText) findViewById(R.id.yourText)).setText("Dear developers, please may I request that you add translation capability for: " + str + "\n\n");
                    type_of_message = "Language request";

                }
                final String str2 = bundle.getString("generic_text");
                if (str2 != null) {
                    log_data = str2;
                    ((EditText) findViewById(R.id.yourText)).setText(log_data.length() > 300 ? "\n\nPlease describe what you think these logs may show. Explain the problem if there is one.\n\nAttached " + log_data.length() + " characters of log data. (hidden)\n\n" : log_data);
                    type_of_message = "Log Push";
                    myrating.setVisibility(View.GONE);
                    ratingtext.setVisibility(View.GONE);
                }
            }
        }
        if (type_of_message.equals("Unknown")) {
            askType();
        }

    }

    public void closeActivity(View myview) {
        finish();
    }

    private void askType() {
        final CharSequence[] items = {"Bug Report", "Compliment", "Question", "Other"};
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Type of feedback?");
        builder.setSingleChoiceItems(items, -1,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int item) {
                        type_of_message = items[item].toString();
                        dialog.dismiss();
                    }
                });
        final AlertDialog typeDialog = builder.create();
        typeDialog.show();
    }

    private void askEmailAddress() {
        final AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Please supply email address or other contact reference");


        final EditText input = new EditText(this);

        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        builder.setView(input);


        builder.setPositiveButton(getString(R.string.ok), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                contact.setText(input.getText().toString());
                sendFeedback(null);
            }
        });
        builder.setNegativeButton(getString(R.string.cancel), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                dialog.cancel();
            }
        });
        AlertDialog dialog = builder.create();
        try {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        } catch (NullPointerException e) {
            //
        }
        dialog.show();
    }

    // Fork: reports go to GlucoMate's GitHub issues, not xDrip's developers. Issues are public, so
    // the person is warned first; the full report also goes on the clipboard, because a link can
    // only carry a few thousand characters.
    public void sendFeedback(View myview) {
        final EditText yourtext = (EditText) findViewById(R.id.yourText);
        if (yourtext.length() == 0) {
            toast("No text entered - cannot send blank");
            return;
        }
        if (type_of_message.equals("Unknown")) {
            askType();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Report on GitHub")
                .setMessage("This opens a new issue on GlucoMate's GitHub page, where anyone can read it. "
                        + (log_data.isEmpty() ? "" : "Your logs are included, and they can contain personal details. ")
                        + "Check the report and remove anything private before you submit it.\n\n"
                        + "The full report is also copied, so you can paste it if the page cuts it short.")
                .setPositiveButton("Open GitHub", (dialog, which) -> openGitHubIssue(yourtext.getText().toString()))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void openGitHubIssue(final String text) {
        final String phone = Build.MANUFACTURER + " " + Build.MODEL;
        String source;
        try {
            source = getBestCollectorHardwareName();
        } catch (Exception e) {
            source = "unknown";
        }
        final String full = GlucoMateReport.INSTANCE.body(text, type_of_message, log_data, BuildConfig.GLUCOMATE_VERSION, phone, Build.VERSION.RELEASE, source);
        final String shortBody = GlucoMateReport.INSTANCE.body(text, type_of_message, "", BuildConfig.GLUCOMATE_VERSION, phone, Build.VERSION.RELEASE, source)
                + (log_data.isEmpty() ? "" : "\nLogs: " + log_data.length() + " characters, on your clipboard. Paste them here.\n");
        try {
            final ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("GlucoMate report", full));
        } catch (Exception e) {
            Log.e(TAG, "Couldn't copy the report: " + e);
        }
        final String url = GlucoMateReport.INSTANCE.issueUrl(GlucoMateUpdates.NEW_ISSUE_URL,
                GlucoMateReport.INSTANCE.title(type_of_message, text), full, shortBody);
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            log_data = "";
            finish();
        } catch (Exception e) {
            toast("No browser found. The report is copied: paste it at " + GlucoMateUpdates.REPO_URL + "/issues");
        }
    }

    private void toast(final String msg) {
        try {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
                }
            });
            Log.d(TAG, "Toast msg: " + msg);
        } catch (Exception e) {
            Log.e(TAG, "Couldn't display toast: " + msg);
        }
    }
}
