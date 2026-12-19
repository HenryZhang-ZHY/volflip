package zone.shuzhi.volflip;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * A small, local-only connection ring buffer. Entries are also persisted to
 * the app's private files directory so the most recent bluetooth session
 * survives a restart or a process death. Nothing leaves the phone unless the
 * user copies or shares the text from developer mode.
 */
public final class Diagnostics {
    private static final int MAX_LINES = 400;
    private static final int MAX_FILE_BYTES = 160_000;
    private static final String FILE_NAME = "volflip-diag.log";

    private static final Deque<String> LINES = new ArrayDeque<>();
    private static final SimpleDateFormat CLOCK =
            new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    private static Context appContext;

    private Diagnostics() {}

    public static synchronized void init(Context context) {
        appContext = context.getApplicationContext();
        loadFile();
    }

    public static synchronized void log(String tag, String message) {
        String line = CLOCK.format(new Date()) + " [" + tag + "] " + message;
        LINES.addLast(line);
        while (LINES.size() > MAX_LINES) LINES.removeFirst();
        appendFile(line);
    }

    public static synchronized List<String> lines() {
        return new ArrayList<>(LINES);
    }

    public static synchronized int count() {
        return LINES.size();
    }

    public static synchronized String text() {
        StringBuilder out = new StringBuilder();
        for (String line : LINES) {
            if (out.length() > 0) out.append('\n');
            out.append(line);
        }
        return out.toString();
    }

    public static synchronized void clear() {
        LINES.clear();
        if (appContext != null) {
            File file = new File(appContext.getFilesDir(), FILE_NAME);
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
        log("diag", "log cleared by user");
    }

    private static void loadFile() {
        if (appContext == null) return;
        File file = new File(appContext.getFilesDir(), FILE_NAME);
        if (!file.isFile()) return;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty()) continue;
                LINES.addLast(line);
                while (LINES.size() > MAX_LINES) LINES.removeFirst();
            }
        } catch (Exception ignored) {
            // Diagnostics must never break the app.
        }
    }

    private static void appendFile(String line) {
        if (appContext == null) return;
        File file = new File(appContext.getFilesDir(), FILE_NAME);
        try {
            if (file.length() > MAX_FILE_BYTES) {
                try (FileOutputStream out = new FileOutputStream(file, false)) {
                    StringBuilder all = new StringBuilder();
                    for (String item : LINES) {
                        all.append(item).append('\n');
                    }
                    out.write(all.toString().getBytes(StandardCharsets.UTF_8));
                }
                return;
            }
            try (FileOutputStream out = new FileOutputStream(file, true)) {
                out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
            // Local log persistence is best-effort.
        }
    }
}
