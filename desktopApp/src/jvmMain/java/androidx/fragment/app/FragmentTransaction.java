package androidx.fragment.app;

/** Desktop stub — top-level class (plugins reference androidx.fragment.app.FragmentTransaction). */
public class FragmentTransaction {
    private final FragmentManager manager;

    public FragmentTransaction() {
        this(new FragmentManager());
    }

    FragmentTransaction(FragmentManager manager) {
        this.manager = manager;
    }

    public FragmentTransaction add(Fragment fragment, String tag) {
        return this;
    }

    public FragmentTransaction add(int containerViewId, Fragment fragment) {
        return this;
    }

    public FragmentTransaction add(int containerViewId, Fragment fragment, String tag) {
        return this;
    }

    public FragmentTransaction remove(Fragment fragment) {
        return this;
    }

    public FragmentTransaction replace(int containerViewId, Fragment fragment) {
        return this;
    }

    public FragmentTransaction replace(int containerViewId, Fragment fragment, String tag) {
        return this;
    }

    public FragmentTransaction hide(Fragment fragment) {
        return this;
    }

    public FragmentTransaction show(Fragment fragment) {
        return this;
    }

    public FragmentTransaction detach(Fragment fragment) {
        return this;
    }

    public FragmentTransaction attach(Fragment fragment) {
        return this;
    }

    public FragmentTransaction setCustomAnimations(int enter, int exit) {
        return this;
    }

    public FragmentTransaction addToBackStack(String name) {
        return this;
    }

    public boolean isEmpty() {
        return true;
    }

    public int commit() {
        return 0;
    }

    public int commitAllowingStateLoss() {
        return 0;
    }

    public void commitNow() {}

    public void commitNowAllowingStateLoss() {}
}
