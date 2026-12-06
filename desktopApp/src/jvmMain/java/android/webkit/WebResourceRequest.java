package android.webkit;

import android.net.Uri;
import java.util.Collections;
import java.util.Map;

public interface WebResourceRequest {
    Uri getUrl();
    boolean isForMainFrame();
    boolean isRedirect();
    boolean hasGesture();
    String getMethod();
    Map<String, String> getRequestHeaders();

    /** Minimal desktop stub implementation. */
    final class Stub implements WebResourceRequest {
        private final Uri url;

        public Stub(Uri url) {
            this.url = url;
        }

        @Override public Uri getUrl() { return url; }
        @Override public boolean isForMainFrame() { return true; }
        @Override public boolean isRedirect() { return false; }
        @Override public boolean hasGesture() { return false; }
        @Override public String getMethod() { return "GET"; }
        @Override public Map<String, String> getRequestHeaders() { return Collections.emptyMap(); }
    }
}
