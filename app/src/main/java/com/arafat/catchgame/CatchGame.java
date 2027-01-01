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
 * Catch Stars module (v3.0): drag the paddle to catch falling stars and
 * power-ups. Falling items: stars, golden stars, life hearts, big-paddle
 * bonus, slow motion (smoothly eased time scale), magnet (attracts stars
 * and facilities to the paddle), pulsar (explodes every star on screen),
 * shield charge (auto-activates a bubble when a rock/alien gets close),
 * and rare cosmic rocks + aliens that cost a life on paddle contact
 * unless shielded. Rocks/aliens that fall past cost nothing.
 */
public class CatchGame extends View {
    private enum ItemType {
        STAR, GOLDEN, LIFE, BONUS, SLOW, MAGNET, PULSAR, SHIELD, ROCK, ALIEN
    }

    private static class Item {
        final ItemType type;
        float x;
        float baseX;
        float y;
        float vx;
        float age;
        final float radius;
        final float speed;
        final float spin;
        final float phase;

        Item(ItemType type, float x, float y, float radius, float speed,
             float spin, float phase) {
            this.type = type;
            this.x = x;
            this.baseX = x;
            this.y = y;
            this.radius = radius;
            this.speed = speed;
            this.spin = spin;
            this.phase = phase;
        }

        boolean isBeneficial() {
            return type != ItemType.ROCK && type != ItemType.ALIEN;
        }

