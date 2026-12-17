package com.arafat.catchgame;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(new GameView(this));
    }

    private static class Star {
        float x;
        float y;
        float radius;
        float speed;
        boolean golden;

        Star(float x, float y, float radius, float speed, boolean golden) {
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.speed = speed;
            this.golden = golden;
        }
    }

    private static class GameView extends View {
        private static final int STATE_READY = 0;
        private static final int STATE_PLAYING = 1;
        private static final int STATE_GAME_OVER = 2;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Random random = new Random();
        private final List<Star> stars = new ArrayList<>();
        private final SharedPreferences prefs;

        private int state = STATE_READY;
        private int score = 0;
        private int lives = 3;
        private int bestScore;
        private float paddleX = -1f;
        private long lastFrameTime = 0L;
        private float spawnTimer = 0f;

        GameView(Context context) {
            super(context);
            prefs = context.getSharedPreferences("catch_game", Context.MODE_PRIVATE);
            bestScore = prefs.getInt("best_score", 0);
            setFocusable(true);
        }

        private void startGame() {
            score = 0;
            lives = 3;
            stars.clear();
            spawnTimer = 0f;
            lastFrameTime = 0L;
            state = STATE_PLAYING;
        }

        private void endGame() {
            state = STATE_GAME_OVER;
            if (score > bestScore) {
                bestScore = score;
                prefs.edit().putInt("best_score", bestScore).apply();
            }
        }

        private float paddleWidth() {
            return getWidth() * 0.30f;
        }

        private float paddleTop() {
            return getHeight() * 0.88f;
        }

        private float paddleHeight() {
            return Math.max(24f, getHeight() * 0.025f);
        }

        private void spawnStar() {
            float radius = getWidth() * (0.035f + random.nextFloat() * 0.02f);
            float x = radius + random.nextFloat() * Math.max(1f, getWidth() - radius * 2f);
            float baseSpeed = getHeight() * 0.28f;
            float speed = baseSpeed * (0.85f + random.nextFloat() * 0.5f)
                    + score * getHeight() * 0.004f;
            boolean golden = random.nextInt(6) == 0;
            stars.add(new Star(x, -radius, radius, speed, golden));
        }

        private void update(float deltaSeconds) {
            if (state != STATE_PLAYING) {
                return;
            }

            spawnTimer -= deltaSeconds;
            float spawnInterval = Math.max(0.35f, 0.85f - score * 0.012f);
            if (spawnTimer <= 0f) {
                spawnStar();
                spawnTimer = spawnInterval;
            }

            float paddleLeft = paddleX - paddleWidth() / 2f;
            float paddleRight = paddleX + paddleWidth() / 2f;
            float top = paddleTop();

            Iterator<Star> iterator = stars.iterator();
            while (iterator.hasNext()) {
                Star star = iterator.next();
                star.y += star.speed * deltaSeconds;

                boolean caught = star.y + star.radius >= top
                        && star.y - star.radius <= top + paddleHeight()
                        && star.x >= paddleLeft
                        && star.x <= paddleRight;
                if (caught) {
                    score += star.golden ? 5 : 1;
                    iterator.remove();
                    continue;
                }

                if (star.y - star.radius > getHeight()) {
                    iterator.remove();
                    lives--;
                    if (lives <= 0) {
                        endGame();
                        break;
                    }
                }
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            if (paddleX < 0f) {
                paddleX = getWidth() / 2f;
            }

            long now = System.nanoTime();
            float delta = lastFrameTime == 0L
                    ? 0f
                    : Math.min(0.05f, (now - lastFrameTime) / 1_000_000_000f);
            lastFrameTime = now;
            update(delta);

            drawBackground(canvas);
            drawStars(canvas);
            drawPaddle(canvas);
            drawHud(canvas);

            if (state == STATE_READY) {
                drawCenterMessage(canvas, "Arafat Catch Game",
                        "Drag to move. Catch the falling stars!",
                        "Tap to start");
            } else if (state == STATE_GAME_OVER) {
                drawCenterMessage(canvas, "Game Over",
                        "Score: " + score + "   Best: " + bestScore,
                        "Tap to play again");
            }

            // Keep the game loop running.
            postInvalidateOnAnimation();
        }

        private void drawBackground(Canvas canvas) {
            canvas.drawColor(Color.rgb(16, 24, 64));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(70, 255, 255, 255));
            // Fixed decorative dots, so the background does not flicker.
            for (int i = 0; i < 45; i++) {
                float x = (i * 173 % 1000) / 1000f * getWidth();
                float y = (i * 311 % 1000) / 1000f * getHeight();
                canvas.drawCircle(x, y, 3f, paint);
            }
        }

        private void drawStars(Canvas canvas) {
            for (Star star : stars) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(star.golden
                        ? Color.rgb(255, 193, 7)
                        : Color.rgb(255, 235, 59));
                canvas.drawPath(starPath(star.x, star.y, star.radius), paint);
            }
        }

        private Path starPath(float cx, float cy, float radius) {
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

        private void drawPaddle(Canvas canvas) {
            float left = paddleX - paddleWidth() / 2f;
            float top = paddleTop();
            RectF rect = new RectF(left, top, left + paddleWidth(), top + paddleHeight());
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.rgb(0, 200, 180));
            canvas.drawRoundRect(rect, paddleHeight() / 2f, paddleHeight() / 2f, paint);
        }

        private void drawHud(Canvas canvas) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            paint.setTextSize(getWidth() * 0.055f);
            paint.setFakeBoldText(true);
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText("Score: " + score, getWidth() * 0.05f, getHeight() * 0.06f, paint);

            paint.setTextAlign(Paint.Align.RIGHT);
            StringBuilder hearts = new StringBuilder();
            for (int i = 0; i < Math.max(0, lives); i++) {
                hearts.append("\u2764 ");
            }
            canvas.drawText(hearts.toString().trim(), getWidth() * 0.95f,
                    getHeight() * 0.06f, paint);
            paint.setFakeBoldText(false);
        }

        private void drawCenterMessage(Canvas canvas, String title,
                                       String subtitle, String action) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(170, 0, 0, 0));
            canvas.drawRect(0, getHeight() * 0.30f, getWidth(), getHeight() * 0.62f, paint);

            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);

            paint.setFakeBoldText(true);
            paint.setTextSize(getWidth() * 0.085f);
            canvas.drawText(title, getWidth() / 2f, getHeight() * 0.42f, paint);

            paint.setFakeBoldText(false);
            paint.setTextSize(getWidth() * 0.045f);
            canvas.drawText(subtitle, getWidth() / 2f, getHeight() * 0.49f, paint);

            paint.setColor(Color.rgb(0, 230, 200));
            paint.setFakeBoldText(true);
            paint.setTextSize(getWidth() * 0.055f);
            canvas.drawText(action, getWidth() / 2f, getHeight() * 0.57f, paint);
            paint.setFakeBoldText(false);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            float x = event.getX();
            float half = paddleWidth() / 2f;
            paddleX = Math.max(half, Math.min(getWidth() - half, x));

            if (event.getAction() == MotionEvent.ACTION_DOWN
                    && state != STATE_PLAYING) {
                startGame();
            }
            return true;
        }
    }
}
