// Pegasus Frontend
// Copyright (C) 2017-2021  Mátyás Mustoha
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program. If not, see <http://www.gnu.org/licenses/>.


package org.pegasus_frontend.android;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;


// Collects the replies of a controller over time, and skips the repeated ones
final class ReplyLog {
    private static final int MAX_LINES = 600;

    private final List<String> m_lines = new ArrayList<>();
    private byte[] m_last = null;
    private int m_checks = 0;
    private int m_blocked = 0;
    private int m_failed = 0;
    private int m_skipped = 0;
    private long m_blocked_since = -1;
    private long m_now = 0;

    private static String time(long ms) {
        return String.format(Locale.ROOT, "%.3f s", ms / 1000.0);
    }

    private void line(long ms, String text) {
        if (m_lines.size() < MAX_LINES)
            m_lines.add(time(ms) + ": " + text);
        else
            m_skipped++;
    }

    private void endBlock(long ms) {
        // short ones are normal when two apps take turns
        if (m_blocked_since >= 0 && ms - m_blocked_since >= 100)
            line(m_blocked_since, "in use by another app for " + time(ms - m_blocked_since));
        m_blocked_since = -1;
    }

    synchronized void blocked(long ms) {
        m_now = ms;
        m_checks++;
        m_blocked++;
        if (m_blocked_since < 0)
            m_blocked_since = ms;
    }

    synchronized void note(long ms, String text) {
        m_now = ms;
        line(ms, text);
    }

    // Cortex sends this when a game with Virtual Controller comes to the front,
    // and the same with 1 when it leaves
    static boolean isTouchMode(byte[] data, int length) {
        return length == RazerReply.SIZE && data[0] == 2 && data[6] == 0x05 && data[7] == 0x04 && data[8] == 3;
    }

    // Returns true if there was something new
    synchronized boolean reply(long ms, byte[] data, int length) {
        m_now = ms;
        m_checks++;
        endBlock(ms);
        if (length < 0) {
            m_failed++;
            return false;
        }
        final byte[] now = Arrays.copyOf(data, length);
        if (m_last != null && Arrays.equals(m_last, now))
            return false;
        m_last = now;
        line(ms, RazerReply.describeShort(now, length));
        return true;
    }

    synchronized String text() {
        final StringBuilder out = new StringBuilder();
        out.append("  ").append(m_checks).append(" checks in ").append(time(m_now))
            .append(", in use by another app: ").append(m_blocked)
            .append(", no answer: ").append(m_failed).append('\n');
        for (String line : m_lines)
            out.append("  ").append(line).append('\n');
        if (m_blocked_since >= 0 && m_now - m_blocked_since >= 100)
            out.append("  ").append(time(m_blocked_since)).append(": in use by another app until the end\n");
        if (m_skipped > 0)
            out.append("  and ").append(m_skipped).append(" more\n");
        return out.toString();
    }
}
