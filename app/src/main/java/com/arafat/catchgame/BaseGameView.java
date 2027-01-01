package com.arafat.catchgame;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Shared shell for the v3.0 game modules (Cosmic Snake, Rocket Rush,
 * Block Breaker): game loop, themed background, HUD with back button,
 * score and lives, floating feedback text, particles, ready / game-over
 * overlays and per-module best score. Subclasses implement resetGame(),
 * updateGame(), drawGame() and onGameTouch().
 */
public abstract class BaseGameView extends View {
    protected static final int STATE_READY = 0;
    protected static final int STATE_PLAYING = 1;
    protected static final int STATE_GAME_OVER = 2;

    protected final SettingsStore settings;
    protected final Runnable onExit;
    protected final String moduleId;
    protected final String title;
    protected final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    protected final Random random = new Random();
    protected final RectF backButton = new RectF();

    protected int state = STATE_READY;
    protected int score = 0;
    protected int lives = 3;
    /** Seconds since the current run started (playing time only). */
    protected float elapsed = 0f;

    private long lastFrameTime = 0L;
    private boolean running = true;
    private float flashTimer = 0f;
    private float shakeTimer = 0f;
    private final List<Floater> floaters = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();

    private static class Floater {
        final String text;
        final int color;
        float x;
        float y;
        float age;

        Floater(String text, int color, float x, float y) {
            this.text = text;
            this.color = color;
            this.x = x;
            this.y = y;
        }
    }

    private static class Particle {
        float x;
        float y;
        float vx;
        float vy;
        float age;
        final float life;
        final int color;
        final float size;

