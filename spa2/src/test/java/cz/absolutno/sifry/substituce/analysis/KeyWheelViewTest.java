package cz.absolutno.sifry.substituce.analysis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.graphics.drawable.ColorDrawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Robolectric coverage of the key-wheel's interaction contract: the view must
 * forward taps, button presses and long presses to the workbench and redraw
 * itself from the result. The cipher maths itself is covered by
 * {@link VigenereWorkbenchTest}; here we only care that the Android skin is
 * wired correctly.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "en-rUS")
public class KeyWheelViewTest {

    private static final String CT = "LXFOPVEFRNHR";

    private VigenereWorkbench workbench;

    private KeyWheelView wheel(int slots) {
        workbench = new VigenereWorkbench(CT, VigenereConvention.APLUSB0, slots);
        KeyWheelView v = new KeyWheelView(RuntimeEnvironment.getApplication(), null);
        v.setWorkbench(workbench);
        return v;
    }

    private static LinearLayout cell(View wheel, int slot) {
        return (LinearLayout) ((KeyWheelView) wheel).getChildAt(slot);
    }

    private static TextView letter(View wheel, int slot) {
        return (TextView) cell(wheel, slot).getChildAt(1);
    }

    /**
     * Draws a vertical gesture on the letter area of a cell, {@code dy} pixels
     * in screen coordinates: negative moves the finger up, positive moves it
     * down. The gesture lands on the letter (which does not consume touches) so
     * the wheel's own GestureDetector receives the whole stream.
     */
    private static void swipeCell(LinearLayout cell, int dy) {
        long downTime = SystemClock.uptimeMillis();
        TextView letter = (TextView) cell.getChildAt(1);
        int x = letter.getLeft() + letter.getWidth() / 2;
        int y = letter.getTop() + letter.getHeight() / 2;
        cell.dispatchTouchEvent(MotionEvent.obtain(downTime, downTime,
                MotionEvent.ACTION_DOWN, x, y, 0));
        // A single move must exceed both the touch slop and SWIPE_STEP_PX.
        cell.dispatchTouchEvent(MotionEvent.obtain(downTime, downTime + 32,
                MotionEvent.ACTION_MOVE, x, y + dy, 0));
        cell.dispatchTouchEvent(MotionEvent.obtain(downTime, downTime + 40,
                MotionEvent.ACTION_UP, x, y + dy, 0));
    }

    @Test
    public void rendersOneCellPerKeySlot() {
        assertEquals(3, wheel(3).getChildCount());
    }

    @Test
    public void tapSelectsSlotWithoutChangingItsLetter() {
        KeyWheelView v = wheel(3);
        cell(v, 2).performClick();
        assertEquals(2, workbench.getSelectedSlot());
        assertEquals("\u2013", letter(v, 2).getText().toString());
    }

    @Test
    public void upButtonRevealsAThenStepsUp() {
        KeyWheelView v = wheel(3);
        Button up = (Button) cell(v, 1).getChildAt(0);
        up.performClick();
        assertEquals("A", letter(v, 1).getText().toString());
        up.performClick();
        assertEquals("B", letter(v, 1).getText().toString());
    }

    @Test
    public void downButtonFromBlankRevealsZ() {
        KeyWheelView v = wheel(3);
        Button down = (Button) cell(v, 0).getChildAt(2);
        down.performClick();
        assertEquals("Z", letter(v, 0).getText().toString());
    }

    @Test
    public void upwardSwipeStepsTheLetterUp() {
        KeyWheelView v = wheel(3);
        swipeCell(cell(v, 1), -95 /* finger up */);
        assertEquals("A", letter(v, 1).getText().toString());
        swipeCell(cell(v, 1), -95);
        swipeCell(cell(v, 1), -95);
        // Blank revealed A on the first swipe, then +1 per swipe.
        assertEquals("C", letter(v, 1).getText().toString());
    }

    @Test
    public void downwardSwipeStepsTheLetterDown() {
        KeyWheelView v = wheel(3);
        swipeCell(cell(v, 0), +95 /* finger down */);
        assertEquals("Z", letter(v, 0).getText().toString());
        swipeCell(cell(v, 0), +95);
        assertEquals("Y", letter(v, 0).getText().toString());
    }

    @Test
    public void lockedMarkerSurvivesSelection() {
        KeyWheelView v = wheel(2);
        cell(v, 1).performClick();     // select the slot
        cell(v, 1).performLongClick(); // then lock it
        TextView l = letter(v, 1);
        // The persistent lock marker (underlined letter) stays visible even
        // though the blue selection frame now covers the whole cell.
        assertTrue((l.getPaintFlags() & android.graphics.Paint.UNDERLINE_TEXT_FLAG) != 0);
        // And the selection frame is drawn on top without replacing the lock.
        assertEquals(0xFF1565C0, ((ColorDrawable) cell(v, 1).getBackground()).getColor());
        String descr = cell(v, 1).getContentDescription().toString();
        assertTrue(descr.contains("locked"));
        assertTrue(descr.contains("selected"));
    }

    @Test
    public void longPressTogglesLock() {
        KeyWheelView v = wheel(3);
        cell(v, 1).performLongClick();
        assertTrue(workbench.getSlot(1).isLocked());
        assertTrue(cell(v, 1).getContentDescription().toString().contains("locked"));
        cell(v, 1).performLongClick();
        assertFalse(workbench.getSlot(1).isLocked());
    }

    @Test
    public void selectionAndChangeAreSpelledOutForAccessibility() {
        KeyWheelView v = wheel(3);
        cell(v, 2).performClick();
        assertTrue(cell(v, 2).getContentDescription().toString().contains("selected"));
        ((Button) cell(v, 2).getChildAt(0)).performClick();
        assertTrue(cell(v, 2).getContentDescription().toString().contains("changed"));
    }

    @Test
    public void everyInteractionNotifiesTheHost() {
        final AtomicBoolean notified = new AtomicBoolean(false);
        KeyWheelView v = wheel(2);
        v.setOnWorkbenchChanged(new KeyWheelView.OnWorkbenchChanged() {
            @Override
            public void onWorkbenchChanged(VigenereWorkbench wb) {
                notified.set(true);
            }
        });
        ((Button) cell(v, 0).getChildAt(0)).performClick();
        assertTrue(notified.get());
    }
}
