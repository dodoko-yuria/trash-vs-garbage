package app.trashvsgarbage.extension.dungeonsquad;

import android.app.Activity;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import java.util.concurrent.atomic.AtomicBoolean;

/** Private bootstrap, not a document provider and not a public IPC interface. */
public final class DungeonStartupProvider extends ContentProvider {
    private static final String TAG = "DungeonRussian";
    private static final String UNITY_ACTIVITY = "unityplayer.UnityActivity";
    private static final AtomicBoolean started = new AtomicBoolean();
    private static final long WAIT_MS = 30000L;

    @Override public boolean onCreate() {
        Context context = getContext();
        if (context == null || !(context.getApplicationContext() instanceof Application)) return false;
        Application app = (Application) context.getApplicationContext();
        if (!"com.GameCoaster.DungeonSquad".equals(app.getPackageName())) return false;
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            private void launch(Activity activity) {
                if (!UNITY_ACTIVITY.equals(activity.getClass().getName()) ||
                    !started.compareAndSet(false, true)) return;
                Thread worker = new Thread(new Runnable() {
                    @Override public void run() { initialize(app); }
                }, "TVG-Dungeon-Locale");
                worker.start();
            }
            @Override public void onActivityPreCreated(Activity activity, Bundle state) { launch(activity); }
            @Override public void onActivityCreated(Activity activity, Bundle state) { launch(activity); }
            @Override public void onActivityResumed(Activity activity) { launch(activity); }
            @Override public void onActivityStarted(Activity activity) {}
            @Override public void onActivityPaused(Activity activity) {}
            @Override public void onActivityStopped(Activity activity) {}
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
            @Override public void onActivityDestroyed(Activity activity) {}
        });
        return true;
    }

    private static void initialize(Context app) {
        try {
            String warning = DungeonLocalization.reload(app);
            if (warning != null) Log.w(TAG, warning);
            long deadline = SystemClock.elapsedRealtime() + WAIT_MS;
            int result;
            do {
                result = DungeonLocalization.installNative(app);
                if (result != 1) {
                    if (result == 0) Log.i(TAG, "Russian localization and language menu hooks installed");
                    else Log.e(TAG, "Localization initialization refused: " + result);
                    return;
                }
                SystemClock.sleep(40);
            } while (SystemClock.elapsedRealtime() < deadline);
            Log.e(TAG, "Unity library did not become available within 30 seconds; restart the game to retry");
        } catch (RuntimeException | LinkageError error) {
            Log.e(TAG, "Localization bootstrap failed; leaving the original game language", error);
        }
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) { throw new UnsupportedOperationException(); }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
