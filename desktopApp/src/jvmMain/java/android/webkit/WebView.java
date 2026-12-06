package android.webkit;

import android.content.Context;
import android.view.View;

public class WebView extends View {
    public WebView(Context context) {
        super();
    }

    public WebSettings getSettings() {
        return new WebSettings();
    }

    public void loadUrl(String url) {
        // No-op stub; desktop uses Playwright instead
    }

    public void setWebViewClient(WebViewClient client) {
        // No-op stub
    }

    public void setWebChromeClient(WebChromeClient client) {
        // No-op stub
    }

    public void addJavascriptInterface(Object obj, String interfaceName) {
        // No-op stub
    }

    public void evaluateJavascript(String script, ValueCallback<String> resultCallback) {
        if (resultCallback != null) {
            resultCallback.onReceiveValue("null");
        }
    }

    public void destroy() {}
    public void stopLoading() {}
    public void clearCache(boolean includeDiskFiles) {}
    public void clearHistory() {}
}
