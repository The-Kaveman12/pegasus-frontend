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


// Looks for the settings of the sticks. The command 02/8a gives a page of nine
// records, and the left stick was seen right after the record of the last button.
// This only reads, and the normal buttons are compared before and after
final class RazerScan {
    private static final int MAX_SILENT = 3;
    private static final int PAGE = 0x028a;
    private static final int OTHER_PAGE = 0x028e;

    // The question as text, and the values of the answer
    final Map<String, String> found = new LinkedHashMap<>();
    // What was noticed on the way
    final List<String> notes = new ArrayList<>();
    // Why it ended early, or null
    String problem = null;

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
    private int ask(int command, int size, int profile, int second, int third) throws InterruptedException, Stopped {
        final byte[] data = new byte[RazerReply.SIZE];
        final byte[] question = RazerTalk.scanQuestion(command, size, profile, second, third);
        final String name = String.format(Locale.ROOT, "%02x/%02x %02x %02x %02x", command >> 8, command & 0xff, profile, second, third);
        if (!RazerTalk.askLoosely(m_channel, question, data)) {
            if (++m_silent >= MAX_SILENT)
                throw new Stopped("the controller stopped answering at " + name);
            return 0;
        }
        m_silent = 0;
        final int status = data[0] & 0xff;
        final String answer = trimmed(data);
        // Not useful if it only repeats the question
        if (status == 2 && !answer.equals(trimmed(question)))
            found.put(name, answer);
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

    private void questions() throws InterruptedException, Stopped {
        final int touch = RazerTalk.TOUCH_PROFILE;
        // The list of controls, then all their records
        ask(0x0284, 80, touch, 0, 0);
        for (int first : new int[] { 0, 9, 18, 19 })
            ask(PAGE, 80, touch, first, 0);
        ask(PAGE, 80, RazerTalk.NORMAL_PROFILE, 19, 0);
        for (int first : new int[] { 0, 8, 9, 16, 18, 19 })
            ask(OTHER_PAGE, 80, touch, 0, first);
        ask(0x0c8b, 1, 0, 0, 0);

        // Commands that exist, but want something else
        final StringBuilder good = new StringBuilder(), refused = new StringBuilder();
        for (int id = 0x80; id <= 0x9f; id++) {
            if (id == 0x84 || id == 0x8a || id == 0x8c || id == 0x8e)
                continue;
            final int status = ask(0x0200 | id, 10, touch, 0, 0);
            if (status == 0 || status == 5)
                continue;
            (status == 2 ? good : refused).append(String.format(Locale.ROOT, " %02x", id));
            for (int control = 1; control <= 0x3f; control++)
                ask(0x0200 | id, 10, touch, control, 0);
        }
        notes.add("other commands in 02: accepted" + (good.length() > 0 ? good : " none") + ", refused" + (refused.length() > 0 ? refused : " none"));
    }

    void run() throws InterruptedException {
        final String before = normalButtons();
        if (before.isEmpty()) {
            problem = "the controller does not answer";
            return;
        }
        try {
            questions();
        }
        catch (Stopped e) {
            problem = e.getMessage();
        }
        final String after = normalButtons();
        notes.add(after.equals(before) ? "normal buttons unchanged"
            : after.isEmpty() ? "normal buttons could not be checked again"
            : "NORMAL BUTTONS CHANGED\n    before " + before + "\n    after " + after);
        notes.add("profile in use " + RazerTalk.currentProfile(m_channel));
    }

    // Lines for the questions that have another answer than before
    List<String> changes(Map<String, String> last) {
        final List<String> out = new ArrayList<>();
        for (Map.Entry<String, String> entry : found.entrySet()) {
            final String old = last.get(entry.getKey());
            if (old != null && !old.equals(entry.getValue()))
                out.add(entry.getKey() + "\n      was " + old + "\n      now " + entry.getValue());
        }
        return out;
    }

    // The records with a touch, for example "01 at 11.9% 74.7%"
    private static String touches(String page) {
        final StringBuilder out = new StringBuilder();
        for (int i = 4; i + 16 <= page.length(); i += 16) {
            if (!page.startsWith("1305", i + 2))
                continue;
            final int x = Integer.parseInt(page.substring(i + 6, i + 10), 16);
            final int y = Integer.parseInt(page.substring(i + 10, i + 14), 16);
            out.append(String.format(Locale.ROOT, "%s%s at %.1f%% from the left, %.1f%% from the top", out.length() > 0 ? "; " : "",
                page.substring(i, i + 2), y * 100.0 / RazerTalk.MAX_Y, 100 - x * 100.0 / RazerTalk.MAX_X));
        }
        return out.toString();
    }

    String report(Map<String, String> last) {
        final StringBuilder out = new StringBuilder();
        if (problem != null)
            out.append("    stopped early: ").append(problem).append('\n');
        for (String note : notes)
            out.append("    ").append(note).append('\n');
        if (!last.isEmpty()) {
            final List<String> changes = changes(last);
            out.append("    changed since the scan before: ").append(changes.isEmpty() ? "nothing" : "").append('\n');
            for (String line : changes)
                out.append("    ").append(line).append('\n');
        }
        out.append("    answers:\n");
        for (Map.Entry<String, String> entry : found.entrySet()) {
            out.append("    ").append(entry.getKey()).append(" = ").append(entry.getValue()).append('\n');
            final String touches = entry.getKey().startsWith("02/8a") ? touches(entry.getValue()) : "";
            if (!touches.isEmpty())
                out.append("      touch ").append(touches).append('\n');
        }
        return out.toString();
    }
}
