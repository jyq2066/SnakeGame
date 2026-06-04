package com.snakegame;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.LinkedList;
import java.util.Random;

/**
 * Core game view for the Snake Game.
 * Implements game loop, rendering, touch controls, and all game logic.
 */
public class SnakeGameView extends SurfaceView implements SurfaceHolder.Callback {

    // ── Game state constants ───────────────────────────────────────────
    private static final int STATE_READY     = 0;
    private static final int STATE_RUNNING   = 1;
    private static final int STATE_PAUSED    = 2;
    private static final int STATE_GAME_OVER = 3;

    // ── Grid & layout ──────────────────────────────────────────────────
    private static final int GRID_COLS = 20;     // number of columns
    private static final int GRID_ROWS = 36;     // number of rows (portrait)
    private static final int HEADER_ROWS = 3;    // rows reserved for score header

    // ── Speed tuning ───────────────────────────────────────────────────
    private static final int BASE_TICK_MS   = 180;  // starting interval (ms)
    private static final int MIN_TICK_MS    = 50;   // fastest interval
    private static final int SPEED_STEP     = 5;    // speed up every N food eaten

    // ── Direction vectors ──────────────────────────────────────────────
    private static final int DIR_UP    = 0;
    private static final int DIR_RIGHT = 1;
    private static final int DIR_DOWN  = 2;
    private static final int DIR_LEFT  = 3;
    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DY = {-1, 0, 1, 0};

    // ── State ──────────────────────────────────────────────────────────
    private int gameState = STATE_READY;
    private int score = 0;
    private int highScore = 0;
    private int currentDirection = DIR_UP;
    private int nextDirection = DIR_UP;

    // ── Snake ──────────────────────────────────────────────────────────
    private final LinkedList<Point> snake = new LinkedList<>();
    private Point food = new Point();

    // ── Rendering ──────────────────────────────────────────────────────
    private int cellSize;          // pixel size of each cell
    private int gridOffsetX;       // left padding to center the grid
    private int gridOffsetY;       // top padding (includes header)
    private int canvasWidth;
    private int canvasHeight;
    private float headerHeight;

    // ── Game loop ──────────────────────────────────────────────────────
    private GameThread gameThread;
    private long lastTickTime;
    private boolean running = false;

    // ── Touch ──────────────────────────────────────────────────────────
    private float touchStartX, touchStartY;
    private static final float SWIPE_THRESHOLD = 30f;

    // ── Misc ───────────────────────────────────────────────────────────
    private final Random random = new Random();

    // ── Paints (created once, reused every frame) ──────────────────────
    private final Paint bgPaint        = new Paint();
    private final Paint gridPaint      = new Paint();
    private final Paint snakeHeadPaint = new Paint();
    private final Paint snakeBodyPaint = new Paint();
    private final Paint foodPaint      = new Paint();
    private final Paint foodGlowPaint  = new Paint();
    private final Paint scorePaint     = new Paint();
    private final Paint titlePaint     = new Paint();
    private final Paint overlayPaint   = new Paint();
    private final Paint goTextPaint    = new Paint();
    private final Paint goSubTextPaint = new Paint();
    private final Paint dividerPaint   = new Paint();

    // Food animation
    private float foodPulse = 0f;

