package android.webkit;

public class CookieManager {
    private static final CookieManager INSTANCE = new CookieManager();

    public static CookieManager getInstance() {
        return INSTANCE;
    }

    public void setAcceptCookie(boolean accept) {
        // No-op stub
    }

    public void setCookie(String url, String value) {
        // No-op stub
    }

    public String getCookie(String url) {
        return null;
    }
}
