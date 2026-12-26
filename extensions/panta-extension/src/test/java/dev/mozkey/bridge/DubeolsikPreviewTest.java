package dev.mozkey.bridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import java.util.ArrayDeque;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/**
 * Unit tests for 2-beolsik in-editor composing preview ({@code ㅇ}/{@code ㄴ}/{@code ㅅ}) in
 * {@link SoftCommit}, including delayed selection reports, atomic replacement, Backspace cancel,
 * Space/Enter safety nets, and external user taps.
 */
@RunWith(RobolectricTestRunner.class)
public class DubeolsikPreviewTest {
    private static final class Editor extends BaseInputConnection {
        final StringBuilder text = new StringBuilder();
        final ArrayDeque<int[]> reports = new ArrayDeque<>();
        int s, e, cs = -1, ce = -1, batch;
        int lastS = -1, lastE = -1, lastCs = -2, lastCe = -2;
        int emptyReplaceCount;

        Editor(View v) {
            super(v, true);
        }

        private void changed() {
            if (batch == 0 && (s != lastS || e != lastE || cs != lastCs || ce != lastCe)) {
                lastS = s;
                lastE = e;
                lastCs = cs;
                lastCe = ce;
                reports.add(new int[] {s, e, cs, ce});
            }
        }

        @Override public boolean beginBatchEdit() {
            batch++;
            return true;
        }

        @Override public boolean endBatchEdit() {
            batch--;
            changed();
            return true;
        }

        @Override public boolean setComposingRegion(int a, int b) {
            cs = a;
            ce = b;
            return true;
        }

        @Override public boolean setComposingText(CharSequence t, int c) {
            String str = t == null ? "" : t.toString();
            int a = cs >= 0 ? cs : s, b = cs >= 0 ? ce : e;
            text.replace(a, b, str);
            if (str.isEmpty()) {
                cs = ce = -1;
                emptyReplaceCount++;
            } else {
                cs = a;
                ce = a + str.length();
            }
            s = e = a + str.length();
            changed();
            return true;
        }

        @Override public boolean finishComposingText() {
            cs = ce = -1;
            changed();
            return true;
        }

        @Override public boolean commitText(CharSequence t, int c) {
            String str = t == null ? "" : t.toString();
            int a = cs >= 0 ? cs : s, b = cs >= 0 ? ce : e;
            text.replace(a, b, str);
            if (str.isEmpty() && a < b) emptyReplaceCount++;
            s = e = a + str.length();
            cs = ce = -1;
            changed();
            return true;
        }

        @Override public boolean setSelection(int a, int b) {
            s = a;
            e = b;
            changed();
            return true;
        }

        @Override public boolean deleteSurroundingText(int before, int after) {
            int from = Math.max(0, s - before);
            int to = Math.min(text.length(), e + after);
            text.delete(from, to);
            s = e = from;
            changed();
            return true;
        }

        @Override public boolean sendKeyEvent(KeyEvent k) {
            if (k.getAction() == KeyEvent.ACTION_DOWN) {
                if (k.getKeyCode() == KeyEvent.KEYCODE_DEL && s > 0) {
                    deleteSurroundingText(1, 0);
                } else if (k.getKeyCode() == KeyEvent.KEYCODE_ENTER) {
                    commitText("\n", 1);
                }
            }
            return true;
        }

        @Override public CharSequence getTextBeforeCursor(int n, int f) {
            return text.substring(Math.max(0, s - n), s);
        }

        @Override public CharSequence getTextAfterCursor(int n, int f) {
            return text.substring(e, Math.min(text.length(), e + n));
        }

        @Override public CharSequence getSelectedText(int f) {
            return s == e ? null : text.substring(s, e);
        }

        @Override public ExtractedText getExtractedText(ExtractedTextRequest r, int f) {
            ExtractedText t = new ExtractedText();
            t.text = text.toString();
            t.selectionStart = s;
            t.selectionEnd = e;
            return t;
        }
    }

    private Editor app;
    private InputConnection ic;

    @Before public void setUp() {
        app = new Editor(new View(RuntimeEnvironment.getApplication()));
        ic = SoftCommit.wrap(app);
        SoftCommit.fixSelection(0, 0, 0, 0, -1, -1);
    }

    private void drainReports(int max) {
        while (max-- > 0 && !app.reports.isEmpty()) {
            int[] r = app.reports.poll();
            SoftCommit.fixSelection(0, 0, r[0], r[1], r[2], r[3]);
        }
    }

