package org.pegasus_frontend.android;
// stand-in for the controller, tests only. Its memory survives the app, as the real one does
class FakePart implements RazerTalk.Channel {
    private final android.content.SharedPreferences m; private byte[] m_reply = new byte[90];
    FakePart(android.content.Context c) { m = c.getSharedPreferences("fake", 0); }
    public int send(byte[] q) { if (!RazerTalk.isAllowed(q)) return -1; m_reply = q.clone(); m_reply[0] = 2; int c = (q[6] & 255) << 8 | q[7] & 255;
        if (c == 0x0504) { m.edit().putInt("p", q[8]).commit(); android.util.Log.i("FakePart", "profile " + q[8]); }
        if (c == 0x0584) m_reply[8] = (byte) m.getInt("p", 1);
        if (c == 0x020c) { String h = ""; for (int i = 8; i < 18; i++) h += String.format("%02x", q[i]); m.edit().putString("a", h).commit(); android.util.Log.i("FakePart", "A " + h); }
        if (c == 0x028c && q[9] != 0x20) { m_reply[11] = 0x10; m_reply[13] = q[9]; }
        if (c == 0x028c && q[9] == 0x20 && q[8] == 3) { String h = m.getString("a", "032000130501180f3bfa"); for (int i = 0; i < 10; i++) m_reply[8 + i] = (byte) Integer.parseInt(h.substring(2 * i, 2 * i + 2), 16); }
        if (c >= 0x0280 && c <= 0x02ff && c != 0x028c && c != 0x0291 || c >= 0x0c80) m_reply[0] = 5;
        if (c == 0x0291) { if (q[9] == 0 || q[9] == 1) m_reply[12] = (byte) (0x40 + q[9]); else m_reply[0] = 3; }
        return 90; }
    public int receive(byte[] d) { System.arraycopy(m_reply, 0, d, 0, 90); return 90; }
    public void pause(int ms) throws InterruptedException { Thread.sleep(ms); }
}
