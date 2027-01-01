package com.arafat.catchgame;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.RectF;
import android.view.MotionEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Cosmic Snake module: grid snake that eats stars and grows. Swipe to
 * steer (or tap a side of the board), walls and self-collision cost a
 * life and respawn the snake; speed rises as you eat.
 */
public class SnakeGame extends BaseGameView {
    private static final int COLS = 18;

    private static class Cell {
        int x;
        int y;

        Cell(int x, int y) {
            this.x = x;
            this.y = y;
        }
    }

    private final List<Cell> snake = new ArrayList<>();
    private int dirX = 1;
    private int dirY = 0;
    private int queuedDirX = 1;
    private int queuedDirY = 0;
    private Cell food = new Cell(12, 10);
    private boolean goldenFood = false;
    private float tickTimer = 0f;
    private float respawnTimer = 0f;
    private float downX = 0f;
    private float downY = 0f;

    public SnakeGame(Activity activity, SettingsStore settings, Runnable onExit) {
        super(activity, settings, onExit, "snake", "Cosmic Snake");
    }

    @Override
    protected String readyHint() {
        return "Swipe to steer, eat stars, grow long!";
    }

    private int rows() {
        float cell = cellSize();
        if (cell <= 0f) {
            return 24;
        }
        return Math.max(12, (int) ((getHeight() * 0.86f) / cell));
    }

    private float cellSize() {
        return getWidth() / (float) COLS;
    }

    private float boardTop() {
        return getHeight() * 0.11f;
    }

    @Override
    protected void resetGame() {
        placeSnake();
        placeFood();
        tickTimer = 0f;
        respawnTimer = 0f;
    }

    private void placeSnake() {
        snake.clear();
        int startY = rows() / 2;
        for (int i = 0; i < 4; i++) {
            snake.add(new Cell(COLS / 2 - i, startY));
        }
        dirX = 1;
        dirY = 0;
        queuedDirX = 1;
        queuedDirY = 0;
    }

    private void placeFood() {
        goldenFood = random.nextFloat() < 0.15f;
        for (int attempt = 0; attempt < 200; attempt++) {
            int x = random.nextInt(COLS);
            int y = random.nextInt(rows());
            boolean onSnake = false;
            for (Cell cell : snake) {
                if (cell.x == x && cell.y == y) {
                    onSnake = true;
                    break;
                }
            }
            if (!onSnake) {
                food = new Cell(x, y);
                return;
            }
        }
        food = new Cell(0, 0);
    }

    private float tickInterval() {
        float base = 0.21f / difficulty().speedFactor;
        float faster = base - score * 0.0016f;
        return Math.max(0.085f, faster);
    }

    @Override
    protected void updateGame(float deltaSeconds) {
        if (respawnTimer > 0f) {
            respawnTimer = Math.max(0f, respawnTimer - deltaSeconds);
            return;
        }
        tickTimer += deltaSeconds;
        while (tickTimer >= tickInterval() && state == STATE_PLAYING) {
            tickTimer -= tickInterval();
            step();
            if (respawnTimer > 0f) {
                tickTimer = 0f;
                break;
            }
        }
    }

    private void step() {
        dirX = queuedDirX;
        dirY = queuedDirY;
        Cell head = snake.get(0);
        int nextX = head.x + dirX;
        int nextY = head.y + dirY;

        if (nextX < 0 || nextX >= COLS || nextY < 0 || nextY >= rows()) {
            crash("CRASH!");
            return;
        }
        boolean eats = nextX == food.x && nextY == food.y;
        int bodyToCheck = eats ? snake.size() : snake.size() - 1;
        for (int i = 0; i < bodyToCheck; i++) {
            Cell cell = snake.get(i);
            if (cell.x == nextX && cell.y == nextY) {
                crash("OUCH!");
                return;
            }
        }

        snake.add(0, new Cell(nextX, nextY));
        if (eats) {
            int points = goldenFood ? 5 : 1;
            score += points;
            float cell = cellSize();
            float fx = (food.x + 0.5f) * cell;
            float fy = boardTop() + (food.y + 0.5f) * cell;
            addFloater("+" + points, goldenFood ? theme().golden : theme().star, fx, fy);
            explode(fx, fy, goldenFood ? theme().golden : theme().star, 10);
            if (goldenFood) {
                // Golden stars grow the snake by an extra segment.
                Cell tail = snake.get(snake.size() - 1);
                snake.add(new Cell(tail.x, tail.y));
            }
            placeFood();
        } else {
            snake.remove(snake.size() - 1);
        }
    }

    private void crash(String reason) {
        Cell head = snake.get(0);
        float cell = cellSize();
        float hx = (head.x + 0.5f) * cell;
        float hy = boardTop() + (head.y + 0.5f) * cell;
        explode(hx, hy, Color.rgb(255, 100, 80), 22);
        loseLife(reason, hx, hy);
        if (state == STATE_PLAYING) {
            placeSnake();
            placeFood();
            respawnTimer = 1.0f;
        }
    }

