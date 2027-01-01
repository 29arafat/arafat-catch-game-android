package com.arafat.catchgame;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Hosts the home screen (game module list), the settings screen and the
 * selected game module. New games plug in through ModuleRegistry.
 */
public class MainActivity extends Activity {
    private SettingsStore settings;
    private boolean onHomeScreen = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new SettingsStore(this);
        showHome();
        if (settings.autoUpdate()) {
            new Handler(Looper.getMainLooper()).postDelayed(
                    () -> UpdateManager.checkForUpdate(this, false), 1200);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        UpdateManager.onResume(this);
    }

    @Override
    public void onBackPressed() {
        if (!onHomeScreen) {
            showHome();
        } else {
            super.onBackPressed();
        }
    }

    private void showHome() {
        onHomeScreen = true;
        setContentView(new HomeView());
    }

    private void showSettings() {
        onHomeScreen = false;
        setContentView(new SettingsView());
    }

    private void showModule(GameModule module) {
        if (!module.playable) {
            Toast.makeText(this, module.title + " is coming soon!",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        onHomeScreen = false;
        setContentView(module.createView(this, settings, this::showHome));
    }

    /** Shared canvas helpers for the home and settings screens. */
    private abstract class ScreenView extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        ScreenView() {
            super(MainActivity.this);
            setFocusable(true);
        }

        GameTheme theme() {
            return settings.theme();
        }

        void drawBackground(Canvas canvas) {
            GameTheme theme = theme();
            canvas.drawColor(theme.background);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(60, Color.red(theme.text),
                    Color.green(theme.text), Color.blue(theme.text)));
            for (int i = 0; i < 45; i++) {
                float x = (i * 173 % 1000) / 1000f * getWidth();
                float y = (i * 311 % 1000) / 1000f * getHeight();
                canvas.drawCircle(x, y, 3f, paint);
            }
        }

        void drawRoundRect(Canvas canvas, RectF rect, int color) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            float radius = Math.min(rect.width(), rect.height()) * 0.22f;
            canvas.drawRoundRect(rect, radius, radius, paint);
        }

