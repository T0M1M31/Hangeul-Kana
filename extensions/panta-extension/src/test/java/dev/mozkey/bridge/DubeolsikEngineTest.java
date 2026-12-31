package dev.mozkey.bridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

/** Unit tests for DubeolsikTable and DubeolsikEngine (buffer-hold d/s/t + 1:1 port of POC-1). */
public class DubeolsikEngineTest {
    private static final Map<String, String> ROMAJI_TO_KANA = new HashMap<>();
    private static final Set<String> ROMAJI_PREFIXES = new HashSet<>();

    static {
        for (Map.Entry<Character, String> e : DubeolsikTable.KANA_TO_ROMAJI.entrySet()) {
            String prev = ROMAJI_TO_KANA.put(e.getValue(), String.valueOf(e.getKey()));
            if (prev != null) throw new IllegalStateException("Duplicate romaji: " + e.getValue());
            String r = e.getValue();
            for (int i = 1; i < r.length(); i++) {
                ROMAJI_PREFIXES.add(r.substring(0, i));
            }
        }
        for (Map.Entry<String, String> e : DubeolsikTable.DIGRAPH_TO_ROMAJI.entrySet()) {
            String prev = ROMAJI_TO_KANA.put(e.getValue(), e.getKey());
            if (prev != null) throw new IllegalStateException("Duplicate digraph romaji: " + e.getValue());
            String r = e.getValue();
            for (int i = 1; i < r.length(); i++) {
                ROMAJI_PREFIXES.add(r.substring(0, i));
            }
        }
    }

    private static final class RunResult {
        final String text;
        final int upgradeBs;

        RunResult(String text, int upgradeBs) {
            this.text = text;
            this.upgradeBs = upgradeBs;
        }
    }

    private static void applyAction(
            DubeolsikEngine.Action act,
            StringBuilder direct,
            StringBuilder sim,
            StringBuilder pendingRoma) {
        for (int b = 0; b < act.bs; b++) {
            if (direct.length() > 0) direct.deleteCharAt(direct.length() - 1);
            if (pendingRoma.length() > 0) pendingRoma.deleteCharAt(pendingRoma.length() - 1);
            else if (sim.length() > 0) sim.deleteCharAt(sim.length() - 1);
        }
        if (!act.kana.isEmpty()) direct.append(act.kana);
        if (act.passthrough != 0) direct.append(act.passthrough);

        for (int j = 0; j < act.romaji.length(); j++) {
            pendingRoma.append(act.romaji.charAt(j));
            String cand = pendingRoma.toString();
            String kana = ROMAJI_TO_KANA.get(cand);
            if (kana != null) {
                sim.append(kana);
                pendingRoma.setLength(0);
            } else {
                assertTrue("invalid romaji: " + cand, ROMAJI_PREFIXES.contains(cand));
            }
        }
        if (act.passthrough != 0) {
            assertEquals("unflushed romaji", 0, pendingRoma.length());
            sim.append(act.passthrough);
        }
    }

    private static RunResult runKeysDetailed(String keys) {
        DubeolsikEngine eng = new DubeolsikEngine();
        StringBuilder direct = new StringBuilder();
        StringBuilder sim = new StringBuilder();
        StringBuilder pendingRoma = new StringBuilder();
        int upgradeBs = 0;

        for (int i = 0; i < keys.length(); ) {
            DubeolsikEngine.Action act;
            if (keys.startsWith("<BS>", i)) {
                act = eng.backspace();
                i += 4;
            } else {
                act = eng.feedKey(keys.charAt(i));
                i++;
                assertTrue("upgrade bs > 1", act.bs <= 1);
                upgradeBs += act.bs;
            }
            applyAction(act, direct, sim, pendingRoma);
        }
        applyAction(eng.flush(), direct, sim, pendingRoma);

        assertEquals("leftover romaji", 0, pendingRoma.length());
        assertEquals("direct vs simulated romaji", direct.toString(), sim.toString());
        return new RunResult(direct.toString(), upgradeBs);
    }

    private static String runKeys(String keys) {
        return runKeysDetailed(keys).text;
    }

