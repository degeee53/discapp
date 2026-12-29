package local.selfdisc.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class MainActivity extends Activity {
    private static final int PHOTO_REQUEST = 1;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            tick();
            handler.postDelayed(this, 1000);
        }
    };

    private Data data;
    private Flow flow;
    private LinearLayout page;
    private TextView countdown;
    private TextView exitCountdown;
    private String shown = "";
    private int photoTask = -1;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        data = new Data(this);
        flow = new Flow(data, ZoneId.systemDefault());
        if (saved != null) photoTask = saved.getInt("photoTask", -1);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(24), dp(24), dp(24));
        scroll.addView(page);
        setContentView(scroll);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        out.putInt("photoTask", photoTask);
        super.onSaveInstanceState(out);
    }

    @Override
    protected void onResume() {
        super.onResume();
        LockService.takingPhoto = false;
        shown = "";
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        super.onPause();
    }

    private void tick() {
        long now = System.currentTimeMillis();
        flow.update(now);
        // Rebuild only when something structural changes, so typing is never interrupted.
        String key = flow.phase() + ":" + flow.testing() + ":" + flow.trialOn() + ":"
                + LockService.connected + ":" + flow.doneCount() + ":" + (flow.exitLeft(now) > 0);
        if (!key.equals(shown)) {
            shown = key;
            render();
        }
        if (countdown != null) countdown.setText(clock(flow.quietLeft(now)));
        if (exitCountdown != null) exitCountdown.setText("Unlocks in " + clock(flow.exitLeft(now)));
    }

    private void render() {
        page.removeAllViews();
        countdown = null;
        exitCountdown = null;

        if (flow.testing()) {
            text("TEST DRIVE. Ends by itself after 15 minutes.", 14);
            button("Stop test now", flow::stopTest);
        }
        if (!LockService.connected && (flow.locked() || flow.trialOn())) {
            text("The lock service is off, so nothing is being blocked.", 14);
            button("Open Accessibility settings", this::openAccessibility);
        }

        switch (flow.phase()) {
            case IDLE: showHome(); break;
            case BIBLE: showBible(); break;
            case QUIET: showQuiet(); break;
            case PLAN: showPlan(); break;
            case WORK: showWork(); break;
            case DONE: showDone(); break;
        }

        if (flow.locked() && !flow.testing()) showExit();
    }

    private void showHome() {
        text("selFdisc", 30);

        if (flow.trialOn()) {
            text("Your week is on, through " + LocalDate.ofEpochDay(flow.trialLastDay())
                    + ". The routine starts at your first unlock after 7:00.", 18);
        } else {
            button((LockService.connected ? "[on] " : "") + "1. Turn on the lock service",
                    this::openAccessibility);
            button((data.hasPicked() ? "[saved] " : "") + "2. Pick apps that must never be blocked",
                    this::pickEssentials);
            Button test = button("3. Test drive", () -> {
                clearDrafts();
                flow.startTest(System.currentTimeMillis());
            });
            test.setEnabled(LockService.connected && data.hasPicked());
            Button week = button("4. Start my week", this::confirmWeek);
            week.setEnabled(LockService.connected && data.hasPicked() && flow.testedOnce());
            if (!flow.testedOnce()) text("Step 4 opens once you finish a whole test drive.", 14);
        }
        showFooter();
    }

    private void showBible() {
        text("Word first.", 30);
        button("Open YouVersion", this::openBible);
        text("What did you read?", 16);
        EditText passage = draft("draft.passage", "e.g. John 15:1-8", false);
        text("Your note", 16);
        EditText note = draft("draft.note", "", true);
        button("Save and continue", () -> {
            boolean test = flow.testing();
            String read = passage.getText().toString();
            String written = note.getText().toString();
            if (flow.submitNote(read, written, System.currentTimeMillis())) {
                data.log(test, "Read: " + read.trim() + "\n" + written.trim());
            } else {
                toast("Write what you read and your note.");
            }
        });
        text("The note isn't checked by AI yet.", 12);
    }

    private void showQuiet() {
        text("Put the phone down.", 30);
        text("Meditate, stretch, breathe.", 18);
        countdown = text("", 56);
        countdown.setGravity(Gravity.CENTER);
    }

    private void showPlan() {
        text("What are you getting done today?", 26);
        text("At least " + Flow.MIN_TASKS + ", one per line.", 16);
        EditText tasks = draft("draft.tasks", "", true);
        button("Start lockdown", () -> {
            if (flow.startWork(tasks.getText().toString())) {
                StringBuilder planned = new StringBuilder("Planned:");
                for (int i = 0; i < flow.taskCount(); i++) planned.append("\n- ").append(flow.task(i));
                data.log(flow.testing(), planned.toString());
            } else {
                toast("List at least " + Flow.MIN_TASKS + " different tasks.");
            }
        });
    }

    private void showWork() {
        text("Locked in.", 30);
        text(flow.doneCount() + " of the " + flow.required() + " you need to unlock", 18);
        showTasks();
    }

    private void showDone() {
        text("Unlocked.", 30);
        if (flow.testing()) {
            text(flow.testedOnce() ? "Test drive complete." : "", 18);
        } else {
            showTasks();
            showFooter();
        }
    }

    private void showTasks() {
        for (int i = 0; i < flow.taskCount(); i++) {
            int index = i;
            text((flow.isDone(i) ? "DONE  " : "") + flow.task(i), 20);
            if (flow.isDone(i)) continue;
            draft("draft.proof" + i, "What did you finish?", false);
            button("Add photo and mark done", () -> takePhoto(index));
        }
    }

    private void showFooter() {
        if (flow.trialOn()) {
            button("Cancel the week", () -> confirm("Cancel the rest of your week?", flow::cancelTrial));
        }
        button("History", () -> new AlertDialog.Builder(this)
                .setTitle("History").setMessage(data.history())
                .setPositiveButton("Close", null).show());
    }

    private void showExit() {
        long now = System.currentTimeMillis();
        text("", 24);
        if (flow.exitLeft(now) > 0) {
            exitCountdown = text("", 14);
            button("Never mind", flow::cancelExit);
        } else {
            button("Emergency exit (60 minute wait)", () -> {
                flow.requestExit(System.currentTimeMillis());
                data.log(false, "Emergency exit requested");
            });
        }
    }

    private void confirmWeek() {
        confirm("Start at the next 7:00, for 7 days? Turning the lock service off in Settings "
                + "always switches blocking off.", () -> {
            if (flow.startTrial(System.currentTimeMillis())) {
                clearDrafts();
                data.log(false, "Week started");
            }
        });
    }

    private void pickEssentials() {
        PackageManager pm = getPackageManager();
        Map<String, String> byName = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo info : pm.queryIntentActivities(launcher, 0)) {
            String app = info.activityInfo.packageName;
            if (app.equals(getPackageName()) || Policy.ALWAYS.contains(app)) continue;
            String name = info.loadLabel(pm).toString();
            if (byName.containsKey(name) && !app.equals(byName.get(name))) name += " (" + app + ")";
            byName.put(name, app);
        }
        String[] names = byName.keySet().toArray(new String[0]);
        String[] apps = byName.values().toArray(new String[0]);
        Set<String> picked = data.essentials();
        boolean[] checked = new boolean[apps.length];
        for (int i = 0; i < apps.length; i++) checked[i] = picked.contains(apps[i]);

        new AlertDialog.Builder(this)
                .setTitle("Never block: bank, maps, medical, alarms, authenticator")
                .setMultiChoiceItems(names, checked, (dialog, which, on) -> {
                    if (on) picked.add(apps[which]);
                    else picked.remove(apps[which]);
                })
                .setPositiveButton("Save", (dialog, which) -> {
                    data.saveEssentials(picked);
                    shown = "";
                    tick();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openBible() {
        Intent intent = getPackageManager().getLaunchIntentForPackage(Policy.YOUVERSION);
        if (intent == null) toast("YouVersion isn't installed.");
        else startActivity(intent);
    }

    private void openAccessibility() {
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void takePhoto(int index) {
        if (data.get("draft.proof" + index).trim().isEmpty()) {
            toast("Write what you finished first.");
            return;
        }
        photoTask = index;
        LockService.takingPhoto = true;
        try {
            startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE), PHOTO_REQUEST);
        } catch (ActivityNotFoundException | SecurityException e) {
            LockService.takingPhoto = false;
            toast("The camera couldn't open.");
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent intent) {
        super.onActivityResult(request, result, intent);
        LockService.takingPhoto = false;
        int index = photoTask;
        photoTask = -1;
        if (request != PHOTO_REQUEST || result != RESULT_OK || index < 0) return;

        Bitmap photo = intent == null ? null : intent.getParcelableExtra("data", Bitmap.class);
        if (photo == null || !data.savePhoto(photo)) {
            toast("No photo came back. Try again.");
            return;
        }
        boolean test = flow.testing();
        String proof = data.get("draft.proof" + index);
        if (flow.completeTask(index, proof, true)) {
            data.log(test, "Finished: " + flow.task(index) + "\n" + proof.trim());
        }
    }

    private void clearDrafts() {
        for (String key : new String[] {"draft.passage", "draft.note", "draft.tasks"}) data.put(key, "");
    }

    private EditText draft(String key, String hint, boolean multiline) {
        // Drafts are per day, so yesterday's note never pre-fills today's.
        String stamp = data.get("handledDay") + ":" + data.get("testEnds");
        if (!stamp.equals(data.get(key + ".for"))) {
            data.put(key, "");
            data.put(key + ".for", stamp);
        }
        EditText field = new EditText(this);
        field.setHint(hint);
        int type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        if (multiline) {
            type |= InputType.TYPE_TEXT_FLAG_MULTI_LINE;
            field.setMinLines(4);
            field.setGravity(Gravity.TOP);
        }
        field.setInputType(type);
        field.setText(data.get(key));
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                data.put(key, text.toString());
            }
        });
        page.addView(field);
        return field;
    }

    private TextView text(String value, int size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setPadding(0, dp(10), 0, dp(6));
        page.addView(view);
        return view;
    }

    private Button button(String label, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(view -> {
            action.run();
            tick();
        });
        page.addView(button);
        return button;
    }

    private void confirm(String message, Runnable action) {
        new AlertDialog.Builder(this).setMessage(message)
                .setPositiveButton("Yes", (dialog, which) -> {
                    action.run();
                    tick();
                })
                .setNegativeButton("No", null).show();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static String clock(long ms) {
        long seconds = (ms + 999) / 1000;
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }
}