    // ── Constructor ────────────────────────────────────────────────────
    public SnakeGameView(Context context) {
        super(context);
        getHolder().addCallback(this);
        setFocusable(true);

        // Grid line paint
        gridPaint.setColor(0x22FFFFFF);
        gridPaint.setStrokeWidth(1f);

        // Score text
        scorePaint.setColor(Color.WHITE);
        scorePaint.setTextAlign(Paint.Align.LEFT);
        scorePaint.setAntiAlias(true);
        scorePaint.setShadowLayer(4f, 0f, 2f, 0xAA000000);

        // Title text
        titlePaint.setColor(0xFF00E676);
        titlePaint.setTextAlign(Paint.Align.LEFT);
        titlePaint.setAntiAlias(true);
        titlePaint.setShadowLayer(4f, 0f, 2f, 0xAA000000);
        titlePaint.setFakeBoldText(true);

        // Divider
        dividerPaint.setColor(0x44FFFFFF);
        dividerPaint.setStrokeWidth(2f);

        // Overlay
        overlayPaint.setColor(0xCC000000);

        // Game over text
        goTextPaint.setColor(Color.WHITE);
        goTextPaint.setTextAlign(Paint.Align.CENTER);
        goTextPaint.setAntiAlias(true);
        goTextPaint.setFakeBoldText(true);

        goSubTextPaint.setColor(0xFFAAAAAA);
        goSubTextPaint.setTextAlign(Paint.Align.CENTER);
        goSubTextPaint.setAntiAlias(true);

        // Snake body
        snakeBodyPaint.setColor(0xFF00C853);
        snakeBodyPaint.setStyle(Paint.Style.FILL);
        snakeBodyPaint.setAntiAlias(true);

        // Snake head
        snakeHeadPaint.setColor(0xFF00E676);
        snakeHeadPaint.setStyle(Paint.Style.FILL);
        snakeHeadPaint.setAntiAlias(true);
        snakeHeadPaint.setShadowLayer(8f, 0f, 0f, 0x8800E676);

        // Food glow (radial gradient set dynamically in drawFood)
        foodGlowPaint.setAntiAlias(true);

        // Food
        foodPaint.setColor(0xFFFF5252);
        foodPaint.setStyle(Paint.Style.FILL);
        foodPaint.setAntiAlias(true);
        foodPaint.setShadowLayer(10f, 0f, 0f, 0xAAFF5252);
    }

    // ── SurfaceHolder callbacks ────────────────────────────────────────
    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        // Start the game loop
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        canvasWidth = width;
        canvasHeight = height;

        // Calculate cell size based on width (fit GRID_COLS within canvas)
        cellSize = canvasWidth / GRID_COLS;
        gridOffsetX = (canvasWidth - cellSize * GRID_COLS) / 2;
        headerHeight = cellSize * HEADER_ROWS;
        gridOffsetY = (int) headerHeight;

        // Adjust text sizes
        scorePaint.setTextSize(cellSize * 0.9f);
        titlePaint.setTextSize(cellSize * 0.8f);
        goTextPaint.setTextSize(cellSize * 1.4f);
        goSubTextPaint.setTextSize(cellSize * 0.55f);

        // Initialize snake if first time
        if (gameState == STATE_READY) {
            initSnake();
            spawnFood();
        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        stopGameLoop();
    }

    // ── Game initialisation ────────────────────────────────────────────
    private void initSnake() {
        snake.clear();
        // Start with 4 segments in the middle of the play area, heading upward
        int startX = GRID_COLS / 2;
        int startY = GRID_ROWS / 2 + 2;
        for (int i = 0; i < 4; i++) {
            snake.add(new Point(startX, startY + i));
        }
        currentDirection = DIR_UP;
        nextDirection = DIR_UP;
        score = 0;
    }

    private void spawnFood() {
        boolean valid;
        do {
            valid = true;
            food.x = random.nextInt(GRID_COLS);
            food.y = random.nextInt(GRID_ROWS);
            // Make sure food doesn't spawn on the snake
            for (Point p : snake) {
                if (p.x == food.x && p.y == food.y) {
                    valid = false;
                    break;
                }
            }
        } while (!valid);
    }

    // ── Game loop control ──────────────────────────────────────────────
    public void pause() {
        if (gameState == STATE_RUNNING) {
            gameState = STATE_PAUSED;
        }
        stopGameLoop();
    }

    public void resume() {
        if (gameState == STATE_PAUSED) {
            gameState = STATE_RUNNING;
            lastTickTime = System.currentTimeMillis();
        }
        startGameLoop();
    }

    private void startGameLoop() {
        if (gameThread != null) {
            gameThread.running = true;
        }
        if (gameThread == null || !gameThread.isAlive()) {
            gameThread = new GameThread();
            gameThread.running = true;
            gameThread.start();
        }
    }

