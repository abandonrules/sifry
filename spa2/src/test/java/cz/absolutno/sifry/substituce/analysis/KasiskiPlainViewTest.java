package cz.absolutno.sifry.substituce.analysis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Robolectric coverage of the plaintext preview's interaction contract: it must
 * render the manual word boundaries as visible separators, turn a double tap on
 * a letter gap into a {@link VigenereWorkbench#toggleBoundaryAfter(int)} call and
 * spell the boundaries out for screen readers. The boundary semantics themselves
 * live in the workbench and are covered by {@link VigenereWorkbenchTest}; here we
 * only check that the view renders and maps taps to the right letter gap.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "en-rUS")
public class KasiskiPlainViewTest {

    /** Ten plaintext letters; with the neutral 'A' every slot the derived text equals it verbatim. */
    private static final String CIPHER = "HELLOWORLD";

    private VigenereWorkbench workbench;

    private KasiskiPlainView view() {
        return view(CIPHER);
    }

    private KasiskiPlainView view(String cipher) {
        // Reuse a workbench the test already built (and toggled) for this cipher.
        if (workbench == null)
            workbench = new VigenereWorkbench(cipher, VigenereConvention.APLUSB0, 1);
        KasiskiPlainView v = new KasiskiPlainView(RuntimeEnvironment.getApplication(), null);
        v.setWorkbench(workbench);
        return v;
    }

    /**
     * X coordinate of the gap immediately before display glyph {@code g}, i.e.
     * the boundary position right after display glyph {@code g - 1}. Uses the
     * same monospace advance the view itself measures, so the mapping stays
     * consistent whatever Robolectric reports for the font.
     */
    private static float tapBefore(KasiskiPlainView v, int g) {
        return v.getPaddingLeft() + v.getPaint().measureText("M") * g;
    }

    @Test
    public void rendersPlaintextVerbatimWithoutBoundaries() {
        KasiskiPlainView v = view();
        assertEquals("HELLOWORLD", v.getText().toString());
    }

    @Test
    public void rendersInsertedSeparatorForABoundary() {
        KasiskiPlainView v = view();
        workbench.toggleBoundaryAfter(2);
        v.render();
        assertEquals("HEL|LOWORLD", v.getText().toString());
    }

    @Test
    public void doubleTapOnLetterGapAddsBoundary() {
        KasiskiPlainView v = view();
        v.toggleAt(tapBefore(v, 2));
        assertTrue(workbench.hasBoundaryAfter(1));
        assertEquals("HE|LLOWORLD", v.getText().toString());
    }

    @Test
    public void doubleTapOnExistingBoundaryRemovesIt() {
        KasiskiPlainView v = view();
        workbench.toggleBoundaryAfter(2);
        v.render();
        v.toggleAt(tapBefore(v, 3));
        assertFalse(workbench.hasBoundaryAfter(2));
        assertEquals("HELLOWORLD", v.getText().toString());
    }

    @Test
    public void doubleTapAfterPassthroughCharacterIsIgnored() {
        KasiskiPlainView v = view("AB CD");
        v.toggleAt(tapBefore(v, 3));
        assertTrue(workbench.getBoundaries().isEmpty());
        assertEquals("AB CD", v.getText().toString());
    }

    @Test
    public void doubleTapAfterLastLetterCannotToggle() {
        KasiskiPlainView v = view();
        v.toggleAt(tapBefore(v, 10));
        assertTrue(workbench.getBoundaries().isEmpty());
    }

    @Test
    public void togglePlacedAnotherBoundaryPersistsInRenderedText() {
        KasiskiPlainView v = view();
        workbench.toggleBoundaryAfter(5);
        v.render();
        assertEquals("HELLOW|ORLD", v.getText().toString());
    }

    @Test
    public void boundariesAreSpelledOutForAccessibility() {
        KasiskiPlainView v = view();
        workbench.toggleBoundaryAfter(2);
        v.render();
        assertTrue(v.getContentDescription().toString().contains("Boundary after plaintext position 3"));
    }

    @Test
    public void nullWorkbenchClearsTextAndDescription() {
        KasiskiPlainView v = view();
        v.setWorkbench(null);
        assertEquals("", v.getText().toString());
        assertEquals("", v.getContentDescription().toString());
    }

    @Test
    public void everyToggleNotifiesTheHost() {
        final AtomicBoolean notified = new AtomicBoolean(false);
        KasiskiPlainView v = view();
        v.setOnWorkbenchChanged(new KeyWheelView.OnWorkbenchChanged() {
            @Override
            public void onWorkbenchChanged(VigenereWorkbench wb) {
                notified.set(true);
            }
        });
        v.toggleAt(tapBefore(v, 2));
        assertTrue(notified.get());
    }
}