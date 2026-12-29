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


// Puts the layout of a game into the controller and switches it between touches
// and normal buttons. Only the touch profile is ever changed
final class TouchSession {
    // What was in the controller before Pegasus changed it for the first time
    static final String FIRST = "first_layout";

    private final RazerTalk.Channel m_channel;
    private final RazerStore.Memory m_memory;
    private final List<String> m_notes;

    TouchSession(RazerTalk.Channel channel, RazerStore.Memory memory, List<String> notes) {
        m_channel = channel;
        m_memory = memory;
        m_notes = notes;
    }

    // The layout that is in the controller now, or null. This changes nothing
    TouchLayout read() throws InterruptedException {
        final TouchLayout out = new TouchLayout();
        for (int i = 0; i < RazerTalk.BUTTONS.length + 2; i++) {
            final boolean stick = i >= RazerTalk.BUTTONS.length;
            final int id = stick ? i - RazerTalk.BUTTONS.length + 1 : RazerTalk.BUTTONS[i];
            final byte[] setting = RazerTalk.currentSetting(m_channel, stick, id);
            if (setting == null) {
                m_notes.add("The controller did not answer for " + TouchLayout.name(TouchLayout.key(stick, id)));
                return null;
            }
            if (RazerTalk.isWritable(setting))
                out.settings.add(setting);
            else
                out.unused.add(TouchLayout.key(stick, id));
        }
        for (int i = 0; i < 2; i++) {
            final boolean stick = i == 0;
            final byte[] setting = RazerTalk.currentAim(m_channel, stick);
            if (setting == null) {
                m_notes.add("The controller did not answer for aiming with A");
                return null;
            }
            if (RazerTalk.isWritable(setting))
                out.settings.add(setting);
            else
                out.unused.add(TouchLayout.key(stick, stick ? RazerTalk.RIGHT_STICK : RazerTalk.AIM_BUTTON) + TouchLayout.AIM);
        }
        if (out.settings.isEmpty()) {
            m_notes.add("There is no touch layout in the controller");
            return null;
        }
        return out;
    }

    private Map<String, String> first() {
        final Map<String, String> out = new LinkedHashMap<>();
        for (String hex : m_memory.get(FIRST).split(" ")) {
            if (!hex.isEmpty())
                out.put(TouchLayout.key(TouchLayout.bytes(hex)), hex);
        }
        return out;
    }

    // Writes what is different. What a control was set to before its first change
    // is saved before anything is written
    private boolean put(List<byte[]> settings, boolean remember, List<String> left_alone) throws InterruptedException {
        final Map<String, String> first = first();
        final List<byte[]> changes = new ArrayList<>();
        final List<String> done = new ArrayList<>();
        for (byte[] setting : settings) {
            final byte[] now = RazerTalk.currentSetting(m_channel, setting);
            if (now == null) {
                m_notes.add("The controller does not answer");
                return false;
            }
            if (RazerTalk.isWritable(now))
                done.add(TouchLayout.name(TouchLayout.key(setting)));
            if (Arrays.equals(now, setting))
                continue;
            // An unused control could not be made unused again, so it stays as it is
            if (!RazerTalk.isWritable(now)) {
                left_alone.add(TouchLayout.name(TouchLayout.key(setting)));
                continue;
            }
            changes.add(setting);
            if (!first.containsKey(TouchLayout.key(now)))
                first.put(TouchLayout.key(now), RazerReply.hex(now, now.length));
        }
        // A has two settings, and one of them is enough
        left_alone.removeAll(done);
        if (remember && !changes.isEmpty()) {
            final StringBuilder text = new StringBuilder();
            for (String hex : first.values())
                text.append(hex).append(' ');
            if (!m_memory.set(FIRST, text.toString().trim())) {
                m_notes.add("The old layout could not be saved, so nothing was changed");
                return false;
            }
        }
        for (byte[] setting : changes) {
            if (!RazerTalk.write(m_channel, setting)) {
                m_notes.add("The controller did not accept " + TouchLayout.name(TouchLayout.key(setting)));
                return false;
            }
        }
        return true;
    }

    int profile() throws InterruptedException {
        return RazerTalk.currentProfile(m_channel);
    }

    private boolean use(int profile) throws InterruptedException {
        return RazerTalk.switchTo(m_channel, profile) && profile() == profile;
    }

    // Normal buttons
    boolean stop() throws InterruptedException {
        return use(RazerTalk.NORMAL_PROFILE);
    }

    // Touches, with the layout that is already there
    boolean resume() throws InterruptedException {
        return use(RazerTalk.TOUCH_PROFILE);
    }

    // Touches, with this layout. If it fails, the normal buttons stay in use
    boolean start(TouchLayout layout) throws InterruptedException {
        final int before = profile();
        if (before < 0 || before != RazerTalk.NORMAL_PROFILE && !stop()) {
            m_notes.add("The controller does not answer");
            return false;
        }
        final List<String> missing = new ArrayList<>();
        if (!put(layout.settings, true, missing))
            return false;

        final List<String> extra = new ArrayList<>();
        for (String key : layout.unused) {
            final boolean stick = key.startsWith("stick ");
            final byte[] now = key.endsWith(TouchLayout.AIM) ? RazerTalk.currentAim(m_channel, stick)
                : RazerTalk.currentSetting(m_channel, stick, Integer.parseInt(key.substring(key.indexOf(' ') + 1), 16));
            if (now != null && RazerTalk.isWritable(now))
                extra.add(TouchLayout.name(key));
        }
        if (!resume()) {
            stop();
            m_notes.add("The controller did not switch to touches");
            return false;
        }
        if (!missing.isEmpty())
            m_notes.add("Not set, as they are off in the controller: " + join(missing));
        if (!extra.isEmpty())
            m_notes.add("Not used by this layout, but they still touch the screen: " + join(extra));
        return true;
    }

    private static String join(List<String> names) {
        final StringBuilder out = new StringBuilder();
        for (String name : names)
            out.append(out.length() > 0 ? ", " : "").append(name);
        return out.toString();
    }

    // What was there before the first change
    boolean putFirstBack() throws InterruptedException {
        final List<byte[]> settings = new ArrayList<>();
        for (String hex : first().values())
            settings.add(TouchLayout.bytes(hex));
        final List<String> left_alone = new ArrayList<>();
        if (!stop() || !put(settings, false, left_alone))
            return false;
        if (!left_alone.isEmpty())
            m_notes.add("Turned off by another app and left alone: " + join(left_alone));
        return m_memory.set(FIRST, "");
    }
}
