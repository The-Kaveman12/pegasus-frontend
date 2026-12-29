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

import java.util.Locale;


// Asks the controller what each of its controls is set to in the touch profile
final class RazerLayout {
    // All others were seen to be refused
    private static final int FIRST_BUTTON = 0x10;
    private static final int LAST_BUTTON = 0x3b;
    private static final int MAX_SILENT = 5;

    private RazerLayout() {}

    private static String values(byte[] data) {
        int end = 8 + Math.min(data[5] & 0xff, 80);
        for (int i = end; i < 88; i++) {
            if (data[i] != 0)
                end = i + 1; // more than announced
        }
        final StringBuilder out = new StringBuilder();
        for (int i = 10; i < end; i++)
            out.append(String.format(Locale.ROOT, " %02x", data[i] & 0xff));
        return out.toString();
    }

    static String read(RazerTalk.Channel channel) throws InterruptedException {
        final StringBuilder out = new StringBuilder();
        final byte[] data = new byte[RazerReply.SIZE];
        int silent = 0;
        {
            final int profile = RazerTalk.TOUCH_PROFILE;
            int found = 0, refused = 0, missing = 0;
            final StringBuilder lines = new StringBuilder();
            for (int button = FIRST_BUTTON; button <= LAST_BUTTON; button++) {
                if (!RazerTalk.ask(channel, RazerTalk.readButton(profile, button), 2, data)) {
                    missing++;
                    if (++silent >= MAX_SILENT) {
                        out.append(lines).append("    stopped at profile ").append(profile).append(", button ")
                            .append(String.format(Locale.ROOT, "%02x", button))
                            .append(": the controller does not answer\n");
                        return out.toString();
                    }
                    continue;
                }
                silent = 0;
                if ((data[0] & 0xff) != 2) {
                    refused++;
                    continue;
                }
                found++;
                lines.append("    ").append(String.format(Locale.ROOT, "%02x:", button)).append(values(data)).append('\n');
            }
            out.append("  profile ").append(profile).append(": ").append(found).append(" buttons, ")
                .append(refused).append(" refused, ").append(missing).append(" without answer\n").append(lines);
        }
        for (int stick = RazerTalk.LEFT_STICK; stick <= RazerTalk.RIGHT_STICK; stick++) {
            final String name = stick == RazerTalk.LEFT_STICK ? "left stick" : "right stick";
            final boolean ok = RazerTalk.ask(channel, RazerTalk.readStick(stick), 2, data) && data[0] == 2;
            out.append("    ").append(name).append(':').append(ok ? values(data) : " no answer").append('\n');
            for (int id : RazerTalk.STICK_VALUES) {
                final boolean good = RazerTalk.ask(channel, RazerTalk.readStickValue(id, stick), 2, data) && data[0] == 2;
                out.append("    ").append(name).append(' ').append(Integer.toHexString(id)).append(':')
                    .append(good ? values(data) : " no answer").append('\n');
            }
        }
        // The same settings as a list, which can hold more than the buttons above
        for (int first : new int[] { 0, 9, 18 }) {
            final boolean ok = RazerTalk.ask(channel, RazerTalk.readPage(first), 2, data) && data[0] == 2;
            out.append("    records from ").append(first).append(':').append(ok ? values(data) : " no answer").append('\n');
        }
        // After another command, so that no older answer can be taken for these
        for (int i = 0; i < 2; i++) {
            final boolean ok = RazerTalk.ask(channel, RazerTalk.readAim(i == 1), 2, data);
            out.append("    ").append(i == 1 ? "right stick" : "button 20").append(" for aiming:")
                .append(!ok ? " no answer" : data[0] == 2 ? values(data) : " refused, answer " + data[0]).append('\n');
        }
        final boolean answered = RazerTalk.ask(channel, RazerTalk.readCameraValue(), 2, data);
        out.append("    camera value 82 15:").append(!answered ? " no answer"
            : data[0] == 2 ? values(data) : " refused, answer " + data[0]).append('\n');
        out.append("    profile in use: ").append(RazerTalk.currentProfile(channel)).append('\n');
        return out.toString();
    }

    // The lines that are different, both the old and the new one
    static String changes(String before, String after) {
        // without what was noted about its own changes
        final int end = before.indexOf("  changed since");
        final java.util.List<String> old = java.util.Arrays.asList((end < 0 ? before : before.substring(0, end)).split("\n"));
        final java.util.List<String> now = java.util.Arrays.asList(after.split("\n"));
        final StringBuilder out = new StringBuilder();
        for (String line : now) {
            final int name = line.indexOf(':');
            if (!line.startsWith("    ") || name < 0 || old.contains(line))
                continue;
            out.append(line).append("  (before");
            boolean found = false;
            for (String other : old) {
                if (other.startsWith(line.substring(0, name + 1))) {
                    out.append(other.substring(name + 1));
                    found = true;
                }
            }
            out.append(found ? ")" : " unknown)").append('\n');
        }
        return out.toString();
    }
}
