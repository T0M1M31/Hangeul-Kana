package dev.mozkey.bridge;

/**
 * Streaming Korean 2-beolsik to Japanese kana state machine with immediate emit and minimal
 * Backspace upgrade.
 *
 * Ported 1:1 from {@code poc1/dubeolsik_kana.py}. No Java {@code record} classes are used so
 * the extension DEX stays compatible with D8 without synthetic RecordTag entries.
 */
final class DubeolsikEngine {
    /** Result of a single key or Backspace event. */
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

    /**
     * Handles user pressing Backspace.
     *
     * If an unemitted bare consonant is pending ({@code buf} non-empty, {@code emitted} empty),
     * cancels it silently so the previous kana on screen stays intact. Otherwise clears any
     * upgradeable state and lets Gboard handle the Backspace natively.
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
            buf = "";
            emitted = "";
            return new Action(0, "", "", key, false);
        }

        char ch = (key >= 'A' && key <= 'Z') ? (char) (key + ('a' - 'A')) : key;
        String cand = buf + ch;

        // 1. Try extending the current buffer.
        if (DubeolsikTable.KEY_TO_KANA.containsKey(cand)
                || DubeolsikTable.STRICT_PREFIXES.contains(cand)) {
            return transition(cand);
        }

        // 2. Finalize previous buffer (already emitted stays; bare consonant drops) and retry fresh.
        buf = "";
        emitted = "";

        String single = String.valueOf(ch);
        if (DubeolsikTable.KEY_TO_KANA.containsKey(single)
                || DubeolsikTable.STRICT_PREFIXES.contains(single)) {
            return transition(single);
        }

        // 3. Unmapped standalone key (e.g. bare 'j'='ㅓ', 'o'='ㅐ', 'u'='ㅕ'): absorb cleanly.
        return Action.ABSORBED;
    }

    private Action transition(String newBuf) {
        String newKana = DubeolsikTable.KEY_TO_KANA.get(newBuf);
        boolean canExtend = DubeolsikTable.STRICT_PREFIXES.contains(newBuf);

        if (newKana == null) {
            buf = newBuf;
            emitted = "";
            return Action.ABSORBED;
        }

        int cp = commonPrefixLen(emitted, newKana);
        int bs = emitted.length() - cp;
        String deltaKana = newKana.substring(cp);
        String deltaRomaji = DubeolsikTable.kanaToRomaji(deltaKana);
        if (deltaRomaji == null) deltaRomaji = "";

        if (canExtend) {
            buf = newBuf;
            emitted = newKana;
        } else {
            buf = "";
            emitted = "";
        }

        return new Action(bs, deltaKana, deltaRomaji, (char) 0, true);
    }

    private static int commonPrefixLen(String a, String b) {
        int n = Math.min(a.length(), b.length());
        int i = 0;
        while (i < n && a.charAt(i) == b.charAt(i)) i++;
        return i;
    }
}
