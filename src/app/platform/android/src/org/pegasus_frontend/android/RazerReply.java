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


// Explains a 90 byte message in the common format of Razer devices: status,
// transaction, remaining packets (2), type, size, class, command, 80 bytes of
// values, checksum, reserved
final class RazerReply {
    static final int SIZE = 90;

    private RazerReply() {}

    static String hex(byte[] data, int length) {
        final StringBuilder out = new StringBuilder();
        for (int i = 0; i < length; i++)
            out.append(String.format(Locale.ROOT, "%02x", data[i] & 0xff));
        return out.toString();
    }

    private static String statusName(int status) {
        switch (status) {
            case 0: return "new";
            case 1: return "busy";
            case 2: return "success";
            case 3: return "failed";
            case 4: return "timeout";
            case 5: return "not supported";
            default: return "unknown";
        }
    }

    // Without the zeros at the end, and without the raw data if all is well
    static String describeShort(byte[] data, int length) {
        final String full = describe(data, length);
        final int raw = full.indexOf(", checksum ok, raw ");
        if (raw < 0)
            return full;
        int end = Math.min(data[5] & 0xff, 80);
        final int count = end;
        while (end > 0 && data[7 + end] == 0)
            end--;
        final StringBuilder out = new StringBuilder(String.format(Locale.ROOT, "%02x/%02x %s, id %02x, %d value(s):",
            data[6] & 0xff, data[7] & 0xff, statusName(data[0] & 0xff), data[1] & 0xff, count));
        for (int i = 0; i < end; i++)
            out.append(String.format(Locale.ROOT, " %02x", data[8 + i] & 0xff));
        if (end < count)
            out.append(" +").append(count - end).append(" zeros");
        // some devices put more into the message than they announce
        for (int i = 8 + count; i < 88; i++) {
            if (data[i] != 0)
                return out + ", raw " + hex(data, length);
        }
        final int left = (data[2] & 0xff) << 8 | data[3] & 0xff;
        return left > 0 ? out + ", " + left + " more to come" : out.toString();
    }

    static String describe(byte[] data, int length) {
        boolean empty = true;
        for (int i = 0; i < length; i++)
            empty &= data[i] == 0;
        if (empty)
            return "empty (" + length + " bytes)";

        final String raw = "raw " + hex(data, length);
        if (length != SIZE)
            return "unusual size, " + length + " bytes, " + raw;

        int sum = 0;
        for (int i = 2; i < 88; i++)
            sum ^= data[i] & 0xff;
        final int count = data[5] & 0xff;
        final StringBuilder values = new StringBuilder();
        for (int i = 0; i < Math.min(count, 80); i++)
            values.append(i > 0 ? " " : "").append(String.format(Locale.ROOT, "%02x", data[8 + i] & 0xff));
        final int status = data[0] & 0xff;
        return String.format(Locale.ROOT, "class %02x, command %02x, status %02x (%s), %d value(s): %s, checksum %s, %s",
            data[6] & 0xff, data[7] & 0xff, status, statusName(status), count,
            count > 0 ? values : "none", sum == (data[88] & 0xff) ? "ok" : "wrong", raw);
    }
}