    @Test
    public void coreWordsAndCaseNormalization() {
        assertEquals("とおみめい", runKeys("Xhdhalapdl"));
        assertEquals("とおみめい", runKeys("xhdhalapdl"));
        assertEquals("わたし", runKeys("dhkxktl"));
        assertEquals("にほん", runKeys("slghs"));
        assertEquals("にほんご", runKeys("slghsrh"));
        assertEquals("さんぽ", runKeys("tksvh"));
        assertEquals("あんない", runKeys("dksskdl"));
        assertEquals("がっこう", runKeys("rktzhdn"));
        assertEquals("ずっと", runKeys("wmtxh"));
        assertEquals("さっか", runKeys("tktzk"));
        assertEquals("いっしょ", runKeys("dltty"));
        assertEquals("いっしゃ", runKeys("dltti"));
        assertEquals("びょういん", runKeys("qydndls"));
        assertEquals("さんびゃく", runKeys("tksqizn"));
        assertEquals("ふぃ", runKeys("gnl"));
        assertEquals("うぃ", runKeys("dnl"));
        assertEquals("ゐゑを", runKeys("dmldodj"));
        assertEquals("こーひー", runKeys("zhmglm"));
        assertEquals("らーめん", runKeys("fkmaps"));
        assertEquals("んー", runKeys("smm"));
        assertEquals("ぅー", runKeys("nm"));
        assertEquals("つゔづぢ", runKeys("cmqmememl"));
    }

    @Test
    public void deferredSingleBufferHoldUsesZeroBsAndFlushesCleanly() {
        String[][] zeroBsCases = {
            {"dk", "あ"}, {"sk", "な"}, {"ak", "ま"}, {"al", "み"}, {"am", "む"},
            {"tk", "さ"}, {"tl", "し"}, {"ti", "しゃ"}, {"do", "ゑ"}, {"sm", "ん"}, {"tm", "す"},
        };
        for (String[] tc : zeroBsCases) {
            RunResult res = runKeysDetailed(tc[0]);
            assertEquals(tc[1], res.text);
            assertEquals("expected 0 BS for " + tc[0], 0, res.upgradeBs);
        }

        // Trailing deferred a/d/s/t flushed before Space / Enter / punctuation
        assertEquals("あっ ", runKeys("dkt "));
        assertEquals("あっ\n", runKeys("dkt\n"));
        assertEquals("ん ", runKeys("s "));
        assertEquals("ん\n", runKeys("d\n"));
        assertEquals("がん ", runKeys("rka "));
        assertEquals("がん\n", runKeys("rka\n"));
        assertEquals("っ.", runKeys("t."));

        // Repeated deferred consonants
        assertEquals("っさ", runKeys("ttk"));
        assertEquals("んあ", runKeys("ddk"));
        assertEquals("んな", runKeys("ssk"));
        assertEquals("がんま", runKeys("rkaak"));
        assertEquals("がんあ", runKeys("rkadk"));

        // Doubled non-deferred consonants emit `っ`
        assertEquals("ばっぐ", runKeys("qkrrn"));
        assertEquals("べっど", runKeys("qpeeh"));
        assertEquals("ぐっず", runKeys("rnwwm"));
        assertEquals("かっぷ", runKeys("zkvvn"));
        assertEquals("ねっと", runKeys("spxxh"));
        assertEquals("さっかー", runKeys("tkzzkm"));
        assertEquals("まっち", runKeys("akccl"));
        assertEquals("っば", runKeys("qqk"));
        assertEquals("っは", runKeys("ggk"));
        assertEquals("っら", runKeys("ffk"));
        assertEquals("っっが", runKeys("rrrk"));
        assertEquals("っか", runKeys("rr<BS>zk"));
        assertEquals("ば", runKeys("rqk"));
        assertEquals("か", runKeys("rzk"));

        // 3-stroke upgrades
        assertEquals("ゐ", runKeys("dml"));
        assertEquals("わ", runKeys("dhk"));
    }

    @Test
    public void tableSizeAndAllPrefixCollisions() {
        assertEquals(142, DubeolsikTable.KEY_TO_KANA.size());
        for (Map.Entry<String, String> e : DubeolsikTable.KEY_TO_KANA.entrySet()) {
            assertEquals(e.getValue(), runKeys(e.getKey()));
        }
        int collisions = 0;
        for (Map.Entry<String, String> a : DubeolsikTable.KEY_TO_KANA.entrySet()) {
            for (Map.Entry<String, String> b : DubeolsikTable.KEY_TO_KANA.entrySet()) {
                if (!a.getKey().equals(b.getKey()) && b.getKey().startsWith(a.getKey())) {
                    collisions++;
                    assertEquals(a.getValue() + " が", runKeys(a.getKey() + " rk"));
                    assertEquals(b.getValue(), runKeys(b.getKey()));
                }
            }
        }
        assertEquals(49, collisions);
    }

