package com.google.android.material.bottomsheet;

import android.view.View;

public class BottomSheetBehavior<V extends View> {
    public static final int STATE_EXPANDED = 3;
    public static final int STATE_COLLAPSED = 4;
    public static final int STATE_HIDDEN = 5;
    public static final int STATE_HALF_EXPANDED = 6;

    public static <V extends View> BottomSheetBehavior<V> from(V view) {
        return new BottomSheetBehavior<>();
    }

    public void setState(int state) {}
    public int getState() { return STATE_COLLAPSED; }
    public void setPeekHeight(int peekHeight) {}
    public void setHideable(boolean hideable) {}
    public void setSkipCollapsed(boolean skipCollapsed) {}
}
