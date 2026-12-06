package android.os;

import java.util.HashMap;
import java.util.Map;

public class Bundle {
    private final Map<String, Object> map = new HashMap<>();

    public Bundle() {}

    public void putString(String key, String value) { map.put(key, value); }
    public String getString(String key) { return (String) map.get(key); }
    public String getString(String key, String defaultValue) {
        Object v = map.get(key);
        return v instanceof String ? (String) v : defaultValue;
    }

    public void putInt(String key, int value) { map.put(key, value); }
    public int getInt(String key) {
        Object v = map.get(key);
        return v instanceof Integer ? (Integer) v : 0;
    }

    public void putBoolean(String key, boolean value) { map.put(key, value); }
    public boolean getBoolean(String key) {
        Object v = map.get(key);
        return v instanceof Boolean ? (Boolean) v : false;
    }

    public boolean containsKey(String key) { return map.containsKey(key); }
    public boolean isEmpty() { return map.isEmpty(); }
    public void clear() { map.clear(); }
}
