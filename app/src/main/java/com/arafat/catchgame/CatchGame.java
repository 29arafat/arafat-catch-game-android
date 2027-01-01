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
 * Catch Stars module: drag the paddle to catch falling stars and power-ups.
 * Lives, paddle-size bonus and slow motion fall occasionally; cosmic rocks
 * cost a life if they hit the paddle but are harmless if they fall past.
 */
public class CatchGame extends View {
    private enum ItemType {STAR, GOLDEN, LIFE, BONUS, SLOW, ROCK}

    private static class Item {
        final ItemType type;
        float x;
        float y;
        final float radius;
        final float speed;
        final float spin;

        Item(ItemType type, float x, float y, float radius, float speed, float spin) {
            this.type = type;
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.speed = speed;
            this.spin = spin;
        }
    }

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

    private static final int STATE_READY = 0;
    private static final int STATE_PLAYING = 1;
    private static final int STATE_GAME_OVER = 2;
    private static final int MAX_LIVES = 6;
    private static final float BONUS_SECONDS = 12f;
    private static final float SLOW_SECONDS = 8f;
    private static final float SLOW_FACTOR = 0.45f;

    private final Activity activity;
    private final SettingsStore settings;
    private final Runnable onExit;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private final List<Item> items = new ArrayList<>();
    private final List<Floater> floaters = new ArrayList<>();
    private final RectF backButton = new RectF();

    private int state = STATE_READY;
    private int score = 0;
    private int lives = 3;
    private float paddleX = -1f;
    private long lastFrameTime = 0L;
    private float spawnTimer = 0f;
    private float bonusTimer = 0f;
    private float slowTimer = 0f;
    private float flashTimer = 0f;
    private float shakeTimer = 0f;
    private boolean running = true;

    public CatchGame(Activity activity, SettingsStore settings, Runnable onExit) {
        super(activity);
        this.activity = activity;
        this.settings = settings;
        this.onExit = onExit;
        setFocusable(true);
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        super.onDetachedFromWindow();
    }

    private SettingsStore.Difficulty difficulty() {
        return settings.difficulty();
    }

    private void startGame() {
        score = 0;
        lives = difficulty().startingLives;
        items.clear();
        floaters.clear();
        spawnTimer = 0f;
        bonusTimer = 0f;
        slowTimer = 0f;
        flashTimer = 0f;
        shakeTimer = 0f;
        lastFrameTime = 0L;
        state = STATE_PLAYING;
    }

    private void endGame() {
        state = STATE_GAME_OVER;
        settings.saveBestScore(score);
    }

    private float paddleWidth() {
        float width = getWidth() * 0.30f;
        if (bonusTimer > 0f) {
            width *= 1.6f;
        }
        return Math.min(width, getWidth() * 0.58f);
    }

    /** Paddle sits a bit higher than in v1 (was 88% of height). */
    private float paddleTop() {
        return getHeight() * 0.82f;
    }

    private float paddleHeight() {
        return Math.max(24f, getHeight() * 0.025f);
    }

    private ItemType pickType() {
        float roll = random.nextFloat();
        float rock = difficulty().rockChance;
        float life = lives <= 1 ? 0.08f : 0.04f;
        float bonus = 0.05f;
        float slow = 0.05f;
        float golden = 0.12f;
        if (roll < rock) return ItemType.ROCK;
        roll -= rock;
        if (roll < life) return ItemType.LIFE;
        roll -= life;
        if (roll < bonus) return ItemType.BONUS;
        roll -= bonus;
        if (roll < slow) return ItemType.SLOW;
        roll -= slow;
        if (roll < golden) return ItemType.GOLDEN;
        return ItemType.STAR;
    }

    private void spawnItem() {
        ItemType type = pickType();
        float radius = getWidth() * (type == ItemType.ROCK
                ? 0.045f + random.nextFloat() * 0.015f
                : 0.035f + random.nextFloat() * 0.02f);
        float x = radius + random.nextFloat() * Math.max(1f, getWidth() - radius * 2f);
        float baseSpeed = getHeight() * 0.28f * difficulty().speedFactor;
        float speed = baseSpeed * (0.85f + random.nextFloat() * 0.5f)
                + score * getHeight() * 0.004f * difficulty().speedFactor;
        items.add(new Item(type, x, -radius, radius, speed,
                random.nextFloat() * 360f));
    }

