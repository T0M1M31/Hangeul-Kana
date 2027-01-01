package dev.mozkey.bridge;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Korean 2-beolsik (두벌식) to Japanese hiragana &amp; romaji mapping tables.
 *
 * Matches {@code poc1/dubeolsik_kana.py} (128 kana entries / 142 ASCII key sequences):
 * - Base 50-on table with multi-mapped u-row &amp; yoon aliases.
 * - Nasal ({@code ん}) on {@code ㅁ} ({@code a}), {@code ㄴ} ({@code s}), {@code ㅇ} ({@code d}), and {@code 느} ({@code sm}).
 * - Sokuon ({@code っ}) on bare / pre-consonant {@code ㅅ} ({@code t}), and doubled non-{@code ㅁㄴㅇ} consonants.
 * - Added yoon: {@code びゃ/びゅ/びょ} ({@code 뱌/뷰/뵤}: {@code qi/qb/qy}).
 * - Archaic kana kept: {@code ゐ} ({@code 의}: {@code dml} -&gt; {@code wyi}),
 *   {@code ゑ} ({@code 애}: {@code do} -&gt; {@code wye}).
 * - Long vowel mark ({@code ー}) on standalone {@code ㅡ} ({@code m}); {@code ぅ} stays on {@code ㅜ} ({@code n}).
 *   (Note: {@code ん} + {@code ー} uses {@code 느} + {@code ㅡ} ({@code sm} + {@code m}) because {@code sm}={@code ん}, {@code dm}={@code う}.)
 */
final class DubeolsikTable {
    /** 2-beolsik Hangul jamo label for each lowercase QWERTY letter {@code 'a'..'z'}. */
    private static final String[] LABELS = {
        "ㅁ", // a
        "ㅠ", // b
        "ㅊ", // c
        "ㅇ", // d
        "ㄷ", // e
        "ㄹ", // f
        "ㅎ", // g
        "ㅗ", // h
        "ㅑ", // i
        "ㅓ", // j
        "ㅏ", // k
        "ㅣ", // l
        "ㅡ", // m
        "ㅜ", // n
        "ㅐ", // o
        "ㅔ", // p
        "ㅂ", // q
        "ㄱ", // r
        "ㄴ", // s
        "ㅅ", // t
        "ㅕ", // u
        "ㅍ", // v
        "ㅈ", // w
        "ㅌ", // x
        "ㅛ", // y
        "ㅋ", // z
    };

    static final Map<String, String> KEY_TO_KANA;
    static final Set<String> STRICT_PREFIXES;
    static final Map<Character, String> KANA_TO_ROMAJI;
    static final Map<String, String> DIGRAPH_TO_ROMAJI;