    @Test public void emptyBoxAndOpenSentenceAtomicPreview() {
        // Test across delayed selection report counts (0 = async WebView, 99 = fast editor).
        for (int delay : new int[] {0, 1, 99}) {
            setUp();
            // ㅇ -> あ -> あㅇ -> あい (zero empty intermediate steps!)
            assertTrue(SoftCommit.setDubeolPreview("ㅇ"));
            assertEquals("ㅇ", app.text.toString());
            assertEquals(0, app.cs);
            assertEquals(1, app.ce);
            assertTrue(SoftCommit.hasDubeolPreview());
            drainReports(delay);
            assertFalse("preview on empty box must not open sentence", SoftCommit.sentenceOpen());

            // Atomic replacement: ㅇ -> あ
            ic.setComposingText("あ", 1);
            assertEquals("あ", app.text.toString());
            assertEquals(-1, app.cs);
            assertFalse(SoftCommit.hasDubeolPreview());
            assertTrue(SoftCommit.sentenceOpen());
            assertEquals("no empty intermediate delete allowed", 0, app.emptyReplaceCount);
            drainReports(delay);
            assertTrue("sentence must stay open after late preview reports", SoftCommit.sentenceOpen());

            // End of open sentence: あ -> あㅇ
            assertTrue(SoftCommit.setDubeolPreview("ㅇ"));
            assertEquals("あㅇ", app.text.toString());
            assertEquals(1, app.cs);
            assertEquals(2, app.ce);
            drainReports(delay);
            assertTrue("preview report must keep sentence open", SoftCommit.sentenceOpen());

            // Atomic replacement: あㅇ -> あい
            ic.setComposingText("あい", 1);
            assertEquals("あい", app.text.toString());
            assertEquals(-1, app.cs);
            assertFalse(SoftCommit.hasDubeolPreview());
            assertEquals("no empty intermediate delete allowed", 0, app.emptyReplaceCount);
            drainReports(99);
            assertTrue(SoftCommit.sentenceOpen());
            assertEquals("あい", app.text.toString());
        }
    }

    @Test public void multiCharRomajiAndRepeatedConsonants() {
        // d + d + k -> ㅇ -> n -> ん -> んㅇ -> んあ
        for (int delay : new int[] {0, 1, 99}) {
            setUp();
            assertTrue(SoftCommit.setDubeolPreview("ㅇ"));
            drainReports(delay);
            ic.setComposingText("n", 1);
            assertEquals("n", app.text.toString());
            drainReports(delay);
            ic.setComposingText("ん", 1);
            assertEquals("ん", app.text.toString());
            drainReports(delay);
            assertTrue(SoftCommit.setDubeolPreview("ㅇ"));
            assertEquals("んㅇ", app.text.toString());
            drainReports(delay);
            ic.setComposingText("んあ", 1);
            drainReports(99);
            assertEquals("んあ", app.text.toString());
            assertTrue(SoftCommit.sentenceOpen());
            assertEquals(0, app.emptyReplaceCount);
        }

        // t + t + k -> ㅅ -> x -> xt -> っ -> っㅅ -> っs -> っさ
        setUp();
        assertTrue(SoftCommit.setDubeolPreview("ㅅ"));
        ic.setComposingText("x", 1);
        ic.setComposingText("xt", 1);
        ic.setComposingText("っ", 1);
        assertTrue(SoftCommit.setDubeolPreview("ㅅ"));
        assertEquals("っㅅ", app.text.toString());
        ic.setComposingText("っs", 1);
        ic.setComposingText("っさ", 1);
        drainReports(99);
        assertEquals("っさ", app.text.toString());
        assertTrue(SoftCommit.sentenceOpen());
        assertEquals(0, app.emptyReplaceCount);
    }

    @Test public void backspaceCancelOnEmptyBoxAndOpenSentence() {
        // Empty box: ㅇ then BS cancel -> empty, then type か cleanly even with delayed reports.
        for (int delay : new int[] {0, 99}) {
            setUp();
            assertTrue(SoftCommit.setDubeolPreview("ㅇ"));
            assertEquals("ㅇ", app.text.toString());
            drainReports(delay);
            SoftCommit.clearDubeolPreview(true);
            assertEquals("", app.text.toString());
            assertFalse(SoftCommit.hasDubeolPreview());
            drainReports(delay);
            ic.setComposingText("k", 1);
            ic.setComposingText("か", 1);
            drainReports(99);
            assertEquals("か", app.text.toString());
            assertTrue(SoftCommit.sentenceOpen());
        }

        // Open sentence: ま then ㅅ then BS cancel -> ま stays open and intact.
        for (int delay : new int[] {0, 99}) {
            setUp();
            ic.setComposingText("ま", 1);
            drainReports(delay);
            assertTrue(SoftCommit.setDubeolPreview("ㅅ"));
            assertEquals("まㅅ", app.text.toString());
            drainReports(delay);
            SoftCommit.clearDubeolPreview(true);
            assertEquals("ま", app.text.toString());
            drainReports(99);
            assertTrue("sentence must stay open after preview BS cancel", SoftCommit.sentenceOpen());
            ic.setComposingText("また", 1);
            drainReports(99);
            assertEquals("また", app.text.toString());
        }
    }

