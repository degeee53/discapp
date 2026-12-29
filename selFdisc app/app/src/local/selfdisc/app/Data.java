package local.selfdisc.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Set;

/** Everything saved. It all lives in the app's private storage and is deleted on uninstall. */
final class Data implements Flow.Store {
    private final Context context;
    private final SharedPreferences prefs;

    Data(Context context) {
        this.context = context;
        this.prefs = context.getSharedPreferences("selfdisc", Context.MODE_PRIVATE);
    }

    @Override
    public String get(String key) {
        return prefs.getString(key, "");
    }

    @Override
    public void put(String key, String value) {
        if (!value.equals(get(key))) prefs.edit().putString(key, value).apply();
    }

    Set<String> essentials() {
        return new HashSet<>(prefs.getStringSet("essentials", Set.of()));
    }

    void saveEssentials(Set<String> apps) {
        prefs.edit().putStringSet("essentials", new HashSet<>(apps)).putString("picked", "1").apply();
    }

    boolean hasPicked() {
        return !get("picked").isEmpty();
    }

    void log(boolean test, String text) {
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("EEE d MMM HH:mm"));
        String entry = time + (test ? " [test]" : "") + "\n" + text + "\n\n";
        try (FileOutputStream out = context.openFileOutput("history.txt", Context.MODE_APPEND)) {
            out.write(entry.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            // A failed log must never keep the phone locked.
        }
    }

    String history() {
        try {
            return new String(Files.readAllBytes(new File(context.getFilesDir(), "history.txt").toPath()),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "Nothing saved yet.";
        }
    }

    boolean savePhoto(Bitmap photo) {
        String name = "proof-" + System.currentTimeMillis() + ".jpg";
        try (FileOutputStream out = context.openFileOutput(name, Context.MODE_PRIVATE)) {
            return photo.compress(Bitmap.CompressFormat.JPEG, 90, out);
        } catch (IOException e) {
            return false;
        }
    }
}
