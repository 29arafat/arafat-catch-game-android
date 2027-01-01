package com.arafat.catchgame;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Rocket Rush module: drag the rocket around the lower screen, dodge
 * falling asteroids and collect stars. Speed and spawn rate rise over
 * time; a hit costs a life and grants brief invulnerability.
 */
public class RocketGame extends BaseGameView {
    private enum Kind {STAR, GOLDEN, ASTEROID}

    private static class Entity {
        final Kind kind;
        float x;
        float y;
        final float radius;
        final float speed;
        final float drift;
        final float spin;
        float age;

        Entity(Kind kind, float x, float y, float radius, float speed,
               float drift, float spin) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.speed = speed;
            this.drift = drift;
            this.spin = spin;
        }
    }

    private final List<Entity> entities = new ArrayList<>();
    private float rocketX = -1f;
    private float rocketY = -1f;
    private float starTimer = 0f;
    private float asteroidTimer = 0f;
    private float invulnerableTimer = 0f;
    private float survivalTimer = 0f;

    public RocketGame(Activity activity, SettingsStore settings, Runnable onExit) {
        super(activity, settings, onExit, "rocket", "Rocket Rush");
    }

    @Override
    protected String readyHint() {
        return "Drag the rocket, dodge asteroids, grab stars!";
    }

    @Override
    protected void resetGame() {
        entities.clear();
        starTimer = 0.3f;
        asteroidTimer = 0.9f;
        invulnerableTimer = 0f;
        survivalTimer = 0f;
        rocketX = getWidth() / 2f;
        rocketY = getHeight() * 0.80f;
    }

    private float rocketRadius() {
        return getWidth() * 0.055f;
    }

    /** Speed multiplier that grows the longer the run lasts. */
    private float pace() {
        return difficulty().speedFactor * (1f + Math.min(1.1f, elapsed * 0.016f));
    }

    private void spawn(Kind kind) {
        float radius = getWidth() * (kind == Kind.ASTEROID
                ? 0.042f + random.nextFloat() * 0.030f
                : 0.034f + random.nextFloat() * 0.018f);
        float x = radius + random.nextFloat() * Math.max(1f, getWidth() - radius * 2f);
        float speed = getHeight() * (0.30f + random.nextFloat() * 0.16f) * pace();
        float drift = (random.nextFloat() - 0.5f) * getWidth() * 0.10f;
        entities.add(new Entity(kind, x, -radius, radius, speed, drift,
                random.nextFloat() * 360f));
    }

    @Override
    protected void updateGame(float deltaSeconds) {
        if (invulnerableTimer > 0f) {
            invulnerableTimer = Math.max(0f, invulnerableTimer - deltaSeconds);
        }
        survivalTimer += deltaSeconds;
        if (survivalTimer >= 2f) {
            survivalTimer -= 2f;
            score += 1; // survival point
        }

        starTimer -= deltaSeconds;
        if (starTimer <= 0f) {
            spawn(random.nextFloat() < 0.16f ? Kind.GOLDEN : Kind.STAR);
            starTimer = (0.75f + random.nextFloat() * 0.5f)
                    * difficulty().spawnFactor / Math.max(0.8f, pace());
        }
        asteroidTimer -= deltaSeconds;
        if (asteroidTimer <= 0f) {
            spawn(Kind.ASTEROID);
            asteroidTimer = (1.05f + random.nextFloat() * 0.65f)
                    * difficulty().spawnFactor / Math.max(0.8f, pace());
        }

        float rr = rocketRadius();
        Iterator<Entity> iterator = entities.iterator();
        while (iterator.hasNext()) {
            Entity entity = iterator.next();
            entity.age += deltaSeconds;
            entity.y += entity.speed * deltaSeconds;
            entity.x += entity.drift * deltaSeconds;
            if (entity.x < entity.radius || entity.x > getWidth() - entity.radius) {
                entity.x = clamp(entity.x, entity.radius, getWidth() - entity.radius);
            }

            float dx = entity.x - rocketX;
            float dy = entity.y - rocketY;
            float hitDistance = entity.radius + rr * 0.82f;
            if (dx * dx + dy * dy <= hitDistance * hitDistance) {
                iterator.remove();
                if (entity.kind == Kind.ASTEROID) {
                    if (invulnerableTimer <= 0f) {
                        explode(rocketX, rocketY, Color.rgb(255, 140, 80), 26);
                        loseLife("-1 LIFE", rocketX, rocketY - rr * 1.6f);
                        if (state != STATE_PLAYING) {
                            return;
                        }
                        invulnerableTimer = 1.6f;
                        clearNearbyAsteroids();
                        // clearNearbyAsteroids modified the list; end the
                        // frame to avoid concurrent modification.
                        return;
                    }
                } else {
                    int points = entity.kind == Kind.GOLDEN ? 5 : 1;
                    score += points;
                    addFloater("+" + points,
                            entity.kind == Kind.GOLDEN ? theme().golden : theme().star,
                            entity.x, entity.y);
                    explode(entity.x, entity.y,
                            entity.kind == Kind.GOLDEN ? theme().golden : theme().star, 8);
                }
                continue;
            }

            if (entity.y - entity.radius > getHeight()) {
                iterator.remove();
            }
        }
    }

    private void clearNearbyAsteroids() {
        Iterator<Entity> iterator = entities.iterator();
        while (iterator.hasNext()) {
            Entity entity = iterator.next();
            if (entity.kind == Kind.ASTEROID) {
                float dx = entity.x - rocketX;
                float dy = entity.y - rocketY;
                if (dx * dx + dy * dy < getWidth() * getWidth() * 0.09f) {
                    explode(entity.x, entity.y, Color.rgb(255, 140, 80), 12);
                    iterator.remove();
                }
            }
        }
    }

    @Override
    protected void drawGame(Canvas canvas, GameTheme theme) {
        // Scrolling speed lines to sell the rush.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(2f, getWidth() * 0.004f));
        paint.setColor(Color.argb(70, Color.red(theme.text),
                Color.green(theme.text), Color.blue(theme.text)));
        float scroll = (elapsed * getHeight() * 0.55f * pace()) % getHeight();
        for (int i = 0; i < 14; i++) {
            float x = (i * 269 % 1000) / 1000f * getWidth();
            float y = ((i * 397 % 1000) / 1000f * getHeight() + scroll) % getHeight();
            canvas.drawLine(x, y, x, y + getHeight() * 0.045f, paint);
        }
        paint.setStyle(Paint.Style.FILL);

        for (Entity entity : entities) {
            if (entity.kind == Kind.ASTEROID) {
                drawRock(canvas, entity.x, entity.y, entity.radius,
                        entity.spin + entity.age * 40f);
            } else {
                drawStar(canvas, entity.x, entity.y,
                        entity.radius * (entity.kind == Kind.GOLDEN ? 1.15f : 1f),
                        entity.kind == Kind.GOLDEN ? theme.golden : theme.star);
            }
        }

        drawRocket(canvas, theme);
    }

    private void drawRocket(Canvas canvas, GameTheme theme) {
        if (rocketX < 0f) {
            rocketX = getWidth() / 2f;
            rocketY = getHeight() * 0.80f;
        }
        boolean blink = invulnerableTimer > 0f
                && ((int) (invulnerableTimer * 9f) % 2 == 0);
        int alpha = blink ? 110 : 255;
        float r = rocketRadius();
        float cx = rocketX;
        float cy = rocketY;

        // Exhaust flame (animated).
        float flame = r * (1.15f + 0.35f * (float) Math.sin(elapsed * 26f));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(alpha, 255, 138, 76));
        Path outerFlame = new Path();
        outerFlame.moveTo(cx - r * 0.42f, cy + r * 1.05f);
        outerFlame.lineTo(cx, cy + r * 1.05f + flame);
        outerFlame.lineTo(cx + r * 0.42f, cy + r * 1.05f);
        outerFlame.close();
        canvas.drawPath(outerFlame, paint);
        paint.setColor(Color.argb(alpha, 255, 213, 79));
        Path innerFlame = new Path();
        innerFlame.moveTo(cx - r * 0.24f, cy + r * 1.05f);
        innerFlame.lineTo(cx, cy + r * 1.05f + flame * 0.62f);
        innerFlame.lineTo(cx + r * 0.24f, cy + r * 1.05f);
        innerFlame.close();
        canvas.drawPath(innerFlame, paint);

        // Fins.
        paint.setColor(Color.argb(alpha, Color.red(theme.paddle),
                Color.green(theme.paddle), Color.blue(theme.paddle)));
        Path leftFin = new Path();
        leftFin.moveTo(cx - r * 0.55f, cy + r * 0.25f);
        leftFin.lineTo(cx - r * 1.25f, cy + r * 1.25f);
        leftFin.lineTo(cx - r * 0.45f, cy + r * 1.15f);
        leftFin.close();
        canvas.drawPath(leftFin, paint);
        Path rightFin = new Path();
        rightFin.moveTo(cx + r * 0.55f, cy + r * 0.25f);
        rightFin.lineTo(cx + r * 1.25f, cy + r * 1.25f);
        rightFin.lineTo(cx + r * 0.45f, cy + r * 1.15f);
        rightFin.close();
        canvas.drawPath(rightFin, paint);

        // Body.
        paint.setColor(Color.argb(alpha, 236, 239, 241));
        Path body = new Path();
        body.moveTo(cx, cy - r * 1.85f);
        body.cubicTo(cx + r * 0.72f, cy - r * 1.05f,
                cx + r * 0.68f, cy + r * 0.35f,
                cx + r * 0.55f, cy + r * 1.15f);
        body.lineTo(cx - r * 0.55f, cy + r * 1.15f);
        body.cubicTo(cx - r * 0.68f, cy + r * 0.35f,
                cx - r * 0.72f, cy - r * 1.05f,
                cx, cy - r * 1.85f);
        body.close();
        canvas.drawPath(body, paint);
        // Nose stripe + window.
        paint.setColor(Color.argb(alpha, 255, 82, 82));
        Path nose = new Path();
        nose.moveTo(cx, cy - r * 1.85f);
        nose.cubicTo(cx + r * 0.40f, cy - r * 1.35f,
                cx + r * 0.55f, cy - r * 0.95f,
                cx + r * 0.60f, cy - r * 0.72f);
        nose.lineTo(cx - r * 0.60f, cy - r * 0.72f);
        nose.cubicTo(cx - r * 0.55f, cy - r * 0.95f,
                cx - r * 0.40f, cy - r * 1.35f,
                cx, cy - r * 1.85f);
        nose.close();
        canvas.drawPath(nose, paint);
        paint.setColor(Color.argb(alpha, 100, 200, 255));
        canvas.drawCircle(cx, cy - r * 0.18f, r * 0.34f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(r * 0.10f);
        paint.setColor(Color.argb(alpha, 120, 144, 170));
        canvas.drawCircle(cx, cy - r * 0.18f, r * 0.34f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(alpha, 255, 255, 255));
        canvas.drawCircle(cx - r * 0.12f, cy - r * 0.30f, r * 0.11f, paint);

        if (invulnerableTimer > 0f) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(2f, getWidth() * 0.005f));
            paint.setColor(Color.argb(170, 80, 220, 255));
            canvas.drawCircle(cx, cy, r * 2.05f, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    @Override
    protected void drawExtraHud(Canvas canvas, GameTheme theme) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.muted);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(getWidth() * 0.038f);
        canvas.drawText("Time: " + (int) elapsed + "s", getWidth() * 0.19f,
                getHeight() * 0.095f, paint);
    }

    @Override
    protected void onGameTouch(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN
                || event.getAction() == MotionEvent.ACTION_MOVE) {
            float r = rocketRadius();
            rocketX = clamp(event.getX(), r, getWidth() - r);
            rocketY = clamp(event.getY(), getHeight() * 0.30f, getHeight() * 0.92f);
        }
    }
}