    @Test public void safetyNetsPreventStrayJamoOnCommitFinishAndExternalTap() {
        // finishComposingText while preview is active must delete preview, not commit "ㅇ".
        setUp();
        assertTrue(SoftCommit.setDubeolPreview("ㅇ"));
        drainReports(99);
        ic.finishComposingText();
        assertEquals("", app.text.toString());
        assertFalse(SoftCommit.hasDubeolPreview());

        // commitText on open sentence with stray preview removes preview atomically.
        setUp();
        ic.setComposingText("あ", 1);
        drainReports(99);
        assertTrue(SoftCommit.setDubeolPreview("ㅇ"));
        assertEquals("あㅇ", app.text.toString());
        ic.commitText("あ", 1);
        drainReports(99);
        assertEquals("あ", app.text.toString());
        assertFalse(SoftCommit.hasDubeolPreview());

        // Hardware Enter while preview active deletes stray preview before newline.
        setUp();
        assertTrue(SoftCommit.setDubeolPreview("ㄴ"));
        drainReports(99);
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        assertEquals("\n", app.text.toString());

        // External user tap inside open sentence while preview is showing clears preview and keeps sentence.
        setUp();
        ic.setComposingText("あいう", 1);
        drainReports(99);
        assertTrue(SoftCommit.setDubeolPreview("ㅇ"));
        drainReports(99);
        assertEquals("あいうㅇ", app.text.toString());
        // Simulate user tapping between あ and い (offset 1).
        app.s = app.e = 1;
        int candStart = SoftCommit.fixSelection(4, 4, 1, 1, 3, 4);
        assertEquals("あいう", app.text.toString());
        assertEquals(1, app.s);
        assertEquals(0, candStart);
        assertEquals(3, SoftCommit.fixedCandEnd());
        assertFalse(SoftCommit.hasDubeolPreview());
        assertTrue(SoftCommit.sentenceOpen());
    }

    @Test public void latePrePreviewReportAfterNewlineDoesNotWipePreview() {
        setUp();
        assertTrue(SoftCommit.setDubeolPreview("ㅇ"));
        ic.setComposingText("あ", 1);
        ic.commitText("あ", 1);
        ic.commitText("\n", 1);
        // Do not drain reports yet: app.reports holds stale (1,1,0,1), (1,1,-1,-1), (2,2,-1,-1).
        assertTrue(SoftCommit.setDubeolPreview("ㅇ"));
        assertEquals("あ\nㅇ", app.text.toString());
        drainReports(99);
        assertEquals("あ\nㅇ", app.text.toString());
        assertTrue(SoftCommit.hasDubeolPreview());
        ic.setComposingText("あ", 1);
        drainReports(99);
        assertEquals("あ\nあ", app.text.toString());
        assertFalse(SoftCommit.hasDubeolPreview());
    }

    @Test public void fallbackWhenSelectionOrMidSentenceOrNative() {
        // Active selection: preview must return false and leave selected text untouched.
        setUp();
        ic.commitText("hello", 1);
        drainReports(99);
        app.s = 1;
        app.e = 4;
        SoftCommit.fixSelection(5, 5, 1, 4, -1, -1);
        assertFalse(SoftCommit.setDubeolPreview("ㅇ"));
        assertEquals("hello", app.text.toString());

        // Mid-sentence cursor: preview must return false and keep sentence untouched.
        setUp();
        ic.setComposingText("あいう", 1);
        drainReports(99);
        app.s = app.e = 1;
        SoftCommit.fixSelection(3, 3, 1, 1, -1, -1);
        assertFalse(SoftCommit.setDubeolPreview("ㅇ"));
        assertEquals("あいう", app.text.toString());

        // Native reconversion: preview must return false.
        setUp();
        ic.commitText("東京", 1);
        drainReports(99);
        ic.setComposingRegion(0, 2);
        assertFalse(SoftCommit.setDubeolPreview("ㅇ"));
        assertEquals("東京", app.text.toString());
    }
}
