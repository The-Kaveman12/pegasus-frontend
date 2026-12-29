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


// What the controller has stored, to see if a command changed something else
final class RazerState {
    private RazerState() {}

    // Name and values, or null if something did not answer
    static Map<String, String> read(RazerTalk.Channel channel) throws InterruptedException {
        final Map<String, byte[]> questions = new LinkedHashMap<>();
        for (int first : new int[] { 0, 9, 18 })
            questions.put("records from " + first, RazerTalk.readPage(first));
        questions.put("left stick", RazerTalk.readStick(RazerTalk.LEFT_STICK));
        questions.put("right stick", RazerTalk.readStick(RazerTalk.RIGHT_STICK));
        questions.put("aiming, right stick", RazerTalk.readAim(true));
        questions.put("aiming, button 20", RazerTalk.readAim(false));
        for (int button = 0x10; button <= 0x3b; button++)
            questions.put("normal button " + Integer.toHexString(button), RazerTalk.readButton(RazerTalk.NORMAL_PROFILE, button));

        final Map<String, String> out = new LinkedHashMap<>();
        final byte[] data = new byte[RazerReply.SIZE];
        for (Map.Entry<String, byte[]> entry : questions.entrySet()) {
            // the third value tells aiming apart from the usual setting
            if (!RazerTalk.ask(channel, entry.getValue(), entry.getKey().startsWith("aiming") ? 3 : 2, data))
                return null;
            // not every number is a button
            out.put(entry.getKey(), data[0] == 2 ? RazerReply.hex(Arrays.copyOfRange(data, 8, 88), 80) : "refused");
        }
        out.put("profile in use", String.valueOf(RazerTalk.currentProfile(channel)));
        return out;
    }

    static List<String> changes(Map<String, String> before, Map<String, String> after) {
        final List<String> out = new ArrayList<>();
        for (Map.Entry<String, String> entry : before.entrySet()) {
            if (!entry.getValue().equals(after.get(entry.getKey())))
                out.add(entry.getKey());
        }
        return out;
    }

    // Writes the values that are already there. True if that was accepted and
    // changed nothing
    static boolean rehearse(RazerTalk.Channel channel, List<byte[]> settings, List<String> notes) throws InterruptedException {
        final Map<String, String> before = read(channel);
        if (before == null) {
            notes.add("not everything could be read before, so nothing was written");
            return false;
        }
        for (byte[] setting : settings) {
            final int status = RazerTalk.send(channel, setting);
            if (status != 2) {
                notes.add("writing back " + RazerReply.hex(setting, setting.length) + ": NOT accepted, answer " + status);
                return false;
            }
        }
        final Map<String, String> after = read(channel);
        if (after == null) {
            notes.add("the controller could not be read after writing the same values back");
            return false;
        }
        final List<String> changes = changes(before, after);
        for (String name : changes)
            notes.add("CHANGED " + name + "\n      was " + before.get(name) + "\n      now " + after.get(name));
        if (changes.isEmpty())
            notes.add("wrote " + settings.size() + " settings back as they were, nothing changed");
        return changes.isEmpty();
    }
}