    private void stopGameLoop() {
        if (gameThread != null) {
            gameThread.running = false;
        }
    }

    // ── Game logic ─────────────────────────────────────────────────────
    private void update() {
        if (gameState != STATE_RUNNING) return;

        long now = System.currentTimeMillis();
        int tickMs = getCurrentTickMs();
        if (now - lastTickTime < tickMs) return;
        lastTickTime = now;

        // Apply queued direction
        currentDirection = nextDirection;

        // Calculate new head position
        Point head = snake.getFirst();
        int newX = head.x + DX[currentDirection];
        int newY = head.y + DY[currentDirection];

        // Check wall collision
        if (newX < 0 || newX >= GRID_COLS || newY < 0 || newY >= GRID_ROWS) {
            gameOver();
            return;
        }

        // Check self collision (skip tail since it will move away)
        for (int i = 0; i < snake.size() - 1; i++) {
            Point seg = snake.get(i);
            if (seg.x == newX && seg.y == newY) {
                gameOver();
                return;
            }
        }

        // Move snake: add new head
        snake.addFirst(new Point(newX, newY));

        // Check food collision
        if (newX == food.x && newY == food.y) {
            score++;
            if (score > highScore) {
                highScore = score;
            }
            spawnFood();
            // Don't remove tail → snake grows
        } else {
            // Remove tail
            snake.removeLast();
        }
    }

    private int getCurrentTickMs() {
        // Speed up every SPEED_STEP points
        int steps = score / SPEED_STEP;
        int tickMs = BASE_TICK_MS - steps * 15;
        return Math.max(tickMs, MIN_TICK_MS);
    }

    private void gameOver() {
        gameState = STATE_GAME_OVER;
    }

    private void restart() {
        initSnake();
        spawnFood();
        gameState = STATE_RUNNING;
        lastTickTime = System.currentTimeMillis();
    }

    // ── Rendering ──────────────────────────────────────────────────────
    private void render() {
        SurfaceHolder holder = getHolder();
        Canvas canvas = null;
        try {
            canvas = holder.lockCanvas();
            if (canvas != null) {
                drawGame(canvas);
            }
        } finally {
            if (canvas != null) {
                holder.unlockCanvasAndPost(canvas);
            }
        }
    }

    private void drawGame(Canvas canvas) {
        canvasWidth = canvas.getWidth();
        canvasHeight = canvas.getHeight();

        // Recalculate dimensions in case of rotation
        cellSize = canvasWidth / GRID_COLS;
        gridOffsetX = (canvasWidth - cellSize * GRID_COLS) / 2;
        headerHeight = cellSize * HEADER_ROWS;
        gridOffsetY = (int) headerHeight;

        // ── Background ─────────────────────────────────────────────────
        canvas.drawColor(0xFF1A1A2E);

        // ── Header area ────────────────────────────────────────────────
        drawHeader(canvas);

        // ── Grid ───────────────────────────────────────────────────────
        drawGrid(canvas);

        // ── Food ───────────────────────────────────────────────────────
        drawFood(canvas);

        // ── Snake ──────────────────────────────────────────────────────
        drawSnake(canvas);

        // ── Overlays ───────────────────────────────────────────────────
        if (gameState == STATE_GAME_OVER) {
            drawGameOver(canvas);
        } else if (gameState == STATE_READY) {
            drawReady(canvas);
        } else if (gameState == STATE_PAUSED) {
            drawPaused(canvas);
        }
    }

