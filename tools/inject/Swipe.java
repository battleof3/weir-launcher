import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.lang.reflect.Method;

/**
 * Task 031 E: one touch with exact times, and a letter, sent from the shell, so that release builds can be measured without asking
 * them anything. Prints its own times in ms of the uptime clock, the one the frame records use. Built and run by tools/open_bench.py:
 *
 *   Swipe WIDTH_FAR X Y0 T1,Y1 [T2,Y2 ...] [letter=far|up|none] [letters=N]
 *
 * The finger goes down at (X, Y0) and is at Y1 after T1 ms, and so on, with a move every 8 ms. "far" is the time of the first event
 * more than WIDTH_FAR px from the start. "letters" sends that many, from a on, right after the lift without a pause. The letter is sent 20 ms after that event or after the lift; "typed" is when its receiver was done with it.
 */
public final class Swipe {
    private static Object manager; private static Method inject;

    private static boolean send(InputEvent e, int mode) throws Exception { return (Boolean) inject.invoke(manager, e, mode); }

    private static void touch(int action, long down, long now, float x, float y) throws Exception {
        MotionEvent e = MotionEvent.obtain(down, now, action, x, y, action == MotionEvent.ACTION_UP ? 0f : 1f, 1f, 0, 1f, 1f, 0, 0);
        e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        send(e, 0);
        e.recycle();
    }

    private static void letter(long at) {
        try {
            long wait = at - SystemClock.uptimeMillis();
            if (wait > 0) Thread.sleep(wait);
            long t = SystemClock.uptimeMillis();
            KeyEvent d = new KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD);
            boolean ok = send(d, 2);
            long done = SystemClock.uptimeMillis();
            send(KeyEvent.changeAction(d, KeyEvent.ACTION_UP), 2);
            System.out.println("sent " + t + "\ntyped " + (ok ? done : -1));
        } catch (Exception e) { System.out.println("typed -1"); }
    }

    public static void main(String[] a) throws Exception {
        Class<?> c = Class.forName("android.hardware.input.InputManagerGlobal");
        manager = c.getMethod("getInstance").invoke(null);
        inject = c.getMethod("injectInputEvent", InputEvent.class, int.class);
        float limit = Float.parseFloat(a[0]), x = Float.parseFloat(a[1]), y0 = Float.parseFloat(a[2]);
        String letter = "none"; int n = 0, letters = 0; float[] t = new float[a.length], y = new float[a.length];
        t[0] = 0; y[0] = y0;
        for (int i = 3; i < a.length; i++) {
            if (a[i].startsWith("letter=")) { letter = a[i].substring(7); continue; }
            if (a[i].startsWith("letters=")) { letters = Integer.parseInt(a[i].substring(8)); continue; }
            String[] p = a[i].split(","); n++; t[n] = Float.parseFloat(p[0]); y[n] = Float.parseFloat(p[1]);
        }
        final long down = SystemClock.uptimeMillis();
        touch(MotionEvent.ACTION_DOWN, down, down, x, y0);
        long far = 0; Thread typing = null; int k = 1; float at = y0;
        for (long next = down + 8; ; next += 8) {
            long wait = next - SystemClock.uptimeMillis();
            if (wait > 0) Thread.sleep(wait);
            long now = SystemClock.uptimeMillis(); float s = Math.min(now - down, t[n]);
            while (k < n && s > t[k]) k++;
            at = y[k - 1] + (y[k] - y[k - 1]) * (s - t[k - 1]) / Math.max(1f, t[k] - t[k - 1]);
            touch(MotionEvent.ACTION_MOVE, down, now, x, at);
            if (far == 0 && Math.abs(at - y0) > limit) {
                far = now;
                if (letter.equals("far")) { final long w = now + 20; typing = new Thread(() -> letter(w)); typing.start(); }
            }
            if (s >= t[n]) break;
        }
        long up = SystemClock.uptimeMillis();
        touch(MotionEvent.ACTION_UP, down, up, x, at);
        for (int i = 0; i < letters; i++) {
            long t0 = SystemClock.uptimeMillis();
            KeyEvent d = new KeyEvent(t0, t0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A + i, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD);
            send(d, 0); send(KeyEvent.changeAction(d, KeyEvent.ACTION_UP), 0);
        }
        if (letter.equals("up")) letter(up + 20);
        if (typing != null) typing.join();
        System.out.println("down " + down + "\nfar " + far + "\nup " + up);
        System.exit(0);
    }
}
