package com.snakegame;

import android.app.Activity;
import android.os.Bundle;
import android.view.WindowManager;

/**
 * Main activity for the Snake Game.
 * Sets up fullscreen mode and hosts the game view.
 */
public class MainActivity extends Activity {

    private SnakeGameView gameView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Set fullscreen with notch/display cutout support
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN
        );

        gameView = new SnakeGameView(this);
        setContentView(gameView);
    }

    @Override
    protected void onPause() {
        super.onPause();
        gameView.pause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        gameView.resume();
    }
}
