package org.pegasus_frontend.android;
// stand-in for the controller, tests only. Its memory survives the app, as the real one does
class FakePart implements RazerTalk.Channel {
    private final android.content.SharedPreferences m; private byte[] m_reply = new byte[90];
    FakePart(android.content.Context c) { m = c.getSharedPreferences("fake", 0); if (!m.contains("s1")) { android.content.SharedPreferences.Editor e = m.edit(); for (int b : RazerTalk.BUTTONS) e.putString("b" + b, String.format("03%02x00%s050064%04xfa", b, b != 0x11 ? "13" : "00", b * 10)); e.putString("s1", "030100130c0265022dfa011b011b000000").putString("s2", "030200130c04230c86fa04000800020000").commit(); } }
    public int send(byte[] q) { if (!RazerTalk.isAllowed(q)) throw new RuntimeException("not allowed"); m_reply = q.clone(); m_reply[0] = 2; int c = (q[6] & 255) << 8 | q[7] & 255; String k = (q[6] == 0x0c ? "s" : "b") + q[9];
        if (c == 0x0504) m.edit().putInt("p", q[8]).commit();
        if (c == 0x0584) m_reply[8] = (byte) m.getInt("p", 1);
        if (c == 0x020c && q[11] == 0) { m_reply[0] = 4; return 90; }
        if (c == 0x020c || c == 0x0c09) { String h = ""; for (int i = 8; i < 8 + q[5]; i++) h += String.format("%02x", q[i]); m.edit().putString(k, h).commit(); }
        if (c == 0x0c89 || c == 0x028c && q[8] == 3) { String h = m.getString(k, ""); if (h.isEmpty()) m_reply[0] = 3; for (int i = 0; i < h.length() / 2; i++) m_reply[8 + i] = (byte) Integer.parseInt(h.substring(2 * i, 2 * i + 2), 16); }
        if (c == 0x028c && q[8] == 1) m_reply[13] = q[9];
        return 90; }
    public int receive(byte[] d) { System.arraycopy(m_reply, 0, d, 0, 90); return 90; }
    public void pause(int ms) throws InterruptedException { Thread.sleep(ms / 3); }
}
