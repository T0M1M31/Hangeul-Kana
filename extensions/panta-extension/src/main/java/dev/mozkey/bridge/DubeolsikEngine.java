package dev.mozkey.bridge;

/**
 * Streaming Korean 2-beolsik to Japanese kana state machine.
 *
 * Single-key consonant kana ({@code a}/{@code d}/{@code s} -&gt; {@code ん}, {@code t} -&gt; {@code っ}) are
 * held in {@code buf} ({@code emitted == ""}) until the next key arrives, so common CV syllables
 * ({@code ま}/{@code あ}/{@code な}/{@code さ} rows) emit directly with {@code bs == 0} without triggering
 * first-character delete/reopen races in async/WebView editors. Non-letter keys and {@link #flush}
 * always emit any held {@code ん}/{@code っ} before passing through. Repeating any other bare consonant
 * (e.g. {@code rr}, {@code ee}, {@code qq}, {@code zz}, {@code xx}, {@code vv}) emits {@code っ} and
 * keeps that consonant pending in {@code buf}.
 *
 * Ported 1:1 from {@code poc1/dubeolsik_kana.py}. No Java {@code record} classes are used so
 * the extension DEX stays compatible with D8 without synthetic RecordTag entries.
 */
final class DubeolsikEngine {
    /** Result of a single key, flush, or Backspace event. */
    static final class Action {
        static final Action ABSORBED = new Action(0, "", "", (char) 0, true);
        static final Action PASS_BACKSPACE = new Action(1, "", "", (char) 0, false);

        final int bs;
        final String kana;
        final String romaji;
        final char passthrough;
        final boolean consumed;

        Action(int bs, String kana, String romaji, char passthrough, boolean consumed) {
            this.bs = bs;
            this.kana = kana;
            this.romaji = romaji;
            this.passthrough = passthrough;
            this.consumed = consumed;
        }
    }

    private String buf = "";
    private String emitted = "";

    synchronized void reset() {
        buf = "";
        emitted = "";
    }

    synchronized String pendingBuf() {
        return buf;
    }

    synchronized String pendingEmitted() {
        return emitted;
    }

    /** Returns the held deferred single key ({@code 'a'}, {@code 'd'}, {@code 's'}, or {@code 't'}), or {@code 0}. */
    synchronized char deferredSingleKey() {
        if (emitted.isEmpty() && buf.length() == 1 && DubeolsikTable.isDeferredSingle(buf)) {
            return buf.charAt(0);
        }
        return 0;
    }

    /**
     * Flushes any held deferred single ({@code a}/{@code d}/{@code s} -&gt; {@code ん}, {@code t} -&gt; {@code っ})
     * and clears pending state. Called before Space, Enter, punctuation, strip taps, etc.
     */
    synchronized Action flush() {
        String flushed = pendingDeferredKana();
        buf = "";
        emitted = "";
        if (flushed.isEmpty()) return Action.ABSORBED;
        String roma = DubeolsikTable.kanaToRomaji(flushed);
        return new Action(0, flushed, roma == null ? "" : roma, (char) 0, true);
    }

    /**
     * Handles user pressing Backspace.
     *
     * If an unemitted consonant (including deferred {@code d}/{@code s}/{@code t}) is pending
     * ({@code buf} non-empty, {@code emitted} empty), cancels it silently so the previous kana on
     * screen stays intact. Otherwise clears any upgradeable state and lets Gboard handle Backspace.
     */
    synchronized Action backspace() {
        if (!buf.isEmpty() && emitted.isEmpty()) {
            buf = buf.substring(0, buf.length() - 1);
            return Action.ABSORBED;
        }
        buf = "";
        emitted = "";
        return Action.PASS_BACKSPACE;
    }

    /** Processes one key press (ASCII letter, or non-letter passthrough). */
    synchronized Action feedKey(char key) {
        if (!((key >= 'a' && key <= 'z') || (key >= 'A' && key <= 'Z'))) {
            String flushed = pendingDeferredKana();
            buf = "";
            emitted = "";
            String roma = flushed.isEmpty() ? "" : DubeolsikTable.kanaToRomaji(flushed);
            return new Action(0, flushed, roma == null ? "" : roma, key, false);
        }

        char ch = (key >= 'A' && key <= 'Z') ? (char) (key + ('a' - 'A')) : key;
        String cand = buf + ch;

        // 1. Try extending the current buffer.
        if (DubeolsikTable.KEY_TO_KANA.containsKey(cand)
                || DubeolsikTable.STRICT_PREFIXES.contains(cand)) {
            return transition(cand, "");
        }

        // 2. Finalize previous buffer: flush any held deferred single (`a`/`d`/`s`/`t`), or emit
        //    `っ` when the same non-deferred consonant is repeated (e.g. `rr` -> `っ` + pending `r`),
        //    drop other bare non-kana consonants, then evaluate `ch` fresh.
        String flushed = pendingDeferredKana();
        if (flushed.isEmpty() && !buf.isEmpty() && emitted.isEmpty()
                && buf.length() == 1 && buf.charAt(0) == ch) {
            flushed = "っ";
        }
        buf = "";
        emitted = "";

        String single = String.valueOf(ch);
        if (DubeolsikTable.KEY_TO_KANA.containsKey(single)
                || DubeolsikTable.STRICT_PREFIXES.contains(single)) {
            return transition(single, flushed);
        }

        // 3. Unmapped standalone key (e.g. bare 'j'='ㅓ', 'o'='ㅐ', 'u'='ㅕ'): absorb cleanly
        //    while still emitting any flushed `ん`/`っ`.
        if (!flushed.isEmpty()) {
            String roma = DubeolsikTable.kanaToRomaji(flushed);
            return new Action(0, flushed, roma == null ? "" : roma, (char) 0, true);
        }
        return Action.ABSORBED;
    }

    private String pendingDeferredKana() {
        if (!buf.isEmpty() && emitted.isEmpty()) {
            String pending = DubeolsikTable.KEY_TO_KANA.get(buf);
            if (pending != null) return pending;
        }
        return "";
    }

    private Action transition(String newBuf, String prefixKana) {
        String newKana = DubeolsikTable.KEY_TO_KANA.get(newBuf);
        boolean canExtend = DubeolsikTable.STRICT_PREFIXES.contains(newBuf);

        if (newKana == null || DubeolsikTable.isDeferredSingle(newBuf)) {
            buf = newBuf;
            emitted = "";
            if (!prefixKana.isEmpty()) {
                String roma = DubeolsikTable.kanaToRomaji(prefixKana);
                return new Action(0, prefixKana, roma == null ? "" : roma, (char) 0, true);
            }
            return Action.ABSORBED;
        }

        int cp = commonPrefixLen(emitted, newKana);
        int bs = emitted.length() - cp;
        String deltaKana = newKana.substring(cp);
        String outKana = prefixKana + deltaKana;
        String outRomaji = DubeolsikTable.kanaToRomaji(outKana);
        if (outRomaji == null) outRomaji = "";

        if (canExtend) {
            buf = newBuf;
            emitted = newKana;
        } else {
            buf = "";
            emitted = "";
        }

        return new Action(bs, outKana, outRomaji, (char) 0, true);
    }

    private static int commonPrefixLen(String a, String b) {
        int n = Math.min(a.length(), b.length());
        int i = 0;
        while (i < n && a.charAt(i) == b.charAt(i)) i++;
        return i;
    }
}
