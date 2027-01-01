package dev.mozkey.bridge;

import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.inputmethod.InputConnection;

/**
 * LongPress "as is" and direct overlay text. Ask Mozkey to fix the sentence as shown
 * (the strip check button), then type into the same editor. Main thread except waiting().
 */
final class LiteralCommit implements Runnable {
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final int SUBMIT_WAIT_MS = 600;
    private static final int SUBMIT_BUSY_MS = 2000;

    private final boolean inside;
    private final StringBuilder pending = new StringBuilder();
    private InputMethodService service;
    private volatile InputConnection target;
    private long since, until;

    LiteralCommit(boolean inside) {
        this.inside = inside;
    }

    boolean waiting() {
        return target != null;
    }

    void insert(InputMethodService ims, String text) {
        InputConnection ic = ims.getCurrentInputConnection();
        if (waiting() && (service != ims || target != ic)) cancel();
        if (ic == null) return;
        if (waiting()) {
            // A second thumb can arrive before the submit reply. Never overtake the first.
            pending.append(text);
            flushIfReady();
            return;
        }
        if (!SoftCommit.sentenceOpen()) {
            SoftCommit.commitLiteral(ic, text, inside);
            return;
        }

        service = ims;
        target = ic;
        pending.append(text);
        since = SystemClock.uptimeMillis();
        until = since + SUBMIT_WAIT_MS;
        MozkeyBridge.requestSubmit(true);
        if (!SoftCommit.pokeCursor(ims, 0)) {
            // A refused poke is not permission to overwrite the open sentence.
            cancel();
            return;
        }
        main.postDelayed(this, 16);
    }

    void flushIfReady() {
        if (!waiting() || SoftCommit.sentenceOpen()) return;
        InputConnection ic = target;
        boolean sameEditor = service.getCurrentInputConnection() == ic;
        String text = pending.toString();
        clear();
        if (sameEditor) SoftCommit.commitLiteral(ic, text, inside);
    }

    @Override public void run() {
        if (!waiting()) return;
        if (service.getCurrentInputConnection() != target) {
            cancel();
            return;
        }
        if (!SoftCommit.sentenceOpen()) {
            flushIfReady();
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (MozkeyBridge.pokeState() < 0) {
            until = Math.min(since + SUBMIT_BUSY_MS, Math.max(until, now + 150));
        }
        if (now < until) main.postDelayed(this, 16);
        else cancel();
    }

    void cancel() {
        if (!waiting()) return;
        MozkeyBridge.requestSubmit(false);
        clear();
    }

    private void clear() {
        main.removeCallbacks(this);
        pending.setLength(0);
        target = null;
        service = null;
    }
}
