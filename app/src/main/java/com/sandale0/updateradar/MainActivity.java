package com.sandale0.updateradar;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    private WebView wv;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFFF2EFE8);
        getWindow().setNavigationBarColor(0xFFF2EFE8);
        getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        wv = new WebView(this);
        wv.setBackgroundColor(0xFFF2EFE8);
        setContentView(wv);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        wv.addJavascriptInterface(new Bridge(), "Android");
        wv.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, android.webkit.WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith("http")) {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)));
                    return true;
                }
                return false;
            }
        });
        wv.loadUrl("file:///android_asset/index.html");
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        Scheduler.schedule(this);
    }

    @Override
    public void onBackPressed() {
        if (wv != null && wv.canGoBack()) wv.goBack();
        else super.onBackPressed();
    }

    class Bridge {
        @JavascriptInterface
        public String getData() {
            return Checker.cached(MainActivity.this);
        }

        @JavascriptInterface
        public void checkNow() {
            final Activity a = MainActivity.this;
            new Thread(new Runnable() {
                public void run() {
                    try {
                        Checker.run(a, false);
                    } catch (Exception e) {
                        // ignore, UI shows cached data
                    }
                    wv.post(new Runnable() {
                        public void run() {
                            wv.evaluateJavascript("window.onData && onData()", null);
                        }
                    });
                }
            }).start();
        }
    }
}
