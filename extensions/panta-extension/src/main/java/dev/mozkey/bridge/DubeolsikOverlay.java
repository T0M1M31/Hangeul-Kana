package dev.mozkey.bridge;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.TextView;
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
 * and LongPress) active underneath. On the Japanese QWERTY kana page, hides the Latin letter
 * {@link TextView} inside each of the 26 letter keys (leaving Gboard's key shapes, themes, glass
 * refraction, sub-labels, and the dedicated {@code ー} key intact), draws the 2-beolsik Hangul
 * jamo in its place, and converts key taps via {@link DubeolsikEngine} into synthetic romaji
 * taps through {@link Glide#injectTaps}.
 *
 * Automatically deactivates on the English page ({@code あa}), symbol/number pages, 12-key
 * keyboards, Korean/English subtypes, password fields, and inline Gboard editors.
 */
final class DubeolsikOverlay {
    private static final String TAG = "MozkeyBridge";
    private static final int HALF_ASCII = 3;
    private static final int FULL_ASCII = 4;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final DubeolsikEngine engine = new DubeolsikEngine();

    private static Glide.Frame frame;
    private static View gboard;
    private static OverlayView overlay;
    private static boolean enabled;
    private static boolean active;
    private static boolean stale = true;
    private static char pageKey;

    private static final Map<Character, RectF> keys = new HashMap<>();
    private static final Map<Character, LabelAnchor> anchors = new HashMap<>();
    private static final Set<TextView> hiddenViews = Collections.newSetFromMap(new WeakHashMap<>());
    private static RectF backspace;

    // Active touch pointers on the 26 letter keys (pointerId -> lowercase qwerty letter).
    private static final Map<Integer, Character> downKeys = new HashMap<>();
    // Order pointers landed so two-thumb roll-over fires in exact press order.
    private static final List<Integer> downOrder = new ArrayList<>();
    // Pointers already committed (roll-over) or cancelled (off-key / Backspace absorbed / LongPress).
    private static final Set<Integer> swallowPointers = new HashSet<>();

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

    /** Resets pending 2-beolsik state (e.g. sentence closed, editor switched). Any thread. */
    static void resetEngine() {
        engine.reset();
    }

    /** LongPress popup took this touch: cancel any pending key tap in the overlay. */
    static void dropTouch() {
        if (downKeys.isEmpty()) return;
        swallowPointers.addAll(downKeys.keySet());
        downKeys.clear();
        downOrder.clear();
        if (overlay != null) overlay.invalidate();
    }

    // ------------------------------------------------------------------ state & scan

    private static void deactivate() {
        boolean wasActive = active;
        active = false;
        keys.clear();
        anchors.clear();
        backspace = null;
        downKeys.clear();
        downOrder.clear();
        swallowPointers.clear();
        engine.reset();
        restoreHiddenTextViews(null);
        if (wasActive && overlay != null) overlay.invalidate();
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

    private static boolean eligible() {
        if (!enabled || frame == null || gboard == null || !frame.isAttachedToWindow()) return false;
        if (FitKeyboard.active()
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
                if (active || !hiddenViews.isEmpty()) deactivate();
                stale = true;
                return;
            }
            // Refresh scan whenever layout changed or overlay is not yet active.
            if (stale || !active) {
                stale = false;
                if (!scanAndApply()) {
                    if (active || !hiddenViews.isEmpty()) deactivate();
                    return;
                }
                active = true;
                if (overlay != null) overlay.invalidate();
                return;
            }
            // Keep hidden TextViews hidden if Gboard re-bound alpha on redraw, and detect
            // silent mode switches (e.g. English page / symbols) cleanly.
            if (!scanAndApply()) {
                deactivate();
            }
        } catch (Throwable t) {
            Log.e(TAG, "dubeolsik update", t);
            deactivate();
        }
    }

    /**
     * Scans Gboard's current SoftKeyViews for a 26-letter Japanese QWERTY kana page.
     * Returns true if valid and anchors/hidden TextViews were updated.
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
            if (v.getVisibility() != View.VISIBLE || v.getWidth() <= 0 || v.getHeight() <= 0) continue;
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
            } else if (l.contains("削除") || l.contains("delete") || l.contains("backspace")) {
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
                if (c >= 'a' && c <= 'z' && !views.containsKey(c)) {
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

        boolean changed = anchors.size() != nextAnchors.size();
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
        if (changed && overlay != null) overlay.invalidate();
        return true;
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
     * Intercepts touches on the 26 letter keys (and absorbed Backspace taps) when active.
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
                        // Finger slid well off the letter area: cancel this tap.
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
        if (SegmentStrip.onStrip(x, y)) {
            engine.reset();
            return false;
        }

        char letter = letterAt(x, y);
        if (letter != 0) {
            // Two-thumb roll-over: commit earlier still-held letter keys in press order.
            if (!downOrder.isEmpty()) {
                List<Integer> earlier = new ArrayList<>(downOrder);
                downOrder.clear();
                for (Integer prevId : earlier) {
                    Character prevChar = downKeys.remove(prevId);
                    swallowPointers.add(prevId);
                    if (prevChar != null) fireKey(prevChar);
                }
            }
            downKeys.put(pid, letter);
            downOrder.add(pid);
            if (overlay != null) overlay.invalidate();
            return true;
        }

        // Backspace: cancel unemitted bare consonant silently; otherwise pass straight to Gboard.
        if (backspace != null && backspace.contains(x, y)) {
            flushPendingRollover();
            DubeolsikEngine.Action act = engine.backspace();
            if (act.consumed) {
                swallowPointers.add(pid);
                return true;
            }
            return false;
        }

        // Any other key (Space, Enter, ー, あa, ?123, punctuation, globe, Shift):
        // commit/reset state and pass through untouched.
        flushPendingRollover();
        engine.reset();
        stale = true;
        return false;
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
        DubeolsikEngine.Action act = engine.feedKey(letter);
        if (act.bs == 0 && act.romaji.isEmpty()) return;

        List<RectF> taps = new ArrayList<>(act.bs + act.romaji.length());
        if (act.bs > 0) {
            if (backspace == null) {
                MozkeyBridge.trace("dubeolsik missing backspace key for upgrade");
                return;
            }
            for (int i = 0; i < act.bs; i++) taps.add(backspace);
        }
        for (int i = 0; i < act.romaji.length(); i++) {
            char rc = act.romaji.charAt(i);
            RectF r = keys.get(rc);
            if (r == null) {
                MozkeyBridge.trace("dubeolsik missing target key '" + rc + "'");
                return;
            }
            taps.add(r);
        }
        if (!taps.isEmpty()) {
            Glide.injectTaps(taps);
        }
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
        protected void onDraw(Canvas canvas) {
            if (!active || anchors.isEmpty()) return;
            int[] palette = SegmentStrip.colors(getContext());
            int accent = palette[5];
            int keyFill = palette[1];
            float corner = dp(6);
            float insetX = dp(2.5f);
            float insetY = dp(4f);

            for (Map.Entry<Character, LabelAnchor> e : anchors.entrySet()) {
                char c = e.getKey();
                LabelAnchor a = e.getValue();
                String jamo = DubeolsikTable.labelFor(c);
                if (jamo == null) continue;

                // Fallback fill only when Gboard's primary TextView could not be hidden directly.
                if (!a.hidTextView) {
                    scratch.set(a.keyRect.left + insetX, a.keyRect.top + insetY,
                        a.keyRect.right - insetX, a.keyRect.bottom - insetY);
                    bgPaint.setColor(keyFill);
                    canvas.drawRoundRect(scratch, corner, corner, bgPaint);
                }

                // Subtle press feedback on the actually touched Korean key.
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
                canvas.drawText(jamo, a.cx, baseline, textPaint);
            }
        }
    }
}
