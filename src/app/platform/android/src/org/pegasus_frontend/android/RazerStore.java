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
import java.util.Map;


// Changes the touch layout of the controller for a while. What was there before
// is saved first, so that it can be put back even if the app was closed
final class RazerStore {
    interface Memory {
        String get(String key); // never null
        boolean set(String key, String value); // true once it is really saved
    }

    static final String OLD = "old_layout";
    static final String MINE = "my_layout";

    private final Memory m_memory;
    private final List<String> m_notes;

    RazerStore(Memory memory, List<String> notes) {
        m_memory = memory;
        m_notes = notes;
    }

    private static String hex(byte[] data) {
        return data == null ? "no answer" : RazerReply.hex(data, data.length);
    }

    private static byte[] bytes(String text) {
        final byte[] out = new byte[text.length() / 2];
        for (int i = 0; i < out.length; i++)
            out[i] = (byte) Integer.parseInt(text.substring(2 * i, 2 * i + 2), 16);
        return out;
    }

    // Settings by the start of their text, which is the profile and control, and
    // the size as sticks and buttons could have the same number
    private static String key(String setting) {
        return setting.length() + "/" + setting.substring(0, 4);
    }

    private Map<String, String> load(String name) {
        final Map<String, String> out = new LinkedHashMap<>();
        for (String setting : m_memory.get(name).split(" ")) {
            if (!setting.isEmpty())
                out.put(key(setting), setting);
        }
        return out;
    }

    private boolean save(String name, Map<String, String> settings) {
        final StringBuilder out = new StringBuilder();
        for (String setting : settings.values())
            out.append(setting).append(' ');
        return m_memory.set(name, out.toString().trim());
    }

    boolean isChanged() {
        return !m_memory.get(OLD).isEmpty();
    }

    // Buttons without a touch. The controller does not accept that they are
    // written, so they could not be put back and are left alone
    final List<Integer> unused = new ArrayList<>();

    // Saves the layout, and checks that it can be put back
    boolean take(RazerTalk.Channel channel) throws InterruptedException {
        final List<byte[]> settings = new ArrayList<>();
        final Map<String, String> old = new LinkedHashMap<>();
        for (int i = 0; i < RazerTalk.BUTTONS.length + 2; i++) {
            final boolean stick = i >= RazerTalk.BUTTONS.length;
            final int id = stick ? i - RazerTalk.BUTTONS.length + 1 : RazerTalk.BUTTONS[i];
            final byte[] setting = RazerTalk.currentSetting(channel, stick, id);
            if (!stick && setting != null && setting[3] == 0) {
                unused.add(id);
                continue;
            }
            if (setting == null || !RazerTalk.isWritable(setting)) {
                m_notes.add((stick ? "stick " : "button ") + Integer.toHexString(id) + " is set to " + hex(setting)
                    + ", which could not be put back, so nothing was changed" + (stick ? ". Both sticks have to be mapped" : ""));
                return false;
            }
            settings.add(setting);
            old.put(key(hex(setting)), hex(setting));
        }
        if (!RazerState.rehearse(channel, settings, m_notes))
            return false;
        if (!m_memory.set(MINE, "") || !save(OLD, old)) {
            m_notes.add("the old layout could not be saved, so nothing was changed");
            return false;
        }
        return true;
    }

    // Only for controls that were saved before
    boolean put(RazerTalk.Channel channel, byte[] setting) throws InterruptedException {
        final String text = hex(setting);
        final Map<String, String> mine = load(MINE);
        if (!load(OLD).containsKey(key(text)))
            return false;
        // noted before it is written, as this could be interrupted at any time
        mine.put(key(text), text);
        if (!save(MINE, mine))
            return false;
        final boolean ok = RazerTalk.write(channel, setting);
        if (!ok)
            m_notes.add("writing " + text + ": NOT accepted");
        return ok;
    }

    // True if there is nothing (more) to put back
    boolean putBack(RazerTalk.Channel channel) throws InterruptedException {
        final Map<String, String> old = load(OLD), mine = load(MINE);
        int back = 0, same = 0, other = 0, failed = 0;
        for (Map.Entry<String, String> entry : old.entrySet()) {
            final byte[] setting = bytes(entry.getValue());
            final byte[] now = RazerTalk.currentSetting(channel, setting);
            if (now == null)
                failed++;
            else if (Arrays.equals(now, setting))
                same++;
            else if (!mine.containsKey(entry.getKey()))
                other++; // not changed here
            else if (RazerTalk.write(channel, setting))
                back++;
            else
                failed++;
        }
        if (!old.isEmpty())
            m_notes.add("old layout: " + back + " put back, " + same + " already right"
                + (other > 0 ? ", " + other + " changed by something else" : "") + (failed > 0 ? ", " + failed + " FAILED" : ""));
        return failed == 0 && m_memory.set(OLD, "") && m_memory.set(MINE, "");
    }
}