    private void drawHeader(Canvas canvas) {
        float margin = cellSize * 0.4f;

        // Header background
        Paint headerBg = new Paint();
        headerBg.setColor(0xDD0D0D1F);
        canvas.drawRect(0, 0, canvasWidth, headerHeight, headerBg);

        // Divider line
        canvas.drawLine(0, headerHeight, canvasWidth, headerHeight, dividerPaint);

        // Title
        titlePaint.setTextSize(cellSize * 0.75f);
        canvas.drawText("🐍 贪吃蛇", margin, headerHeight * 0.45f, titlePaint);

        // Score
        scorePaint.setTextSize(cellSize * 0.7f);
        String scoreStr = "得分: " + score;
        canvas.drawText(scoreStr, margin, headerHeight * 0.82f, scorePaint);

        // High score
        scorePaint.setTextSize(cellSize * 0.55f);
        scorePaint.setColor(0xFFFFD740);
        String highStr = "最高: " + highScore;
        float highWidth = scorePaint.measureText(highStr);
        canvas.drawText(highStr, canvasWidth - highWidth - margin, headerHeight * 0.5f, scorePaint);

        // Speed indicator
        scorePaint.setColor(0xFF78909C);
        int level = score / SPEED_STEP + 1;
        String speedStr = "Lv." + level;
        canvas.drawText(speedStr, canvasWidth - scorePaint.measureText(speedStr) - margin,
                headerHeight * 0.82f, scorePaint);

        // Reset score color
        scorePaint.setColor(Color.WHITE);
    }

    private void drawGrid(Canvas canvas) {
        // Draw subtle grid lines
        for (int col = 0; col <= GRID_COLS; col++) {
            float x = gridOffsetX + col * cellSize;
            canvas.drawLine(x, gridOffsetY, x, gridOffsetY + GRID_ROWS * cellSize, gridPaint);
        }
        for (int row = 0; row <= GRID_ROWS; row++) {
            float y = gridOffsetY + row * cellSize;
            canvas.drawLine(gridOffsetX, y, gridOffsetX + GRID_COLS * cellSize, y, gridPaint);
        }

        // Draw border
        Paint border = new Paint();
        border.setColor(0x44FFFFFF);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(2f);
        canvas.drawRect(gridOffsetX, gridOffsetY,
                gridOffsetX + GRID_COLS * cellSize,
                gridOffsetY + GRID_ROWS * cellSize, border);
    }

