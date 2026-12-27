package video.tertap;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.FutureTask;
import java.util.function.Supplier;

import static android.os.SystemClock.sleep;
import static android.os.SystemClock.uptimeMillis;

/** Independent instrumentation. Use screen coordinates from laid-out views, including the dialog. */
public final class Promo extends Instrumentation {
    private static final String APP = "com.tertap.app";
    private static final String EDITOR = "tertap_editor_view";
    private static final String INPUT = "terminal_toolbar_text_input";
    private final StringBuilder cues = new StringBuilder();
    private Activity activity;
    private UiAutomation automation;
    private long start;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }

    @Override public void onStart() {
        try {
            automation = getUiAutomation();
            activity = startActivitySync(new Intent(Intent.ACTION_MAIN)
                .setClassName(APP, APP + ".TertapActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            waitForIdleSync();
            prepare();
            signal("ready", "ok");
            await("go", 30000);
            start = uptimeMillis();
            shoot();
            signal("cues", cues.toString());
            await("stop", 60000);
            finish(Activity.RESULT_OK, new Bundle());
        } catch (Throwable error) {
            Bundle failure = new Bundle();
            failure.putString("stream", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, failure);
        }
    }

    private void prepare() throws Exception {
        bounds("terminal_toolbar_extra_keys");
        command("raf yeni Öyküler", 0);
        command("yeni Son Vapur", 0);
        command("raf Öyküler", 0);
        command("yazı kitap", 0);
        command("boyut 18", 0);
        type(EDITOR, "# Son Vapur\nİskelede ikimiz kalmıştık. Karşı kıyının sarı ışıkları suya düşüyor, "
            + "her dalgayla biraz daha uzuyordu.\n“Yarın burada olacak mısın?” diye sordu.\n"
            + "Defterimi kapattım. Arasında kuruttuğum çiçeğin ucu dışarıda kalmıştı. "
            + "Onu içeri itmek için kapağı bir daha açtım.\n"
            + "Saat kulesi üçü vurdu. Çaycı, son iki bardağı da tepsisine koyup yanımızdan geçti.\n", 0);
        // Let the last command's transient status clear before recording.
        sleep(4100);
        status("kelime");
    }

    private void shoot() throws Exception {
        sleep(280);
        type(EDITOR, "“Buradayım,” dedim. Vapurun düdüğü çaldı.", 86);
        sleep(800);

        mark("shelf");
        Rect drawer = bounds("drawer_layout");
        swipe(drawer.left + 8, drawer.centerY(), drawer.right - 80, drawer.centerY(), 460);
        sleep(520);
        tap("▸ Diğer");
        sleep(750);
        tap("▸ Öyküler");
        sleep(600);
        tap("▸ 1");
        bounds("▾ 1");
        sleep(1050);
        tap("▾ 1");
        sleep(320);
        Rect panel = bounds("left_drawer");
        int outside = (panel.right + drawer.right) / 2;
        swipe(outside, panel.centerY(), outside, panel.centerY(), 95);
        sleep(600);
        if (ui(() -> find("left_drawer").isShown())) {
            sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            sleep(600);
        }
        if (ui(() -> find("left_drawer").isShown())) throw new AssertionError("Drawer still open");

        mark("guide");
        command("?", 220);
        bounds("~/rehber");
        sleep(950);
        tap("KİTAPLAR");
        sleep(530);
        tap("SAYFA & BÖLÜM");
        sleep(850);
        tap("[ESC]");
        sleep(470);

        mark("tools");
        command("kelime 500", 80);
        status("/500");
        sleep(430);
        command("odak 25", 96);
        status("/500");
        status("24:");
        // Keep the live countdown visible under the closing title.
        sleep(1300);
        mark("end");
    }

    private void command(String text, int delay) throws Exception {
        Rect keys = bounds("terminal_toolbar_extra_keys");
        swipe(keys.left + keys.width()/6, keys.centerY(), keys.right - 90, keys.centerY(), 310);
        sleep(430);
        type(INPUT, text, delay);
        if (delay > 0) sleep(240);
        sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER);
        sleep(410);
        if (!text.equals("?")) bounds("terminal_toolbar_extra_keys");
    }

    // ADB's "input text" cannot reliably encode the Turkish alphabet. Commit
    // through the same InputConnection used by the editor and command EditText.
    private void type(String id, String text, int delay) throws Exception {
        bounds(id);
        InputConnection connection = ui(() -> {
            View view = find(id);
            view.requestFocus();
            return view.onCreateInputConnection(new EditorInfo());
        });
        long next = uptimeMillis();
        for (int i = 0; i < text.length();) {
            int end = delay == 0 ? text.length() : text.offsetByCodePoints(i, 1);
            String piece = text.substring(i, end);
            if (!ui(() -> connection.commitText(piece, 1))) throw new AssertionError("Input: " + id);
            next += delay;
            if (next > uptimeMillis()) sleep(Math.max(0, next - uptimeMillis()));
            i = end;
        }
    }

    private void status(String expected) throws Exception {
        long until = uptimeMillis() + 6000;
        String value;
        do {
            value = ui(() -> ((TextView) find("writer_status")).getText().toString());
            if (value.contains(expected)) return;
            sleep(80);
        } while (uptimeMillis() < until);
        throw new AssertionError("Status: " + value + " (expected " + expected + ")");
    }

    private <T> T ui(Supplier<T> work) throws Exception {
        FutureTask<T> task = new FutureTask<>(work::get);
        runOnMainSync(task);
        return task.get();
    }

    private View find(String key) {
        int id = activity.getResources().getIdentifier(key, "id", APP);
        if (id != 0) return activity.findViewById(id);
        for (View root : WindowInspector.getGlobalWindowViews()) {
            View result = byText(root, key);
            if (result != null) return result;
        }
        return null;
    }

    private View byText(View v, String label) {
        if (!v.isShown()) return null;
        if (v instanceof TextView && label.contentEquals(((TextView) v).getText())) return v;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = byText(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }

    private Rect bounds(String key) throws Exception {
        long until = uptimeMillis() + 5000;
        do {
            Rect r = ui(() -> {
                View view = find(key);
                if (view == null || !view.isShown() || !view.getGlobalVisibleRect(new Rect())) return null;
                int[] xy = new int[2];
                view.getLocationOnScreen(xy);
                return new Rect(xy[0], xy[1], xy[0]+view.getWidth(), xy[1]+view.getHeight());
            });
            if (r != null && r.centerX() >= 0 && r.centerX() < 1080 && r.centerY() < 2400) return r;
            sleep(60);
        } while (uptimeMillis() < until);
        throw new AssertionError("Not visible: " + key);
    }

    private void tap(String key) throws Exception {
        Rect r = bounds(key);
        swipe(r.centerX(), r.centerY(), r.centerX(), r.centerY(), 95);
    }

    private void swipe(int x, int y, int endX, int endY, int ms) {
        long down = uptimeMillis();
        if (start != 0) {
            cues.append("touch ").append(down-start).append(' ').append(ms).append(' ')
                .append(x).append(' ').append(y).append(' ').append(endX).append(' ').append(endY).append('\n');
        }
        event(down, MotionEvent.ACTION_DOWN, x, y);
        while (uptimeMillis() - down < ms) {
            sleep(16);
            float fraction = Math.min(1f, (uptimeMillis() - down) / (float) ms);
            if (x != endX || y != endY) {
                event(down, MotionEvent.ACTION_MOVE, x + fraction*(endX-x), y + fraction*(endY-y));
            }
        }
        event(down, MotionEvent.ACTION_UP, endX, endY);
    }

    private void event(long down, int action, float x, float y) {
        MotionEvent e = MotionEvent.obtain(down, uptimeMillis(), action, x, y, 0);
        e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        boolean sent = automation.injectInputEvent(e, action != MotionEvent.ACTION_MOVE);
        e.recycle();
        if (!sent) throw new AssertionError("Touch injection failed");
    }

    private void mark(String key) {
        cues.append(key).append(' ').append(uptimeMillis()-start).append('\n');
    }

    private void signal(String name, String content) throws Exception {
        File file = new File(activity.getFilesDir(), name);
        Files.write(file.toPath(), content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private void await(String name, long timeout) {
        File file = new File(activity.getFilesDir(), name);
        long until = uptimeMillis() + timeout;
        while (!file.exists() && uptimeMillis() < until) sleep(30);
        if (!file.exists()) throw new AssertionError("Timeout: " + name);
    }
}
