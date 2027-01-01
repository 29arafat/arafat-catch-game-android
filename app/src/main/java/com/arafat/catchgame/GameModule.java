package com.arafat.catchgame;

import android.app.Activity;
import android.view.View;

/**
 * One playable game inside the app. To add a new game in the future:
 * create a class extending GameModule, build its screen in createView(),
 * and register it in ModuleRegistry. The home screen lists it automatically.
 */
public abstract class GameModule {
    public final String id;
    public final String title;
    public final String subtitle;
    /** Short symbol drawn on the module card, e.g. a star or heart glyph. */
    public final String symbol;
    public final boolean playable;

    protected GameModule(String id, String title, String subtitle,
                         String symbol, boolean playable) {
        this.id = id;
        this.title = title;
        this.subtitle = subtitle;
        this.symbol = symbol;
        this.playable = playable;
    }

    /** Builds the module's full-screen view. Call onExit to return home. */
    public abstract View createView(Activity activity, SettingsStore settings, Runnable onExit);
}
