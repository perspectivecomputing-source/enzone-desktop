package android.text;

public class SpannableStringBuilder implements CharSequence {
    private final StringBuilder sb = new StringBuilder();
    public SpannableStringBuilder() {}
    public SpannableStringBuilder(CharSequence text) { sb.append(text); }
    public SpannableStringBuilder append(CharSequence text) { sb.append(text); return this; }
    public SpannableStringBuilder append(char c) { sb.append(c); return this; }
    public void setSpan(Object what, int start, int end, int flags) {}
    public void clear() { sb.setLength(0); }
    @Override public int length() { return sb.length(); }
    @Override public char charAt(int index) { return sb.charAt(index); }
    @Override public CharSequence subSequence(int start, int end) { return sb.substring(start, end); }
    @Override public String toString() { return sb.toString(); }
}
