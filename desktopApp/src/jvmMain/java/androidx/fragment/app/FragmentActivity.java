package androidx.fragment.app;

import android.app.Activity;

/** Desktop stub matching Android: FragmentActivity sits above AppCompatActivity. */
public class FragmentActivity extends Activity {
    private final FragmentManager fragmentManager = new FragmentManager();

    public FragmentManager getSupportFragmentManager() {
        return fragmentManager;
    }
}