        void drawText(Canvas canvas, String text, float x, float y,
                      float size, int color, boolean bold, Paint.Align align) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            paint.setTextSize(size);
            paint.setFakeBoldText(bold);
            paint.setTextAlign(align);
            canvas.drawText(text, x, y, paint);
            paint.setFakeBoldText(false);
        }

        String ellipsize(String text, float size, float maxWidth) {
            paint.setTextSize(size);
            if (paint.measureText(text) <= maxWidth) {
                return text;
            }
            String result = text;
            while (result.length() > 3
                    && paint.measureText(result + "\u2026") > maxWidth) {
                result = result.substring(0, result.length() - 1);
            }
            return result.trim() + "\u2026";
        }
    }

    private class HomeView extends ScreenView {
        private final List<RectF> cardRects = new ArrayList<>();
        private final RectF settingsButton = new RectF();

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            GameTheme theme = theme();
            float w = getWidth();
            float h = getHeight();
            drawBackground(canvas);

            drawText(canvas, "Arafat Games", w / 2f, h * 0.095f,
                    w * 0.105f, theme.text, true, Paint.Align.CENTER);
            drawText(canvas, "Pick a game module", w / 2f, h * 0.135f,
                    w * 0.045f, theme.muted, false, Paint.Align.CENTER);
            if (settings.bestScore() > 0) {
                drawText(canvas, "Best score: " + settings.bestScore(),
                        w / 2f, h * 0.172f, w * 0.042f, theme.golden,
                        true, Paint.Align.CENTER);
            }

            List<GameModule> modules = ModuleRegistry.modules();
            cardRects.clear();
            float cardX = w * 0.06f;
            float cardW = w * 0.88f;
            float cardH = h * 0.102f;
            float gap = h * 0.016f;
            float y = h * 0.205f;
            for (GameModule module : modules) {
                RectF card = new RectF(cardX, y, cardX + cardW, y + cardH);
                cardRects.add(card);
                drawRoundRect(canvas, card, theme.panel);
                if (module.playable) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(w * 0.005f);
                    paint.setColor(theme.accent);
                    float radius = Math.min(card.width(), card.height()) * 0.22f;
                    canvas.drawRoundRect(card, radius, radius, paint);
                }
                float circleCx = cardX + cardH * 0.55f;
                float circleCy = y + cardH / 2f;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(module.playable ? theme.paddle : theme.muted);
                canvas.drawCircle(circleCx, circleCy, cardH * 0.36f, paint);
                drawText(canvas, module.symbol, circleCx,
                        circleCy + cardH * 0.16f, cardH * 0.44f,
                        Color.WHITE, true, Paint.Align.CENTER);

                float textX = cardX + cardH * 1.12f;
                float textMaxW = cardW - cardH * 1.12f - w * 0.19f;
                drawText(canvas, module.title, textX, y + cardH * 0.42f,
                        w * 0.052f, theme.text, true, Paint.Align.LEFT);
                drawText(canvas,
                        ellipsize(module.subtitle, w * 0.036f, textMaxW),
                        textX, y + cardH * 0.72f,
                        w * 0.036f, theme.muted, false, Paint.Align.LEFT);

                String badge = module.playable ? "PLAY" : "SOON";
                float badgeW = w * 0.155f;
                RectF badgeRect = new RectF(cardX + cardW - badgeW - w * 0.03f,
                        y + cardH * 0.30f, cardX + cardW - w * 0.03f,
                        y + cardH * 0.70f);
                drawRoundRect(canvas, badgeRect,
                        module.playable ? theme.accent : theme.muted);
                drawText(canvas, badge, badgeRect.centerX(),
                        badgeRect.centerY() + cardH * 0.085f,
                        w * 0.036f, Color.WHITE, true, Paint.Align.CENTER);
                y += cardH + gap;
            }

            settingsButton.set(w * 0.06f, h * 0.885f, w * 0.94f, h * 0.95f);
            drawRoundRect(canvas, settingsButton, theme.panel);
            drawText(canvas, "\u2699  Settings", w / 2f, h * 0.928f,
                    w * 0.052f, theme.text, true, Paint.Align.CENTER);
            drawText(canvas, "Version " + UpdateManager.currentVersionName(MainActivity.this),
                    w / 2f, h * 0.982f, w * 0.034f, theme.muted,
                    false, Paint.Align.CENTER);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() != MotionEvent.ACTION_DOWN) {
                return true;
            }
            float x = event.getX();
            float y = event.getY();
            if (settingsButton.contains(x, y)) {
                showSettings();
                return true;
            }
            List<GameModule> modules = ModuleRegistry.modules();
            for (int i = 0; i < cardRects.size() && i < modules.size(); i++) {
                if (cardRects.get(i).contains(x, y)) {
                    showModule(modules.get(i));
                    return true;
                }
            }
            return true;
        }
    }

    private class SettingsView extends ScreenView {
        private final RectF backButton = new RectF();
        private final List<RectF> themeRects = new ArrayList<>();
        private final List<RectF> difficultyRects = new ArrayList<>();
        private final RectF autoUpdateRow = new RectF();
        private final RectF checkButton = new RectF();

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            GameTheme theme = theme();
            float w = getWidth();
            float h = getHeight();
            drawBackground(canvas);

            float buttonSize = w * 0.11f;
            backButton.set(w * 0.05f, h * 0.025f,
                    w * 0.05f + buttonSize, h * 0.025f + buttonSize);
            drawRoundRect(canvas, backButton, theme.panel);
            drawText(canvas, "\u2190", backButton.centerX(),
                    backButton.centerY() + buttonSize * 0.22f,
                    buttonSize * 0.62f, theme.text, true, Paint.Align.CENTER);
            drawText(canvas, "Settings", w / 2f, h * 0.072f,
                    w * 0.082f, theme.text, true, Paint.Align.CENTER);

            // --- Color themes (4 per row) ---
            drawText(canvas, "Color theme", w * 0.06f, h * 0.128f,
                    w * 0.05f, theme.text, true, Paint.Align.LEFT);
            themeRects.clear();
            int columns = 4;
            float gridX = w * 0.06f;
            float cellW = w * 0.88f / columns;
            float cellH = h * 0.118f;
            float gridY = h * 0.145f;
            for (int i = 0; i < GameTheme.ALL.size(); i++) {
                GameTheme candidate = GameTheme.ALL.get(i);
                int col = i % columns;
                int row = i / columns;
                RectF cell = new RectF(gridX + col * cellW + w * 0.008f,
                        gridY + row * cellH,
                        gridX + (col + 1) * cellW - w * 0.008f,
                        gridY + (row + 1) * cellH - h * 0.01f);
                themeRects.add(cell);
                drawRoundRect(canvas, cell, theme.panel);
                if (candidate.id.equals(theme.id)) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(w * 0.006f);
                    paint.setColor(theme.accent);
                    float radius = Math.min(cell.width(), cell.height()) * 0.22f;
                    canvas.drawRoundRect(cell, radius, radius, paint);
                }
                float cx = cell.centerX();
                float cy = cell.top + cell.height() * 0.38f;
                float r = Math.min(cell.width(), cell.height()) * 0.27f;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(candidate.background);
                canvas.drawCircle(cx, cy, r, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2f);
                paint.setColor(theme.muted);
                canvas.drawCircle(cx, cy, r, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(candidate.star);
                canvas.drawPath(CatchGame.starPath(cx - r * 0.35f, cy - r * 0.15f, r * 0.42f), paint);
                paint.setColor(candidate.paddle);
                RectF miniPaddle = new RectF(cx - r * 0.55f, cy + r * 0.42f,
                        cx + r * 0.55f, cy + r * 0.68f);
                canvas.drawRoundRect(miniPaddle, r * 0.13f, r * 0.13f, paint);
                drawText(canvas, candidate.name, cx, cell.bottom - cell.height() * 0.10f,
                        w * 0.031f, theme.text,
                        candidate.id.equals(theme.id), Paint.Align.CENTER);
            }

            // --- Difficulty ---
            float diffLabelY = gridY + 2 * cellH + h * 0.035f;
            drawText(canvas, "Difficulty", w * 0.06f, diffLabelY,
                    w * 0.05f, theme.text, true, Paint.Align.LEFT);
            difficultyRects.clear();
            SettingsStore.Difficulty[] difficulties = SettingsStore.Difficulty.values();
            float diffY = diffLabelY + h * 0.018f;
            float diffH = h * 0.062f;
            float diffW = w * 0.88f / difficulties.length;
            for (int i = 0; i < difficulties.length; i++) {
                RectF rect = new RectF(gridX + i * diffW + w * 0.008f, diffY,
                        gridX + (i + 1) * diffW - w * 0.008f, diffY + diffH);
                difficultyRects.add(rect);
                boolean selected = difficulties[i] == settings.difficulty();
                drawRoundRect(canvas, rect, selected ? theme.accent : theme.panel);
                drawText(canvas, difficulties[i].label, rect.centerX(),
                        rect.centerY() + diffH * 0.14f, w * 0.045f,
                        selected ? Color.WHITE : theme.text, true, Paint.Align.CENTER);
            }
            drawText(canvas, "Easy: slower, 5 lives \u00b7 Medium: 3 lives \u00b7 Hard: faster, more rocks",
                    w / 2f, diffY + diffH + h * 0.032f, w * 0.034f,
                    theme.muted, false, Paint.Align.CENTER);

            // --- Auto update ---
            float updateLabelY = diffY + diffH + h * 0.082f;
            drawText(canvas, "Updates", w * 0.06f, updateLabelY,
                    w * 0.05f, theme.text, true, Paint.Align.LEFT);
            float rowY = updateLabelY + h * 0.018f;
            float rowH = h * 0.072f;
            autoUpdateRow.set(gridX, rowY, gridX + w * 0.88f, rowY + rowH);
            drawRoundRect(canvas, autoUpdateRow, theme.panel);
            drawText(canvas, "Auto-check for updates", gridX + w * 0.045f,
                    rowY + rowH * 0.44f, w * 0.044f, theme.text,
                    true, Paint.Align.LEFT);
            drawText(canvas, "Ask before downloading a new version",
                    gridX + w * 0.045f, rowY + rowH * 0.78f, w * 0.033f,
                    theme.muted, false, Paint.Align.LEFT);
            // Toggle pill.
            float pillW = w * 0.15f;
            float pillH = rowH * 0.5f;
            RectF pill = new RectF(autoUpdateRow.right - pillW - w * 0.04f,
                    rowY + (rowH - pillH) / 2f,
                    autoUpdateRow.right - w * 0.04f,
                    rowY + (rowH + pillH) / 2f);
            drawRoundRect(canvas, pill,
                    settings.autoUpdate() ? theme.accent : theme.muted);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            float knobR = pillH * 0.38f;
            float knobX = settings.autoUpdate()
                    ? pill.right - pillH / 2f
                    : pill.left + pillH / 2f;
            canvas.drawCircle(knobX, pill.centerY(), knobR, paint);

            float checkY = rowY + rowH + h * 0.02f;
            float checkH = h * 0.066f;
            checkButton.set(gridX, checkY, gridX + w * 0.88f, checkY + checkH);
            drawRoundRect(canvas, checkButton, theme.accent);
            drawText(canvas, "Check for updates", w / 2f,
                    checkY + checkH * 0.64f, w * 0.048f,
                    Color.WHITE, true, Paint.Align.CENTER);
            drawText(canvas,
                    "Current version: " + UpdateManager.currentVersionName(MainActivity.this)
                            + " (build " + UpdateManager.currentVersionCode(MainActivity.this) + ")",
                    w / 2f, checkY + checkH + h * 0.038f, w * 0.036f,
                    theme.muted, false, Paint.Align.CENTER);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() != MotionEvent.ACTION_DOWN) {
                return true;
            }
            float x = event.getX();
            float y = event.getY();
            if (backButton.contains(x, y)) {
                showHome();
                return true;
            }
            for (int i = 0; i < themeRects.size() && i < GameTheme.ALL.size(); i++) {
                if (themeRects.get(i).contains(x, y)) {
                    settings.setTheme(GameTheme.ALL.get(i));
                    invalidate();
                    return true;
                }
            }
            SettingsStore.Difficulty[] difficulties = SettingsStore.Difficulty.values();
            for (int i = 0; i < difficultyRects.size() && i < difficulties.length; i++) {
                if (difficultyRects.get(i).contains(x, y)) {
                    settings.setDifficulty(difficulties[i]);
                    invalidate();
                    return true;
                }
            }
            if (autoUpdateRow.contains(x, y)) {
                settings.setAutoUpdate(!settings.autoUpdate());
                invalidate();
                return true;
            }
            if (checkButton.contains(x, y)) {
                Toast.makeText(MainActivity.this, "Checking for updates\u2026",
                        Toast.LENGTH_SHORT).show();
                UpdateManager.checkForUpdate(MainActivity.this, true);
                return true;
            }
            return true;
        }
    }
}
