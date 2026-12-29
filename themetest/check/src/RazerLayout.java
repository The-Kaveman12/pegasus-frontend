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


// Asks the controller what each of its buttons is set to
final class RazerLayout {
    private static final int PROFILES = 3;
    private static final int LAST_BUTTON = 0x40;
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
        for (int profile = 1; profile <= PROFILES; profile++) {
            int found = 0, refused = 0, missing = 0;
            final StringBuilder lines = new StringBuilder();
            for (int button = 0; button <= LAST_BUTTON; button++) {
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
        return out.toString();
    }
}
