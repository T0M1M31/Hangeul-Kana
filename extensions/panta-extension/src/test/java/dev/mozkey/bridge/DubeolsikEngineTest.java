package dev.mozkey.bridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

/** Unit tests for DubeolsikTable and DubeolsikEngine (1:1 port of POC-1). */
public class DubeolsikEngineTest {
    private static final Map<String, Character> ROMAJI_TO_KANA = new HashMap<>();
    private static final Set<String> ROMAJI_PREFIXES = new HashSet<>();

    static {
        for (Map.Entry<Character, String> e : DubeolsikTable.KANA_TO_ROMAJI.entrySet()) {
            ROMAJI_TO_KANA.put(e.getValue(), e.getKey());
            String r = e.getValue();
            for (int i = 1; i < r.length(); i++) {
                ROMAJI_PREFIXES.add(r.substring(0, i));
            }
        }
    }

    private static String runKeys(String keys) {
        DubeolsikEngine eng = new DubeolsikEngine();
        StringBuilder direct = new StringBuilder();
        StringBuilder sim = new StringBuilder();
        StringBuilder pendingRoma = new StringBuilder();

        for (int i = 0; i < keys.length(); ) {
            DubeolsikEngine.Action act;
            if (keys.startsWith("<BS>", i)) {
                act = eng.backspace();
                i += 4;
            } else {
                act = eng.feedKey(keys.charAt(i));
                i++;
                assertTrue("upgrade bs > 1", act.bs <= 1);
            }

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
                Character kana = ROMAJI_TO_KANA.get(cand);
                if (kana != null) {
                    sim.append(kana.charValue());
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
        assertEquals("leftover romaji", 0, pendingRoma.length());
        assertEquals("direct vs simulated romaji", direct.toString(), sim.toString());
        return direct.toString();
    }

    @Test
    public void coreWordsAndCaseNormalization() {
        assertEquals("とおみめい", runKeys("Xhdhalapdl"));
        assertEquals("とおみめい", runKeys("xhdhalapdl"));
        assertEquals("わたし", runKeys("dhkxktl"));
        assertEquals("にほん", runKeys("slghs"));
        assertEquals("あんない", runKeys("dksskdl")); // dk s sk dl
        assertEquals("がっこう", runKeys("rktzhdn"));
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
    public void tableSizeAndAllPrefixCollisions() {
        assertEquals(141, DubeolsikTable.KEY_TO_KANA.size());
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
        assertEquals(40, collisions);
    }

    @Test
    public void backspaceAndUnmappedKeys() {
        assertEquals("さ", runKeys("tkr<BS>"));
        assertEquals("ぁ", runKeys("dh<BS>k"));
        assertEquals("ぁ", runKeys("t<BS>k"));
        assertEquals("ふ", runKeys("gnl<BS>"));
        assertEquals("ば", runKeys("rqk"));
        assertEquals("", runKeys("jou"));
        assertEquals("あ", runKeys("dk"));

        DubeolsikEngine eng = new DubeolsikEngine();
        eng.feedKey('r');
        assertTrue(eng.backspace().consumed);
        assertFalse(eng.backspace().consumed);
    }
}
