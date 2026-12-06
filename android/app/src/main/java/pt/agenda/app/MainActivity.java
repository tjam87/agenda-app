package pt.agenda.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.util.ArrayList;

public class MainActivity extends Activity {
    private static final int VOICE = 41;
    private static WeakReference<MainActivity> current;
    private WebView web;

    /** Runs code in the page of the open window, if there is one. */
    static void toJs(String code) {
        MainActivity a = current == null ? null : current.get();
        if (a != null) a.js(code);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        current = new WeakReference<>(this);
        Alarms.ensureChannel(this);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setTextZoom(100);
        web.setWebViewClient(new WebViewClient());
        web.addJavascriptInterface(new Bridge(), "Android");
        setContentView(web);
        if (state != null) web.restoreState(state);
        else web.loadUrl("file:///android_asset/index.html");

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    void js(String code) {
        runOnUiThread(() -> web.evaluateJavascript(code, null));
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        js("window.applyTheme&&window.applyTheme()");
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.handleBack&&window.handleBack()", v -> {
            if (!"true".equals(v)) finish();
        });
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != VOICE) return;
        String text = "";
        if (res == RESULT_OK && data != null) {
            ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) text = r.get(0);
        }
        js("window.onVoice(" + JSONObject.quote(text) + ")");
    }

    class Bridge {
        @JavascriptInterface
        public void startVoice() {
            runOnUiThread(() -> {
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-PT");
                i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Diz a tarefa, o dia e a hora");
                try {
                    startActivityForResult(i, VOICE);
                } catch (ActivityNotFoundException e) {
                    js("window.onVoiceError('indisponivel')");
                }
            });
        }

        @JavascriptInterface
        public void setAlarms(String json) {
            Alarms.replaceAll(MainActivity.this, json);
        }

        @JavascriptInterface
        public String version() {
            return Updater.currentName(MainActivity.this);
        }

        @JavascriptInterface
        public void checkUpdate() {
            Updater.check(MainActivity.this, MainActivity.this::js);
        }

        @JavascriptInterface
        public void installUpdate() {
            runOnUiThread(() -> Updater.install(MainActivity.this, MainActivity.this::js));
        }

        /** Opens Google's QR scanner (no camera permission needed) and hands the text to the page. */
        @JavascriptInterface
        public void scanQr() {
            runOnUiThread(() -> {
                GmsBarcodeScannerOptions opts = new GmsBarcodeScannerOptions.Builder()
                        .setBarcodeFormats(Barcode.FORMAT_QR_CODE).build();
                GmsBarcodeScanning.getClient(MainActivity.this, opts).startScan()
                        .addOnSuccessListener(b -> js("window.onQr&&window.onQr(" + JSONObject.quote(
                                b.getRawValue() == null ? "" : b.getRawValue()) + ")"))
                        .addOnCanceledListener(() -> js("window.onQr&&window.onQr('')"))
                        .addOnFailureListener(e -> js("window.onQrError&&window.onQrError()"));
            });
        }

        @JavascriptInterface
        public boolean isNight() {
            return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
        }

        @JavascriptInterface
        public boolean canExact() {
            if (Build.VERSION.SDK_INT < 31) return true;
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            return am.canScheduleExactAlarms();
        }

        @JavascriptInterface
        public void openAlarmSettings() {
            if (Build.VERSION.SDK_INT >= 31) {
                startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + getPackageName())));
            }
        }
    }
}