        boolean isEnemy() {
            return type == ItemType.ROCK || type == ItemType.ALIEN;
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

    /** Expanding ring visual (pulsar blast, shield activation). */
    private static class Ring {
        final float x;
        final float y;
        final int color;
        float age;
        final float life;

        Ring(float x, float y, int color, float life) {
            this.x = x;
            this.y = y;
            this.color = color;
            this.life = life;
        }
    }

    private static final int STATE_READY = 0;
    private static final int STATE_PLAYING = 1;
    private static final int STATE_GAME_OVER = 2;
    private static final int MAX_LIVES = 6;
    private static final int MAX_SHIELD_CHARGES = 2;
    private static final float BONUS_SECONDS = 12f;
    private static final float SLOW_SECONDS = 8f;
    private static final float SLOW_FACTOR = 0.45f;
    private static final float MAGNET_SECONDS = 10f;
    private static final float SHIELD_SECONDS = 5f;

    private final SettingsStore settings;
    private final Runnable onExit;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();
    private final List<Item> items = new ArrayList<>();
    private final List<Floater> floaters = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();
    private final List<Ring> rings = new ArrayList<>();
    private final RectF backButton = new RectF();

    private int state = STATE_READY;
    private int score = 0;
    private int lives = 3;
    private float paddleX = -1f;
    private long lastFrameTime = 0L;
    private float elapsed = 0f;
    private float spawnTimer = 0f;
    private float bonusTimer = 0f;
    private float slowTimer = 0f;
    /** Current eased time scale; lerps toward its target, never jumps. */
    private float timeScale = 1f;
    private float magnetTimer = 0f;
    private int shieldCharges = 0;
    private float shieldTimer = 0f;
    /** Seconds until another rock / alien is allowed to spawn. */
    private float rockCooldown = 0f;
    private float alienCooldown = 0f;
    private float flashTimer = 0f;
    private float shakeTimer = 0f;
    private boolean running = true;

    public CatchGame(Activity activity, SettingsStore settings, Runnable onExit) {
        super(activity);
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
        particles.clear();
        rings.clear();
        elapsed = 0f;
        spawnTimer = 0f;
        bonusTimer = 0f;
        slowTimer = 0f;
        timeScale = 1f;
        magnetTimer = 0f;
        shieldCharges = 0;
        shieldTimer = 0f;
        // First rock/alien only after a calm opening stretch.
        rockCooldown = 14f;
        alienCooldown = 22f;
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

    private float paddleCenterY() {
        return paddleTop() + paddleHeight() / 2f;
    }

    /** Minimum seconds between cosmic rocks, by difficulty. */
    private float rockCooldownSeconds() {
        switch (difficulty()) {
            case EASY:
                return 26f;
            case HARD:
                return 18f;
            default:
                return 22f;
        }
    }

    /** Minimum seconds between aliens, by difficulty. */
    private float alienCooldownSeconds() {
        switch (difficulty()) {
            case EASY:
                return 32f;
            case HARD:
                return 24f;
            default:
                return 28f;
        }
    }

    private float alienChance() {
        switch (difficulty()) {
            case EASY:
                return 0.008f;
            case HARD:
                return 0.016f;
            default:
                return 0.012f;
        }
    }

    private ItemType pickType() {
        float roll = random.nextFloat();
        // Enemies are rare AND cooldown-gated (v3.0 balance fix).
        if (rockCooldown <= 0f) {
            if (roll < difficulty().rockChance) return ItemType.ROCK;
            roll -= difficulty().rockChance;
        }
        if (alienCooldown <= 0f) {
            if (roll < alienChance()) return ItemType.ALIEN;
            roll -= alienChance();
        }
        float life = lives <= 1 ? 0.08f : 0.04f;
        if (roll < life) return ItemType.LIFE;
        roll -= life;
        if (roll < 0.05f) return ItemType.BONUS;
        roll -= 0.05f;
        if (roll < 0.05f) return ItemType.SLOW;
        roll -= 0.05f;
        if (roll < 0.035f) return ItemType.MAGNET;
        roll -= 0.035f;
        if (roll < 0.025f) return ItemType.PULSAR;
        roll -= 0.025f;
        float shield = shieldCharges >= MAX_SHIELD_CHARGES ? 0.008f : 0.032f;
        if (roll < shield) return ItemType.SHIELD;
        roll -= shield;
        if (roll < 0.11f) return ItemType.GOLDEN;
        return ItemType.STAR;
    }

    private void spawnItem() {
        ItemType type = pickType();
        if (type == ItemType.ROCK) {
            rockCooldown = rockCooldownSeconds();
        } else if (type == ItemType.ALIEN) {
            alienCooldown = alienCooldownSeconds();
        }
        float radius = getWidth() * ((type == ItemType.ROCK || type == ItemType.ALIEN)
                ? 0.045f + random.nextFloat() * 0.015f
                : 0.035f + random.nextFloat() * 0.02f);
        float x = radius + random.nextFloat() * Math.max(1f, getWidth() - radius * 2f);
        float baseSpeed = getHeight() * 0.28f * difficulty().speedFactor;
        float speed = baseSpeed * (0.85f + random.nextFloat() * 0.5f)
                + score * getHeight() * 0.004f * difficulty().speedFactor;
        if (type == ItemType.ALIEN) {
            speed *= 0.72f; // aliens drift down slower, weaving side to side
        }
        items.add(new Item(type, x, -radius, radius, speed,
                random.nextFloat() * 360f, random.nextFloat() * 6.28f));
    }

    private void addFloater(String text, int color, float x, float y) {
        floaters.add(new Floater(text, color, x, y));
    }

    private void explode(float x, float y, int color, int count) {
        float base = getHeight() * 0.24f;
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
            case MAGNET:
                magnetTimer = MAGNET_SECONDS;
                addFloater("MAGNET ON!", Color.rgb(255, 110, 110), item.x, item.y);
                rings.add(new Ring(paddleX, paddleCenterY(),
                        Color.rgb(255, 110, 110), 0.7f));
                break;
            case PULSAR:
                firePulsar(item);
                break;
            case SHIELD:
                if (shieldCharges < MAX_SHIELD_CHARGES) {
                    shieldCharges++;
                    addFloater("SHIELD +1", Color.rgb(80, 220, 255), item.x, item.y);
                } else {
                    score += 3;
                    addFloater("+3", Color.rgb(80, 220, 255), item.x, item.y);
                }
                break;
            case ROCK:
            case ALIEN:
                // Only reached unshielded; shielded contact is handled earlier.
                explode(item.x, item.y, Color.rgb(255, 120, 80), 18);
                loseLife("-1 LIFE", item.x, item.y);
                break;
        }
    }

    /** Pulsar pulse: every star on screen explodes and pays its points. */
    private void firePulsar(Item source) {
        GameTheme theme = settings.theme();
        int gained = 0;
        int count = 0;
        Iterator<Item> iterator = items.iterator();
        while (iterator.hasNext()) {
            Item item = iterator.next();
            if (item.type == ItemType.STAR || item.type == ItemType.GOLDEN) {
                gained += item.type == ItemType.GOLDEN ? 5 : 1;
                count++;
                explode(item.x, item.y,
                        item.type == ItemType.GOLDEN ? theme.golden : theme.star, 12);
                iterator.remove();
            }
        }
        score += gained;
        rings.add(new Ring(source.x, source.y, Color.rgb(190, 130, 255), 0.9f));
        rings.add(new Ring(paddleX, paddleCenterY(), Color.rgb(190, 130, 255), 0.9f));
        addFloater(count > 0 ? "PULSAR +" + gained : "PULSAR!",
                Color.rgb(210, 160, 255), source.x, source.y);
    }

    /** Auto-activate the shield when an enemy gets very close to the paddle. */
    private void maybeAutoShield() {
        if (shieldTimer > 0f || shieldCharges <= 0) {
            return;
        }
        float triggerY = paddleTop() - getHeight() * 0.17f;
        float half = paddleWidth() / 2f + getWidth() * 0.10f;
        for (Item item : items) {
            if (item.isEnemy()
                    && item.y + item.radius >= triggerY
                    && item.y - item.radius <= paddleTop() + paddleHeight()
                    && Math.abs(item.x - paddleX) <= half + item.radius) {
                shieldCharges--;
                shieldTimer = SHIELD_SECONDS;
                addFloater("SHIELD ON!", Color.rgb(80, 220, 255),
                        paddleX, paddleTop() - getHeight() * 0.06f);
                rings.add(new Ring(paddleX, paddleCenterY(),
                        Color.rgb(80, 220, 255), 0.7f));
                return;
            }
        }
    }

    private void update(float deltaSeconds) {
        if (bonusTimer > 0f) bonusTimer = Math.max(0f, bonusTimer - deltaSeconds);
        if (slowTimer > 0f) slowTimer = Math.max(0f, slowTimer - deltaSeconds);
        if (magnetTimer > 0f) magnetTimer = Math.max(0f, magnetTimer - deltaSeconds);
        if (shieldTimer > 0f) shieldTimer = Math.max(0f, shieldTimer - deltaSeconds);
        if (flashTimer > 0f) flashTimer = Math.max(0f, flashTimer - deltaSeconds);
        if (shakeTimer > 0f) shakeTimer = Math.max(0f, shakeTimer - deltaSeconds);
        if (rockCooldown > 0f) rockCooldown = Math.max(0f, rockCooldown - deltaSeconds);
        if (alienCooldown > 0f) alienCooldown = Math.max(0f, alienCooldown - deltaSeconds);

        // Smooth slow motion: ease the time scale toward its target both
        // ways (~1.5-2s to settle), so speed never jumps when it ends.
        float targetScale = slowTimer > 0f ? SLOW_FACTOR : 1f;
        float blend = Math.min(1f, deltaSeconds / 0.55f);
        timeScale += (targetScale - timeScale) * blend;
        if (Math.abs(targetScale - timeScale) < 0.005f) {
            timeScale = targetScale;
        }

        Iterator<Floater> floaterIt = floaters.iterator();
        while (floaterIt.hasNext()) {
            Floater floater = floaterIt.next();
            floater.age += deltaSeconds;
            floater.y -= getHeight() * 0.06f * deltaSeconds;
            if (floater.age > 1.1f) {
                floaterIt.remove();
            }
        }
        Iterator<Particle> particleIt = particles.iterator();
        while (particleIt.hasNext()) {
            Particle p = particleIt.next();
            p.age += deltaSeconds;
            p.x += p.vx * deltaSeconds;
            p.y += p.vy * deltaSeconds;
            p.vy += getHeight() * 0.35f * deltaSeconds;
            if (p.age > p.life) {
                particleIt.remove();
            }
        }
        Iterator<Ring> ringIt = rings.iterator();
        while (ringIt.hasNext()) {
            Ring ring = ringIt.next();
            ring.age += deltaSeconds;
            if (ring.age > ring.life) {
                ringIt.remove();
            }
        }

        if (state != STATE_PLAYING) {
            return;
        }
        elapsed += deltaSeconds;

        spawnTimer -= deltaSeconds;
        float spawnInterval = Math.max(0.32f, 0.85f - score * 0.012f)
                * difficulty().spawnFactor
                / Math.max(0.45f, timeScale);
        if (spawnTimer <= 0f) {
            spawnItem();
            spawnTimer = spawnInterval;
        }

        maybeAutoShield();

        float paddleLeft = paddleX - paddleWidth() / 2f;
        float paddleRight = paddleX + paddleWidth() / 2f;
        float top = paddleTop();
        float centerY = paddleCenterY();

        Iterator<Item> iterator = items.iterator();
        while (iterator.hasNext()) {
            Item item = iterator.next();
            item.age += deltaSeconds;

            float fallSpeed = item.speed * timeScale;
            if (magnetTimer > 0f && item.isBeneficial()) {
                // Magnetism: curve stars/facilities toward the paddle.
                float dx = paddleX - item.x;
                float dy = centerY - item.y;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                float range = getWidth() * 0.85f;
                if (dist > 1f && dist < range) {
                    float pull = getWidth() * 2.6f * (1f - dist / range + 0.35f);
                    item.vx += dx / dist * pull * deltaSeconds;
                    fallSpeed += dy / dist * pull * 0.55f * deltaSeconds
                            * getHeight() / Math.max(1f, getWidth());
                    if (dist < getWidth() * 0.30f) {
                        // Close in: home straight onto the paddle.
                        float homing = getHeight() * 1.15f * deltaSeconds;
                        item.x += dx / dist * Math.min(homing, dist);
                        item.y += dy / dist * Math.min(homing, dist);
                        item.baseX = item.x;
                    }
                }
            } else {
                item.vx *= Math.max(0f, 1f - deltaSeconds * 3f);
            }
            item.vx = Math.max(-getWidth() * 0.9f,
                    Math.min(getWidth() * 0.9f, item.vx));
            item.baseX += item.vx * deltaSeconds;
            item.y += fallSpeed * deltaSeconds;
            if (item.type == ItemType.ALIEN) {
                // Sine-wave weave around its falling column.
                item.x = item.baseX
                        + (float) Math.sin(item.age * 2.4f + item.phase)
                        * getWidth() * 0.11f;
            } else {
                item.x = item.baseX;
            }
            item.x = Math.max(item.radius * 0.4f,
                    Math.min(getWidth() - item.radius * 0.4f, item.x));

            // Shield bubble: enemies touching it explode harmlessly.
            if (shieldTimer > 0f && item.isEnemy()) {
                float bubbleRx = paddleWidth() / 2f + getWidth() * 0.07f;
                float bubbleRy = getHeight() * 0.085f;
                float nx = (item.x - paddleX) / bubbleRx;
                float ny = (item.y - centerY) / bubbleRy;
                if (nx * nx + ny * ny <= 1f) {
                    iterator.remove();
                    int points = item.type == ItemType.ALIEN ? 5 : 2;
                    score += points;
                    explode(item.x, item.y, Color.rgb(80, 220, 255), 22);
                    addFloater("SHIELDED +" + points,
                            Color.rgb(80, 220, 255), item.x, item.y);
                    continue;
                }
            }

            boolean caught = item.y + item.radius >= top
                    && item.y - item.radius <= top + paddleHeight()
                    && item.x >= paddleLeft
                    && item.x <= paddleRight;
            // Magnet-assisted collection once an item reaches the paddle.
            if (!caught && magnetTimer > 0f && item.isBeneficial()) {
                float dx = item.x - paddleX;
                float dy = item.y - centerY;
                float reach = paddleWidth() / 2f + item.radius;
                caught = dx * dx + dy * dy <= reach * reach
                        && item.y > top - getHeight() * 0.10f;
            }
            if (caught) {
                iterator.remove();
                boolean wasPulsar = item.type == ItemType.PULSAR;
                catchItem(item);
                // Pulsar removes stars from the list; end this frame's
                // iteration to avoid concurrent modification.
                if (state != STATE_PLAYING || wasPulsar) {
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
                // Enemies and power-ups that fall past cost nothing.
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
        drawMagnetField(canvas);
        drawPaddle(canvas, theme);
        drawShieldBubble(canvas);
        drawParticlesAndRings(canvas);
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
                    difficulty().label + "  \u00b7  Catch stars, dodge rocks & aliens!",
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
        if (timeScale < 0.98f) {
            // Blue tint fades with the eased time scale.
            int alpha = (int) (64 * (1f - timeScale) / (1f - SLOW_FACTOR));
            paint.setColor(Color.argb(Math.max(0, Math.min(64, alpha)), 80, 180, 255));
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
                case MAGNET:
                    drawMagnet(canvas, item.x, item.y, item.radius);
                    break;
                case PULSAR:
                    drawPulsar(canvas, item.x, item.y, item.radius, item.age);
                    break;
                case SHIELD:
                    drawShieldItem(canvas, item.x, item.y, item.radius);
                    break;
                case ROCK:
                    drawRock(canvas, item);
                    break;
                case ALIEN:
                    drawAlien(canvas, item);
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

    /** Magnet: red/white horseshoe magnet. */
    private void drawMagnet(Canvas canvas, float cx, float cy, float radius) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(80, 255, 90, 90));
        canvas.drawCircle(cx, cy, radius * 1.5f, paint);

        float armW = radius * 0.52f;
        float armGap = radius * 0.42f;
        float topY = cy - radius * 0.95f;
        float bottomY = cy + radius * 0.95f;
        // U body: two arms joined by a semicircular top.
        Path body = new Path();
        body.moveTo(cx - armGap - armW, bottomY);
        body.lineTo(cx - armGap - armW, topY + radius * 0.45f);
        body.arcTo(new RectF(cx - armGap - armW, topY,
                        cx + armGap + armW, topY + (armGap + armW) * 2f),
                180f, 180f);
        body.lineTo(cx + armGap + armW, bottomY);
        body.lineTo(cx + armGap, bottomY);
        body.lineTo(cx + armGap, topY + radius * 0.75f);
        body.arcTo(new RectF(cx - armGap, topY + radius * 0.30f,
                        cx + armGap, topY + radius * 0.30f + armGap * 2f),
                0f, -180f);
        body.lineTo(cx - armGap, bottomY);
        body.close();
        paint.setColor(Color.rgb(229, 57, 53));
        canvas.drawPath(body, paint);
        // Silver pole tips.
        paint.setColor(Color.rgb(236, 239, 241));
        canvas.drawRect(cx - armGap - armW, bottomY - radius * 0.38f,
                cx - armGap, bottomY, paint);
        canvas.drawRect(cx + armGap, bottomY - radius * 0.38f,
                cx + armGap + armW, bottomY, paint);
        paint.setColor(Color.rgb(176, 190, 197));
        canvas.drawRect(cx - armGap - armW, bottomY - radius * 0.38f,
                cx - armGap, bottomY - radius * 0.26f, paint);
        canvas.drawRect(cx + armGap, bottomY - radius * 0.38f,
                cx + armGap + armW, bottomY - radius * 0.26f, paint);
    }

    /** Pulsar: bright core with rotating beams and pulse rings. */
    private void drawPulsar(Canvas canvas, float cx, float cy, float radius, float age) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(80, 170, 110, 255));
        canvas.drawCircle(cx, cy, radius * 1.55f, paint);

        float pulse = 0.5f + 0.5f * (float) Math.sin(age * 7f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 2; i++) {
            float ringR = radius * (1.05f + i * 0.38f + pulse * 0.12f);
            paint.setStrokeWidth(radius * 0.13f);
            paint.setColor(Color.argb(190 - i * 70, 190, 130, 255));
            canvas.drawCircle(cx, cy, ringR, paint);
        }
        // Rotating beams.
        paint.setStrokeWidth(radius * 0.20f);
        paint.setColor(Color.argb(220, 210, 160, 255));
        double beamAngle = age * 3.2f;
        for (int i = 0; i < 2; i++) {
            double a = beamAngle + i * Math.PI;
            canvas.drawLine(cx, cy,
                    cx + (float) Math.cos(a) * radius * 1.35f,
                    cy + (float) Math.sin(a) * radius * 1.35f, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(240, 225, 255));
        canvas.drawCircle(cx, cy, radius * (0.52f + pulse * 0.10f), paint);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(cx, cy, radius * 0.28f, paint);
    }

    static Path shieldPath(float cx, float cy, float size) {
        Path path = new Path();
        path.moveTo(cx, cy - size);
        path.lineTo(cx + size * 0.82f, cy - size * 0.68f);
        path.cubicTo(cx + size * 0.82f, cy + size * 0.25f,
                cx + size * 0.48f, cy + size * 0.72f,
                cx, cy + size);
        path.cubicTo(cx - size * 0.48f, cy + size * 0.72f,
                cx - size * 0.82f, cy + size * 0.25f,
                cx - size * 0.82f, cy - size * 0.68f);
        path.close();
        return path;
    }

    /** Shield charge item: cyan shield with a star. */
    private void drawShieldItem(Canvas canvas, float cx, float cy, float radius) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(80, 80, 220, 255));
        canvas.drawCircle(cx, cy, radius * 1.5f, paint);
        paint.setColor(Color.rgb(0, 150, 199));
        canvas.drawPath(shieldPath(cx, cy, radius * 1.05f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(radius * 0.13f);
        paint.setColor(Color.rgb(160, 235, 255));
        canvas.drawPath(shieldPath(cx, cy, radius * 1.05f), paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        canvas.drawPath(starPath(cx, cy - radius * 0.05f, radius * 0.45f), paint);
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

    /** Alien UFO: glass dome, green pilot, saucer with blinking lights. */
    private void drawAlien(Canvas canvas, Item item) {
        float cx = item.x;
        float cy = item.y;
        float r = item.radius;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(70, 120, 255, 140));
        canvas.drawCircle(cx, cy, r * 1.45f, paint);

        // Tractor beam hint underneath.
        paint.setColor(Color.argb(45, 140, 255, 170));
        Path beam = new Path();
        beam.moveTo(cx - r * 0.55f, cy + r * 0.45f);
        beam.lineTo(cx + r * 0.55f, cy + r * 0.45f);
        beam.lineTo(cx + r * 0.95f, cy + r * 1.55f);
        beam.lineTo(cx - r * 0.95f, cy + r * 1.55f);
        beam.close();
        canvas.drawPath(beam, paint);

        // Dome.
        paint.setColor(Color.argb(190, 170, 235, 255));
        Path dome = new Path();
        dome.arcTo(new RectF(cx - r * 0.62f, cy - r * 1.05f,
                cx + r * 0.62f, cy + r * 0.20f), 180f, 180f);
        dome.close();
        canvas.drawPath(dome, paint);
        // Alien head inside the dome.
        paint.setColor(Color.rgb(105, 220, 120));
        canvas.drawCircle(cx, cy - r * 0.42f, r * 0.34f, paint);
        paint.setColor(Color.rgb(20, 40, 24));
        canvas.drawCircle(cx - r * 0.14f, cy - r * 0.46f, r * 0.09f, paint);
        canvas.drawCircle(cx + r * 0.14f, cy - r * 0.46f, r * 0.09f, paint);

        // Saucer body.
        paint.setColor(Color.rgb(120, 144, 170));
        canvas.drawOval(new RectF(cx - r * 1.25f, cy - r * 0.28f,
                cx + r * 1.25f, cy + r * 0.55f), paint);
        paint.setColor(Color.rgb(84, 110, 140));
        canvas.drawOval(new RectF(cx - r * 1.25f, cy + r * 0.08f,
                cx + r * 1.25f, cy + r * 0.55f), paint);
        // Blinking rim lights.
        int[] lightColors = {Color.rgb(255, 82, 82), Color.rgb(255, 213, 79),
                Color.rgb(105, 240, 174), Color.rgb(100, 200, 255),
                Color.rgb(255, 105, 180)};
        for (int i = 0; i < lightColors.length; i++) {
            float lx = cx + (i - 2) * r * 0.48f;
            boolean on = ((int) (item.age * 4f) + i) % 2 == 0;
            paint.setColor(on ? lightColors[i]
                    : Color.argb(110, Color.red(lightColors[i]),
                    Color.green(lightColors[i]), Color.blue(lightColors[i])));
            canvas.drawCircle(lx, cy + r * 0.24f, r * 0.13f, paint);
        }
    }

    /** Pulsing magnetic field rings around the paddle. */
    private void drawMagnetField(Canvas canvas) {
        if (magnetTimer <= 0f || state != STATE_PLAYING) {
            return;
        }
        float cy = paddleCenterY();
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 3; i++) {
            float phase = (elapsed * 0.9f + i / 3f) % 1f;
            float rx = paddleWidth() * (0.55f + phase * 0.85f);
            float ry = getHeight() * (0.035f + phase * 0.075f);
            paint.setStrokeWidth(Math.max(2f, getWidth() * 0.005f));
            paint.setColor(Color.argb((int) (150 * (1f - phase)), 255, 110, 110));
            canvas.drawOval(new RectF(paddleX - rx, cy - ry, paddleX + rx, cy + ry), paint);
        }
        paint.setStyle(Paint.Style.FILL);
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

    /** Translucent bubble while the auto-shield is active. */
    private void drawShieldBubble(Canvas canvas) {
        if (shieldTimer <= 0f) {
            return;
        }
        float rx = paddleWidth() / 2f + getWidth() * 0.07f;
        float ry = getHeight() * 0.085f;
        float cy = paddleCenterY();
        float pulse = 1f + 0.03f * (float) Math.sin(elapsed * 8f);
        RectF bubble = new RectF(paddleX - rx * pulse, cy - ry * pulse,
                paddleX + rx * pulse, cy + ry * pulse);
        int fade = shieldTimer < 1f ? (int) (255 * shieldTimer) : 255;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(36 * fade / 255, 80, 220, 255));
        canvas.drawOval(bubble, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2.5f, getWidth() * 0.006f));
        paint.setColor(Color.argb(200 * fade / 255, 120, 230, 255));
        canvas.drawOval(bubble, paint);
        // Hex-ish sparkle points on the bubble rim.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(220 * fade / 255, 200, 245, 255));
        for (int i = 0; i < 6; i++) {
            double a = elapsed * 1.6f + i * Math.PI / 3;
            canvas.drawCircle(paddleX + (float) Math.cos(a) * rx * pulse,
                    cy + (float) Math.sin(a) * ry * pulse,
                    getWidth() * 0.008f, paint);
        }
    }

    private void drawParticlesAndRings(Canvas canvas) {
        paint.setStyle(Paint.Style.FILL);
        for (Particle p : particles) {
            int alpha = (int) (255 * Math.max(0f, 1f - p.age / p.life));
            paint.setColor(Color.argb(alpha, Color.red(p.color),
                    Color.green(p.color), Color.blue(p.color)));
            canvas.drawCircle(p.x, p.y, p.size, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        for (Ring ring : rings) {
            float progress = ring.age / ring.life;
            float radius = getWidth() * 0.08f + progress * getWidth() * 0.85f;
            paint.setStrokeWidth(Math.max(2f, getWidth() * 0.010f * (1f - progress)));
            paint.setColor(Color.argb((int) (210 * (1f - progress)),
                    Color.red(ring.color), Color.green(ring.color),
                    Color.blue(ring.color)));
            canvas.drawCircle(ring.x, ring.y, radius, paint);
        }
        paint.setStyle(Paint.Style.FILL);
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
        paint.setColor(theme.text);
        canvas.drawText("Score: " + score, w * 0.19f, h * 0.062f, paint);

        // Lives as hearts (top-right).
        float heartSize = w * 0.028f;
        for (int i = 0; i < Math.max(0, lives); i++) {
            float cx = w * 0.95f - i * heartSize * 2.5f;
            paint.setColor(Color.rgb(255, 64, 129));
            canvas.drawPath(heartPath(cx, h * 0.045f, heartSize), paint);
        }
        paint.setFakeBoldText(false);

        // Shield charges held (under the hearts).
        if (shieldCharges > 0 || shieldTimer > 0f) {
            float iconSize = w * 0.030f;
            float cx = w * 0.95f - iconSize;
            float cy = h * 0.095f;
            paint.setColor(shieldTimer > 0f
                    ? Color.rgb(80, 220, 255) : Color.rgb(0, 150, 199));
            canvas.drawPath(shieldPath(cx, cy, iconSize), paint);
            paint.setColor(Color.WHITE);
            canvas.drawPath(starPath(cx, cy, iconSize * 0.42f), paint);
            paint.setColor(theme.text);
            paint.setTextAlign(Paint.Align.RIGHT);
            paint.setFakeBoldText(true);
            paint.setTextSize(w * 0.042f);
            canvas.drawText(shieldTimer > 0f ? "ON" : "x" + shieldCharges,
                    cx - iconSize * 1.5f, cy + iconSize * 0.55f, paint);
            paint.setFakeBoldText(false);
        }

        // Active effect timers.
        float chipY = h * 0.085f;
        if (bonusTimer > 0f) {
            chipY = drawEffectChip(canvas, theme, "BIG PADDLE", bonusTimer,
                    BONUS_SECONDS, Color.rgb(0, 200, 120), chipY);
        }
        if (magnetTimer > 0f) {
            chipY = drawEffectChip(canvas, theme, "MAGNET", magnetTimer,
                    MAGNET_SECONDS, Color.rgb(229, 57, 53), chipY);
        }
        if (shieldTimer > 0f) {
            chipY = drawEffectChip(canvas, theme, "SHIELD", shieldTimer,
                    SHIELD_SECONDS, Color.rgb(0, 150, 199), chipY);
        }
        if (slowTimer > 0f || timeScale < 0.97f) {
            float shown = Math.max(slowTimer, (1f - timeScale) * 3f);
            drawEffectChip(canvas, theme,
                    slowTimer > 0f ? "SLOW MOTION" : "SPEEDING UP",
                    shown, SLOW_SECONDS, Color.rgb(30, 140, 230), chipY);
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
        canvas.drawRect(0, getHeight() * 0.28f, getWidth(), getHeight() * 0.66f, paint);

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(theme.text);
        paint.setFakeBoldText(true);
        paint.setTextSize(getWidth() * 0.085f);
        canvas.drawText(title, getWidth() / 2f, getHeight() * 0.40f, paint);

        paint.setFakeBoldText(false);
        paint.setColor(theme.muted);
        paint.setTextSize(getWidth() * 0.041f);
        canvas.drawText(subtitle, getWidth() / 2f, getHeight() * 0.47f, paint);
        canvas.drawText("\u2764 life  \u25C6 big paddle  \u25F7 slow  \uD83E\uDDF2 magnet",
                getWidth() / 2f, getHeight() * 0.512f, paint);
        canvas.drawText("\u2726 pulsar explodes stars  \uD83D\uDEE1 shield blocks rocks/aliens",
                getWidth() / 2f, getHeight() * 0.552f, paint);

        paint.setColor(theme.accent);
        paint.setFakeBoldText(true);
        paint.setTextSize(getWidth() * 0.055f);
        canvas.drawText(action, getWidth() / 2f, getHeight() * 0.62f, paint);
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
