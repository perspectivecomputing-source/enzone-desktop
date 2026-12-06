package android.graphics.drawable;

public class LayerDrawable extends Drawable {
    public LayerDrawable(Drawable[] layers) {}
    public void setDrawableByLayerId(int id, Drawable drawable) {}
    public Drawable findDrawableByLayerId(int id) { return null; }
    public void setId(int index, int id) {}
}
