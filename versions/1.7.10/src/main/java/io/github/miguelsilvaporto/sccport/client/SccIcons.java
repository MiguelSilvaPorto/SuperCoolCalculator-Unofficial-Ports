package io.github.miguelsilvaporto.sccport.client;

import java.util.HashMap;
import java.util.Map;

/**
 * Pixel icons of the Storage Connector buttons as drawn by the original window. Art, shape and
 * dark theme colours are from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * de/scc/calculator/client/screen/SccIcons.java (only the icons this port shows).
 */
public final class SccIcons {

    private static final Map<String, String[]> ART = new HashMap<String, String[]>();

    static {
        put(
            "dir_in",
            ".....oo.....",
            "....o+#o....",
            "....o+#o....",
            "...oo+#oo...",
            "..o+####-o..",
            ".o.o+##-o.o.",
            "oto.o##o.oto",
            "oto..oo..oto",
            "otooooooooto",
            "osssssssssso",
            "otttttttttto",
            ".oooooooooo.");
        put(
            "dir_out",
            ".....oo.....",
            "....o##o....",
            "...o+##-o...",
            "..o+####-o..",
            ".o.oo+#oo.o.",
            "oto.o+#o.oto",
            "oto.o+#o.oto",
            "oto.o+#o.oto",
            "otooooooooto",
            "osssssssssso",
            "otttttttttto",
            ".oooooooooo.");
        put(
            "dir_both",
            "...o....o...",
            "..o#o..o#o..",
            "..o#o.o###o.",
            ".oo#oo#####o",
            "o#####oo#oo.",
            ".o###o.o#oo.",
            "oto#o..o#oto",
            "otoo....ooto",
            "otooooooooto",
            "osssssssssso",
            "otttttttttto",
            ".oooooooooo.");
        put(
            "list_white",
            ".oooooooooo.",
            "owwwwwwwwwwo",
            "owwwwwwwKwwo",
            "owwwwwwKKwwo",
            "owKwwwKKwwwo",
            "owKKwKKwwwwo",
            "owwKKKwwwwwo",
            "owwwKwwwwwwo",
            "owwwwwwwwwwo",
            "owttttttwwwo",
            "owwwwwwwwwwo",
            ".oooooooooo.");
        put(
            "list_black",
            ".oooooooooo.",
            "oSSSSSSSSSSo",
            "oSrSSSSSSrSo",
            "oSSrSSSSrSSo",
            "oSSSrSSrSSSo",
            "oSSSSrrSSSSo",
            "oSSSSrrSSSSo",
            "oSSSrSSrSSSo",
            "oSSrSSSSrSSo",
            "oSrSSSSSSrSo",
            "oSSSSSSSSSSo",
            ".oooooooooo.");
        put(
            "eye",
            "....oooo....",
            "..oowwwwoo..",
            ".owwwuuwwwo.",
            "owwwuoouwwwo",
            "owwwuoouwwwo",
            ".owwwuuwwwo.",
            "..oowwwwoo..",
            "....oooo....");
        put("plus", "........", "...##...", "...##...", ".######.", ".######.", "...##...", "...##...", "........");
        put("minus", "........", ".######.", ".######.", "........");
        put("equal", "........", ".######.", ".######.", "........", ".######.", ".######.", "........");
        put("zero", "........", "..####..", ".##..##.", ".##..##.", ".##..##.", ".##..##.", "..####..", "........");
    }

    private SccIcons() {}

    private static void put(String name, String... rows) {
        ART.put(name, rows);
    }

    public static boolean has(String name) {
        return name != null && ART.containsKey(name);
    }

    private static int colour(char c) {
        switch (c) {
            case '#':
                return SccGui.ACCENT;
            case '*':
            case 'p':
                return -30080;
            case '+':
                return -3870977;
            case '-':
                return -13858636;
            case ':':
            case 'n':
                return -9734777;
            case 'B':
                return -9747168;
            case 'G':
                return -4689396;
            case 'K':
                return -14452173;
            case 'R':
                return -8515563;
            case 'S':
                return -10787466;
            case 'U':
                return -14725208;
            case 'V':
                return -8770640;
            case '^':
            case 'y':
                return -1834;
            case 'b':
                return -5736898;
            case 'g':
                return -14802;
            case 'k':
                return -10695830;
            case 'o':
                return -16381682;
            case 'r':
                return -2087893;
            case 's':
                return -2695962;
            case 't':
                return -6774093;
            case 'u':
                return -11887120;
            case 'v':
                return -3118081;
            case 'w':
                return -1;
            default:
                return 0;
        }
    }

    public static void draw(String name, int x, int y, int width, int height) {
        String[] rows = ART.get(name);
        if (rows == null || rows.length == 0) {
            return;
        }
        int startX = x + (width - rows[0].length()) / 2;
        int startY = y + (height - rows.length) / 2;
        for (int row = 0; row < rows.length; row++) {
            String line = rows[row];
            for (int col = 0; col < line.length(); col++) {
                int color = colour(line.charAt(col));
                if (color != 0) {
                    SccGui.rect(startX + col, startY + row, startX + col + 1, startY + row + 1, color);
                }
            }
        }
    }
}
