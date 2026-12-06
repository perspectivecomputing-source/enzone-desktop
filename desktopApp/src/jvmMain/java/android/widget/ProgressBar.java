package android.widget;

import android.content.Context;
import android.view.View;

public class ProgressBar extends View {
    public ProgressBar(Context context) {
        super(context);
    }

    public ProgressBar(Context context, android.util.AttributeSet attrs) {
        super(context);
    }

    public void setIndeterminate(boolean indeterminate) {}
    public void setMax(int max) {}
    public void setProgress(int progress) {}
    public int getProgress() { return 0; }
}
