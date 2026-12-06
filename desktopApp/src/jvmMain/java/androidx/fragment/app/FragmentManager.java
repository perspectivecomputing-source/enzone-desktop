package androidx.fragment.app;

import java.util.ArrayList;
import java.util.List;

/** Desktop no-op FragmentManager so plugins that only need the type can load. */
public class FragmentManager {
    private final List<Fragment> fragments = new ArrayList<>();
    private boolean stateSaved = false;

    public boolean isStateSaved() {
        return stateSaved;
    }

    public List<Fragment> getFragments() {
        return fragments;
    }

    public Fragment findFragmentByTag(String tag) {
        return null;
    }

    public Fragment findFragmentById(int id) {
        return null;
    }

    public FragmentTransaction beginTransaction() {
        return new FragmentTransaction(this);
    }

    public void executePendingTransactions() {}

    public void popBackStack() {}

    public boolean popBackStackImmediate() {
        return false;
    }
}
