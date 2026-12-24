package org.owasp.mobileshepherd.ui;

import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import org.owasp.mobileshepherd.R;
import org.owasp.mobileshepherd.utils.KeyProvider;
import org.owasp.mobileshepherd.utils.KeyValidator;
import org.owasp.mobileshepherd.utils.ModuleInfoHelper;
import org.owasp.mobileshepherd.utils.ProgressTracker;

/**
 * Shared base for every lesson and challenge fragment.
 *
 * <p>Each module fragment repeats the same lifecycle: build a {@link ProgressTracker}, fetch the
 * module key via {@link KeyProvider}, wire the help FAB to {@link ModuleInfoHelper}, and — once the
 * user submits a key — validate it with {@link KeyValidator}, mark the module completed on success
 * and show a result. This base class centralises that flow so each fragment only supplies its own
 * {@link #getModule() module} and its own screen-specific UI.
 *
 * <p>Subclasses keep ownership of their view binding and layout; the helpers here are opt-in. None
 * of this changes how any individual module is solved — only the surrounding boilerplate.
 */
public abstract class BaseModuleFragment extends Fragment {

    /** Progress store for this module. Available from {@link #onCreate(Bundle)} onward. */
    protected ProgressTracker progressTracker;

    /** The most recent key value fetched via {@link #fetchKey()}; empty until one arrives. */
    protected String currentKey = "";

    /** The module this fragment represents. */
    protected abstract KeyValidator.Module getModule();

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        progressTracker = new ProgressTracker(requireContext());
    }

    /** Fetches the module key into {@link #currentKey}. */
    protected void fetchKey() {
        fetchKey(null);
    }

    /**
     * Fetches the module key into {@link #currentKey} and, when it arrives, invokes {@code onReady}
     * on the main thread (may be {@code null}).
     */
    protected void fetchKey(@Nullable KeyProvider.KeyCallback onReady) {
        KeyProvider.getKey(requireContext(), getModule(), key -> {
            currentKey = key == null ? "" : key;
            if (onReady != null) {
                onReady.onKey(currentKey);
            }
        });
    }

    /**
     * Wires the host activity's help FAB ({@code R.id.fab}) to show this module's info dialog.
     * Safe to call when no such FAB is present.
     */
    protected void wireHelpFab() {
        FloatingActionButton fab = requireActivity().findViewById(R.id.fab);
        if (fab != null) {
            fab.setOnClickListener(
                    v -> ModuleInfoHelper.showDialog(requireContext(), getModule()));
        }
    }

    /** Result of a key submission, delivered on the main thread. */
    public interface KeyResult {
        /**
         * @param key the key that was accepted
         * @param completionCount how many times this module has now been completed
         */
        void onCorrect(@NonNull String key, int completionCount);

        /** The submitted key was rejected. */
        void onIncorrect();
    }

    /**
     * Validates {@code key} for this module, marks the module completed on success, and reports the
     * outcome via {@code result}. The callback runs on the main thread and only while the fragment
     * is still added, so subclasses need no {@code isAdded()} guard of their own.
     */
    protected void submitKey(String key, @NonNull KeyResult result) {
        KeyValidator.validateKey(requireContext(), getModule(), key, correct -> {
            if (!isAdded()) {
                return;
            }
            if (correct) {
                progressTracker.markCompleted(getModule());
                result.onCorrect(key == null ? "" : key,
                        progressTracker.getCompletionCount(getModule()));
            } else {
                result.onIncorrect();
            }
        });
    }
}
