package cz.absolutno.sifry.substituce.analysis;

import android.content.Context;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

import java.util.Set;

import cz.absolutno.sifry.R;

/**
 * Monospace plaintext preview for the Vigenère / Kasiski screen (issue #37,
 * implementation step 3). It renders the derived plaintext together with the
 * manual word boundaries, and a double tap on a gap between two letters toggles
 * the boundary there.
 *
 * <p>Rendering and hit-testing share one coordinate space: every display glyph —
 * letters, passthrough characters and the inserted separators — advances by the
 * same monospace width, so a tap position maps onto a display index by simple
 * division. Like {@link KeyWheelView} the view is a thin renderer: it owns no
 * cipher logic and forwards every toggle to the {@link VigenereWorkbench}.</p>
 */
public final class KasiskiPlainView extends TextView {

    /** Inserted after a letter that carries a boundary; ASCII so the advance is stable in any monospace font. */
    private static final char SEPARATOR = '|';

    private VigenereWorkbench workbench;
    private KeyWheelView.OnWorkbenchChanged listener;
    private final GestureDetector gestures;

    /**
     * For every display index, the number of plaintext letters strictly before
     * it. A gap after display char {@code g} is a boundary after plaintext
     * letter {@code lettersBefore[g]} when char {@code g} is a letter, and after
     * {@code lettersBefore[g] - 1} when it is an inserted separator.
     */
    private int[] lettersBefore = new int[0];

    /** Selects one of the two boundaries adjacent to a tap on a letter. */
    public KasiskiPlainView(Context context, AttributeSet attrs) {
        super(context, attrs);
        gestures = new GestureDetector(context, new DoubleTapListener());
        setOnTouchListener(new OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                boolean handled = gestures.onTouchEvent(event);
                if (event.getActionMasked() == MotionEvent.ACTION_UP)
                    v.performClick();
                return handled;
            }
        });
    }

    /** Attaches (or detaches, with {@code null}) the workbench this view renders. */
    public void setWorkbench(VigenereWorkbench workbench) {
        this.workbench = workbench;
        render();
    }

    /** Registers the listener notified after a boundary toggle. */
    public void setOnWorkbenchChanged(KeyWheelView.OnWorkbenchChanged listener) {
        this.listener = listener;
    }

    /** Redraws the plaintext and its boundary separators from the workbench. */
    public void render() {
        if (workbench == null) {
            setText("");
            setContentDescription("");
            lettersBefore = new int[0];
            return;
        }
        String plain = workbench.getPlaintext();
        Set<Integer> boundaries = workbench.getBoundaries();
        StringBuilder sb = new StringBuilder(plain.length() + boundaries.size());
        lettersBefore = new int[plain.length() + boundaries.size()];
        int letter = 0;
        int j = 0;
        for (int i = 0; i < plain.length(); i++) {
            char c = plain.charAt(i);
            sb.append(c);
            lettersBefore[j++] = letter;
            if (VigenereEngine.isLetter(c)) {
                if (boundaries.contains(letter)) {
                    sb.append(SEPARATOR);
                    lettersBefore[j++] = letter + 1;
                }
                letter++;
            }
        }
        setText(sb);
        setContentDescription(contentDescription(sb));
    }

    /**
     * Toggles the boundary nearest to a double tap at {@code x}. The tap is
     * snapped onto the closest display gap; the gap must lie immediately after a
     * letter (or the separator that letter carries) and that letter must have a
     * following letter. Anything else is ignored.
     */
    void toggleAt(float x) {
        if (workbench == null || lettersBefore.length == 0)
            return;
        float width = advanceWidth();
        if (width <= 0)
            return;
        int g = Math.round((x - getPaddingLeft()) / width) - 1;
        if (g < 0 || g >= lettersBefore.length)
            return;
        char left = getText().charAt(g);
        final int letter;
        if (VigenereEngine.isLetter(left))
            letter = lettersBefore[g];
        else if (left == SEPARATOR)
            letter = lettersBefore[g] - 1;
        else
            return; // the gap after a space or punctuation is already a break
        if (letter < 0 || letter >= workbench.getLetterCount() - 1)
            return;
        workbench.toggleBoundaryAfter(letter);
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        render();
        if (listener != null)
            listener.onWorkbenchChanged(workbench);
    }

    private CharSequence contentDescription(CharSequence displayed) {
        if (workbench == null)
            return "";
        Set<Integer> boundaries = workbench.getBoundaries();
        StringBuilder cd = new StringBuilder(displayed);
        for (int b : boundaries)
            cd.append(", ").append(getContext().getString(R.string.patKasiskiBoundary, b + 1));
        return cd;
    }

    /** The shared monospace advance of one display glyph, in pixels. */
    private float advanceWidth() {
        return getPaint().measureText("M");
    }

    private final class DoubleTapListener extends GestureDetector.SimpleOnGestureListener {
        @Override
        public boolean onDoubleTap(MotionEvent e) {
            toggleAt(e.getX());
            return true;
        }
    }
}