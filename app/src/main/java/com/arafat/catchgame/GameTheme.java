package com.arafat.catchgame;

import android.graphics.Color;

import java.util.Arrays;
import java.util.List;

/** A named color theme applied across the home, settings and game screens. */
public class GameTheme {
    public final String id;
    public final String name;
    public final int background;
    public final int panel;
    public final int paddle;
    public final int star;
    public final int golden;
    public final int accent;
    public final int text;
    public final int muted;

    private GameTheme(String id, String name, int background, int panel, int paddle,
                      int star, int golden, int accent, int text, int muted) {
        this.id = id;
        this.name = name;
        this.background = background;
        this.panel = panel;
        this.paddle = paddle;
        this.star = star;
        this.golden = golden;
        this.accent = accent;
        this.text = text;
        this.muted = muted;
    }

    public static final List<GameTheme> ALL = Arrays.asList(
            new GameTheme("midnight", "Midnight",
                    Color.rgb(16, 24, 64), Color.rgb(30, 41, 96), Color.rgb(0, 200, 180),
                    Color.rgb(255, 235, 59), Color.rgb(255, 193, 7), Color.rgb(0, 230, 200),
                    Color.WHITE, Color.rgb(178, 190, 230)),
            new GameTheme("royal", "Royal Purple",
                    Color.rgb(38, 16, 74), Color.rgb(62, 32, 110), Color.rgb(186, 104, 255),
                    Color.rgb(255, 241, 118), Color.rgb(255, 171, 0), Color.rgb(224, 164, 255),
                    Color.WHITE, Color.rgb(205, 190, 235)),
            new GameTheme("ocean", "Ocean",
                    Color.rgb(4, 47, 74), Color.rgb(8, 74, 110), Color.rgb(0, 196, 255),
                    Color.rgb(224, 247, 250), Color.rgb(255, 213, 79), Color.rgb(64, 224, 208),
                    Color.WHITE, Color.rgb(168, 216, 234)),
            new GameTheme("forest", "Forest",
                    Color.rgb(14, 48, 32), Color.rgb(24, 74, 48), Color.rgb(105, 240, 174),
                    Color.rgb(255, 249, 196), Color.rgb(255, 193, 7), Color.rgb(178, 255, 89),
                    Color.WHITE, Color.rgb(178, 223, 194)),
            new GameTheme("sunset", "Sunset",
                    Color.rgb(74, 24, 54), Color.rgb(110, 38, 66), Color.rgb(255, 138, 76),
                    Color.rgb(255, 236, 179), Color.rgb(255, 213, 79), Color.rgb(255, 110, 140),
                    Color.WHITE, Color.rgb(240, 196, 205)),
            new GameTheme("rose", "Rose Pink",
                    Color.rgb(74, 18, 48), Color.rgb(110, 30, 72), Color.rgb(255, 105, 180),
                    Color.rgb(255, 240, 246), Color.rgb(255, 204, 0), Color.rgb(255, 160, 210),
                    Color.WHITE, Color.rgb(245, 196, 220)),
            new GameTheme("crimson", "Crimson Night",
                    Color.rgb(48, 10, 16), Color.rgb(84, 20, 30), Color.rgb(255, 82, 82),
                    Color.rgb(255, 224, 178), Color.rgb(255, 193, 7), Color.rgb(255, 138, 101),
                    Color.WHITE, Color.rgb(235, 190, 190)),
            new GameTheme("arctic", "Arctic Light",
                    Color.rgb(226, 242, 252), Color.rgb(255, 255, 255), Color.rgb(0, 150, 199),
                    Color.rgb(255, 183, 0), Color.rgb(255, 140, 0), Color.rgb(0, 121, 180),
                    Color.rgb(18, 42, 66), Color.rgb(90, 120, 145))
    );

    public static GameTheme byId(String id) {
        for (GameTheme theme : ALL) {
            if (theme.id.equals(id)) {
                return theme;
            }
        }
        return ALL.get(0);
    }
}
