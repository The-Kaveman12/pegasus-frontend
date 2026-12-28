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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;


// Sums up a USB HID report descriptor: what the device says it is, and the size
// of the messages that it sends (input) and accepts (output, feature)
final class HidDescriptor {
    private HidDescriptor() {}

    static String hex(byte[] data, int length) {
        final StringBuilder out = new StringBuilder();
        for (int i = 0; i < length; i++)
            out.append(String.format(Locale.ROOT, "%02x", data[i] & 0xff));
        return out.toString();
    }

    private static String useName(int page, int usage) {
        switch (page << 16 | usage) {
            case 0x010002: return "mouse";
            case 0x010004: return "joystick";
            case 0x010005: return "gamepad";
            case 0x010006: return "keyboard";
            case 0x010080: return "system control";
            case 0x0c0001: return "media buttons";
            case 0x0d0004: return "TOUCHSCREEN";
            case 0x0d0005: return "touchpad";
            case 0x0d000e: return "touch settings";
            case 0x0d0022: return "finger";
            default:
                return (page >= 0xff00 ? "vendor specific " : "use ")
                    + String.format(Locale.ROOT, "%04x:%04x", page, usage);
        }
    }

    static List<String> summarize(byte[] data, int length) {
        final List<String> lines = new ArrayList<>();
        final Map<String, Integer> sizes = new TreeMap<>(); // in bits
        final List<int[]> stack = new ArrayList<>();
        int page = 0, bits = 0, count = 0, id = 0, usage = -1;
        long max = 0;
        int depth = 0, fingers = 0;
        boolean contacts = false;

        for (int i = 0; i < length;) {
            final int head = data[i++] & 0xff;
            if (head == 0xfe) { // long item, unused in practice
                i += i < length ? 2 + (data[i] & 0xff) : 0;
                continue;
            }
            final int size = (head & 3) == 3 ? 4 : head & 3;
            if (i + size > length)
                break;
            long value = 0;
            for (int j = 0; j < size; j++)
                value |= (data[i + j] & 0xffL) << (8 * j);
            i += size;

            switch (head & 0xfc) {
                case 0x04: page = (int) value; break;
                case 0x24: max = value; break;
                case 0x74: bits = (int) value; break;
                case 0x84: id = (int) value; break;
                case 0x94: count = (int) value; break;
                case 0xa4: stack.add(new int[] { page, bits, count, id, (int) max }); break;
                case 0xb4:
                    if (!stack.isEmpty()) {
                        final int[] old = stack.remove(stack.size() - 1);
                        page = old[0]; bits = old[1]; count = old[2]; id = old[3]; max = old[4];
                    }
                    break;
                case 0x08:
                    if (usage < 0)
                        usage = size == 4 ? (int) value : page << 16 | (int) value;
                    if ((size == 4 ? (int) value : page << 16 | (int) value) == 0x0d0055)
                        contacts = true;
                    break;
                case 0xa0: // collection
                    if (depth++ == 0)
                        lines.add(useName(usage < 0 ? page : usage >>> 16, usage < 0 ? 0 : usage & 0xffff));
                    else if (usage == 0x0d0022)
                        fingers++;
                    usage = -1;
                    break;
                case 0xc0: depth = Math.max(0, depth - 1); usage = -1; break;
                case 0x80: case 0x90: case 0xb0: {
                    final String type = (head & 0xfc) == 0x80 ? "sends" : (head & 0xfc) == 0x90 ? "accepts, output" : "accepts, feature";
                    final String key = type + " " + id;
                    final Integer old = sizes.get(key);
                    sizes.put(key, (old == null ? 0 : old) + bits * count);
                    if (contacts && (head & 0xfc) == 0xb0)
                        lines.add("most fingers at once: " + max);
                    contacts = false;
                    usage = -1;
                    break;
                }
                default: break;
            }
        }
        if (fingers > 0)
            lines.add("finger slots in a message: " + fingers);
        for (Map.Entry<String, Integer> entry : sizes.entrySet()) {
            final int cut = entry.getKey().lastIndexOf(' ');
            lines.add(entry.getKey().substring(0, cut) + ": message " + entry.getKey().substring(cut + 1)
                + ", " + (entry.getValue() + 7) / 8 + " bytes");
        }
        return lines;
    }
}