    private void addFloater(String text, int color, float x, float y) {
        floaters.add(new Floater(text, color, x, y));
    }

    private void loseLife(String reason, float x, float y) {
        lives--;
        flashTimer = 0.35f;
        shakeTimer = 0.35f;
        addFloater(reason, Color.rgb(255, 82, 82), x, y);
        if (lives <= 0) {
            endGame();
        }
    }

    private void catchItem(Item item) {
        GameTheme theme = settings.theme();
        switch (item.type) {
            case STAR:
                score += 1;
                addFloater("+1", theme.star, item.x, item.y);
                break;
            case GOLDEN:
                score += 5;
                addFloater("+5", theme.golden, item.x, item.y);
                break;
            case LIFE:
                if (lives < MAX_LIVES) {
                    lives++;
                    addFloater("+1 LIFE", Color.rgb(255, 105, 160), item.x, item.y);
                } else {
                    score += 3;
                    addFloater("+3", Color.rgb(255, 105, 160), item.x, item.y);
                }
                break;
            case BONUS:
                bonusTimer = BONUS_SECONDS;
                addFloater("BIG PADDLE!", Color.rgb(105, 240, 174), item.x, item.y);
                break;
            case SLOW:
                slowTimer = SLOW_SECONDS;
                addFloater("SLOW MOTION!", Color.rgb(100, 200, 255), item.x, item.y);
                break;
            case ROCK:
                loseLife("-1 LIFE", item.x, item.y);
                break;
        }
    }

    private void update(float deltaSeconds) {
        if (bonusTimer > 0f) bonusTimer = Math.max(0f, bonusTimer - deltaSeconds);
        if (slowTimer > 0f) slowTimer = Math.max(0f, slowTimer - deltaSeconds);
        if (flashTimer > 0f) flashTimer = Math.max(0f, flashTimer - deltaSeconds);
        if (shakeTimer > 0f) shakeTimer = Math.max(0f, shakeTimer - deltaSeconds);

        Iterator<Floater> floaterIt = floaters.iterator();
        while (floaterIt.hasNext()) {
            Floater floater = floaterIt.next();
            floater.age += deltaSeconds;
            floater.y -= getHeight() * 0.06f * deltaSeconds;
            if (floater.age > 1.1f) {
                floaterIt.remove();
            }
        }

        if (state != STATE_PLAYING) {
            return;
        }

        spawnTimer -= deltaSeconds;
        float spawnInterval = Math.max(0.32f, 0.85f - score * 0.012f)
                * difficulty().spawnFactor
                * (slowTimer > 0f ? 1.5f : 1f);
        if (spawnTimer <= 0f) {
            spawnItem();
            spawnTimer = spawnInterval;
        }

        float fallFactor = slowTimer > 0f ? SLOW_FACTOR : 1f;
        float paddleLeft = paddleX - paddleWidth() / 2f;
        float paddleRight = paddleX + paddleWidth() / 2f;
        float top = paddleTop();

        Iterator<Item> iterator = items.iterator();
        while (iterator.hasNext()) {
            Item item = iterator.next();
            item.y += item.speed * fallFactor * deltaSeconds;

            boolean caught = item.y + item.radius >= top
                    && item.y - item.radius <= top + paddleHeight()
                    && item.x >= paddleLeft
                    && item.x <= paddleRight;
            if (caught) {
                iterator.remove();
                catchItem(item);
                if (state != STATE_PLAYING) {
                    break;
                }
                continue;
            }

            if (item.y - item.radius > getHeight()) {
                iterator.remove();
                if (item.type == ItemType.STAR || item.type == ItemType.GOLDEN) {
                    loseLife("MISS", item.x, getHeight() * 0.94f);
                    if (state != STATE_PLAYING) {
                        break;
                    }
                }
                // Rocks and power-ups that fall past cost nothing.
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        GameTheme theme = settings.theme();

        if (paddleX < 0f) {
            paddleX = getWidth() / 2f;
        }

        long now = System.nanoTime();
        float delta = lastFrameTime == 0L
                ? 0f
                : Math.min(0.05f, (now - lastFrameTime) / 1_000_000_000f);
        lastFrameTime = now;
        update(delta);

        canvas.save();
        if (shakeTimer > 0f) {
            float amount = getWidth() * 0.012f * (shakeTimer / 0.35f);
            canvas.translate((random.nextFloat() - 0.5f) * 2f * amount,
                    (random.nextFloat() - 0.5f) * 2f * amount);
        }
        drawBackground(canvas, theme);
        drawItems(canvas, theme);
        drawPaddle(canvas, theme);
        canvas.restore();

        if (flashTimer > 0f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb((int) (110 * flashTimer / 0.35f), 255, 0, 0));
            canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
        }

        drawHud(canvas, theme);
        drawFloaters(canvas);

        if (state == STATE_READY) {
            drawCenterMessage(canvas, theme, "Catch Stars",
                    difficulty().label + "  \u00b7  Catch stars, dodge rocks!",
                    "Tap to start");
        } else if (state == STATE_GAME_OVER) {
            drawCenterMessage(canvas, theme, "Game Over",
                    "Score: " + score + "   Best: " + settings.bestScore(),
                    "Tap to play again");
        }

        if (running) {
            postInvalidateOnAnimation();
        }
    }

    private void drawBackground(Canvas canvas, GameTheme theme) {
        canvas.drawColor(theme.background);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(70, Color.red(theme.text),
                Color.green(theme.text), Color.blue(theme.text)));
        for (int i = 0; i < 45; i++) {
            float x = (i * 173 % 1000) / 1000f * getWidth();
            float y = (i * 311 % 1000) / 1000f * getHeight();
            canvas.drawCircle(x, y, 3f, paint);
        }
        if (slowTimer > 0f) {
            paint.setColor(Color.argb(36, 80, 180, 255));
            canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
        }
    }

