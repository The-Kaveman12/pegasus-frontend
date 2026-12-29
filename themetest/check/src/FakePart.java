package org.pegasus_frontend.android;
// stand-in for the controller, tests only
class FakePart implements RazerTalk.Channel {
    static int s_profile = 1; private byte[] m_reply = new byte[90];
    public int send(byte[] q) { if (!RazerTalk.isAllowed(q)) return -1; m_reply = q.clone(); m_reply[0] = 2;
        if (q[7] == 4) { s_profile = q[8]; android.util.Log.i("FakePart", "profile " + s_profile); } else m_reply[8] = (byte) s_profile; return 90; }
    public int receive(byte[] d) { System.arraycopy(m_reply, 0, d, 0, 90); return 90; }
    public void pause(int ms) throws InterruptedException { Thread.sleep(ms); }
}