        Particle(float x, float y, float vx, float vy, float life, int color, float size) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.life = life;
            this.color = color;
            this.size = size;
        }
    }

    protected BaseGameView(Activity activity, SettingsStore settings, Runnable onExit,
                           String moduleId, String title) {
        super(activity);
        this.settings = settings;
        this.onExit = onExit;
        this.moduleId = moduleId;
        this.title = title;
        this.lives = settings.difficulty().startingLives;
        setFocusable(true);
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        super.onDetachedFromWindow();
    }

    protected SettingsStore.Difficulty difficulty() {
        return settings.difficulty();
    }

    protected GameTheme theme() {
        return settings.theme();
    }

    protected final void startGame() {
        score = 0;
        lives = difficulty().startingLives;
        elapsed = 0f;
        floaters.clear();
        particles.clear();
        flashTimer = 0f;
        shakeTimer = 0f;
        lastFrameTime = 0L;
        resetGame();
        state = STATE_PLAYING;
    }

    protected final void endGame() {
        state = STATE_GAME_OVER;
        settings.saveBestScore(moduleId, score);
    }

    /** Lose a life with feedback; ends the game when lives run out. */
    protected final void loseLife(String reason, float x, float y) {
        lives--;
        flashTimer = 0.35f;
        shakeTimer = 0.35f;
        addFloater(reason, Color.rgb(255, 82, 82), x, y);
        if (lives <= 0) {
            endGame();
        }
    }

    protected final void addFloater(String text, int color, float x, float y) {
        floaters.add(new Floater(text, color, x, y));
    }

    /** Burst of coloured particles, e.g. an explosion. */
    protected final void explode(float x, float y, int color, int count) {
        float base = getHeight() * 0.22f;
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            float speed = base * (0.35f + random.nextFloat() * 0.9f);
            particles.add(new Particle(x, y,
                    (float) Math.cos(angle) * speed,
                    (float) Math.sin(angle) * speed,
                    0.45f + random.nextFloat() * 0.5f,
                    color, Math.max(3f, getWidth() * 0.008f)
                            * (0.7f + random.nextFloat() * 0.8f)));
        }
    }

    protected abstract void resetGame();

    protected abstract void updateGame(float deltaSeconds);

    protected abstract void drawGame(Canvas canvas, GameTheme theme);

    protected abstract void onGameTouch(MotionEvent event);

    /** One-line hint shown on the ready overlay. */
    protected abstract String readyHint();

    /** Extra HUD elements drawn under the score (level, timers, ...). */
    protected void drawExtraHud(Canvas canvas, GameTheme theme) {
    }

    @Override
    protected final void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        GameTheme theme = theme();

        long now = System.nanoTime();
        float delta = lastFrameTime == 0L
                ? 0f
                : Math.min(0.05f, (now - lastFrameTime) / 1_000_000_000f);
        lastFrameTime = now;

        if (flashTimer > 0f) flashTimer = Math.max(0f, flashTimer - delta);
        if (shakeTimer > 0f) shakeTimer = Math.max(0f, shakeTimer - delta);
        updateFloatersAndParticles(delta);
        if (state == STATE_PLAYING) {
            elapsed += delta;
            updateGame(delta);
        }

        canvas.save();
        if (shakeTimer > 0f) {
            float amount = getWidth() * 0.012f * (shakeTimer / 0.35f);
            canvas.translate((random.nextFloat() - 0.5f) * 2f * amount,
                    (random.nextFloat() - 0.5f) * 2f * amount);
        }
        drawBackground(canvas, theme);
        drawGame(canvas, theme);
        drawParticles(canvas);
        canvas.restore();

        if (flashTimer > 0f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb((int) (110 * flashTimer / 0.35f), 255, 0, 0));
            canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
        }

        drawHud(canvas, theme);
        drawFloaters(canvas);

        if (state == STATE_READY) {
            drawCenterMessage(canvas, theme, title,
                    difficulty().label + "  \u00b7  " + readyHint(),
                    "Tap to start");
        } else if (state == STATE_GAME_OVER) {
            drawCenterMessage(canvas, theme, "Game Over",
                    "Score: " + score + "   Best: " + settings.bestScore(moduleId),
                    "Tap to play again");
        }

        if (running) {
            postInvalidateOnAnimation();
        }
    }

    private void updateFloatersAndParticles(float delta) {
        Iterator<Floater> floaterIt = floaters.iterator();
        while (floaterIt.hasNext()) {
            Floater floater = floaterIt.next();
            floater.age += delta;
            floater.y -= getHeight() * 0.06f * delta;
            if (floater.age > 1.1f) {
                floaterIt.remove();
            }
        }
        Iterator<Particle> particleIt = particles.iterator();
        while (particleIt.hasNext()) {
            Particle p = particleIt.next();
            p.age += delta;
            p.x += p.vx * delta;
            p.y += p.vy * delta;
            p.vy += getHeight() * 0.35f * delta;
            if (p.age > p.life) {
                particleIt.remove();
            }
        }
    }

    protected void drawBackground(Canvas canvas, GameTheme theme) {
        canvas.drawColor(theme.background);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(70, Color.red(theme.text),
                Color.green(theme.text), Color.blue(theme.text)));
        for (int i = 0; i < 45; i++) {
            float x = (i * 173 % 1000) / 1000f * getWidth();
            float y = (i * 311 % 1000) / 1000f * getHeight();
            canvas.drawCircle(x, y, 3f, paint);
        }
    }

    private void drawParticles(Canvas canvas) {
        paint.setStyle(Paint.Style.FILL);
        for (Particle p : particles) {
            int alpha = (int) (255 * Math.max(0f, 1f - p.age / p.life));
            paint.setColor(Color.argb(alpha, Color.red(p.color),
                    Color.green(p.color), Color.blue(p.color)));
            canvas.drawCircle(p.x, p.y, p.size, paint);
        }
    }

    protected void drawHud(Canvas canvas, GameTheme theme) {
        float w = getWidth();
        float h = getHeight();

        float buttonSize = w * 0.11f;
        backButton.set(w * 0.04f, h * 0.025f, w * 0.04f + buttonSize, h * 0.025f + buttonSize);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(120, Color.red(theme.panel),
                Color.green(theme.panel), Color.blue(theme.panel)));
        canvas.drawRoundRect(backButton, buttonSize * 0.3f, buttonSize * 0.3f, paint);
        paint.setColor(theme.text);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(true);
        paint.setTextSize(buttonSize * 0.62f);
        canvas.drawText("\u2190", backButton.centerX(),
                backButton.centerY() + buttonSize * 0.22f, paint);

        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(w * 0.055f);
        paint.setColor(theme.text);
        canvas.drawText("Score: " + score, w * 0.19f, h * 0.062f, paint);

        float heartSize = w * 0.028f;
        for (int i = 0; i < Math.max(0, lives); i++) {
            float cx = w * 0.95f - i * heartSize * 2.5f;
            paint.setColor(Color.rgb(255, 64, 129));
            canvas.drawPath(CatchGame.heartPath(cx, h * 0.045f, heartSize), paint);
        }
        paint.setFakeBoldText(false);

        drawExtraHud(canvas, theme);
    }

    private void drawFloaters(Canvas canvas) {
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(true);
        paint.setTextSize(getWidth() * 0.05f);
        for (Floater floater : floaters) {
            int alpha = (int) (255 * Math.max(0f, 1f - floater.age / 1.1f));
            paint.setColor(Color.argb(alpha, Color.red(floater.color),
                    Color.green(floater.color), Color.blue(floater.color)));
            canvas.drawText(floater.text, floater.x, floater.y, paint);
        }
        paint.setFakeBoldText(false);
    }

    protected void drawCenterMessage(Canvas canvas, GameTheme theme, String heading,
                                     String subtitle, String action) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(170, Color.red(theme.panel),
                Color.green(theme.panel), Color.blue(theme.panel)));
        canvas.drawRect(0, getHeight() * 0.30f, getWidth(), getHeight() * 0.64f, paint);

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(theme.text);
        paint.setFakeBoldText(true);
        paint.setTextSize(getWidth() * 0.085f);
        canvas.drawText(heading, getWidth() / 2f, getHeight() * 0.42f, paint);

        paint.setFakeBoldText(false);
        paint.setColor(theme.muted);
        paint.setTextSize(getWidth() * 0.043f);
        canvas.drawText(subtitle, getWidth() / 2f, getHeight() * 0.50f, paint);

        paint.setColor(theme.accent);
        paint.setFakeBoldText(true);
        paint.setTextSize(getWidth() * 0.055f);
        canvas.drawText(action, getWidth() / 2f, getHeight() * 0.59f, paint);
        paint.setFakeBoldText(false);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN
                && backButton.contains(event.getX(), event.getY())) {
            onExit.run();
            return true;
        }
        if (event.getAction() == MotionEvent.ACTION_DOWN && state != STATE_PLAYING) {
            startGame();
            // Still forward the touch so drag games position themselves.
            onGameTouch(event);
            return true;
        }
        onGameTouch(event);
        return true;
    }

    protected static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    protected void drawStar(Canvas canvas, float cx, float cy, float radius, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawPath(CatchGame.starPath(cx, cy, radius), paint);
    }

    /** Jagged cosmic rock with craters, shared by Rocket Rush. */
    protected void drawRock(Canvas canvas, float cx, float cy, float r, float spin) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(70, 255, 80, 60));
        canvas.drawCircle(cx, cy, r * 1.35f, paint);
        Path rock = new Path();
        int points = 9;
        for (int i = 0; i < points; i++) {
            double angle = Math.toRadians(spin) + i * 2 * Math.PI / points;
            float wobble = 0.78f + ((i * 37) % 10) / 10f * 0.34f;
            float x = cx + (float) Math.cos(angle) * r * wobble;
            float y = cy + (float) Math.sin(angle) * r * wobble;
            if (i == 0) {
                rock.moveTo(x, y);
            } else {
                rock.lineTo(x, y);
            }
        }
        rock.close();
        paint.setColor(Color.rgb(112, 96, 88));
        canvas.drawPath(rock, paint);
        paint.setColor(Color.rgb(84, 70, 64));
        canvas.drawCircle(cx - r * 0.32f, cy - r * 0.18f, r * 0.24f, paint);
        canvas.drawCircle(cx + r * 0.3f, cy + r * 0.28f, r * 0.3f, paint);
        canvas.drawCircle(cx + r * 0.38f, cy - r * 0.42f, r * 0.16f, paint);
    }
}