    static {
        Map<String, String> m = new HashMap<>(256);
        // 청음 / 기본
        put(m, "あ", "dk");
        put(m, "い", "dl");
        put(m, "う", "dn", "dm");
        put(m, "え", "dp");
        put(m, "お", "dh");

        put(m, "か", "zk");
        put(m, "き", "zl");
        put(m, "く", "zn", "zm");
        put(m, "け", "zp");
        put(m, "こ", "zh");

        put(m, "さ", "tk");
        put(m, "し", "tl");
        put(m, "す", "tn", "tm");
        put(m, "せ", "tp");
        put(m, "そ", "th");

        put(m, "た", "xk");
        put(m, "ち", "cl");
        put(m, "つ", "cm");
        put(m, "て", "xp");
        put(m, "と", "xh");

        put(m, "な", "sk");
        put(m, "に", "sl");
        put(m, "ぬ", "sn");
        put(m, "ね", "sp");
        put(m, "の", "sh");

        put(m, "は", "gk");
        put(m, "ひ", "gl");
        put(m, "ふ", "gn", "gm");
        put(m, "へ", "gp");
        put(m, "ほ", "gh");

        put(m, "ま", "ak");
        put(m, "み", "al");
        put(m, "む", "an", "am");
        put(m, "め", "ap");
        put(m, "も", "ah");

        put(m, "や", "di");
        put(m, "ゆ", "db");
        put(m, "よ", "dy");

        put(m, "ら", "fk");
        put(m, "り", "fl");
        put(m, "る", "fn");
        put(m, "れ", "fp");
        put(m, "ろ", "fh");

        put(m, "わ", "dhk");
        put(m, "ゐ", "dml");
        put(m, "ゑ", "do");
        put(m, "を", "dj");
        put(m, "ん", "s", "d", "a", "sm");
        put(m, "っ", "t");
        put(m, "ー", "m");

        // 탁음 / 반탁음
        put(m, "が", "rk");
        put(m, "ぎ", "rl");
        put(m, "ぐ", "rn", "rm");
        put(m, "げ", "rp");
        put(m, "ご", "rh");

        put(m, "ざ", "wk");
        put(m, "じ", "wl");
        put(m, "ず", "wm");
        put(m, "ぜ", "wp");
        put(m, "ぞ", "wh");

        put(m, "だ", "ek");
        put(m, "ぢ", "eml");
        put(m, "づ", "em");
        put(m, "で", "ep");
        put(m, "ど", "eh");

        put(m, "ば", "qk");
        put(m, "び", "ql");
        put(m, "ぶ", "qn");
        put(m, "べ", "qp");
        put(m, "ぼ", "qh");

        put(m, "ぱ", "vk");
        put(m, "ぴ", "vl");
        put(m, "ぷ", "vn", "vm");
        put(m, "ぺ", "vp");
        put(m, "ぽ", "vh");

        put(m, "ゔ", "qm");

        // 소문자 모음 / 소문자 や행
        put(m, "ぁ", "k");
        put(m, "ぃ", "l");
        put(m, "ぅ", "n");
        put(m, "ぇ", "p");
        put(m, "ぉ", "h");
        put(m, "ゃ", "i");
        put(m, "ゅ", "b");
        put(m, "ょ", "y");

        // 요음 / 외래음
        put(m, "きゃ", "zi");
        put(m, "きゅ", "zb");
        put(m, "きょ", "zy");

        put(m, "くぁ", "zhk");
        put(m, "くぃ", "znl");
        put(m, "くぇ", "znp");

        put(m, "ぎゃ", "ri");
        put(m, "ぎゅ", "rb");
        put(m, "ぎょ", "ry");

        put(m, "しゃ", "ti");
        put(m, "しゅ", "tb");
        put(m, "しょ", "ty");

        put(m, "じゃ", "wi");
        put(m, "じゅ", "wn", "wb");
        put(m, "じょ", "wy");

        put(m, "ちゃ", "ck", "ci");
        put(m, "ちゅ", "cn", "cb");
        put(m, "ちぇ", "cp");
        put(m, "ちょ", "ch", "cy");

        put(m, "てぃ", "xl");
        put(m, "とぅ", "xn");
        put(m, "でぃ", "el");
        put(m, "どぅ", "en");

        put(m, "にゃ", "si");
        put(m, "にゅ", "sb");
        put(m, "にょ", "sy");

        put(m, "ひゃ", "gi");
        put(m, "ひゅ", "gb");
        put(m, "ひょ", "gy");

        put(m, "びゃ", "qi");
        put(m, "びゅ", "qb");
        put(m, "びょ", "qy");

        put(m, "ふぁ", "ghk");
        put(m, "ふぃ", "gnl");
        put(m, "ふぇ", "gnp");

        put(m, "ぴゃ", "vi");
        put(m, "ぴゅ", "vb");
        put(m, "ぴょ", "vy");

        put(m, "みゃ", "ai");
        put(m, "みゅ", "ab");
        put(m, "みょ", "ay");

        put(m, "りゃ", "fi");
        put(m, "りゅ", "fb");
        put(m, "りょ", "fy");

        Set<String> prefixes = new HashSet<>(64);
        for (String seq : m.keySet()) {
            for (int i = 1; i < seq.length(); i++) {
                prefixes.add(seq.substring(0, i));
            }
        }
        KEY_TO_KANA = Collections.unmodifiableMap(m);
        STRICT_PREFIXES = Collections.unmodifiableSet(prefixes);

        // Matches Glide.INPUT + archaic kana (ゐ -> wyi, ゑ -> wye).
        Map<Character, String> r = new HashMap<>(128);
        String[] rows = {
            "あa", "いi", "うu", "えe", "おo", "かka", "きki", "くku", "けke", "こko",
            "さsa", "しsi", "すsu", "せse", "そso", "たta", "ちti", "つtu", "てte", "とto",
            "なna", "にni", "ぬnu", "ねne", "のno", "はha", "ひhi", "ふhu", "へhe", "ほho",
            "まma", "みmi", "むmu", "めme", "もmo", "やya", "ゆyu", "よyo",
            "らra", "りri", "るru", "れre", "ろro", "わwa", "ゐwyi", "ゑwye", "をwo", "んnn",
            "がga", "ぎgi", "ぐgu", "げge", "ごgo", "ざza", "じzi", "ずzu", "ぜze", "ぞzo",
            "だda", "ぢdi", "づdu", "でde", "どdo", "ばba", "びbi", "ぶbu", "べbe", "ぼbo",
            "ぱpa", "ぴpi", "ぷpu", "ぺpe", "ぽpo", "ぁxa", "ぃxi", "ぅxu", "ぇxe", "ぉxo",
            "ゃxya", "ゅxyu", "ょxyo", "っxtu", "ゎxwa", "ゔvu", "ー-",
        };
        for (String row : rows) {
            r.put(row.charAt(0), row.substring(1));
        }
        KANA_TO_ROMAJI = Collections.unmodifiableMap(r);

        // Compact Mozc direct romaji for 2-kana yoon & foreign digraphs (2-3 taps instead of 4-5).
        // Avoids completing an intermediate standalone kana mid-syllable (e.g. `じょ` -> `jo`
        // instead of `zixyo`, which completed `じ` -> `かのじ` -> `かの地` before `xyo` arrived).
        Map<String, String> d = new HashMap<>(64);
        String[] digraphs = {
            "きゃkya", "きゅkyu", "きょkyo",
            "ぎゃgya", "ぎゅgyu", "ぎょgyo",
            "しゃsya", "しゅsyu", "しょsyo",
            "じゃja", "じゅju", "じょjo",
            "ちゃtya", "ちゅtyu", "ちょtyo", "ちぇtye",
            "にゃnya", "にゅnyu", "にょnyo",
            "ひゃhya", "ひゅhyu", "ひょhyo",
            "びゃbya", "びゅbyu", "びょbyo",
            "ぴゃpya", "ぴゅpyu", "ぴょpyo",
            "みゃmya", "みゅmyu", "みょmyo",
            "りゃrya", "りゅryu", "りょryo",
            "てぃthi", "でぃdhi", "とぅtwu", "どぅdwu",
            "ふぁfa", "ふぃfi", "ふぇfe",
            "くぁkwa",
        };
        for (String row : digraphs) {
            d.put(row.substring(0, 2), row.substring(2));
        }
        DIGRAPH_TO_ROMAJI = Collections.unmodifiableMap(d);
    }

