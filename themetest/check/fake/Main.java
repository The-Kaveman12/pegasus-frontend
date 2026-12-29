package com.razer.bianca;
import android.app.*; import android.content.*; import android.os.*; import android.view.*; import android.widget.*;
// stand-in for an app that sends a list of messages and then starts a game
public class Main extends Activity {
    int page = 0;
    void send(String hex) { getContentResolver().call(android.net.Uri.parse("content://fake.kishi"), "m", hex, null); SystemClock.sleep(28); }
    protected void onCreate(Bundle b) { super.onCreate(b); final TextView v = new TextView(this); v.setTextSize(40); v.setText("page 1"); setContentView(v);
        new Thread(() -> { send("020000000001000403"); send("0200000000030086"); }).start();
        v.setOnTouchListener((w, e) -> { if (e.getAction() != MotionEvent.ACTION_UP) return true; float x = e.getX() / w.getWidth(), y = e.getY() / w.getHeight();
            android.util.Log.i("FakeCortex", "touch " + x + " " + y);
            if (page == 0 && x > .6 && y < .4) { page = 1; v.setText("page 2"); } else if (page == 1 && x < .4 && y > .6) { page = 2; v.setText("starting"); new Thread(this::play).start(); } return true; }); }
    void play() { SystemClock.sleep(200); send("02000000000200810202");
        for (int i = 0; i < 20; i++) send(String.format("0200000000 0a020c03%02x001305%04x%04xfa", 0x20 + i, 100 + i, 200 + i).replace(" ", ""));
        send("02000000000c021203010013050280026bfa"); send("02000000000c0212030200130504380" + "7f4fa"); send("020000000050050403");
        startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
}
