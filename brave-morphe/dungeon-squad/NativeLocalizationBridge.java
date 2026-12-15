package app.trashvsgarbage.extension.dungeonsquad;

import android.content.Context;
import android.util.Log;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Explicit opt-in bridge. Never loads or hooks Unity automatically. */
final class NativeLocalizationBridge {
    private static final String TAG = "DungeonNativeLocale";
    private static boolean verified, loaded, installed;
    private static volatile Context application;
    private static LocalizationDictionary published;
    private static boolean publishedEnabled;
    private static final String[][] INPUTS = {
        {"assets/bin/Data/Managed/Metadata/global-metadata.dat", "1205518cd3c780c15425d38265eff926b6c52b600c0f3537540f4f2b88d7ee2d"},
        {"lib/arm64-v8a/libil2cpp.so", "785184c56559c4069b666e4d7c579113f1b8a3b7e9a7784ccf69493d4d092de6"},
        {"lib/armeabi-v7a/libil2cpp.so", "49e7de05628dab38e0b46a96ab3d6d3cbce7a82a7d124ee645627294b4a74097"}
    };
    private NativeLocalizationBridge() {}

    // Called on a worker thread. 1 = retry after Unity loads libil2cpp.
    static synchronized int install(Context context, LocalizationDictionary dictionary, boolean enabled) {
        if (dictionary == null) return -1;
        application = context.getApplicationContext();
        if (!verified) {
            try {
                verify(context);
                verified = true;
            } catch (IOException | RuntimeException e) {
                Log.e(TAG, "Unrecognized original Unity binary", e);
                return -6;
            }
        }
        if (!loaded) {
            try {
                System.loadLibrary("tvg_dungeon_localization");
                loaded = true;
            } catch (UnsatisfiedLinkError e) {
                Log.e(TAG, "Native localization library unavailable", e);
                return -7;
            }
        }
        if (published != dictionary || publishedEnabled != enabled) {
            if (!publish(dictionary, enabled)) return -8;
        }
        int result = nativeInstall();
        installed = result == 0;
        if (result < 0) {
            nativeSetEnabled(false);
            Log.e(TAG, "IL2CPP localization hook refused: " + result);
        }
        return result;
    }

    static synchronized boolean refresh(LocalizationDictionary dictionary, boolean enabled) {
        if (!loaded) return true;
        if (dictionary == null) {
            nativeSetEnabled(false);
            return false;
        }
        return publish(dictionary, enabled);
    }

    static synchronized void setEnabled(boolean enabled) {
        if (loaded) nativeSetEnabled(enabled && installed);
    }

    private static boolean publish(LocalizationDictionary dictionary, boolean enabled) {
        Map<String, String> entries = dictionary.snapshot();
        String[] keys = new String[entries.size()], values = new String[entries.size()];
        int index = 0;
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            keys[index] = entry.getKey();
            values[index++] = entry.getValue();
        }
        if (nativePublish(keys, values, enabled)) {
            published = dictionary;
            publishedEnabled = enabled;
            return true;
        }
        nativeSetEnabled(false);
        Log.e(TAG, "Native dictionary publication rejected");
        return false;
    }

    private static void verify(Context context) throws IOException {
        if (!"com.GameCoaster.DungeonSquad".equals(context.getPackageName()))
            throw new IOException("Unexpected package");
        try (ZipFile apk = new ZipFile(context.getApplicationInfo().sourceDir)) {
            for (String[] target : INPUTS) {
                ZipEntry entry = apk.getEntry(target[0]);
                if (entry == null || entry.getSize() <= 0 || entry.getSize() > 128L * 1024 * 1024)
                    throw new IOException("Missing or invalid binary: " + target[0]);
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                byte[] buffer = new byte[65536];
                try (InputStream input = apk.getInputStream(entry)) {
                    long bytes = 0;
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        bytes += count;
                        if (bytes > entry.getSize()) throw new IOException("Invalid ZIP entry size");
                        digest.update(buffer, 0, count);
                    }
                    if (bytes != entry.getSize()) throw new IOException("Truncated ZIP entry");
                }
                StringBuilder hash = new StringBuilder(64);
                for (byte value : digest.digest()) {
                    hash.append(Character.forDigit((value & 255) >>> 4, 16));
                    hash.append(Character.forDigit(value & 15, 16));
                }
                if (!target[1].equals(hash.toString())) throw new IOException("Binary fingerprint mismatch: " + target[0]);
            }
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    // Called from the Unity thread by the common language selector hook.
    private static boolean onLanguageSelected(boolean russian) {
        Context context = application;
        return context != null && DungeonLocalization.onNativeSelection(context, russian);
    }

    private static native boolean nativePublish(String[] keys, String[] values, boolean enabled);
    private static native void nativeSetEnabled(boolean enabled);
    private static native int nativeInstall();
}
