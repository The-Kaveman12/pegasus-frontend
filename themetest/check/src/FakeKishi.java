package org.pegasus_frontend.android;
import android.content.*; import android.net.Uri; import android.os.Bundle; import android.database.Cursor;
// tests only: remembers the last message
public class FakeKishi extends ContentProvider {
    static volatile byte[] last = new byte[90]; static int count = 0;
    public Bundle call(String m, String hex, Bundle b) { byte[] d = new byte[90]; for (int i = 0; i < hex.length() / 2; i++) d[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16); last = d; return null; }
    public boolean onCreate() { return true; } public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; } public String getType(Uri u) { return null; }
    public Uri insert(Uri u, ContentValues v) { return null; } public int delete(Uri u, String s, String[] a) { return 0; } public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
    static class Part implements RazerTalk.Channel { public int send(byte[] q) { throw new RuntimeException("sent something"); } public int receive(byte[] d) { System.arraycopy(last, 0, d, 0, 90); return 90; } public void pause(int ms) throws InterruptedException { Thread.sleep(ms); } }
}
