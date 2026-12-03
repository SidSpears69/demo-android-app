package ru.cupnear.demo;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Objects;

public final class MainActivity extends Activity {
    private static final String ASSET_HOST = "appassets.androidplatform.net";
    private static final String ASSET_PREFIX = "/assets/";
    private static final Uri DEMO_URL = Uri.parse(
            "https://" + ASSET_HOST + ASSET_PREFIX + "index.html");
    private static final int CREAM = Color.rgb(246, 239, 227);
    private static final int ESPRESSO = Color.rgb(39, 25, 18);

    private WebView browser;
    private WebHistoryBackCallback webHistoryBackCallback;
    private LinearLayout errorPanel;
    private Uri home;
    private Uri retryPage;

    @Override
    protected void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        home = websiteUrl();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(CREAM);

        browser = new WebView(this);
        browser.setBackgroundColor(CREAM);
        WebSettings settings = browser.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptEnabled(!home.equals(DEMO_URL));
        settings.setDomStorageEnabled(!home.equals(DEMO_URL));
        browser.setWebViewClient(new SiteClient());

        root.addView(browser, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        errorPanel = buildErrorPanel();
        root.addView(errorPanel, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
        setupInsets(root);
        root.requestApplyInsets();

        if (savedState == null || browser.restoreState(savedState) == null) {
            browser.loadUrl(home.toString());
        }
        updateWebBackNavigation();
    }

    private Uri websiteUrl() {
        Uri configured = Uri.parse(getString(R.string.site_url).trim());
        if ("https".equals(configured.getScheme()) && configured.getHost() != null
                && configured.getUserInfo() == null && !ASSET_HOST.equals(configured.getHost())) {
            return configured;
        }
        return DEMO_URL;
    }

    private void setupInsets(FrameLayout root) {
        // Android 15 and later enforce edge-to-edge for this app's target SDK.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return;
        }
        WindowInsetsController controls = getWindow().getInsetsController();
        if (controls != null) {
            int lightBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            controls.setSystemBarsAppearance(lightBars, lightBars);
        }
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets safe = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return WindowInsets.CONSUMED;
        });
    }

    private LinearLayout buildErrorPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(24), dp(20), dp(24), dp(20));
        panel.setBackgroundColor(CREAM);
        panel.setVisibility(View.GONE);

        TextView title = new TextView(this);
        title.setText(R.string.load_error_title);
        title.setTextColor(ESPRESSO);
        title.setTextSize(23);
        title.setGravity(Gravity.CENTER);
        panel.addView(title);

        TextView details = new TextView(this);
        details.setText(R.string.load_error_details);
        details.setTextColor(ESPRESSO);
        details.setGravity(Gravity.CENTER);
        details.setPadding(0, dp(9), 0, dp(16));
        panel.addView(details);

        Button retry = new Button(this);
        retry.setText(R.string.retry);
        retry.setOnClickListener(view -> browser.loadUrl(
                (retryPage == null ? home : retryPage).toString()));
        panel.addView(retry);
        return panel;
    }

    private int dp(int pixels) {
        return Math.round(pixels * getResources().getDisplayMetrics().density);
    }

    private boolean isAllowedPage(Uri uri) {
        return "https".equals(uri.getScheme()) && uri.getUserInfo() == null
                && Objects.requireNonNull(home.getHost()).equalsIgnoreCase(uri.getHost())
                && home.getPort() == uri.getPort();
    }

    private void showLoadError(Uri uri) {
        retryPage = isAllowedPage(uri) ? uri : home;
        browser.setVisibility(View.INVISIBLE);
        errorPanel.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle state) {
        browser.saveState(state);
        super.onSaveInstanceState(state);
    }

    @Override
    public boolean onKeyUp(int keyCode, @NonNull KeyEvent event) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                && keyCode == KeyEvent.KEYCODE_BACK && event.isTracking() && !event.isCanceled()
                && browser.canGoBack()) {
            browser.goBack();
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    private void updateWebBackNavigation() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        if (webHistoryBackCallback == null) {
            webHistoryBackCallback = new WebHistoryBackCallback(getOnBackInvokedDispatcher(), browser);
        }
        webHistoryBackCallback.update();
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private static final class WebHistoryBackCallback {
        private final OnBackInvokedDispatcher dispatcher;
        private final WebView browser;
        private final OnBackInvokedCallback callback;
        private boolean registered;

        private WebHistoryBackCallback(OnBackInvokedDispatcher dispatcher, WebView browser) {
            this.dispatcher = dispatcher;
            this.browser = browser;
            callback = browser::goBack;
        }

        private void update() {
            boolean canGoBack = browser.canGoBack();
            if (canGoBack == registered) {
                return;
            }
            if (canGoBack) {
                dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
            } else {
                dispatcher.unregisterOnBackInvokedCallback(callback);
            }
            registered = canGoBack;
        }
    }

    private final class SiteClient extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return request.isForMainFrame() && !isAllowedPage(request.getUrl());
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri uri = request.getUrl();
            if (!ASSET_HOST.equals(uri.getHost())) {
                return null;
            }
            String path = uri.getPath();
            if (!"https".equals(uri.getScheme()) || path == null || !path.startsWith(ASSET_PREFIX)) {
                return notFound();
            }
            String name = path.substring(ASSET_PREFIX.length());
            String mimeType;
            switch (name) {
                case "index.html":
                case "menu.html":
                case "contacts.html":
                    mimeType = "text/html";
                    break;
                case "styles.css":
                    mimeType = "text/css";
                    break;
                case "coffee-hero.jpg":
                    mimeType = "image/jpeg";
                    break;
                default:
                    return notFound();
            }
            try {
                String encoding = "image/jpeg".equals(mimeType) ? null : "UTF-8";
                return new WebResourceResponse(mimeType, encoding, getAssets().open("site/" + name));
            } catch (IOException ignored) {
                return notFound();
            }
        }

        @Override
        public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
            updateWebBackNavigation();
        }

        @Override
        public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
            errorPanel.setVisibility(View.GONE);
            view.setVisibility(View.VISIBLE);
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (request.isForMainFrame()) {
                showLoadError(request.getUrl());
            }
        }

        @Override
        public void onReceivedHttpError(WebView view, WebResourceRequest request,
                WebResourceResponse response) {
            if (request.isForMainFrame()) {
                showLoadError(request.getUrl());
            }
        }
    }

    private static WebResourceResponse notFound() {
        return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found",
                java.util.Collections.emptyMap(),
                new ByteArrayInputStream(new byte[0]));
    }
}
