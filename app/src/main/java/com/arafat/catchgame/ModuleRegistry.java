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
                new SnakeModule(),
                new RocketModule(),
                new BlockBreakerModule()
        );
    }

    private static class CatchStarsModule extends GameModule {
        CatchStarsModule() {
            super("catch_stars", "Catch Stars",
                    "Magnet, pulsar & shield vs rocks and aliens",
                    "\u2605", true);
        }

        @Override
        public View createView(Activity activity, SettingsStore settings, Runnable onExit) {
            return new CatchGame(activity, settings, onExit);
        }
    }

    private static class SnakeModule extends GameModule {
        SnakeModule() {
            super("snake", "Cosmic Snake",
                    "Eat stars, grow longer, don't bite yourself",
                    "\uD83D\uDC0D", true);
        }

        @Override
        public View createView(Activity activity, SettingsStore settings, Runnable onExit) {
            return new SnakeGame(activity, settings, onExit);
        }
    }

    private static class RocketModule extends GameModule {
        RocketModule() {
            super("rocket", "Rocket Rush",
                    "Dodge asteroids and grab stars at speed",
                    "\uD83D\uDE80", true);
        }

        @Override
        public View createView(Activity activity, SettingsStore settings, Runnable onExit) {
            return new RocketGame(activity, settings, onExit);
        }
    }

    private static class BlockBreakerModule extends GameModule {
        BlockBreakerModule() {
            super("blocks", "Block Breaker",
                    "Bounce the ball and smash every brick",
                    "\uD83E\uDDF1", true);
        }

        @Override
        public View createView(Activity activity, SettingsStore settings, Runnable onExit) {
            return new BlockBreakerGame(activity, settings, onExit);
        }
    }
}