    private void drawItems(Canvas canvas, GameTheme theme) {
        for (Item item : items) {
            switch (item.type) {
                case STAR:
                    drawStar(canvas, item.x, item.y, item.radius, theme.star);
                    break;
                case GOLDEN:
                    drawStar(canvas, item.x, item.y, item.radius * 1.15f, theme.golden);
                    break;
                case LIFE:
                    drawHeart(canvas, item.x, item.y, item.radius,
                            Color.rgb(255, 64, 129));
                    break;
                case BONUS:
                    drawBonus(canvas, item.x, item.y, item.radius);
                    break;
                case SLOW:
                    drawClock(canvas, item.x, item.y, item.radius);
                    break;
                case ROCK:
                    drawRock(canvas, item);
                    break;
            }
        }
    }

    private void drawStar(Canvas canvas, float cx, float cy, float radius, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawPath(starPath(cx, cy, radius), paint);
    }

    static Path starPath(float cx, float cy, float radius) {
        Path path = new Path();
        float inner = radius * 0.45f;
        for (int i = 0; i < 10; i++) {
            double angle = -Math.PI / 2 + i * Math.PI / 5;
            float r = (i % 2 == 0) ? radius : inner;
            float x = cx + (float) (Math.cos(angle) * r);
            float y = cy + (float) (Math.sin(angle) * r);
            if (i == 0) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }
        path.close();
        return path;
    }

    static Path heartPath(float cx, float cy, float size) {
        Path path = new Path();
        path.moveTo(cx, cy + size * 0.85f);
        path.cubicTo(cx - size * 1.5f, cy - size * 0.1f,
                cx - size * 0.8f, cy - size * 1.15f,
                cx, cy - size * 0.45f);
        path.cubicTo(cx + size * 0.8f, cy - size * 1.15f,
                cx + size * 1.5f, cy - size * 0.1f,
                cx, cy + size * 0.85f);
        path.close();
        return path;
    }

