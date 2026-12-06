package androidx.fragment.app;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

public class Fragment {
    private FragmentActivity activity;
    private Bundle arguments;

    public Fragment() {}

    public void setArguments(Bundle args) {
        this.arguments = args;
    }

    public Bundle getArguments() {
        return arguments;
    }

    public Context getContext() {
        return activity;
    }

    public FragmentActivity getActivity() {
        return activity;
    }

    public FragmentActivity requireActivity() {
        if (activity == null) {
            throw new IllegalStateException("Fragment not attached");
        }
        return activity;
    }

    public final FragmentManager getParentFragmentManager() {
        return activity != null ? activity.getSupportFragmentManager() : new FragmentManager();
    }

    public final FragmentManager getChildFragmentManager() {
        return new FragmentManager();
    }

    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return null;
    }

    public void onViewCreated(View view, Bundle savedInstanceState) {}
    public void onCreate(Bundle savedInstanceState) {}
    public void onStart() {}
    public void onResume() {}
    public void onPause() {}
    public void onStop() {}
    public void onDestroyView() {}
    public void onDestroy() {}
    public void onDetach() {}

    public boolean isAdded() { return activity != null; }
    public boolean isDetached() { return activity == null; }
    public boolean isRemoving() { return false; }
    public boolean isVisible() { return false; }

    void attach(FragmentActivity host) {
        this.activity = host;
    }
}
