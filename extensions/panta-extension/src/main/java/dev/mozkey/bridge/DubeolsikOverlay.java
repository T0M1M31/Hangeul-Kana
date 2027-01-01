package dev.mozkey.bridge;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.inputmethod.InputConnection;
import android.widget.FrameLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import dev.mozkey.bridge.DubeolsikTable.Mode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Korean 2-beolsik (두벌식) visual overlay and touch interceptor for Gboard's Japanese QWERTY
 * keyboard.
 *
 * Keeps Gboard's Japanese subtype (and thus Mozkey, Zenz, SoftCommit, SegmentStrip, GlassLayer,
 * and LongPress) active underneath. On the Japanese QWERTY kana page:
 * - Hides the Latin letter {@link TextView} inside each of the 26 letter keys (leaving Gboard's
 *   key shapes, themes, glass refraction, and sub-labels intact) and draws the 2-beolsik Hangul
 *   jamo in its place.
 * - Hides the 10th middle-row {@code ー} key and centers {@code a..l} (9 keys) under {@code q..p}
 *   so the middle row matches Korean 2-beolsik geometry. Standalone {@code ㅡ} ({@code m}) injects
 *   {@code ー} through the hidden {@code ー} key (or falls back to direct commitText if absent).
 * - Shift cycles between kana, full-width uppercase and full-width lowercase on the same keys.
 * - In kana mode converts key taps via {@link DubeolsikEngine} into serialized synthetic romaji taps through
 *   {@link Glide#injectTaps}, with a brief settle gap after upgrade Backspaces so async/WebView
 *   editors (such as OpenMausBot) do not lose the replacement character on the first letter.
 *
 * Automatically deactivates and restores all views on the English page ({@code あa}), symbol/number
 * pages, 12-key keyboards, Korean/English subtypes, password fields, and inline Gboard editors.
 */
final class DubeolsikOverlay {
    private static final String TAG = "MozkeyBridge";
    private static final int HALF_ASCII = 3;
    private static final int FULL_ASCII = 4;
    private static final String MIDDLE_ROW = "asdfghjkl";
    /** Settle delay (ms) between a 3-stroke upgrade Backspace (e.g. お->わ) and replacement taps. */
    private static final long UPGRADE_SETTLE_MS = 40L;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final DubeolsikEngine engine = new DubeolsikEngine();

    private static Glide.Frame frame;
    private static View gboard;
    private static OverlayView overlay;
    private static PopupWindow previewWindow;
    private static PreviewBadgeView previewBadge;
    private static boolean enabled;
    private static boolean active;
    private static boolean stale = true;
    private static char pageKey;

    private static final Map<Character, RectF> keys = new HashMap<>();
    private static final Map<Character, LabelAnchor> anchors = new HashMap<>();
    private static final Set<TextView> hiddenViews = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<View> shiftedRowViews = Collections.newSetFromMap(new WeakHashMap<>());
    private static View hiddenDashView;
    private static RectF hiddenDashRect;
    private static RectF dashTapRect;
    private static RectF backspace;
    private static RectF shiftKey;
    private static Mode inputMode = Mode.DUBEOLSIK;
    private static final LiteralCommit literals = new LiteralCommit(false);

    // Active touch pointers on the 26 letter keys (pointerId -> lowercase qwerty letter).
    private static final Map<Integer, Character> downKeys = new HashMap<>();
    // Order pointers landed so two-thumb roll-over fires in exact press order.
    private static final List<Integer> downOrder = new ArrayList<>();
    // Pointers already committed (roll-over) or cancelled (off-key / Backspace absorbed / LongPress).
    private static final Set<Integer> swallowPointers = new HashSet<>();

    // Serialized FIFO tap queue so upgrade BS + replacement romaji never reorder under fast typing.
    private static final ArrayDeque<TapStep> tapQueue = new ArrayDeque<>();
    private static boolean drainScheduled;
    private static boolean upgradeInFlight;
    private static final Runnable DRAIN = DubeolsikOverlay::drainNextStep;

    /** Measured position and style of one key's primary Latin TextView (or SoftKeyView fallback). */
    private static final class LabelAnchor {
        final RectF keyRect;
        final float cx;
        final float cy;
        final float textSize;
        final int textColor;
        final Typeface typeface;
        final boolean hidTextView;

        LabelAnchor(RectF keyRect, float cx, float cy, float textSize, int textColor,
                Typeface typeface, boolean hidTextView) {
            this.keyRect = keyRect;
            this.cx = cx;
            this.cy = cy;
            this.textSize = textSize;
            this.textColor = textColor;
            this.typeface = typeface;
            this.hidTextView = hidTextView;
        }
    }

    /** One serialized synthetic injection step. */
    private static final class TapStep {
        final long delayMs;
        final List<RectF> taps;
        final boolean needsHiddenDash;
        final String directFallback;

        TapStep(long delayMs, List<RectF> taps, boolean needsHiddenDash, String directFallback) {
            this.delayMs = delayMs;
            this.taps = taps;
            this.needsHiddenDash = needsHiddenDash;
            this.directFallback = directFallback;
        }
    }

    private DubeolsikOverlay() {}

    // ------------------------------------------------------------------ lifecycle

    static void attach(Glide.Frame f, View gboardView) {
        deactivate();
        frame = f;
        gboard = gboardView;
        stale = true;
        Context ctx = f.getContext();
        enabled = Settings.bool(ctx, Settings.DUBEOLSIK, false);

        if (overlay == null || overlay.getContext() != ctx) {
            overlay = new OverlayView(ctx);
        }
        if (overlay.getParent() instanceof ViewGroup) {
            ((ViewGroup) overlay.getParent()).removeView(overlay);
        }
        f.addView(overlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final Glide.Frame own = f;
        ViewTreeObserver.OnPreDrawListener preDraw = () -> {
            if (own == frame) update();
            return true;
        };
        ViewTreeObserver.OnGlobalLayoutListener layout = () -> stale = true;
        f.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                watch(v.getViewTreeObserver(), preDraw, layout);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                v.getViewTreeObserver().removeOnPreDrawListener(preDraw);
                v.getViewTreeObserver().removeOnGlobalLayoutListener(layout);
                deactivate();
            }
        });
        if (f.isAttachedToWindow()) {
            watch(f.getViewTreeObserver(), preDraw, layout);
        }
    }

    private static void watch(ViewTreeObserver observer, ViewTreeObserver.OnPreDrawListener preDraw,
            ViewTreeObserver.OnGlobalLayoutListener layout) {
        observer.addOnPreDrawListener(preDraw);
        observer.addOnGlobalLayoutListener(layout);
        stale = true;
    }

    static void onSettingsChanged() {
        main.post(() -> {
            if (frame == null) return;
            enabled = Settings.bool(frame.getContext(), Settings.DUBEOLSIK, false);
            stale = true;
            if (!enabled) {
                deactivate();
            } else {
                update();
            }
        });
    }

    /** True while the 2-beolsik overlay is active on the Japanese QWERTY kana page. */
    static boolean active() {
        return active;
    }

    /** Hard reset on editor switch or deactivation. Any thread. */
    static void resetEngine() {
        engine.reset();
        postSyncPreview();
    }

    /**
     * Called from {@link SegmentStrip#onSentenceClosed()}. Ignores closes caused by our own
     * in-flight upgrade Backspace or while an unemitted consonant (including deferred
     * {@code d}/{@code s}/{@code t}) is held in {@code buf}, so starting a new word is never
     * wiped by a late sentence-close callback.
     */
    static void onSentenceClosed() {
        // The close can arrive on a worker, inside SoftCommit's batch edit.
        if (literals.waiting()) main.post(literals::flushIfReady);
        if (Glide.isInjecting() || upgradeInFlight) return;
        if (!engine.pendingBuf().isEmpty() && engine.pendingEmitted().isEmpty()) return;
        engine.reset();
        postSyncPreview();
    }

    /** LongPress popup took this touch: cancel any pending key tap and hide preview badge. */
    static void dropTouch() {
        dismissPreviewPopup();
        if (downKeys.isEmpty()) return;
        swallowPointers.addAll(downKeys.keySet());
        downKeys.clear();
        downOrder.clear();
        if (overlay != null) overlay.invalidate();
    }

    // ------------------------------------------------------------------ state & scan

    private static void deactivate() {
        boolean wasActive = active;
        dismissPreviewPopup();
        clearQueue();
        active = false;
        keys.clear();
        anchors.clear();
        backspace = null;
        shiftKey = null;
        inputMode = Mode.DUBEOLSIK;
        literals.cancel();
        downKeys.clear();
        downOrder.clear();
        swallowPointers.clear();
        engine.reset();
        restoreHiddenTextViews(null);
        restoreMiddleRowLayout();
        if (wasActive && overlay != null) overlay.invalidate();
    }

    private static void clearQueue() {
        main.removeCallbacks(DRAIN);
        tapQueue.clear();
        drainScheduled = false;
        upgradeInFlight = false;
    }

    private static void flushQueueNow() {
        if (tapQueue.isEmpty() && !drainScheduled) return;
        main.removeCallbacks(DRAIN);
        drainScheduled = false;
        while (!tapQueue.isEmpty()) {
            TapStep step = tapQueue.pollFirst();
            executeStep(step);
        }
        upgradeInFlight = false;
    }

    private static void restoreHiddenTextViews(Set<TextView> keepHidden) {
        Iterator<TextView> it = hiddenViews.iterator();
        while (it.hasNext()) {
            TextView tv = it.next();
            if (tv == null) {
                it.remove();
                continue;
            }
            if (keepHidden == null || !keepHidden.contains(tv)) {
                try {
                    if (tv.getAlpha() < 0.99f) tv.setAlpha(1f);
                } catch (Throwable ignored) {}
                it.remove();
            }
        }
    }

    private static void restoreMiddleRowLayout() {
        boolean changed = false;
        Iterator<View> it = shiftedRowViews.iterator();
        while (it.hasNext()) {
            View v = it.next();
            if (v != null) {
                try {
                    if (Math.abs(v.getTranslationX()) > 0.1f) {
                        v.setTranslationX(0f);
                        changed = true;
                    }
                } catch (Throwable ignored) {}
            }
            it.remove();
        }
        if (hiddenDashView != null) {
            try {
                hiddenDashView.setAlpha(1f);
                hiddenDashView.setVisibility(View.VISIBLE);
            } catch (Throwable ignored) {}
            hiddenDashView = null;
            changed = true;
        }
        hiddenDashRect = null;
        dashTapRect = null;
        if (changed) GlassLayer.changed();
    }

    private static boolean eligible() {
        if (!enabled || frame == null || gboard == null || !frame.isAttachedToWindow()) return false;
        if (frame.getWindowVisibility() != View.VISIBLE || FitKeyboard.active()
                || SoftCommit.inPasswordField()
                || SegmentStrip.isInlineEditorActive()
                || SegmentStrip.shiftEnglish()
                || !Glide.isJapaneseSubtype()) {
            return false;
        }
        return true;
    }

    private static void update() {
        try {
            if (!eligible()) {
                if (active || !hiddenViews.isEmpty() || hiddenDashView != null || !shiftedRowViews.isEmpty()) {
                    deactivate();
                }
                stale = true;
                return;
            }
            if (stale || !active) {
                stale = false;
                if (!scanAndApply()) {
                    if (active || !hiddenViews.isEmpty() || hiddenDashView != null || !shiftedRowViews.isEmpty()) {
                        deactivate();
                    }
                    return;
                }
                active = true;
                if (overlay != null) overlay.invalidate();
                return;
            }
            if (!scanAndApply()) {
                deactivate();
            }
        } catch (Throwable t) {
            Log.e(TAG, "dubeolsik update", t);
            deactivate();
        }
    }

    /**
     * Scans Gboard's current SoftKeyViews for a 26-letter Japanese QWERTY kana page, hides the
     * 10th middle-row {@code ー} key to center {@code a..l} (9 keys), and updates label anchors.
     */
    private static boolean scanAndApply() {
        if (gboard == null || frame == null || !gboard.isAttachedToWindow()) return false;
        int[] f = new int[2];
        int[] p = new int[2];
        frame.getLocationInWindow(f);

        List<View> found = new ArrayList<>();
        ArrayDeque<View> todo = new ArrayDeque<>();
        todo.add(gboard);
        float minW = dp(20);
        float maxW = frame.getWidth() * 0.2f;
        float minH = dp(30);
        float maxH = dp(90);

        while (!todo.isEmpty()) {
            View v = todo.poll();
            if ((v.getVisibility() != View.VISIBLE && v != hiddenDashView)
                    || v.getWidth() <= 0 || v.getHeight() <= 0) {
                continue;
            }
            String name = v.getClass().getSimpleName();
            if (name.equals("SoftKeyView") || (name.contains("Key") && !(v instanceof ViewGroup)
                    && v.getWidth() >= minW && v.getWidth() <= maxW
                    && v.getHeight() >= minH && v.getHeight() <= maxH)) {
                found.add(v);
                continue;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) todo.add(g.getChildAt(i));
            }
        }

        Map<Character, RectF> map = new HashMap<>();
        Map<Character, View> views = new HashMap<>();
        RectF bs = null;
        RectF shift = null;
        List<RectF> rects = new ArrayList<>();
        Map<RectF, String> names = new IdentityHashMap<>();
        Map<RectF, View> rectToView = new IdentityHashMap<>();
        pageKey = 0;

        for (View v : found) {
            v.getLocationInWindow(p);
            RectF r = new RectF(
                p[0] - f[0],
                p[1] - f[1],
                p[0] - f[0] + v.getWidth(),
                p[1] - f[1] + v.getHeight()
            );
            String l = label(v).trim().toLowerCase(Locale.ROOT);
            if (l.equals("アルファベット入力キーボード")) pageKey = 'a';
            else if (l.equals("かな入力キーボード") && pageKey == 0) pageKey = 'k';
            if (r.width() < minW || r.width() > maxW || r.height() < minH || r.height() > maxH) continue;
            rects.add(r);
            names.put(r, l);
            rectToView.put(r, v);
            boolean letter = l.length() == 1 && l.charAt(0) >= 'a' && l.charAt(0) <= 'z';
            if (letter) {
                char c = l.charAt(0);
                map.put(c, r);
                views.put(c, v);
            } else if (l.equals("ー") || l.equals("-") || l.contains("長音")) {
                map.put('-', r);
                views.put('-', v);
            } else if (isShiftLabel(l)) {
                shift = r;
            } else if (l.contains("削除") || l.contains("삭제") || l.contains("delete") || l.contains("backspace")) {
                bs = r;
            }
        }

        // Check English page (あa) or Mozkey ASCII mode before proceeding.
        int mode = pageKey == 0 ? MozkeyBridge.inputMode() : -1;
        if (pageKey == 'k' || mode == HALF_ASCII || mode == FULL_ASCII) {
            return false;
        }

        if (map.size() < 26) {
            geometry(rects, map);
            if (!Glide.mayBeLetters(map, names)) return false;
            for (Map.Entry<Character, RectF> e : map.entrySet()) {
                char c = e.getKey();
                if (!views.containsKey(c)) {
                    View v = rectToView.get(e.getValue());
                    if (v != null) views.put(c, v);
                }
            }
        }
        int letterCount = 0;
        for (char c = 'a'; c <= 'z'; c++) {
            if (map.containsKey(c)) letterCount++;
        }
        if (letterCount < 26) return false;
        if (bs == null) bs = rowEnd(rects, map.get('m'));
        // Some accessible letter labels also contain 大文字 (e.g. "大文字 m").
        RectF z = map.get('z');
        if (shift == null || shift.centerX() >= z.left
                || Math.abs(shift.centerY() - z.centerY()) >= z.height() / 2) {
            shift = rowStart(rects, z);
        }
        boolean shiftMoved = shift == null ? shiftKey != null : !shift.equals(shiftKey);
        shiftKey = shift;

        // Align middle row (a..l) to 9 centered keys by hiding the 10th `ー` key if present.
        applyMiddleRowAlignment(map, views);

        keys.clear();
        keys.putAll(map);
        backspace = bs;

        // Measure primary Latin TextView inside each letter key and hide only that TextView.
        Set<TextView> nextHidden = Collections.newSetFromMap(new IdentityHashMap<>());
        Map<Character, LabelAnchor> nextAnchors = new HashMap<>(32);
        int[] palette = SegmentStrip.colors(frame.getContext());
        int fallbackTextColor = palette[2];
        float fallbackTextSize = dp(20);

        for (char c = 'a'; c <= 'z'; c++) {
            RectF r = map.get(c);
            View kv = views.get(c);
            TextView tv = kv != null ? findLetterTextView(kv, c) : null;
            if (tv != null) {
                tv.getLocationInWindow(p);
                float cx = p[0] - f[0] + tv.getWidth() * 0.5f;
                float cy = p[1] - f[1] + tv.getHeight() * 0.5f;
                float ts = tv.getTextSize() > 0 ? tv.getTextSize() : fallbackTextSize;
                int tc = tv.getCurrentTextColor();
                if ((tc >>> 24) == 0) tc = fallbackTextColor;
                nextAnchors.put(c, new LabelAnchor(r, cx, cy, ts, tc, tv.getTypeface(), true));
                if (tv.getAlpha() > 0.01f) tv.setAlpha(0f);
                nextHidden.add(tv);
                hiddenViews.add(tv);
            } else {
                nextAnchors.put(c, new LabelAnchor(r, r.centerX(), r.centerY(),
                    fallbackTextSize, fallbackTextColor, Typeface.DEFAULT, false));
            }
        }
        restoreHiddenTextViews(nextHidden);

        boolean changed = shiftMoved || anchors.size() != nextAnchors.size();
        if (!changed) {
            for (Map.Entry<Character, LabelAnchor> e : nextAnchors.entrySet()) {
                LabelAnchor prev = anchors.get(e.getKey());
                LabelAnchor cur = e.getValue();
                if (prev == null
                        || Math.abs(prev.cx - cur.cx) > 0.5f
                        || Math.abs(prev.cy - cur.cy) > 0.5f
                        || prev.textColor != cur.textColor) {
                    changed = true;
                    break;
                }
            }
        }
        anchors.clear();
        anchors.putAll(nextAnchors);
        if (changed) {
            if (overlay != null) overlay.invalidate();
            syncPreviewPopup();
        }
        return true;
    }

    /**
     * When Gboard's Japanese QWERTY places {@code ー} as a 10th key to the right of {@code l},
     * hides {@code ー} ({@code INVISIBLE} + {@code alpha=0}) and shifts {@code a..l} right by
     * half a key width so the middle row centers cleanly under {@code q..p} like Korean 2-beolsik.
     */
    private static void applyMiddleRowAlignment(Map<Character, RectF> map, Map<Character, View> views) {
        View dashView = views.get('-');
        RectF dashRect = map.get('-');
        RectF qRect = map.get('q');
        RectF pRect = map.get('p');
        RectF aRect = map.get('a');
        RectF lRect = map.get('l');
        View aView = views.get('a');
        View lView = views.get('l');

        boolean hasAllRow2 = dashView != null && dashRect != null
            && qRect != null && pRect != null && aRect != null && lRect != null
            && aView != null && lView != null;
        if (hasAllRow2) {
            for (int i = 0; i < MIDDLE_ROW.length(); i++) {
                if (views.get(MIDDLE_ROW.charAt(i)) == null) {
                    hasAllRow2 = false;
                    break;
                }
            }
        }

        if (!hasAllRow2) {
            if (hiddenDashView != null || !shiftedRowViews.isEmpty()) restoreMiddleRowLayout();
            return;
        }

        float aUnshiftedLeft = aRect.left - aView.getTranslationX();
        float lUnshiftedRight = lRect.right - lView.getTranslationX();
        float dashUnshiftedLeft = dashRect.left - dashView.getTranslationX();
        boolean dashOnMiddleRow = Math.abs(dashRect.centerY() - lRect.centerY()) < lRect.height() * 0.5f
            && dashUnshiftedLeft >= lUnshiftedRight - dp(4);
        if (!dashOnMiddleRow) {
            if (hiddenDashView != null || !shiftedRowViews.isEmpty()) restoreMiddleRowLayout();
            return;
        }

        float row1Center = (qRect.left + pRect.right) * 0.5f;
        float row2UnshiftedCenter = (aUnshiftedLeft + lUnshiftedRight) * 0.5f;
        float shiftX = row1Center - row2UnshiftedCenter;
        if (shiftX <= dp(4) || shiftX >= lRect.width()) {
            if (hiddenDashView != null || !shiftedRowViews.isEmpty()) restoreMiddleRowLayout();
            return;
        }

        boolean layoutChanged = false;
        if (hiddenDashView != null && hiddenDashView != dashView) {
            try {
                hiddenDashView.setAlpha(1f);
                hiddenDashView.setVisibility(View.VISIBLE);
            } catch (Throwable ignored) {}
            layoutChanged = true;
        }

        Set<View> nextShifted = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int i = 0; i < MIDDLE_ROW.length(); i++) {
            char c = MIDDLE_ROW.charAt(i);
            View v = views.get(c);
            RectF r = map.get(c);
            float oldTx = v.getTranslationX();
            if (Math.abs(oldTx - shiftX) > 0.5f) {
                v.setTranslationX(shiftX);
                if (r != null) r.offset(shiftX - oldTx, 0f);
                layoutChanged = true;
            }
            nextShifted.add(v);
            shiftedRowViews.add(v);
        }

        // Restore any previously shifted view that is no longer part of row 2.
        Iterator<View> it = shiftedRowViews.iterator();
        while (it.hasNext()) {
            View v = it.next();
            if (v == null || !nextShifted.contains(v)) {
                if (v != null) {
                    try { v.setTranslationX(0f); } catch (Throwable ignored) {}
                }
                it.remove();
            }
        }

        // Keep dashView unshifted at the right edge, invisible at rest, with a non-overlapping tap point.
        if (Math.abs(dashView.getTranslationX()) > 0.1f) dashView.setTranslationX(0f);
        if (dashView.getAlpha() > 0.01f) dashView.setAlpha(0f);
        if (dashView.getVisibility() != View.INVISIBLE) {
            dashView.setVisibility(View.INVISIBLE);
            layoutChanged = true;
        }
        hiddenDashView = dashView;
        hiddenDashRect = new RectF(dashRect);
        float tapX = dashRect.left + dashRect.width() * 0.75f;
        float tapY = dashRect.centerY();
        dashTapRect = new RectF(tapX - 1f, tapY - 1f, tapX + 1f, tapY + 1f);

        if (layoutChanged) GlassLayer.changed();
    }

    /** Finds the primary Latin letter TextView inside a SoftKeyView (ignoring small sub-hints). */
    private static TextView findLetterTextView(View v, char expectedLower) {
        TextView best = null;
        ArrayDeque<View> todo = new ArrayDeque<>();
        todo.add(v);
        while (!todo.isEmpty()) {
            View cur = todo.poll();
            if (cur.getVisibility() != View.VISIBLE || cur.getWidth() <= 0 || cur.getHeight() <= 0) continue;
            if (cur instanceof TextView) {
                TextView tv = (TextView) cur;
                String t = String.valueOf(tv.getText()).trim().toLowerCase(Locale.ROOT);
                if (t.length() == 1 && t.charAt(0) == expectedLower) {
                    if (best == null || tv.getTextSize() > best.getTextSize()) {
                        best = tv;
                    }
                }
                continue;
            }
            if (cur instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) cur;
                for (int i = 0; i < g.getChildCount(); i++) todo.add(g.getChildAt(i));
            }
        }
        return best;
    }

    private static String label(View v) {
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.length() > 0) return cd.toString();
        if (v instanceof TextView) return String.valueOf(((TextView) v).getText());
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                String s = label(g.getChildAt(i));
                if (!s.isEmpty()) return s;
            }
        }
        return "";
    }

    private static void geometry(List<RectF> rects, Map<Character, RectF> map) {
        List<List<RectF>> rows = new ArrayList<>();
        List<RectF> sorted = new ArrayList<>(rects);
        sorted.sort((a, b) -> a.centerY() != b.centerY()
            ? Float.compare(a.centerY(), b.centerY()) : Float.compare(a.left, b.left));
        for (RectF r : sorted) {
            List<RectF> row = rows.isEmpty() ? null : rows.get(rows.size() - 1);
            if (row == null || Math.abs(row.get(0).centerY() - r.centerY()) > r.height() / 2) {
                row = new ArrayList<>();
                rows.add(row);
            }
            row.add(r);
        }
        for (List<RectF> row : rows) row.sort((a, b) -> Float.compare(a.left, b.left));
        for (int i = 0; i + 2 < rows.size(); i++) {
            List<RectF> a = rows.get(i);
            List<RectF> b = rows.get(i + 1);
            List<RectF> c = rows.get(i + 2);
            if (a.size() != 10 || (b.size() != 9 && b.size() != 10) || c.size() != 9) continue;
            map.clear();
            String r1 = "qwertyuiop";
            String r2 = "asdfghjkl";
            String r3 = "zxcvbnm";
            for (int k = 0; k < 10; k++) map.put(r1.charAt(k), a.get(k));
            for (int k = 0; k < 9; k++) map.put(r2.charAt(k), b.get(k));
            if (b.size() == 10) map.put('-', b.get(9));
            for (int k = 0; k < 7; k++) map.put(r3.charAt(k), c.get(k + 1));
            return;
        }
    }

    // label() prefers the key's content description. The scanner normalizes it to lowercase.
    static boolean isShiftLabel(String label) {
        return label.contains("shift") || label.contains("シフト") || label.contains("大文字")
            || label.contains("시프트") || label.contains("대문자") || label.equals("⇧");
    }

    /** Nearest key to the left of z, including keys with touching edges. */
    static RectF rowStart(List<RectF> rects, RectF z) {
        if (z == null) return null;
        RectF best = null;
        for (RectF r : rects) {
            if (Math.abs(r.centerY() - z.centerY()) < z.height() / 2 && r.right <= z.left + 1f
                    && (best == null || r.right > best.right)) best = r;
        }
        return best;
    }

    private static RectF rowEnd(List<RectF> rects, RectF m) {
        if (m == null) return null;
        RectF best = null;
        for (RectF r : rects) {
            if (Math.abs(r.centerY() - m.centerY()) < m.height() / 2 && r.left > m.right
                    && (best == null || r.left > best.left)) {
                best = r;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ touch handling

    /**
     * Intercepts Shift, the 26 letter keys and absorbed Backspace/margin taps when active.
     * Returns true if this touch was consumed by the 2-beolsik overlay.
     */
    static boolean onTouch(MotionEvent ev) {
        if (!active || Glide.isInjecting()) return false;
        int action = ev.getActionMasked();
        int idx = ev.getActionIndex();
        int pid = ev.getPointerId(idx);

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                downKeys.clear();
                downOrder.clear();
                swallowPointers.clear();
                return handlePointerDown(pid, ev.getX(idx), ev.getY(idx));

            case MotionEvent.ACTION_POINTER_DOWN:
                return handlePointerDown(pid, ev.getX(idx), ev.getY(idx));

            case MotionEvent.ACTION_MOVE: {
                boolean anyOurs = !downKeys.isEmpty() || !swallowPointers.isEmpty();
                if (!anyOurs) return false;
                boolean redraw = false;
                for (int i = 0; i < ev.getPointerCount(); i++) {
                    int id = ev.getPointerId(i);
                    Character prev = downKeys.get(id);
                    if (prev == null) continue;
                    float x = ev.getX(i);
                    float y = ev.getY(i);
                    char now = letterAt(x, y);
                    if (now != 0) {
                        if (now != prev) {
                            downKeys.put(id, now);
                            redraw = true;
                        }
                    } else if (!nearKey(prev, x, y)) {
                        downKeys.remove(id);
                        downOrder.remove(Integer.valueOf(id));
                        swallowPointers.add(id);
                        redraw = true;
                    }
                }
                if (redraw && overlay != null) overlay.invalidate();
                return true;
            }

            case MotionEvent.ACTION_POINTER_UP:
                return handlePointerUp(pid, ev.getX(idx), ev.getY(idx));

            case MotionEvent.ACTION_UP: {
                boolean handled = handlePointerUp(pid, ev.getX(idx), ev.getY(idx));
                downKeys.clear();
                downOrder.clear();
                swallowPointers.clear();
                if (overlay != null) overlay.invalidate();
                return handled;
            }

            case MotionEvent.ACTION_CANCEL: {
                boolean had = !downKeys.isEmpty() || !swallowPointers.isEmpty();
                downKeys.clear();
                downOrder.clear();
                swallowPointers.clear();
                if (had && overlay != null) overlay.invalidate();
                return had;
            }

            default:
                return false;
        }
    }

    private static boolean handlePointerDown(int pid, float x, float y) {
        // A Space or Backspace can land after submit but before its posted callback.
        literals.flushIfReady();
        if (SegmentStrip.onStrip(x, y)) {
            flushPendingConsonant();
            return false;
        }

        if (shiftKey != null && shiftKey.contains(x, y)) {
            // Finish older fingers in their original mode before changing the key legends.
            if (inputMode == Mode.DUBEOLSIK) flushPendingConsonant();
            else flushPendingRollover();
            inputMode = inputMode.next();
            swallowPointers.add(pid);
            if (overlay != null) overlay.invalidate();
            return true;
        }

        char letter = letterAt(x, y);
        if (letter != 0) {
            // Two-thumb roll-over: commit earlier still-held letter keys in press order.
            flushPendingRollover();
            downKeys.put(pid, letter);
            downOrder.add(pid);
            if (overlay != null) overlay.invalidate();
            return true;
        }

        // Backspace: cancel unemitted consonant (including held d/s/t) silently; otherwise flush & pass.
        if (backspace != null && backspace.contains(x, y)) {
            flushPendingRollover();
            if (inputMode != Mode.DUBEOLSIK) return false;
            flushQueueNow();
            DubeolsikEngine.Action act = engine.backspace();
            syncPreviewPopup();
            if (overlay != null) overlay.invalidate();
            if (act.consumed) {
                swallowPointers.add(pid);
                return true;
            }
            return false;
        }

        // Empty right margin left by the hidden `ー` key: swallow so stray taps never fire `ー`.
        if (hiddenDashRect != null && hiddenDashRect.contains(x, y)) {
            swallowPointers.add(pid);
            return true;
        }

        // Any other key (Space, Enter, あa, ?123, punctuation, globe, candidate bar):
        // flush any held d/s/t (`ん`/`っ`) + queued taps synchronously BEFORE Gboard sees this touch.
        flushPendingConsonant();
        stale = true;
        return false;
    }

    /** Flushes any held roll-over finger, any held deferred d/s/t (`ん`/`っ`), and any queued taps. */
    private static void flushPendingConsonant() {
        flushPendingRollover();
        DubeolsikEngine.Action act = engine.flush();
        if (!act.romaji.isEmpty()) {
            enqueueAction(act);
        }
        flushQueueNow();
        syncPreviewPopup();
        if (overlay != null) overlay.invalidate();
    }

    private static boolean handlePointerUp(int pid, float x, float y) {
        if (swallowPointers.remove(pid)) {
            return true;
        }
        Character c = downKeys.remove(pid);
        downOrder.remove(Integer.valueOf(pid));
        if (c == null) return false;
        char downChar = c.charValue();
        char atUp = letterAt(x, y);
        char target = atUp != 0 ? atUp : (nearKey(downChar, x, y) ? downChar : (char) 0);
        if (overlay != null) overlay.invalidate();
        if (target != 0) {
            fireKey(target);
        }
        return true;
    }

    private static void flushPendingRollover() {
        if (downOrder.isEmpty()) return;
        List<Integer> earlier = new ArrayList<>(downOrder);
        downOrder.clear();
        for (Integer prevId : earlier) {
            Character prevChar = downKeys.remove(prevId);
            swallowPointers.add(prevId);
            if (prevChar != null) fireKey(prevChar);
        }
        if (overlay != null) overlay.invalidate();
    }

    private static void fireKey(char letter) {
        if (inputMode != Mode.DUBEOLSIK) {
            commitDirectText(DubeolsikTable.labelFor(letter, inputMode));
            return;
        }
        DubeolsikEngine.Action act = engine.feedKey(letter);
        enqueueAction(act);
        syncPreviewPopup();
        if (overlay != null) overlay.invalidate();
    }

    private static void enqueueAction(DubeolsikEngine.Action act) {
        if (act.bs == 0 && act.romaji.isEmpty()) return;

        List<RectF> bsTaps = null;
        if (act.bs > 0) {
            if (backspace == null) {
                MozkeyBridge.trace("dubeolsik missing backspace key for upgrade");
                return;
            }
            bsTaps = new ArrayList<>(act.bs);
            for (int i = 0; i < act.bs; i++) bsTaps.add(backspace);
        }

        List<RectF> romaTaps = null;
        boolean needsHiddenDash = false;
        String directFallback = null;
        if (!act.romaji.isEmpty()) {
            if ("-".equals(act.romaji)) {
                if (hiddenDashView != null && dashTapRect != null) {
                    romaTaps = Collections.singletonList(dashTapRect);
                    needsHiddenDash = true;
                } else {
                    RectF dashKey = keys.get('-');
                    if (dashKey != null) {
                        romaTaps = Collections.singletonList(dashKey);
                    } else {
                        directFallback = "ー";
                    }
                }
            } else if (act.romaji.indexOf('-') >= 0) {
                // Multi-kana emission that includes a trailing `-` (e.g. held `d`/`s`/`t` flushed
                // before standalone `m` -> `ー`, though `dm`/`sm`/`tm` combine directly): split cleanly.
                StringBuilder bufRoma = new StringBuilder();
                if (bsTaps != null) {
                    upgradeInFlight = true;
                    tapQueue.addLast(new TapStep(0L, bsTaps, false, null));
                }
                long nextDelay = bsTaps != null ? UPGRADE_SETTLE_MS : 0L;
                for (int i = 0; i < act.romaji.length(); i++) {
                    char rc = act.romaji.charAt(i);
                    if (rc == '-') {
                        if (bufRoma.length() > 0) {
                            List<RectF> part = resolveRomajiTaps(bufRoma.toString());
                            if (part == null) return;
                            tapQueue.addLast(new TapStep(nextDelay, part, false, null));
                            nextDelay = 0L;
                            bufRoma.setLength(0);
                        }
                        if (hiddenDashView != null && dashTapRect != null) {
                            tapQueue.addLast(new TapStep(nextDelay, Collections.singletonList(dashTapRect), true, null));
                        } else if (keys.get('-') != null) {
                            tapQueue.addLast(new TapStep(nextDelay, Collections.singletonList(keys.get('-')), false, null));
                        } else {
                            tapQueue.addLast(new TapStep(nextDelay, Collections.emptyList(), false, "ー"));
                        }
                        nextDelay = 0L;
                    } else {
                        bufRoma.append(rc);
                    }
                }
                if (bufRoma.length() > 0) {
                    List<RectF> part = resolveRomajiTaps(bufRoma.toString());
                    if (part == null) return;
                    tapQueue.addLast(new TapStep(nextDelay, part, false, null));
                }
                if (!drainScheduled) drainNextStep();
                return;
            } else {
                romaTaps = resolveRomajiTaps(act.romaji);
                if (romaTaps == null) return;
            }
        }

        if (bsTaps != null && (romaTaps != null || directFallback != null)) {
            upgradeInFlight = true;
            tapQueue.addLast(new TapStep(0L, bsTaps, false, null));
            tapQueue.addLast(new TapStep(UPGRADE_SETTLE_MS, romaTaps, needsHiddenDash, directFallback));
        } else if (bsTaps != null) {
            tapQueue.addLast(new TapStep(0L, bsTaps, false, null));
        } else if (romaTaps != null || directFallback != null) {
            tapQueue.addLast(new TapStep(0L, romaTaps, needsHiddenDash, directFallback));
        }

        if (!drainScheduled) {
            drainNextStep();
        }
    }

    private static List<RectF> resolveRomajiTaps(String romaji) {
        List<RectF> taps = new ArrayList<>(romaji.length());
        for (int i = 0; i < romaji.length(); i++) {
            char rc = romaji.charAt(i);
            RectF r = tapRectFor(rc);
            if (r == null) {
                MozkeyBridge.trace("dubeolsik missing target key '" + rc + "'");
                return null;
            }
            taps.add(r);
        }
        return taps;
    }

    private static void drainNextStep() {
        drainScheduled = false;
        while (!tapQueue.isEmpty()) {
            TapStep step = tapQueue.peekFirst();
            if (step.delayMs > 0L) {
                tapQueue.pollFirst();
                tapQueue.addFirst(new TapStep(0L, step.taps, step.needsHiddenDash, step.directFallback));
                drainScheduled = true;
                main.postDelayed(DRAIN, step.delayMs);
                return;
            }
            tapQueue.pollFirst();
            executeStep(step);
        }
        upgradeInFlight = false;
        syncPreviewPopup();
    }

    private static void executeStep(TapStep step) {
        if (step.directFallback != null) {
            commitDirectText(step.directFallback);
            return;
        }
        if (step.taps == null || step.taps.isEmpty()) return;
        if (step.needsHiddenDash && hiddenDashView != null) {
            View dash = hiddenDashView;
            int prevVis = dash.getVisibility();
            try {
                dash.setAlpha(0f);
                dash.setVisibility(View.VISIBLE);
                Glide.injectTaps(step.taps);
            } finally {
                dash.setVisibility(prevVis);
                dash.setAlpha(0f);
            }
        } else {
            Glide.injectTaps(step.taps);
        }
    }

    private static void commitDirectText(String text) {
        InputMethodService ims = SegmentStrip.service();
        if (ims != null) literals.insert(ims, text);
    }

    private static RectF tapRectFor(char rc) {
        RectF r = keys.get(rc);
        if (r == null) return null;
        if (rc == 'l' && hiddenDashView != null) {
            // Aim slightly left of center on shifted `l` so it never touches the hidden `ー` slot.
            float x = r.left + r.width() * 0.35f;
            float y = r.centerY();
            return new RectF(x - 1f, y - 1f, x + 1f, y + 1f);
        }
        return r;
    }

    private static char letterAt(float x, float y) {
        for (char c = 'a'; c <= 'z'; c++) {
            RectF r = keys.get(c);
            if (r != null && r.contains(x, y)) return c;
        }
        return 0;
    }

    private static boolean nearKey(char c, float x, float y) {
        RectF r = keys.get(c);
        if (r == null) return false;
        float pad = Math.max(r.width() * 0.45f, dp(12));
        return x >= r.left - pad && x <= r.right + pad && y >= r.top - pad && y <= r.bottom + pad;
    }

    private static float dp(float v) {
        Context c = frame != null ? frame.getContext() : null;
        return c == null ? v * 3f
            : TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    // ------------------------------------------------------------------ floating preview popup

    /**
     * Computes window coordinates {winX, winY} for the floating preview badge PopupWindow so it
     * sits cleanly above the held key (even on the top row {@code ㅅ}) while staying clamped
     * horizontally within the keyboard frame and vertically on-screen.
     */
    static int[] computeBadgePosition(
            float keyCx,
            float keyTop,
            int frameW,
            int frameWinX,
            int frameWinY,
            int badgeW,
            int badgeH,
            int pad,
            float gap,
            float margin) {
        float maxLeft = Math.max(margin, frameW - margin - badgeW);
        float pillLeft = Math.max(margin, Math.min(keyCx - badgeW * 0.5f, maxLeft));
        float pillTop = keyTop - badgeH - gap;
        int winX = frameWinX + Math.round(pillLeft - pad);
        int winY = Math.max(0, frameWinY + Math.round(pillTop - pad));
        return new int[] {winX, winY};
    }

    private static void postSyncPreview() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            syncPreviewPopup();
            if (overlay != null) overlay.invalidate();
        } else {
            main.post(() -> {
                syncPreviewPopup();
                if (overlay != null) overlay.invalidate();
            });
        }
    }

    /**
     * Shows, updates, or dismisses the non-touchable floating pill badge above the held
     * {@code a}/{@code d}/{@code s}/{@code t} ({@code ㅁ}/{@code ㅇ}/{@code ㄴ}/{@code ㅅ}) key. Main thread only.
     * Never touches {@link InputConnection} or {@link SoftCommit}.
     */
    private static void syncPreviewPopup() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            postSyncPreview();
            return;
        }
        char pending = engine.deferredSingleKey();
        if (!active || pending == 0 || LongPress.holding()
                || frame == null || !frame.isAttachedToWindow()
                || frame.getWindowToken() == null
                || frame.getWindowVisibility() != View.VISIBLE
                || frame.getWidth() <= 0 || frame.getHeight() <= 0) {
            dismissPreviewPopup();
            return;
        }

        LabelAnchor a = anchors.get(pending);
        RectF keyRect = a != null ? a.keyRect : keys.get(pending);
        String jamo = DubeolsikTable.labelFor(pending);
        if (keyRect == null || jamo == null) {
            dismissPreviewPopup();
            return;
        }

        Context ctx = frame.getContext();
        int badgeW = Math.round(dp(42f));
        int badgeH = Math.round(dp(34f));
        int pad = Math.round(dp(6f));
        int winW = badgeW + pad * 2;
        int winH = badgeH + pad * 2;
        float gap = dp(6f);
        float margin = dp(4f);
        float keyCx = a != null ? a.cx : keyRect.centerX();
        Typeface tf = a != null && a.typeface != null ? a.typeface : Typeface.DEFAULT;
        int[] palette = SegmentStrip.colors(ctx);

        int[] f = new int[2];
        frame.getLocationInWindow(f);
        int[] pos = computeBadgePosition(keyCx, keyRect.top, frame.getWidth(), f[0], f[1],
            badgeW, badgeH, pad, gap, margin);

        if (previewBadge == null || previewBadge.getContext() != ctx) {
            dismissPreviewPopup();
            previewBadge = new PreviewBadgeView(ctx);
        }
        previewBadge.configure(jamo, palette, tf, badgeW, badgeH, pad);

        try {
            if (previewWindow != null && previewWindow.isShowing()) {
                previewWindow.update(pos[0], pos[1], winW, winH);
                previewBadge.invalidate();
            } else {
                dismissPreviewPopup();
                if (previewBadge.getParent() instanceof ViewGroup) {
                    ((ViewGroup) previewBadge.getParent()).removeView(previewBadge);
                }
                PopupWindow pw = new PopupWindow(previewBadge, winW, winH);
                pw.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                pw.setTouchable(false);
                pw.setFocusable(false);
                pw.setOutsideTouchable(false);
                pw.setClippingEnabled(false);
                pw.setAnimationStyle(0);
                pw.showAtLocation(frame, Gravity.NO_GRAVITY, pos[0], pos[1]);
                previewWindow = pw;
            }
        } catch (Throwable t) {
            MozkeyBridge.trace("dubeolsik preview popup failed " + t);
            dismissPreviewPopup();
        }
    }

    private static void dismissPreviewPopup() {
        PopupWindow pw = previewWindow;
        previewWindow = null;
        if (pw != null) {
            try {
                if (pw.isShowing()) pw.dismiss();
            } catch (Throwable ignored) {}
        }
    }

    /** Theme-aware non-touchable floating pill showing the single held jamo (ㅁ / ㅇ / ㄴ / ㅅ). */
    private static final class PreviewBadgeView extends View {
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF pill = new RectF();
        private final RectF shadow = new RectF();
        private String jamo = "";
        private int badgeW;
        private int badgeH;
        private int pad;

        PreviewBadgeView(Context c) {
            super(c);
            setWillNotDraw(false);
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            shadowPaint.setStyle(Paint.Style.FILL);
            fillPaint.setStyle(Paint.Style.FILL);
            borderPaint.setStyle(Paint.Style.STROKE);
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        void configure(String label, int[] palette, Typeface tf, int w, int h, int p) {
            jamo = label;
            badgeW = w;
            badgeH = h;
            pad = p;
            int chip = palette[1];
            int text = palette[2];
            int accent = palette[5];
            boolean dark = SegmentStrip.luminanceOf(palette[0]) < 0.5;
            int fill = 0xFF000000 | (SegmentStrip.mixColor(chip, accent, dark ? 0.16f : 0.12f) & 0x00FFFFFF);
            fillPaint.setColor(fill);
            borderPaint.setColor((0xD8 << 24) | (accent & 0x00FFFFFF));
            borderPaint.setStrokeWidth(dp(1.5f));
            shadowPaint.setColor(dark ? 0x55000000 : 0x26000000);
            textPaint.setColor(text);
            textPaint.setTypeface(Typeface.create(tf, Typeface.BOLD));
            textPaint.setTextSize(dp(19f));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (jamo.isEmpty()) return;
            float r = badgeH * 0.5f;
            float drop = dp(2f);
            shadow.set(pad, pad + drop, pad + badgeW, pad + badgeH + drop);
            canvas.drawRoundRect(shadow, r, r, shadowPaint);
            pill.set(pad, pad, pad + badgeW, pad + badgeH);
            canvas.drawRoundRect(pill, r, r, fillPaint);
            canvas.drawRoundRect(pill, r, r, borderPaint);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float baseline = pill.centerY() - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(jamo, pill.centerX(), baseline, textPaint);
        }
    }

    // ------------------------------------------------------------------ drawing

    private static final class OverlayView extends View {
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF scratch = new RectF();

        OverlayView(Context c) {
            super(c);
            setWillNotDraw(false);
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            textPaint.setTextAlign(Paint.Align.CENTER);
            bgPaint.setStyle(Paint.Style.FILL);
            pressPaint.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            if (this != overlay) return;
            if (visibility != VISIBLE) deactivate();
            stale = true;
        }

        @Override
        protected void onDetachedFromWindow() {
            dismissPreviewPopup();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (!active || anchors.isEmpty()) return;
            int[] palette = SegmentStrip.colors(getContext());
            int accent = palette[5];
            int keyFill = palette[1];
            float corner = dp(6);
            float insetX = dp(2.5f);
            float insetY = dp(4f);
            char pendingDeferred = engine.deferredSingleKey();
            float barHalfW = dp(7f);
            float barH = dp(2.5f);

            if (inputMode != Mode.DUBEOLSIK && shiftKey != null) {
                float cx = shiftKey.centerX();
                float bottom = shiftKey.bottom - dp(7f);
                scratch.set(cx - barHalfW, bottom - barH, cx + barHalfW, bottom);
                pressPaint.setColor(accent);
                canvas.drawRoundRect(scratch, barH * 0.5f, barH * 0.5f, pressPaint);
            }

            for (Map.Entry<Character, LabelAnchor> e : anchors.entrySet()) {
                char c = e.getKey();
                LabelAnchor a = e.getValue();
                String legend = DubeolsikTable.labelFor(c, inputMode);
                if (legend == null) continue;

                // Fallback fill only when Gboard's primary TextView could not be hidden directly.
                if (!a.hidTextView) {
                    scratch.set(a.keyRect.left + insetX, a.keyRect.top + insetY,
                        a.keyRect.right - insetX, a.keyRect.bottom - insetY);
                    bgPaint.setColor(keyFill);
                    canvas.drawRoundRect(scratch, corner, corner, bgPaint);
                }

                // Subtle press feedback on the actually touched key.
                if (downKeys.containsValue(c)) {
                    scratch.set(a.keyRect.left + insetX, a.keyRect.top + insetY,
                        a.keyRect.right - insetX, a.keyRect.bottom - insetY);
                    pressPaint.setColor((0x38 << 24) | (accent & 0x00FFFFFF));
                    canvas.drawRoundRect(scratch, corner, corner, pressPaint);
                }

                textPaint.setColor(a.textColor);
                textPaint.setTypeface(a.typeface != null ? a.typeface : Typeface.DEFAULT);
                // Hangul glyphs read slightly taller than lowercase Latin; 0.92x keeps optical balance.
                textPaint.setTextSize(a.textSize * 0.92f);
                Paint.FontMetrics fm = textPaint.getFontMetrics();
                float baseline = a.cy - (fm.ascent + fm.descent) * 0.5f;
                canvas.drawText(legend, a.cx, baseline, textPaint);

                // Subtle bottom accent bar while a/d/s/t (`ん`/`っ`) is held in buffer.
                if (c == pendingDeferred) {
                    float barBottom = a.keyRect.bottom - dp(7f);
                    scratch.set(a.cx - barHalfW, barBottom - barH, a.cx + barHalfW, barBottom);
                    pressPaint.setColor((0xB0 << 24) | (accent & 0x00FFFFFF));
                    canvas.drawRoundRect(scratch, barH * 0.5f, barH * 0.5f, pressPaint);
                }
            }
        }
    }
}