    private static void put(Map<String, String> map, String kana, String... keys) {
        for (String k : keys) {
            String prev = map.put(k, kana);
            if (prev != null && !prev.equals(kana)) {
                throw new IllegalStateException("Duplicate key mapping " + k + ": " + prev + " vs " + kana);
            }
        }
    }

    /** Returns true for 1-key consonant kana ({@code a}/{@code d}/{@code s} -> {@code ん}, {@code t} -> {@code っ}) held in buffer. */
    static boolean isDeferredSingle(String seq) {
        return "a".equals(seq) || "d".equals(seq) || "s".equals(seq) || "t".equals(seq);
    }

    enum Mode {
        DUBEOLSIK, FULLWIDTH_UPPER, FULLWIDTH_LOWER;

        Mode next() {
            switch (this) {
                case DUBEOLSIK: return FULLWIDTH_UPPER;
                case FULLWIDTH_UPPER: return FULLWIDTH_LOWER;
                default: return DUBEOLSIK;
            }
        }
    }

    /** The full-width key legend is also the exact literal sent to the editor. */
    static String labelFor(char qwertyLower, Mode mode) {
        if (mode == Mode.DUBEOLSIK) return labelFor(qwertyLower);
        if (qwertyLower < 'a' || qwertyLower > 'z') return null;
        char base = mode == Mode.FULLWIDTH_UPPER ? '\uFF21' : '\uFF41';
        return String.valueOf((char) (base + qwertyLower - 'a'));
    }

    /** Returns the Hangul 2-beolsik display label for ASCII letter {@code 'a'..'z'}, or null. */
    static String labelFor(char qwertyLower) {
        if (qwertyLower >= 'a' && qwertyLower <= 'z') {
            return LABELS[qwertyLower - 'a'];
        }
        return null;
    }

    /**
     * Converts a hiragana string to Mozc romaji key taps, matching 2-char yoon/foreign digraphs
     * first so multi-char kana never emit an intermediate standalone kana, or null if unknown.
     */
    static String kanaToRomaji(String kana) {
        if (kana == null || kana.isEmpty()) return "";
        StringBuilder out = new StringBuilder(kana.length() * 2);
        int i = 0;
        int n = kana.length();
        while (i < n) {
            if (i + 2 <= n) {
                String di = DIGRAPH_TO_ROMAJI.get(kana.substring(i, i + 2));
                if (di != null) {
                    out.append(di);
                    i += 2;
                    continue;
                }
            }
            String roma = KANA_TO_ROMAJI.get(kana.charAt(i));
            if (roma == null) return null;
            out.append(roma);
            i++;
        }
        return out.toString();
    }

    private DubeolsikTable() {}
}
