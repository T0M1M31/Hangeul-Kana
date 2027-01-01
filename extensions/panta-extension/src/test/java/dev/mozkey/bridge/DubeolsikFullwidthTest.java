package dev.mozkey.bridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.util.ReflectionHelpers.getField;
import static org.robolectric.util.ReflectionHelpers.getStaticField;
import static org.robolectric.util.ReflectionHelpers.setField;
import static org.robolectric.util.ReflectionHelpers.setStaticField;

import android.app.Activity;
import android.graphics.RectF;
import android.inputmethodservice.InputMethodService;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.InputConnection;
import android.widget.FrameLayout;
import android.widget.TextView;
import dev.mozkey.bridge.DubeolsikTable.Mode;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w400dp-h800dp-mdpi")
public class DubeolsikFullwidthTest {
    @Test public void shiftCyclesUpperFirstAndLegendsMatchAllLetters() {
        Mode mode = Mode.DUBEOLSIK;
        assertEquals(Mode.FULLWIDTH_UPPER, mode.next());
        assertEquals(Mode.FULLWIDTH_LOWER, mode.next().next());
        assertEquals(mode, mode.next().next().next());
        for (char c = 'a'; c <= 'z'; c++) {
            assertEquals(DubeolsikTable.labelFor(c), DubeolsikTable.labelFor(c, mode));
            assertEquals("ＡＢＣＤＥＦＧＨＩＪＫＬＭＮＯＰＱＲＳＴＵＶＷＸＹＺ".charAt(c - 'a'),
                DubeolsikTable.labelFor(c, mode.next()).charAt(0));
            assertEquals("ａｂｃｄｅｆｇｈｉｊｋｌｍｎｏｐｑｒｓｔｕｖｗｘｙｚ".charAt(c - 'a'),
                DubeolsikTable.labelFor(c, mode.next().next()).charAt(0));
        }
        assertNull(DubeolsikTable.labelFor('-', Mode.FULLWIDTH_UPPER));
    }

    @Test public void shiftLabelsAndGeometry() {
        for (String s : Arrays.asList("shift", "シフト", "大文字", "시프트", "대문자", "⇧")) {
            assertTrue(s, DubeolsikOverlay.isShiftLabel(s));
        }
        assertFalse(DubeolsikOverlay.isShiftLabel("削除"));
        RectF above = new RectF(0, 50, 60, 100);
        RectF shift = new RectF(0, 100, 60, 150);
        RectF z = new RectF(60, 100, 100, 150);
        RectF x = new RectF(100, 100, 140, 150);
        assertSame(shift, DubeolsikOverlay.rowStart(Arrays.asList(x, above, z, shift), z));
        assertNull(DubeolsikOverlay.rowStart(Arrays.asList(x, above, z), z));
    }

    public static class Ime extends InputMethodService {
        InputConnection ic;
        int reports;
        @Override public InputConnection getCurrentInputConnection() { return ic; }
        @Override public void onUpdateSelection(int a, int b, int c, int d, int e, int f) {
            reports++; // The test supplies the asynchronous Gboard reply.
        }
    }

    private static final class SoftKeyView extends TextView {
        SoftKeyView(Activity context) { super(context); }
    }

    private Activity activity;
    private Glide.Frame frame;
    private FrameLayout keyboard;
    private BaseInputConnection app;
    private Ime ime;

