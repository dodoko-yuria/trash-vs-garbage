package app.trashvsgarbage.extension.dungeonsquad;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.JsonReader;
import android.util.JsonToken;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Android-side localization state and explicit IL2CPP bridge entry point.
 * Reload and preference writes must be called on a worker thread.
 * Only installNative explicitly installs hooks; original locale storage is untouched.
 */
public final class DungeonLocalization {
    private static final String TAG = "DungeonLocalization";
    private static final String PREFS = "tvg_dungeon_localization";
    private static final String ENABLED = "russian_enabled";
    private static final String ASSET = "tvg-dungeon-squad/ru.json";
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static volatile State state = new State(null, false);

    private DungeonLocalization() {}

    private static final class State {
        final LocalizationDictionary dictionary;
        final boolean enabled;
        State(LocalizationDictionary dictionary, boolean enabled) {
            this.dictionary = dictionary;
            this.enabled = enabled;
        }
    }

    /** Returns null on success, otherwise a diagnostic for the caller. */
    public static synchronized String reload(Context context) {
        LocalizationDictionary base;
        try (InputStream stream = context.getAssets().open(ASSET)) {
            base = LocalizationDictionary.create(readTable(stream));
        } catch (IOException | RuntimeException error) {
            state = new State(null, false);
            NativeLocalizationBridge.setEnabled(false);
            Log.e(TAG, "Built-in localization unavailable", error);
            return "Built-in localization unavailable: " + error.getClass().getSimpleName();
        }
        LocalizationDictionary selected = base;
        String diagnostic = null;
        try {
            File directory = new File(context.getFilesDir().getCanonicalFile(), "tvg-dungeon-squad/Localization");
            File custom = new File(directory, "ru.json");
            if (!directory.getCanonicalFile().equals(directory) ||
                !custom.getCanonicalFile().equals(custom)) throw new IOException("Unexpected override path");
            if (custom.exists()) {
                if (!custom.isFile()) throw new IOException("Override is not a regular file");
                try (InputStream stream = new FileInputStream(custom)) {
                    selected = base.withOverrides(readTable(stream));
                }
            }
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Rejected external localization; using built-in dictionary", error);
            diagnostic = "External localization rejected: " + error.getClass().getSimpleName();
        }
        state = new State(selected, preferences(context).getBoolean(ENABLED, false));
        if (!NativeLocalizationBridge.refresh(selected, state.enabled))
            return "Native dictionary publication failed";
        return diagnostic;
    }

    public static synchronized boolean setRussianEnabled(Context context, boolean enabled) {
        State current = state;
        if (enabled && current.dictionary == null) return false;
        if (!preferences(context).edit().putBoolean(ENABLED, enabled).commit()) return false;
        state = new State(current.dictionary, enabled);
        NativeLocalizationBridge.setEnabled(enabled);
        return true;
    }

    /** Worker-thread only; caller must wait for Unity library readiness and handle failure. */
    public static synchronized int installNative(Context context) {
        State current = state;
        return NativeLocalizationBridge.install(context, current.dictionary, current.enabled);
    }

    // Unity's callback changes only the independent preference, not the original locale enum.
    static synchronized boolean onNativeSelection(Context context, boolean russian) {
        State current = state;
        if (russian && current.dictionary == null) return false;
        preferences(context).edit().putBoolean(ENABLED, russian).apply();
        state = new State(current.dictionary, russian);
        return true;
    }

    public static boolean isRussianEnabled() { return state.enabled; }

    /** A null return means delegate to the original game method. No I/O here. */
    public static String lookup(String category, String key) {
        State current = state;
        return current.enabled && current.dictionary != null
            ? current.dictionary.lookup(category, key) : null;
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static Map<String, String> readTable(InputStream stream) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = stream.read(buffer)) != -1) {
            if (n > MAX_BYTES - bytes.size()) throw new IOException("Localization exceeds size limit");
            bytes.write(buffer, 0, n);
        }
        String json = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
        Map<String, String> result = new HashMap<>();
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            reader.setLenient(false);
            reader.beginObject();
            while (reader.hasNext()) {
                String key = reader.nextName();
                if (key.length() > 128 || result.size() >= 4064 || result.containsKey(key))
                    throw new IOException("Invalid or duplicate localization key");
                if (reader.peek() != JsonToken.STRING) throw new IOException("Localization value must be a string");
                result.put(key, reader.nextString());
            }
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Unexpected trailing JSON data");
        }
        return result;
    }
}