    private void drawHeart(Canvas canvas, float cx, float cy, float radius, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(80, 255, 64, 129));
        canvas.drawCircle(cx, cy, radius * 1.45f, paint);
        paint.setColor(color);
        canvas.drawPath(heartPath(cx, cy, radius * 0.95f), paint);
        paint.setColor(Color.argb(200, 255, 255, 255));
        canvas.drawCircle(cx - radius * 0.38f, cy - radius * 0.42f, radius * 0.18f, paint);
    }

    /** Bonus: a green gem with left/right expand arrows. */
    private void drawBonus(Canvas canvas, float cx, float cy, float radius) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(80, 105, 240, 174));
        canvas.drawCircle(cx, cy, radius * 1.45f, paint);
        paint.setColor(Color.rgb(0, 200, 120));
        Path gem = new Path();
        gem.moveTo(cx, cy - radius);
        gem.lineTo(cx + radius * 0.8f, cy - radius * 0.25f);
        gem.lineTo(cx, cy + radius);
        gem.lineTo(cx - radius * 0.8f, cy - radius * 0.25f);
        gem.close();
        canvas.drawPath(gem, paint);
        paint.setColor(Color.argb(190, 255, 255, 255));
        Path facet = new Path();
        facet.moveTo(cx, cy - radius);
        facet.lineTo(cx + radius * 0.8f, cy - radius * 0.25f);
        facet.lineTo(cx - radius * 0.8f, cy - radius * 0.25f);
        facet.close();
        canvas.drawPath(facet, paint);
        // Expand arrows either side.
        paint.setColor(Color.rgb(105, 240, 174));
        drawArrow(canvas, cx - radius * 1.55f, cy, radius * 0.5f, -1);
        drawArrow(canvas, cx + radius * 1.55f, cy, radius * 0.5f, 1);
    }

    private void drawArrow(Canvas canvas, float cx, float cy, float size, int direction) {
        Path arrow = new Path();
        arrow.moveTo(cx + direction * size, cy);
        arrow.lineTo(cx - direction * size * 0.4f, cy - size * 0.7f);
        arrow.lineTo(cx - direction * size * 0.4f, cy + size * 0.7f);
        arrow.close();
        canvas.drawPath(arrow, paint);
    }

    /** Slow motion: a blue clock face. */
    private void drawClock(Canvas canvas, float cx, float cy, float radius) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(80, 100, 200, 255));
        canvas.drawCircle(cx, cy, radius * 1.45f, paint);
        paint.setColor(Color.rgb(230, 245, 255));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(radius * 0.16f);
        paint.setColor(Color.rgb(30, 120, 220));
        canvas.drawCircle(cx, cy, radius * 0.92f, paint);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(cx, cy, cx, cy - radius * 0.62f, paint);
        canvas.drawLine(cx, cy, cx + radius * 0.45f, cy + radius * 0.2f, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, cy, radius * 0.12f, paint);
    }

    /** Cosmic rock: grey-brown jagged rock with craters. */
    private void drawRock(Canvas canvas, Item item) {
        float cx = item.x;
        float cy = item.y;
        float r = item.radius;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(70, 255, 80, 60));
        canvas.drawCircle(cx, cy, r * 1.35f, paint);

        Path rock = new Path();
        int points = 9;
        for (int i = 0; i < points; i++) {
            double angle = Math.toRadians(item.spin) + i * 2 * Math.PI / points;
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
        paint.setColor(Color.rgb(150, 132, 120));
        canvas.drawCircle(cx - r * 0.38f, cy - r * 0.26f, r * 0.1f, paint);
    }

    private void drawPaddle(Canvas canvas, GameTheme theme) {
        float left = paddleX - paddleWidth() / 2f;
        float top = paddleTop();
        if (bonusTimer > 0f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(70, 105, 240, 174));
            RectF glow = new RectF(left - 8f, top - 8f,
                    left + paddleWidth() + 8f, top + paddleHeight() + 8f);
            canvas.drawRoundRect(glow, paddleHeight(), paddleHeight(), paint);
        }
        RectF rect = new RectF(left, top, left + paddleWidth(), top + paddleHeight());
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.paddle);
        canvas.drawRoundRect(rect, paddleHeight() / 2f, paddleHeight() / 2f, paint);
        paint.setColor(Color.argb(120, 255, 255, 255));
        RectF shine = new RectF(left + paddleWidth() * 0.08f, top + paddleHeight() * 0.15f,
                left + paddleWidth() * 0.92f, top + paddleHeight() * 0.45f);
        canvas.drawRoundRect(shine, paddleHeight() / 3f, paddleHeight() / 3f, paint);
    }

    private void drawHud(Canvas canvas, GameTheme theme) {
        float w = getWidth();
        float h = getHeight();

        // Back button (top-left).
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
        canvas.drawText("Score: " + score, w * 0.19f, h * 0.062f, paint);

        // Lives as hearts (top-right).
        float heartSize = w * 0.028f;
        for (int i = 0; i < Math.max(0, lives); i++) {
            float cx = w * 0.95f - i * heartSize * 2.5f;
            paint.setColor(Color.rgb(255, 64, 129));
            canvas.drawPath(heartPath(cx, h * 0.045f, heartSize), paint);
        }
        paint.setFakeBoldText(false);

        // Active effect timers.
        float chipY = h * 0.085f;
        if (bonusTimer > 0f) {
            chipY = drawEffectChip(canvas, theme, "BIG PADDLE", bonusTimer,
                    BONUS_SECONDS, Color.rgb(0, 200, 120), chipY);
        }
        if (slowTimer > 0f) {
            drawEffectChip(canvas, theme, "SLOW MOTION", slowTimer,
                    SLOW_SECONDS, Color.rgb(30, 140, 230), chipY);
        }
    }

    private float drawEffectChip(Canvas canvas, GameTheme theme, String label,
                                 float remaining, float total, int color, float y) {
        float w = getWidth();
        float chipW = w * 0.52f;
        float chipH = getHeight() * 0.032f;
        float x = (w - chipW) / 2f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(150, Color.red(theme.panel),
                Color.green(theme.panel), Color.blue(theme.panel)));
        RectF bg = new RectF(x, y, x + chipW, y + chipH);
        canvas.drawRoundRect(bg, chipH / 2f, chipH / 2f, paint);
        paint.setColor(color);
        RectF bar = new RectF(x, y, x + chipW * Math.max(0f, remaining / total), y + chipH);
        canvas.drawRoundRect(bar, chipH / 2f, chipH / 2f, paint);
        paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(true);
        paint.setTextSize(chipH * 0.62f);
        canvas.drawText(label + "  " + (int) Math.ceil(remaining) + "s",
                w / 2f, y + chipH * 0.72f, paint);
        paint.setFakeBoldText(false);
        return y + chipH + getHeight() * 0.012f;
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

    private void drawCenterMessage(Canvas canvas, GameTheme theme, String title,
                                   String subtitle, String action) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(170, Color.red(theme.panel),
                Color.green(theme.panel), Color.blue(theme.panel)));
        canvas.drawRect(0, getHeight() * 0.30f, getWidth(), getHeight() * 0.64f, paint);

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(theme.text);
        paint.setFakeBoldText(true);
        paint.setTextSize(getWidth() * 0.085f);
        canvas.drawText(title, getWidth() / 2f, getHeight() * 0.42f, paint);

        paint.setFakeBoldText(false);
        paint.setColor(theme.muted);
        paint.setTextSize(getWidth() * 0.043f);
        canvas.drawText(subtitle, getWidth() / 2f, getHeight() * 0.49f, paint);
        canvas.drawText("\u2764 life   \u25C6 big paddle   \u25F7 slow   \u2604 rock = -1 life",
                getWidth() / 2f, getHeight() * 0.535f, paint);

        paint.setColor(theme.accent);
        paint.setFakeBoldText(true);
        paint.setTextSize(getWidth() * 0.055f);
        canvas.drawText(action, getWidth() / 2f, getHeight() * 0.60f, paint);
        paint.setFakeBoldText(false);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        if (event.getAction() == MotionEvent.ACTION_DOWN && backButton.contains(x, y)) {
            onExit.run();
            return true;
        }
        float half = paddleWidth() / 2f;
        paddleX = Math.max(half, Math.min(getWidth() - half, x));
        if (event.getAction() == MotionEvent.ACTION_DOWN && state != STATE_PLAYING) {
            startGame();
        }
        return true;
    }
}