    private void keyboard() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        ime = Robolectric.buildService(Ime.class).get();
        app = new BaseInputConnection(new View(activity), true);
        ime.ic = SoftCommit.wrap(app);
        SoftCommit.fixSelection(0, 0, 0, 0, -1, -1);
        setStaticField(SegmentStrip.class, "service", ime);
        Settings.prefs(activity).edit().putBoolean(Settings.DUBEOLSIK, true).commit();
        frame = new Glide.Frame(activity);
        keyboard = new FrameLayout(activity);
        frame.addView(keyboard);
        setStaticField(Glide.class, "frame", frame);
        row("qwertyuiop", 0, 0);
        row("asdfghjklー", 0, 50);
        key("Shift", 0, 100, 60);
        row("zxcvbnm", 60, 100);
        key("削除", 340, 100, 60);
        DubeolsikOverlay.attach(frame, keyboard);
        activity.setContentView(frame);
        // Robolectric attaches this synthetic IME to an activity whose window starts GONE.
        Object attachInfo = getField(frame, "mAttachInfo");
        setField(attachInfo, "mWindowVisibility", View.VISIBLE);
        int exact = View.MeasureSpec.EXACTLY;
        frame.measure(View.MeasureSpec.makeMeasureSpec(400, exact), View.MeasureSpec.makeMeasureSpec(200, exact));
        frame.layout(0, 0, 400, 200);
        frame.getViewTreeObserver().dispatchOnPreDraw();
        assertTrue(DubeolsikOverlay.active());
    }

    @After public void tearDown() {
        if (activity == null) return;
        activity.setContentView(new View(activity));
        Settings.prefs(activity).edit().remove(Settings.DUBEOLSIK).commit();
        setStaticField(SegmentStrip.class, "service", null);
        setStaticField(Glide.class, "frame", null);
    }

    private void row(String keys, int x, int y) {
        for (int i = 0; i < keys.length(); i++) key(keys.substring(i, i + 1), x + i * 40, y, 40);
    }

    private void key(String text, int x, int y, int width) {
        SoftKeyView key = new SoftKeyView(activity);
        key.setContentDescription(text);
        key.setText(text);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(width, 50);
        lp.leftMargin = x;
        lp.topMargin = y;
        keyboard.addView(key, lp);
    }

    private void tap(int x, int y, boolean consumed) {
        for (int action : new int[] { MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP }) {
            MotionEvent ev = MotionEvent.obtain(0, 0, action, x, y, 0);
            assertEquals(consumed, DubeolsikOverlay.onTouch(ev));
            ev.recycle();
        }
    }

    @Test public void fullwidthSurvivesPassThroughAndRescanButNotDeactivation() {
        keyboard();
        tap(30, 125, true);
        tap(40, 75, true);
        tap(370, 125, false); // Backspace
        tap(200, 175, false); // Space
        DubeolsikOverlay.onSentenceClosed();
        frame.getViewTreeObserver().dispatchOnPreDraw();
        assertEquals(20f, keyboard.getChildAt(10).getTranslationX(), 0.1f);
        assertEquals(View.INVISIBLE, keyboard.getChildAt(19).getVisibility());
        tap(80, 125, true);
        tap(30, 125, true);
        tap(20, 25, true);
        assertEquals("ＡＺｑ", app.getEditable().toString());
        assertFalse(SegmentStrip.shiftEnglish());
        keyboard.setVisibility(View.INVISIBLE);
        frame.getViewTreeObserver().dispatchOnPreDraw();
        assertFalse(DubeolsikOverlay.active());
        assertSame(Mode.DUBEOLSIK, getStaticField(DubeolsikOverlay.class, "inputMode"));
    }

    @Test public void secondThumbOnShiftCommitsFirstFingerInOriginalCase() {
        keyboard();
        tap(30, 125, true);
        MotionEvent.PointerProperties left = new MotionEvent.PointerProperties();
        MotionEvent.PointerProperties right = new MotionEvent.PointerProperties();
        left.id = 0;
        right.id = 1;
        MotionEvent.PointerCoords q = new MotionEvent.PointerCoords();
        MotionEvent.PointerCoords shift = new MotionEvent.PointerCoords();
        q.x = 20;
        q.y = 25;
        shift.x = 30;
        shift.y = 125;
        int second = 1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT;
        for (int action : new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN | second,
                MotionEvent.ACTION_POINTER_UP | second, MotionEvent.ACTION_UP}) {
            MotionEvent ev = MotionEvent.obtain(0, 0, action, action < second ? 1 : 2,
                new MotionEvent.PointerProperties[] {left, right},
                new MotionEvent.PointerCoords[] {q, shift}, 0, 0, 1, 1, 0, 0, 0, 0);
            assertTrue(DubeolsikOverlay.onTouch(ev));
            ev.recycle();
        }
        tap(20, 25, true);
        assertEquals("Ｑｑ", app.getEditable().toString());
    }

    @Test public void hiddenWindowCancelsQueuedLetterAndResetsMode() {
        keyboard();
        ime.ic.setComposingText("入力", 1);
        tap(30, 125, true);
        tap(40, 75, true);
        frame.dispatchWindowVisibilityChanged(View.GONE);
        assertFalse(DubeolsikOverlay.active());
        assertSame(Mode.DUBEOLSIK, getStaticField(DubeolsikOverlay.class, "inputMode"));
        ShadowLooper.idleMainLooper(32, TimeUnit.MILLISECONDS);
        assertEquals("入力", app.getEditable().toString());
    }

    @Test public void longPressPairStillPlacesCursorInsideAfterSubmit() {
        keyboard();
        ime.ic.setComposingText("説明", 1);
        LongPress.insert("（）", true, true);
        assertEquals("説明", app.getEditable().toString());
        ime.ic.commitText("説明", 1);
        ShadowLooper.idleMainLooper(32, TimeUnit.MILLISECONDS);
        assertEquals("説明（）", app.getEditable().toString());
        assertEquals(3, android.text.Selection.getSelectionStart(app.getEditable()));
    }

    @Test public void openSentenceIsFixedBeforeQueuedLetters() {
        keyboard();
        ime.ic.setComposingText("とうきょう", 1);
        assertTrue(SoftCommit.rewrite("東京"));
        assertFalse(SoftCommit.commitLiteral(ime.ic, "Ａ", false));
        tap(30, 125, true);
        tap(40, 75, true);
        tap(80, 125, true);
        assertTrue(ime.reports > 0);
        assertTrue(SoftCommit.sentenceOpen());
        assertEquals("東京", app.getEditable().toString());
        ime.ic.commitText("東京", 1); // Mozkey submit reply
        assertFalse(SoftCommit.sentenceOpen());
        tap(20, 25, true); // Beat the posted close callback.
        assertEquals("東京ＡＺＱ", app.getEditable().toString());
    }

    @Test public void oneLetterFollowsSubmitWithoutAnotherTap() {
        keyboard();
        ime.ic.setComposingText("日本語", 1);
        tap(30, 125, true);
        tap(40, 75, true);
        ime.ic.commitText("日本語", 1);
        ShadowLooper.idleMainLooper(32, TimeUnit.MILLISECONDS);
        assertEquals("日本語Ａ", app.getEditable().toString());
        tap(30, 125, true);
        tap(30, 125, true);
        assertSame(Mode.DUBEOLSIK, getStaticField(DubeolsikOverlay.class, "inputMode"));
    }

    @Test public void shiftFlushesHeldConsonantThroughGboardFirst() {
        keyboard();
        StringBuilder romaji = new StringBuilder();
        for (int i = 0; i < keyboard.getChildCount(); i++) {
            keyboard.getChildAt(i).setOnTouchListener((key, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_UP) romaji.append(key.getContentDescription());
                return true;
            });
        }
        tap(40, 75, true); // ㅁ
        assertEquals("", romaji.toString());
        tap(30, 125, true);
        assertEquals("nn", romaji.toString());
        tap(40, 75, true);
        assertEquals("Ａ", app.getEditable().toString());
    }

    @Test public void timeoutLeavesOpenSentenceUntouched() {
        keyboard();
        ime.ic.setComposingText("未確定", 1);
        tap(30, 125, true);
        tap(40, 75, true);
        ShadowLooper.idleMainLooper(700, TimeUnit.MILLISECONDS);
        assertTrue(SoftCommit.sentenceOpen());
        ime.ic.commitText("未確定", 1);
        tap(80, 125, true);
        assertEquals("未確定Ｚ", app.getEditable().toString());
    }

    @Test public void lateSubmitCannotTypeIntoAnotherEditor() {
        keyboard();
        ime.ic.setComposingText("日本", 1);
        LiteralCommit pending = new LiteralCommit(false);
        pending.insert(ime, "Ａ");
        assertTrue(pending.waiting());
        BaseInputConnection next = new BaseInputConnection(new View(activity), true);
        ime.ic = SoftCommit.wrap(next);
        pending.run();
        assertFalse(pending.waiting());
        assertEquals("日本", app.getEditable().toString());
        assertEquals("", next.getEditable().toString());
    }
}
