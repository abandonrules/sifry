package cz.absolutno.sifry.substituce;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cz.absolutno.sifry.R;
import cz.absolutno.sifry.substituce.analysis.KeyWheelView;

/**
 * Robolectric host for {@link SubstDFragment} running the real
 * {@link SubstActivity}: selects the Kasiski subtype, drives the key wheel and
 * exercises the fragment lifecycle (Go/Enter rebuild, activity recreation).
 */
@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "en-rUS")
public class SubstDFragmentTest {

    /** Position of the "Key analysis / Kasiski" entry in {@code iaSDTypy}. */
    private static final int KASISKI_SUBTYPE_IX = 8;

    private ActivityController<SubstActivity> controller;
    private SubstActivity activity;

    @Before
    public void setUp() {
        controller = Robolectric.buildActivity(SubstActivity.class);
        controller.setup();
        activity = controller.get();
        ((Spinner) activity.findViewById(R.id.spSDTyp)).setSelection(KASISKI_SUBTYPE_IX);
    }

    private KasiskiSubtype kasiski() {
        return new KasiskiSubtype(activity);
    }

    private void go() {
        activity.findViewById(R.id.ivGo).performClick();
    }

    /** Narrow view onto the Kasiski-only controls of the fragment. */
    private static final class KasiskiSubtype {
        final SubstActivity activity;

        KasiskiSubtype(SubstActivity activity) {
            this.activity = activity;
        }

        KeyWheelView wheel() {
            return activity.findViewById(R.id.kvSDKasiski);
        }

        EditText ciphertext() {
            return activity.findViewById(R.id.etSDSifra);
        }

        EditText keyLength() {
            return activity.findViewById(R.id.etSDKasiskiDelka);
        }

        Spinner candidates() {
            return activity.findViewById(R.id.spSDKasiskiKandidati);
        }

        /** The root cell of the given key position on the wheel. */
        LinearLayout cell(int slot) {
            return (LinearLayout) wheel().getChildAt(slot);
        }

        TextView letter(int slot) {
            return (TextView) cell(slot).getChildAt(1);
        }

        void stepUp(int slot) {
            ((Button) cell(slot).getChildAt(0)).performClick();
        }

        void lock(int slot) {
            cell(slot).performLongClick();
        }

        void select(int slot) {
            cell(slot).performClick();
        }
    }

    // ---- Findings ------------------------------------------------------------

    /**
     * Candidate selection bypasses the 1..64 bound enforced by
     * {@code currentKeyLength()} (PR review, SubstDFragment.java:137). A long
     * ciphertext exposes a period above 64; selecting it must not build that
     * many wheel cells.
     */
    @Test
    public void candidateSelectionStaysWithinSupportedRange() {
        KasiskiSubtype k = kasiski();
        k.ciphertext().setText("TAG" + repeat('Q', 67) + "TAG"); // second TAG at index 70
        go();

        Spinner sp = k.candidates();
        assertTrue(sp.getAdapter().getCount() > 0);
        Pattern periodOnly = Pattern.compile("Length (\\d+)");
        for (int i = 0; i < sp.getAdapter().getCount(); i++) {
            Matcher m = periodOnly.matcher((String) sp.getAdapter().getItem(i));
            assertTrue("unparsable candidate " + sp.getAdapter().getItem(i), m.find());
            int period = Integer.parseInt(m.group(1));
            assertTrue("candidate period " + period + " exceeds the supported range",
                    period >= 1 && period <= 64);
        }
    }

    /**
     * Go/Enter always rebuilds a fresh controller, silently discarding key
     * letters, locks and selection (PR review, SubstDFragment.java:166). After
     * editing only the key length the surviving slots must keep their letters.
     */
    @Test
    public void goKeepsKeyLettersWhenOnlyTheKeyLengthChanges() {
        KasiskiSubtype k = kasiski();
        k.ciphertext().setText("ABCDEFGHIJ");
        k.keyLength().setText("2");
        go();
        k.stepUp(0);
        assertEquals("A", k.letter(0).getText().toString());

        k.keyLength().setText("3");
        go();

        assertEquals(3, k.wheel().getChildCount());
        assertEquals("A", k.letter(0).getText().toString());
    }

    /**
     * On activity recreation the fragment is rebuilt from instance state and
     * {@code restoreWorkbench()} is skipped, so the wheel loses every Kasiski
     * field (PR review, SubstDFragment.java:505). The letters, locks, selection
     * and key length must all survive a recreation.
     */
    @Test
    public void kasiskiWorkbenchSurvivesRecreation() {
        KasiskiSubtype k = kasiski();
        k.ciphertext().setText("THISISASECRETANDITSAKEY");
        k.keyLength().setText("3");
        go();
        k.stepUp(0);
        k.stepUp(1);
        k.stepUp(1);
        k.lock(2);
        k.select(1);
        assertEquals("A", k.letter(0).getText().toString());
        assertEquals("B", k.letter(1).getText().toString());

        controller.recreate();
        activity = controller.get();

        SubstDFragment restored = (SubstDFragment) activity.getSupportFragmentManager()
                .findFragmentById(R.id.content);
        assertNotNull(restored);
        KasiskiSubtype k2 = new KasiskiSubtype(activity);
        assertEquals(3, k2.wheel().getChildCount());
        assertEquals("A", k2.letter(0).getText().toString());
        assertEquals("B", k2.letter(1).getText().toString());
        String locked = k2.cell(2).getContentDescription().toString();
        assertTrue("slot 2 must stay locked, desc=" + locked, locked.contains("locked"));
        String selected = k2.cell(1).getContentDescription().toString();
        assertTrue("slot 1 must stay selected, desc=" + selected, selected.contains("selected"));
    }

    private static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++)
            sb.append(c);
        return sb.toString();
    }
}