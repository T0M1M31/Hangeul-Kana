package dev.mozkey.bridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/**
 * Verifies that SoftCommit closes an open Japanese sentence (and clears SegmentStrip state) on
 * editor actions (Search/Send), setComposingRegion, external composing selection (cs >= 0),
 * subtype switch to non-Japanese, and keyboard hide, then cleanly starts a fresh sentence later.
 */
@RunWith(RobolectricTestRunner.class)
public class SegmentStripCloseTest {
    private static final class SimpleEditor extends BaseInputConnection {
        final StringBuilder text = new StringBuilder();
        int s, e, cs = -1, ce = -1;
        int lastAction = -1;

        SimpleEditor(View v) {
            super(v, true);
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
            } else {
                cs = a;
                ce = a + str.length();
            }
            s = e = a + str.length();
            return true;
        }

        @Override public boolean commitText(CharSequence t, int c) {
            String str = t == null ? "" : t.toString();
            int a = cs >= 0 ? cs : s, b = cs >= 0 ? ce : e;
            text.replace(a, b, str);
            s = e = a + str.length();
            cs = ce = -1;
            return true;
        }

        @Override public boolean finishComposingText() {
            cs = ce = -1;
            return true;
        }

        @Override public boolean performEditorAction(int actionCode) {
            lastAction = actionCode;
            return true;
        }

        @Override public ExtractedText getExtractedText(ExtractedTextRequest r, int f) {
            ExtractedText et = new ExtractedText();
            et.text = text.toString();
            et.selectionStart = s;
            et.selectionEnd = e;
            return et;
        }
    }

    private SimpleEditor app;
    private InputConnection ic;

    @Before public void setUp() {
        app = new SimpleEditor(new View(RuntimeEnvironment.getApplication()));
        ic = SoftCommit.wrap(app);
        SoftCommit.fixSelection(0, 0, 0, 0, -1, -1);
    }

    @Test public void performEditorActionClosesOpenSentence() {
        ic.setComposingText("がく", 1);
        ic.setComposingText("学マス", 1);
        assertTrue(SoftCommit.sentenceOpen());

        assertTrue(ic.performEditorAction(EditorInfo.IME_ACTION_SEARCH));
        assertEquals(EditorInfo.IME_ACTION_SEARCH, app.lastAction);
        assertFalse("search action must close open sentence", SoftCommit.sentenceOpen());
        assertEquals("学マス", app.text.toString());

        // Subsequent Japanese typing starts cleanly without overwriting committed text.
        SoftCommit.fixSelection(3, 3, 3, 3, -1, -1);
        ic.setComposingText("あ", 1);
        assertTrue(SoftCommit.sentenceOpen());
        assertEquals("学マスあ", app.text.toString());
    }

    @Test public void setComposingRegionAndNativeFinishCloseSentence() {
        ic.setComposingText("学マス", 1);
        assertTrue(SoftCommit.sentenceOpen());

        ic.setComposingRegion(0, 3);
        assertFalse("setComposingRegion must close soft-commit sentence", SoftCommit.sentenceOpen());

        ic.finishComposingText();
        assertFalse(SoftCommit.sentenceOpen());

        // Back to normal Japanese typing after native composing finishes.
        SoftCommit.fixSelection(3, 3, 3, 3, -1, -1);
        ic.setComposingText("い", 1);
        assertTrue(SoftCommit.sentenceOpen());
        assertEquals("学マスい", app.text.toString());
    }

    @Test public void externalComposingSelectionClosesOpenSentence() {
        ic.setComposingText("学マス", 1);
        assertTrue(SoftCommit.sentenceOpen());

        // Korean or another IME begins composing (cs >= 0) without calling commitText first.
        int cand = SoftCommit.fixSelection(3, 3, 4, 4, 3, 4);
        assertEquals(3, cand);
        assertFalse("external cs >= 0 must close open sentence", SoftCommit.sentenceOpen());
    }

    @Test public void subtypeSwitchAndKeyboardHideCloseAndRecoverCleanly() {
        ic.setComposingText("学マス", 1);
        assertTrue(SoftCommit.sentenceOpen());

        SoftCommit.onNonJapaneseSubtype();
        assertFalse(SoftCommit.sentenceOpen());

        // Simulate Korean text typed in the editor, then returning to Japanese.
        app.commitText("티켓", 1);
        SoftCommit.fixSelection(3, 3, 5, 5, -1, -1);
        ic.setComposingText("か", 1);
        assertTrue(SoftCommit.sentenceOpen());
        assertEquals("学マス티켓か", app.text.toString());

        // Keyboard hidden by app UI closes the open sentence too.
        SoftCommit.onKeyboardHidden();
        assertFalse(SoftCommit.sentenceOpen());
    }

    @Test public void languageTagClassification() {
        assertFalse(SegmentStrip.isNonJapaneseLanguageTag(null));
        assertFalse(SegmentStrip.isNonJapaneseLanguageTag(""));
        assertFalse(SegmentStrip.isNonJapaneseLanguageTag("ja"));
        assertFalse(SegmentStrip.isNonJapaneseLanguageTag("ja-JP"));
        assertFalse(SegmentStrip.isNonJapaneseLanguageTag("ja_JP"));
        assertTrue(SegmentStrip.isNonJapaneseLanguageTag("ko"));
        assertTrue(SegmentStrip.isNonJapaneseLanguageTag("ko-KR"));
        assertTrue(SegmentStrip.isNonJapaneseLanguageTag("en-US"));
    }
}
