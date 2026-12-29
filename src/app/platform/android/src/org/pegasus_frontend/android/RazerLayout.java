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


// Asks the controller what each of its buttons is set to. This is the only
// thing here that sends something to the controller, and it can send just one
// command: 02/8c, which reads the setting of a button
final class RazerLayout {
    interface Channel {
        // both return the number of bytes, or a negative number
        int send(byte[] message);
        int receive(byte[] message);
        void pause(int ms) throws InterruptedException;
    }

    private static final int CLASS = 0x02;
    private static final int READ_BUTTON = 0x8c;
    private static final int VALUES = 10;
    private static final int PROFILES = 3;
    private static final int LAST_BUTTON = 0x40;
    private static final int TRIES = 15;
    private static final int MAX_SILENT = 5;

    private RazerLayout() {}

    static byte[] question(int profile, int button) {
        final byte[] out = new byte[RazerReply.SIZE];
        out[5] = VALUES;
        out[6] = CLASS;
        out[7] = (byte) READ_BUTTON;
        out[8] = (byte) profile;
        out[9] = (byte) button;
        out[88] = (byte) checksum(out);
        return out;
    }

    private static int checksum(byte[] data) {
        int sum = 0;
        for (int i = 2; i < 88; i++)
            sum ^= data[i] & 0xff;
        return sum;
    }

    // Commands that change something have a number below 80
    static boolean isAllowed(byte[] message) {
        return message.length == RazerReply.SIZE
            && message[6] == CLASS && (message[7] & 0xff) == READ_BUTTON
            && message[8] >= 1 && message[8] <= PROFILES
            && (message[88] & 0xff) == checksum(message);
    }

    // The answer to the question in `data`, false if there was none
    private static boolean ask(Channel channel, int profile, int button, byte[] data) throws InterruptedException {
        final byte[] message = question(profile, button);
        if (!isAllowed(message))
            throw new IllegalStateException("not a read command");
        if (channel.send(message) < 0)
            return false;
        for (int i = 0; i < TRIES; i++) {
            channel.pause(i < 5 ? 5 : 20);
            if (channel.receive(data) != RazerReply.SIZE)
                continue;
            final int status = data[0] & 0xff;
            // the previous answer stays until the new one is ready
            if (status >= 2 && data[6] == CLASS && (data[7] & 0xff) == READ_BUTTON
                && data[8] == message[8] && data[9] == message[9])
                return true;
        }
        return false;
    }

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

    static String read(Channel channel) throws InterruptedException {
        final StringBuilder out = new StringBuilder();
        final byte[] data = new byte[RazerReply.SIZE];
        int silent = 0;
        for (int profile = 1; profile <= PROFILES; profile++) {
            int found = 0, refused = 0, missing = 0;
            final StringBuilder lines = new StringBuilder();
            for (int button = 0; button <= LAST_BUTTON; button++) {
                if (!ask(channel, profile, button, data)) {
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
        return out.toString();
    }
}
