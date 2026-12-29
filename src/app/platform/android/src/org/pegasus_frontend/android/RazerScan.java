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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;


// Looks for settings that are stored in the controller, by asking the questions
// that Razer's format allows: commands from 80 up only read. Only the groups 02
// and 0c are asked, and the normal buttons are compared before and after
final class RazerScan {
    private static final int[] GROUPS = { 0x02, 0x0c };
    private static final int MAX_SILENT = 8;
    private static final int[] SIZES = { 10, 80, 2 };
    private static final int CONTROLS = 12;

    // The question as text, and the values of the answer
    final Map<String, String> found = new LinkedHashMap<>();
    // What was noticed on the way
    final List<String> notes = new ArrayList<>();
    boolean complete = false;

    private final RazerTalk.Channel m_channel;
    private int m_silent = 0;

    RazerScan(RazerTalk.Channel channel) {
        m_channel = channel;
    }

    private static final class Stopped extends Exception {
        private static final long serialVersionUID = 1;
        Stopped(String message) {
            super(message);
        }
    }

    private static String trimmed(byte[] data) {
        int end = 88;
        while (end > 8 && data[end - 1] == 0)
            end--;
        return RazerReply.hex(Arrays.copyOfRange(data, 8, end), end - 8);
    }

    // The status of the answer, 0 if there was none
    private int ask(int group, int id, int size, int control, byte[] data) throws InterruptedException, Stopped {
        if (!RazerTalk.askLoosely(m_channel, RazerTalk.scanQuestion(group, id, size, RazerTalk.TOUCH_PROFILE, control), data)) {
            if (++m_silent >= MAX_SILENT)
                throw new Stopped(String.format(Locale.ROOT, "stopped at %02x/%02x, the controller does not answer", group, id));
            return 0;
        }
        m_silent = 0;
        final int status = data[0] & 0xff;
        if (status == 2) {
            found.put(String.format(Locale.ROOT, "%02x/%02x size %d, 03 %02x", group, id, size, control),
                (data[5] & 0xff) + ": " + trimmed(data));
        }
        return status;
    }

    private String normalButtons() throws InterruptedException {
        final StringBuilder out = new StringBuilder();
        final byte[] data = new byte[RazerReply.SIZE];
        for (int button = 0x10; button <= 0x3b; button++) {
            if (RazerTalk.ask(m_channel, RazerTalk.readButton(RazerTalk.NORMAL_PROFILE, button), 2, data) && data[0] == 2)
                out.append(trimmed(data)).append(' ');
        }
        return out.toString();
    }

    void run() throws InterruptedException {
        final byte[] data = new byte[RazerReply.SIZE];
        final String before = normalButtons();
        if (before.isEmpty()) {
            notes.add("not started, the normal buttons could not be read");
            return;
        }
        try {
            for (int group : GROUPS) {
                final StringBuilder known = new StringBuilder();
                for (int id = 0x80; id <= 0xff; id++) {
                    boolean any = false;
                    for (int size : SIZES) {
                        final int status = ask(group, id, size, 0, data);
                        if (status == 5 || status == 0)
                            break; // not known to the controller
                        any = true;
                    }
                    if (!any)
                        continue;
                    int good = 0;
                    for (int size : SIZES) {
                        for (int control = 0; control < CONTROLS; control++)
                            good += control > 0 && ask(group, id, size, control, data) == 2 ? 1 : 0;
                    }
                    // Controls can have any number. Not needed for 02/8c, which has
                    // been read, and if the number makes no difference
                    final java.util.Set<String> different = new java.util.HashSet<>();
                    for (int control = 0; control < CONTROLS; control++)
                        different.add(String.valueOf(found.get(String.format(Locale.ROOT, "%02x/%02x size 10, 03 %02x", group, id, control))));
                    if ((group != 0x02 || id != 0x8c) && (different.size() > 1 || different.contains("null"))) {
                        for (int control = CONTROLS; control <= 0xff; control++)
                            good += ask(group, id, 10, control, data) == 2 ? 1 : 0;
                    }
                    known.append(String.format(Locale.ROOT, " %02x (%d)", id, good));
                }
                notes.add(String.format(Locale.ROOT, "group %02x knows:%s", group, known.length() > 0 ? known : " nothing"));
            }
            complete = true;
        }
        catch (Stopped e) {
            notes.add(e.getMessage());
        }
        final String after = normalButtons();
        notes.add(after.equals(before) ? "normal buttons unchanged"
            : after.isEmpty() ? "normal buttons could not be checked again" : "NORMAL BUTTONS CHANGED\n    before " + before + "\n    after " + after);
        notes.add("profile in use " + RazerTalk.currentProfile(m_channel));
    }

    // `last` is the result of the scan before, or empty
    String report(Map<String, String> last) {
        final StringBuilder out = new StringBuilder();
        for (String note : notes)
            out.append("    ").append(note).append('\n');
        if (!last.isEmpty()) {
            out.append("    changed since the scan before:\n");
            for (Map.Entry<String, String> entry : found.entrySet()) {
                final String old = last.get(entry.getKey());
                if (!entry.getValue().equals(old))
                    out.append("    ").append(entry.getKey()).append(" = ").append(old).append(" -> ").append(entry.getValue()).append('\n');
            }
        }
        // The same answer to several questions is listed once
        final Map<String, StringBuilder> answers = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : found.entrySet()) {
            final String key = entry.getKey().substring(0, 5) + " " + entry.getValue();
            if (!answers.containsKey(key))
                answers.put(key, new StringBuilder(entry.getKey()));
            else
                answers.get(key).append(" +").append(entry.getKey().substring(entry.getKey().indexOf("size ") + 5).replace(", 03 ", "/"));
        }
        out.append("    all answers:\n");
        for (Map.Entry<String, StringBuilder> entry : answers.entrySet())
            out.append("    ").append(entry.getValue()).append(" = ").append(entry.getKey().substring(6)).append('\n');
        return out.toString();
    }
}