    private void drawSnake(Canvas canvas) {
        if (snake.isEmpty()) return;

        float padding = cellSize * 0.08f;  // small gap between segments
        float cornerRadius = cellSize * 0.25f;

        for (int i = snake.size() - 1; i >= 0; i--) {
            Point seg = snake.get(i);
            float left = gridOffsetX + seg.x * cellSize + padding;
            float top = gridOffsetY + seg.y * cellSize + padding;
            float right = left + cellSize - padding * 2;
            float bottom = top + cellSize - padding * 2;
            RectF rect = new RectF(left, top, right, bottom);

            if (i == 0) {
                // Head — bright green with glow
                snakeHeadPaint.setColor(0xFF00E676);
                snakeHeadPaint.setShadowLayer(cellSize * 0.5f, 0f, 0f, 0x8800E676);
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, snakeHeadPaint);

                // Draw eyes
                drawEyes(canvas, seg, left, top, right, bottom);
            } else {
                // Body — gradient from green to darker green
                float ratio = (float) i / snake.size();
                int r = (int) (0x00 + (0x00 - 0x00) * ratio);
                int g = (int) (0xE6 - (0xE6 - 0x69) * ratio);  // 230 → 105
                int b_ = (int) (0x76 - (0x76 - 0xF0) * ratio); // 118 → 240
                // Use a blue-ish tail for visual interest
                int green = (int) (200 - 120 * ratio);
                int red = (int) (0 + 100 * ratio);
                int blue = (int) (80 + 140 * ratio);
                snakeBodyPaint.setColor(Color.rgb(red, green, blue));
                snakeBodyPaint.setShadowLayer(0, 0, 0, 0);
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, snakeBodyPaint);
            }
        }
    }

    private void drawEyes(Canvas canvas, Point head, float left, float top,
                          float right, float bottom) {
        float eyeRadius = cellSize * 0.1f;
        float cx = (left + right) * 0.5f;
        float cy = (top + bottom) * 0.5f;
        float offset = cellSize * 0.18f;

        Paint eyePaint = new Paint();
        eyePaint.setColor(Color.BLACK);
        eyePaint.setStyle(Paint.Style.FILL);
        eyePaint.setAntiAlias(true);

        switch (currentDirection) {
            case DIR_UP:
                canvas.drawCircle(cx - offset, cy - offset, eyeRadius, eyePaint);
                canvas.drawCircle(cx + offset, cy - offset, eyeRadius, eyePaint);
                break;
            case DIR_DOWN:
                canvas.drawCircle(cx - offset, cy + offset, eyeRadius, eyePaint);
                canvas.drawCircle(cx + offset, cy + offset, eyeRadius, eyePaint);
                break;
            case DIR_LEFT:
                canvas.drawCircle(cx - offset, cy - offset, eyeRadius, eyePaint);
                canvas.drawCircle(cx - offset, cy + offset, eyeRadius, eyePaint);
                break;
            case DIR_RIGHT:
                canvas.drawCircle(cx + offset, cy - offset, eyeRadius, eyePaint);
                canvas.drawCircle(cx + offset, cy + offset, eyeRadius, eyePaint);
                break;
        }
    }

    private void drawFood(Canvas canvas) {
        // Pulsing animation
        foodPulse += 0.08f;
        float pulseScale = 1f + 0.15f * (float) Math.sin(foodPulse);

        float cx = gridOffsetX + food.x * cellSize + cellSize * 0.5f;
        float cy = gridOffsetY + food.y * cellSize + cellSize * 0.5f;
        float radius = cellSize * 0.4f * pulseScale;

        // Glow
        Paint glow = new Paint();
        glow.setAntiAlias(true);
        glow.setShader(new RadialGradient(cx, cy, radius * 2.5f,
                new int[]{0x44FF5252, 0x22FF5252, 0x00FF5252},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius * 2.5f, glow);

        // Food body
        foodPaint.setShadowLayer(radius * 0.6f, 0f, 0f, 0xAAFF5252);
        canvas.drawCircle(cx, cy, radius, foodPaint);

        // Highlight (shine)
        Paint shine = new Paint();
        shine.setAntiAlias(true);
        shine.setColor(0x44FFFFFF);
        canvas.drawCircle(cx - radius * 0.25f, cy - radius * 0.3f,
                radius * 0.3f, shine);
    }

    private void drawGameOver(Canvas canvas) {
        // Semi-transparent overlay
        canvas.drawRect(0, 0, canvasWidth, canvasHeight, overlayPaint);

        float cx = canvasWidth * 0.5f;
        float cy = canvasHeight * 0.42f;

        // Game Over box
        Paint boxPaint = new Paint();
        boxPaint.setColor(0xDD1A1A2E);
        boxPaint.setStyle(Paint.Style.FILL);
        RectF box = new RectF(cx - cellSize * 6, cy - cellSize * 3,
                cx + cellSize * 6, cy + cellSize * 3.5f);
        canvas.drawRoundRect(box, cellSize * 0.5f, cellSize * 0.5f, boxPaint);

        Paint boxBorder = new Paint();
        boxBorder.setColor(0x66FFFFFF);
        boxBorder.setStyle(Paint.Style.STROKE);
        boxBorder.setStrokeWidth(2f);
        canvas.drawRoundRect(box, cellSize * 0.5f, cellSize * 0.5f, boxBorder);

        // Title
        goTextPaint.setTextSize(cellSize * 1.3f);
        goTextPaint.setColor(0xFFFF5252);
        canvas.drawText("游戏结束", cx, cy - cellSize * 1.2f, goTextPaint);

        // Score
        goTextPaint.setTextSize(cellSize * 0.8f);
        goTextPaint.setColor(Color.WHITE);
        canvas.drawText("得分: " + score, cx, cy + cellSize * 0.2f, goTextPaint);

        // High score
        goTextPaint.setColor(0xFFFFD740);
        goTextPaint.setTextSize(cellSize * 0.55f);
        canvas.drawText("最高分: " + highScore, cx, cy + cellSize * 1.0f, goTextPaint);

        // Restart hint
        goSubTextPaint.setTextSize(cellSize * 0.55f);
        goSubTextPaint.setColor(0xFFAAAAAA);
        canvas.drawText("点击屏幕重新开始", cx, cy + cellSize * 2.2f, goSubTextPaint);
    }

    private void drawReady(Canvas canvas) {
        float cx = canvasWidth * 0.5f;
        float cy = gridOffsetY + GRID_ROWS * cellSize * 0.4f;

        goTextPaint.setTextSize(cellSize * 1.0f);
        goTextPaint.setColor(0xFF00E676);
        canvas.drawText("滑动屏幕开始游戏", cx, cy, goTextPaint);

        goSubTextPaint.setTextSize(cellSize * 0.5f);
        goSubTextPaint.setColor(0xFF78909C);
        canvas.drawText("上下左右滑动控制蛇的方向", cx, cy + cellSize * 1.5f, goSubTextPaint);
    }

    private void drawPaused(Canvas canvas) {
        canvas.drawRect(0, 0, canvasWidth, canvasHeight, overlayPaint);

        float cx = canvasWidth * 0.5f;
        float cy = canvasHeight * 0.4f;

        goTextPaint.setTextSize(cellSize * 1.2f);
        goTextPaint.setColor(Color.WHITE);
        canvas.drawText("已暂停", cx, cy, goTextPaint);

        goSubTextPaint.setTextSize(cellSize * 0.5f);
        goSubTextPaint.setColor(0xFFAAAAAA);
        canvas.drawText("点击屏幕继续", cx, cy + cellSize * 1.5f, goSubTextPaint);
    }

    // ── Touch handling ─────────────────────────────────────────────────
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                touchStartX = event.getX();
                touchStartY = event.getY();
                return true;

            case MotionEvent.ACTION_UP:
                float dx = event.getX() - touchStartX;
                float dy = event.getY() - touchStartY;

                // Check if it was a tap (for game over / pause restart)
                if (Math.abs(dx) < SWIPE_THRESHOLD && Math.abs(dy) < SWIPE_THRESHOLD) {
                    handleTap();
                    return true;
                }

                // Determine swipe direction
                if (gameState == STATE_RUNNING) {
                    handleSwipe(dx, dy);
                } else if (gameState == STATE_READY) {
                    handleSwipe(dx, dy);
                    gameState = STATE_RUNNING;
                    lastTickTime = System.currentTimeMillis();
                    startGameLoop();
                }
                return true;
        }
        return super.onTouchEvent(event);
    }

    private void handleTap() {
        if (gameState == STATE_GAME_OVER) {
            restart();
        } else if (gameState == STATE_PAUSED) {
            gameState = STATE_RUNNING;
            lastTickTime = System.currentTimeMillis();
        }
    }

    private void handleSwipe(float dx, float dy) {
        int newDir;
        if (Math.abs(dx) > Math.abs(dy)) {
            // Horizontal swipe
            newDir = (dx > 0) ? DIR_RIGHT : DIR_LEFT;
        } else {
            // Vertical swipe
            newDir = (dy > 0) ? DIR_DOWN : DIR_UP;
        }

        // Prevent 180-degree reversal
        if ((currentDirection == DIR_UP && newDir != DIR_DOWN)
                || (currentDirection == DIR_DOWN && newDir != DIR_UP)
                || (currentDirection == DIR_LEFT && newDir != DIR_RIGHT)
                || (currentDirection == DIR_RIGHT && newDir != DIR_LEFT)) {
            nextDirection = newDir;
        }
    }

    // ── Game loop thread ───────────────────────────────────────────────
    private class GameThread extends Thread {
        volatile boolean running = false;

        @Override
        public void run() {
            lastTickTime = System.currentTimeMillis();

            while (running) {
                update();
                render();

                // Cap rendering at ~60 fps
                try {
                    Thread.sleep(1000 / 60);
                } catch (InterruptedException ignored) {
                }
            }
        }
    }
}
