package local.selfdisc.locktest;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            render();
            handler.postDelayed(this, 500);
        }
    };

    private TextView status;
    private Button start;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setFitsSystemWindows(true);

        status = new TextView(this);
        status.setTextSize(20);
        layout.addView(status);

        addButton(layout, "1. Turn on the lock service",
                () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        start = addButton(layout, "2. Lock for 2 minutes", LockState::start);
        addButton(layout, "Stop test", LockState::stop);

        setContentView(layout);
    }

    private Button addButton(LinearLayout layout, String label, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setOnClickListener(view -> {
            action.run();
            render();
        });
        layout.addView(button);
        return button;
    }

    private void render() {
        long left = LockState.secondsLeft();
        start.setEnabled(LockState.serviceConnected && left == 0);
        status.setText("Service: " + (LockState.serviceConnected ? "on" : "off")
                + "\nLock: " + (left > 0 ? left + "s left" : "off")
                + "\nBlocked: " + LockState.blockedCount
                + "\nLast blocked: " + LockState.lastBlocked);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(refresh);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }
}
