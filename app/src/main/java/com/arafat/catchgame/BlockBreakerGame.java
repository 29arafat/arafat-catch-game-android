package com.arafat.catchgame;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;

/**
 * Block Breaker module: drag the paddle, bounce the ball, smash the
 * brick grid. Clearing the grid advances a level (faster ball, tougher
 * top rows); dropping the ball costs a life.
 */
public class BlockBreakerGame extends BaseGameView {
    private static final int COLS = 8;
    private static final int ROWS = 6;

    private final int[][] brickHp = new int[ROWS][COLS];
    private int level = 1;
    private float paddleX = -1f;
    private float ballX = 0f;
    private float ballY = 0f;
    private float ballVx = 0f;
    private float ballVy = 0f;
    private boolean ballStuck = true;

    public BlockBreakerGame(Activity activity, SettingsStore settings, Runnable onExit) {
        super(activity, settings, onExit, "blocks", "Block Breaker");
    }

    @Override
    protected String readyHint() {
        return "Drag the paddle, smash every brick!";
    }

    @Override
    protected void resetGame() {
        level = 1;
        paddleX = getWidth() / 2f;
        buildLevel();
        stickBall();
    }

    private void buildLevel() {
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                // Top rows gain hit points on later levels.
                int hp = 1;
                if (level >= 2 && row < 2) hp = 2;
                if (level >= 3 && row == 0) hp = 3;
                brickHp[row][col] = hp;
            }
        }
    }

    private void stickBall() {
        ballStuck = true;
        ballVx = 0f;
        ballVy = 0f;
        ballX = paddleX;
        ballY = paddleTop() - ballRadius() - 2f;
    }

    private void launchBall() {
        if (!ballStuck) {
            return;
        }
        ballStuck = false;
        float speed = ballSpeed();
        double angle = Math.toRadians(-90 + (random.nextFloat() - 0.5f) * 50f);
        ballVx = (float) Math.cos(angle) * speed;
        ballVy = (float) Math.sin(angle) * speed;
    }

    private float ballSpeed() {
        return getHeight() * 0.52f * difficulty().speedFactor
                * (1f + (level - 1) * 0.10f);
    }

    private float ballRadius() {
        return getWidth() * 0.021f;
    }

    private float paddleWidth() {
        return getWidth() * 0.26f;
    }

    private float paddleTop() {
        return getHeight() * 0.90f;
    }

    private float paddleHeight() {
        return Math.max(22f, getHeight() * 0.024f);
    }

    private float brickLeft() {
        return getWidth() * 0.04f;
    }

    private float brickTop() {
        return getHeight() * 0.14f;
    }

    private float brickWidth() {
        return getWidth() * 0.92f / COLS;
    }

    private float brickHeight() {
        return getHeight() * 0.042f;
    }

    private RectF brickRect(int row, int col) {
        float gap = getWidth() * 0.008f;
        float x = brickLeft() + col * brickWidth();
        float y = brickTop() + row * (brickHeight() + gap);
        return new RectF(x + gap / 2f, y, x + brickWidth() - gap / 2f, y + brickHeight());
    }

    @Override
    protected void updateGame(float deltaSeconds) {
        if (ballStuck) {
            ballX = paddleX;
            ballY = paddleTop() - ballRadius() - 2f;
            return;
        }
        // Sub-step so a fast ball cannot tunnel through bricks/paddle.
        float distance = ballSpeed() * deltaSeconds;
        int steps = Math.max(1, (int) Math.ceil(distance / (ballRadius() * 0.8f)));
        float stepDelta = deltaSeconds / steps;
        for (int i = 0; i < steps && state == STATE_PLAYING && !ballStuck; i++) {
            stepBall(stepDelta);
        }
    }

    private void stepBall(float delta) {
        float r = ballRadius();
        ballX += ballVx * delta;
        ballY += ballVy * delta;

        if (ballX < r) {
            ballX = r;
            ballVx = Math.abs(ballVx);
        } else if (ballX > getWidth() - r) {
            ballX = getWidth() - r;
            ballVx = -Math.abs(ballVx);
        }
        if (ballY < r) {
            ballY = r;
            ballVy = Math.abs(ballVy);
        }

        // Paddle bounce: angle depends on where the ball lands.
        float top = paddleTop();
        if (ballVy > 0f
                && ballY + r >= top
                && ballY - r <= top + paddleHeight()
                && ballX >= paddleX - paddleWidth() / 2f - r
                && ballX <= paddleX + paddleWidth() / 2f + r) {
            float offset = clamp((ballX - paddleX) / (paddleWidth() / 2f), -1f, 1f);
            double angle = Math.toRadians(-90 + offset * 62f);
            float speed = ballSpeed();
            ballVx = (float) Math.cos(angle) * speed;
            ballVy = (float) Math.sin(angle) * speed;
            ballY = top - r - 1f;
            return;
        }

        // Brick collision (circle vs rect, bounce on the smaller overlap axis).
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                if (brickHp[row][col] <= 0) {
                    continue;
                }
                RectF rect = brickRect(row, col);
                float closestX = clamp(ballX, rect.left, rect.right);
                float closestY = clamp(ballY, rect.top, rect.bottom);
                float dx = ballX - closestX;
                float dy = ballY - closestY;
                if (dx * dx + dy * dy > r * r) {
                    continue;
                }
                hitBrick(row, col, rect);
                if (Math.abs(dx) > Math.abs(dy)) {
                    ballVx = dx > 0 ? Math.abs(ballVx) : -Math.abs(ballVx);
                } else {
                    ballVy = dy > 0 ? Math.abs(ballVy) : -Math.abs(ballVy);
                }
                return;
            }
        }

        if (ballY - r > getHeight()) {
            loseLife("-1 LIFE", ballX, getHeight() * 0.96f);
            if (state == STATE_PLAYING) {
                stickBall();
            }
        }
    }

    private void hitBrick(int row, int col, RectF rect) {
        brickHp[row][col]--;
        float cx = rect.centerX();
        float cy = rect.centerY();
        if (brickHp[row][col] <= 0) {
            score += 10;
            addFloater("+10", theme().golden, cx, cy);
            explode(cx, cy, brickColor(row), 10);
            if (allBricksCleared()) {
                level++;
                score += 50;
                addFloater("LEVEL " + level + "!", theme().accent,
                        getWidth() / 2f, getHeight() * 0.55f);
                buildLevel();
                stickBall();
            }
        } else {
            score += 2;
            explode(cx, cy, brickColor(row), 5);
        }
    }

    private boolean allBricksCleared() {
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                if (brickHp[row][col] > 0) {
                    return false;
                }
            }
        }
        return true;
    }

    private int brickColor(int row) {
        GameTheme theme = theme();
        int[] colors = {
                Color.rgb(255, 82, 82),
                Color.rgb(255, 138, 76),
                theme.golden,
                Color.rgb(105, 240, 174),
                Color.rgb(100, 200, 255),
                theme.paddle
        };
        return colors[row % colors.length];
    }

    @Override
    protected void drawGame(Canvas canvas, GameTheme theme) {
        if (paddleX < 0f) {
            paddleX = getWidth() / 2f;
            stickBall();
        }

        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                int hp = brickHp[row][col];
                if (hp <= 0) {
                    continue;
                }
                RectF rect = brickRect(row, col);
                int base = brickColor(row);
                // Tougher bricks look deeper; damage lightens them.
                int color = hp >= 3 ? darken(base, 0.62f)
                        : hp == 2 ? darken(base, 0.82f) : base;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(color);
                float radius = brickHeight() * 0.28f;
                canvas.drawRoundRect(rect, radius, radius, paint);
                paint.setColor(Color.argb(110, 255, 255, 255));
                RectF shine = new RectF(rect.left + rect.width() * 0.06f,
                        rect.top + rect.height() * 0.12f,
                        rect.right - rect.width() * 0.06f,
                        rect.top + rect.height() * 0.42f);
                canvas.drawRoundRect(shine, radius, radius, paint);
                if (hp > 1) {
                    paint.setColor(Color.WHITE);
                    paint.setTextAlign(Paint.Align.CENTER);
                    paint.setFakeBoldText(true);
                    paint.setTextSize(brickHeight() * 0.62f);
                    canvas.drawText(String.valueOf(hp), rect.centerX(),
                            rect.centerY() + brickHeight() * 0.22f, paint);
                    paint.setFakeBoldText(false);
                }
            }
        }

        // Paddle.
        float left = paddleX - paddleWidth() / 2f;
        RectF paddle = new RectF(left, paddleTop(),
                left + paddleWidth(), paddleTop() + paddleHeight());
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.paddle);
        canvas.drawRoundRect(paddle, paddleHeight() / 2f, paddleHeight() / 2f, paint);
        paint.setColor(Color.argb(120, 255, 255, 255));
        RectF shine = new RectF(left + paddleWidth() * 0.08f,
                paddleTop() + paddleHeight() * 0.15f,
                left + paddleWidth() * 0.92f,
                paddleTop() + paddleHeight() * 0.45f);
        canvas.drawRoundRect(shine, paddleHeight() / 3f, paddleHeight() / 3f, paint);

        // Ball with glow.
        float r = ballRadius();
        paint.setColor(Color.argb(90, 255, 235, 120));
        canvas.drawCircle(ballX, ballY, r * 1.9f, paint);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(ballX, ballY, r, paint);
        paint.setColor(theme.golden);
        canvas.drawCircle(ballX - r * 0.25f, ballY - r * 0.25f, r * 0.45f, paint);

        if (ballStuck && state == STATE_PLAYING) {
            paint.setColor(theme.muted);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(getWidth() * 0.042f);
            canvas.drawText("Tap to launch", getWidth() / 2f,
                    paddleTop() - getHeight() * 0.055f, paint);
        }
    }

    private int darken(int color, float factor) {
        return Color.rgb(
                (int) (Color.red(color) * factor),
                (int) (Color.green(color) * factor),
                (int) (Color.blue(color) * factor));
    }

    @Override
    protected void drawExtraHud(Canvas canvas, GameTheme theme) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(theme.muted);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(getWidth() * 0.038f);
        canvas.drawText("Level: " + level, getWidth() * 0.19f,
                getHeight() * 0.095f, paint);
    }

    @Override
    protected void onGameTouch(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN
                || event.getAction() == MotionEvent.ACTION_MOVE) {
            float half = paddleWidth() / 2f;
            paddleX = clamp(event.getX(), half, getWidth() - half);
            if (ballStuck) {
                ballX = paddleX;
            }
        }
        if (event.getAction() == MotionEvent.ACTION_UP && state == STATE_PLAYING) {
            launchBall();
        }
    }
}