    @Test
    public void backspaceAndUnmappedKeys() {
        assertEquals("さ", runKeys("tkr<BS>"));
        assertEquals("ぁ", runKeys("dh<BS>k"));
        assertEquals("ぁ", runKeys("t<BS>k"));
        assertEquals("ぁ", runKeys("a<BS>k"));
        assertEquals("", runKeys("t<BS>"));
        assertEquals("", runKeys("a<BS>"));
        assertEquals("ま", runKeys("akt<BS>"));
        assertEquals("ま", runKeys("aks<BS>"));
        assertEquals("ま", runKeys("akd<BS>"));
        assertEquals("ま", runKeys("aka<BS>"));
        assertEquals("ふ", runKeys("gnl<BS>"));
        assertEquals("ば", runKeys("rqk"));
        assertEquals("", runKeys("jou"));
        assertEquals("", runKeys("jj"));
        assertEquals("っ", runKeys("tu"));
        assertEquals("ん", runKeys("sj"));
        assertEquals("ん", runKeys("aj"));
        assertEquals("あ", runKeys("dk"));

        DubeolsikEngine eng = new DubeolsikEngine();
        eng.feedKey('a');
        assertEquals('a', eng.deferredSingleKey());
        assertTrue(eng.backspace().consumed);
        assertEquals(0, eng.deferredSingleKey());
        eng.feedKey('t');
        assertEquals('t', eng.deferredSingleKey());
        assertTrue(eng.backspace().consumed);
        assertEquals(0, eng.deferredSingleKey());
        assertFalse(eng.backspace().consumed);
    }

    @Test
    public void compactDigraphRomajiAvoidsIntermediateKana() {
        assertEquals(42, DubeolsikTable.DIGRAPH_TO_ROMAJI.size());
        for (String roma : ROMAJI_TO_KANA.keySet()) {
            assertFalse("prefix collision on romaji: " + roma, ROMAJI_PREFIXES.contains(roma));
        }
        assertEquals("jo", DubeolsikTable.kanaToRomaji("じょ"));
        assertEquals("ja", DubeolsikTable.kanaToRomaji("じゃ"));
        assertEquals("ju", DubeolsikTable.kanaToRomaji("じゅ"));
        assertEquals("sya", DubeolsikTable.kanaToRomaji("しゃ"));
        assertEquals("tya", DubeolsikTable.kanaToRomaji("ちゃ"));
        assertEquals("tye", DubeolsikTable.kanaToRomaji("ちぇ"));
        assertEquals("kya", DubeolsikTable.kanaToRomaji("きゃ"));
        assertEquals("byo", DubeolsikTable.kanaToRomaji("びょ"));
        assertEquals("fa", DubeolsikTable.kanaToRomaji("ふぁ"));
        assertEquals("thi", DubeolsikTable.kanaToRomaji("てぃ"));
        assertEquals("dhi", DubeolsikTable.kanaToRomaji("でぃ"));
        assertEquals("twu", DubeolsikTable.kanaToRomaji("とぅ"));
        assertEquals("dwu", DubeolsikTable.kanaToRomaji("どぅ"));
        assertEquals("kwa", DubeolsikTable.kanaToRomaji("くぁ"));
        assertEquals("xtusyo", DubeolsikTable.kanaToRomaji("っしょ"));
        assertEquals("nnja", DubeolsikTable.kanaToRomaji("んじゃ"));

        // `카노죠` (`zkshwy`) emits `ka`, `no`, `jo` (no intermediate `zi` -> `じ`/`かの地`).
        DubeolsikEngine eng = new DubeolsikEngine();
        StringBuilder emittedRomaji = new StringBuilder();
        for (char c : "zkshwy".toCharArray()) {
            DubeolsikEngine.Action act = eng.feedKey(c);
            assertEquals(0, act.bs);
            emittedRomaji.append(act.romaji);
        }
        assertEquals("", eng.flush().romaji);
        assertEquals("kanojo", emittedRomaji.toString());
        assertEquals("かのじょ", runKeys("zkshwy"));
    }
}