    @Override
    protected void drawGame(Canvas canvas, GameTheme theme) {
        float cell = cellSize();
        float top = boardTop();
        int rows = rows();

        // Board panel + subtle grid.
        paint.setStyle(android.graphics.Paint.Style.FILL);
        paint.setColor(Color.argb(90, Color.red(theme.panel),
                Color.green(theme.panel), Color.blue(theme.panel)));
        canvas.drawRoundRect(new RectF(0, top, getWidth(), top + rows * cell),
                cell * 0.4f, cell * 0.4f, paint);
        paint.setColor(Color.argb(28, Color.red(theme.text),
                Color.green(theme.text), Color.blue(theme.text)));
        for (int x = 1; x < COLS; x++) {
            canvas.drawRect(x * cell - 1f, top, x * cell + 1f, top + rows * cell, paint);
        }
        for (int y = 1; y < rows; y++) {
            canvas.drawRect(0, top + y * cell - 1f, getWidth(), top + y * cell + 1f, paint);
        }

        // Food star (pulsing).
        float pulse = 1f + 0.12f * (float) Math.sin(elapsed * 6f);
        drawStar(canvas, (food.x + 0.5f) * cell, top + (food.y + 0.5f) * cell,
                cell * 0.42f * pulse, goldenFood ? theme.golden : theme.star);

        // Snake, tail first so the head draws on top.
        boolean blink = respawnTimer > 0f && ((int) (respawnTimer * 8f) % 2 == 0);
        for (int i = snake.size() - 1; i >= 0; i--) {
            Cell segment = snake.get(i);
            float cx = (segment.x + 0.5f) * cell;
            float cy = top + (segment.y + 0.5f) * cell;
            float fraction = snake.size() <= 1 ? 0f : (float) i / (snake.size() - 1);
            float radius = cell * (0.46f - fraction * 0.16f);
            int color = blend(theme.paddle, theme.accent, fraction);
            if (blink) {
                color = Color.argb(120, Color.red(color), Color.green(color),
                        Color.blue(color));
            }
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(color);
            canvas.drawCircle(cx, cy, radius, paint);
            if (i == 0) {
                drawHeadDetails(canvas, cx, cy, radius);
            }
        }
    }

    private void drawHeadDetails(Canvas canvas, float cx, float cy, float radius) {
        // Eyes look toward the travel direction; tongue flicks out.
        float eyeOffsetX = dirY != 0 ? radius * 0.38f : 0f;
        float eyeOffsetY = dirX != 0 ? radius * 0.38f : 0f;
        float lookX = dirX * radius * 0.22f;
        float lookY = dirY * radius * 0.22f;
        paint.setStyle(android.graphics.Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(cx - eyeOffsetX + lookX, cy - eyeOffsetY + lookY,
                radius * 0.30f, paint);
        canvas.drawCircle(cx + eyeOffsetX + lookX, cy + eyeOffsetY + lookY,
                radius * 0.30f, paint);
        paint.setColor(Color.rgb(24, 32, 40));
        canvas.drawCircle(cx - eyeOffsetX + lookX * 1.6f, cy - eyeOffsetY + lookY * 1.6f,
                radius * 0.15f, paint);
        canvas.drawCircle(cx + eyeOffsetX + lookX * 1.6f, cy + eyeOffsetY + lookY * 1.6f,
                radius * 0.15f, paint);
        if ((int) (elapsed * 2f) % 2 == 0) {
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(2f, radius * 0.12f));
            paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            paint.setColor(Color.rgb(255, 82, 82));
            float tongueX = cx + dirX * radius * 1.45f;
            float tongueY = cy + dirY * radius * 1.45f;
            canvas.drawLine(cx + dirX * radius * 0.8f, cy + dirY * radius * 0.8f,
                    tongueX, tongueY, paint);
            paint.setStyle(android.graphics.Paint.Style.FILL);
        }
    }

    private int blend(int from, int to, float fraction) {
        return Color.rgb(
                (int) (Color.red(from) + (Color.red(to) - Color.red(from)) * fraction),
                (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * fraction),
                (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * fraction));
    }

    @Override
    protected void drawExtraHud(Canvas canvas, GameTheme theme) {
        paint.setStyle(android.graphics.Paint.Style.FILL);
        paint.setColor(theme.muted);
        paint.setTextAlign(android.graphics.Paint.Align.LEFT);
        paint.setTextSize(getWidth() * 0.038f);
        canvas.drawText("Length: " + snake.size(), getWidth() * 0.19f,
                getHeight() * 0.095f, paint);
    }

    private void queueDirection(int x, int y) {
        // Never reverse straight into the neck.
        if (snake.size() > 1 && x == -dirX && y == -dirY) {
            return;
        }
        queuedDirX = x;
        queuedDirY = y;
    }

    @Override
    protected void onGameTouch(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                break;
            case MotionEvent.ACTION_MOVE: {
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                float threshold = getWidth() * 0.055f;
                if (Math.abs(dx) > threshold || Math.abs(dy) > threshold) {
                    if (Math.abs(dx) > Math.abs(dy)) {
                        queueDirection(dx > 0 ? 1 : -1, 0);
                    } else {
                        queueDirection(0, dy > 0 ? 1 : -1);
                    }
                    downX = event.getX();
                    downY = event.getY();
                }
                break;
            }
            case MotionEvent.ACTION_UP: {
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if (Math.abs(dx) < getWidth() * 0.03f
                        && Math.abs(dy) < getWidth() * 0.03f
                        && state == STATE_PLAYING && !snake.isEmpty()) {
                    // Tap a side of the board relative to the head.
                    float cell = cellSize();
                    float headX = (snake.get(0).x + 0.5f) * cell;
                    float headY = boardTop() + (snake.get(0).y + 0.5f) * cell;
                    float tapDx = event.getX() - headX;
                    float tapDy = event.getY() - headY;
                    if (Math.abs(tapDx) > Math.abs(tapDy)) {
                        queueDirection(tapDx > 0 ? 1 : -1, 0);
                    } else {
                        queueDirection(0, tapDy > 0 ? 1 : -1);
                    }
                }
                break;
            }
            default:
                break;
        }
    }
}
