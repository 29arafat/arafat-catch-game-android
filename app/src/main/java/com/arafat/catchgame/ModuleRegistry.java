package com.arafat.catchgame;

import android.app.Activity;
import android.view.View;

import java.util.Arrays;
import java.util.List;

/** All game modules shown on the home screen, in display order. */
public final class ModuleRegistry {

    private ModuleRegistry() {
    }

    public static List<GameModule> modules() {
        return Arrays.asList(
                new CatchStarsModule(),
                new ComingSoonModule("snake", "Cosmic Snake",
                        "Eat stars, grow longer, don't bite yourself", "\uD83D\uDC0D"),
                new ComingSoonModule("memory", "Memory Match",
                        "Flip the cards and find every pair", "\uD83C\uDCCF"),
                new ComingSoonModule("flappy", "Rocket Rush",
                        "Tap to fly the rocket through the gates", "\uD83D\uDE80"),
                new ComingSoonModule("blocks", "Block Breaker",
                        "Bounce the ball and smash every brick", "\uD83E\uDDF1")
        );
    }

    private static class CatchStarsModule extends GameModule {
        CatchStarsModule() {
            super("catch_stars", "Catch Stars",
                    "Drag the paddle, catch stars and power-ups, dodge cosmic rocks",
                    "\u2605", true);
        }

        @Override
        public View createView(Activity activity, SettingsStore settings, Runnable onExit) {
            return new CatchGame(activity, settings, onExit);
        }
    }

    private static class ComingSoonModule extends GameModule {
        ComingSoonModule(String id, String title, String subtitle, String symbol) {
            super(id, title, subtitle, symbol, false);
        }

        @Override
        public View createView(Activity activity, SettingsStore settings, Runnable onExit) {
            return null;
        }
    }
}
