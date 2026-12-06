package androidx.fragment.app;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

/** Desktop stub — dialogs are not shown on JVM. */
public class DialogFragment extends Fragment {
    private Dialog dialog;
    private boolean cancelable = true;

    public Dialog onCreateDialog(Bundle savedInstanceState) {
        Context context = getContext();
        dialog = new Dialog(context != null ? context : new android.content.Context());
        return dialog;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return null;
    }

    public void show(FragmentManager manager, String tag) {
        // No-op on desktop
    }

    public void showNow(FragmentManager manager, String tag) {
        // No-op on desktop
    }

    public void dismiss() {
        if (dialog != null) dialog.dismiss();
    }

    public void dismissAllowingStateLoss() {
        dismiss();
    }

    public Dialog getDialog() {
        return dialog;
    }

    public void setCancelable(boolean cancelable) {
        this.cancelable = cancelable;
    }

    public boolean isCancelable() {
        return cancelable;
    }

    public void onCancel(DialogInterface dialog) {}

    public void onDismiss(DialogInterface dialog) {}
}
