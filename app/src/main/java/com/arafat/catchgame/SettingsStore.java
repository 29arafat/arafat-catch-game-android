package com.arafat.catchgame;

import android.content.Context;
import android.content.SharedPreferences;

/** Persists theme, difficulty, auto-update preference and best score. */
public class SettingsStore {
    public enum Difficulty {
        // Cosmic rocks are rare in v3.0: a 1-2% spawn chance, and CatchGame
        // additionally enforces a long cooldown between rocks and aliens.
        EASY("Easy", 0.72f, 1.15f, 5, 0.010f),
        MEDIUM("Medium", 1.0f, 1.0f, 3, 0.015f),
        HARD("Hard", 1.32f, 0.78f, 3, 0.020f);

        public final String label;
        /** Multiplier on falling speed. */
        public final float speedFactor;
        /** Multiplier on spawn interval (higher = fewer items). */
        public final float spawnFactor;
        public final int startingLives;
        /** Probability that a spawned item is a cosmic rock. */
        public final float rockChance;

        Difficulty(String label, float speedFactor, float spawnFactor,
                   int startingLives, float rockChance) {
            this.label = label;
            this.speedFactor = speedFactor;
            this.spawnFactor = spawnFactor;
            this.startingLives = startingLives;
            this.rockChance = rockChance;
        }

        public static Difficulty byName(String name) {
            for (Difficulty d : values()) {
                if (d.name().equals(name)) {
                    return d;
                }
            }
            return MEDIUM;
        }
    }

    private final SharedPreferences prefs;
    private final SharedPreferences legacyPrefs;

    public SettingsStore(Context context) {
        prefs = context.getSharedPreferences("catch_game_settings", Context.MODE_PRIVATE);
        legacyPrefs = context.getSharedPreferences("catch_game", Context.MODE_PRIVATE);
    }

    public GameTheme theme() {
        return GameTheme.byId(prefs.getString("theme_id", GameTheme.ALL.get(0).id));
    }

    public void setTheme(GameTheme theme) {
        prefs.edit().putString("theme_id", theme.id).apply();
    }

    public Difficulty difficulty() {
        return Difficulty.byName(prefs.getString("difficulty", Difficulty.MEDIUM.name()));
    }

    public void setDifficulty(Difficulty difficulty) {
        prefs.edit().putString("difficulty", difficulty.name()).apply();
    }

    public boolean autoUpdate() {
        return prefs.getBoolean("auto_update", true);
    }

    public void setAutoUpdate(boolean enabled) {
        prefs.edit().putBoolean("auto_update", enabled).apply();
    }

    public int bestScore() {
        // Read the v1 key too so existing players keep their best score.
        return Math.max(prefs.getInt("best_score", 0),
                legacyPrefs.getInt("best_score", 0));
    }

    public void saveBestScore(int score) {
        if (score > bestScore()) {
            prefs.edit().putInt("best_score", score).apply();
        }
    }

    /** Best score for one game module, e.g. "snake", "rocket", "blocks". */
    public int bestScore(String moduleId) {
        if ("catch_stars".equals(moduleId)) {
            return bestScore();
        }
        return prefs.getInt("best_score_" + moduleId, 0);
    }

    public void saveBestScore(String moduleId, int score) {
        if ("catch_stars".equals(moduleId)) {
            saveBestScore(score);
        } else if (score > bestScore(moduleId)) {
            prefs.edit().putInt("best_score_" + moduleId, score).apply();
        }
    }
}
