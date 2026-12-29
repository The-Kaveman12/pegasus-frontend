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
import java.util.List;


// A layout while it is changed: which controls there are, where they are and how
// to go back. Nothing here talks to the controller
final class TouchEdit {
    // Of a stick, in the units of the controller. The largest is what may be written
    private static final int MIN_REACH = 60;
    private static final int MAX_REACH = RazerTalk.MAX_X / 2;
    private static final int MAX_UNDO = 50;

    final TouchLayout layout;
    // Places in the list of settings. A and aiming with A are in the same place on
    // the screen, so those are one control and move together
    final List<List<Integer>> controls = new ArrayList<>();
    int selected = -1;

    private final List<List<byte[]>> m_undo = new ArrayList<>();
    private String m_saved;

    TouchEdit(TouchLayout from) {
        layout = from;
        m_saved = from.toText();
        List<Integer> a = null;
        for (int i = 0; i < layout.settings.size(); i++) {
            final byte[] setting = layout.settings.get(i);
            final boolean of_a = TouchLayout.isAim(setting)
                || !TouchLayout.isStick(setting) && setting[1] == RazerTalk.AIM_BUTTON;
            if (of_a && a != null && samePlace(setting, layout.settings.get(a.get(0)))) {
                a.add(i);
                continue;
            }
            final List<Integer> control = new ArrayList<>();
            control.add(i);
            controls.add(control);
            if (of_a && a == null)
                a = control;
        }
    }

    private static boolean samePlace(byte[] a, byte[] b) {
        return Arrays.equals(Arrays.copyOfRange(a, 5, 9), Arrays.copyOfRange(b, 5, 9));
    }

    // The one that stands for the control: the button, if it has one
    byte[] main(int control) {
        for (int i : controls.get(control)) {
            if (!TouchLayout.isStick(layout.settings.get(i)))
                return layout.settings.get(i);
        }
        return layout.settings.get(controls.get(control).get(0));
    }

    // If the layout was already changed before, and is not the saved one
    void setSaved(TouchLayout saved) {
        m_saved = saved != null ? saved.toText() : "";
    }

    boolean isChanged() {
        return !layout.toText().equals(m_saved);
    }

    boolean canUndo() {
        return !m_undo.isEmpty();
    }

    // Before each change that can be undone. The settings themselves are never
    // changed, only replaced, so the list is enough
    void remember() {
        if (m_undo.size() >= MAX_UNDO)
            m_undo.remove(0);
        m_undo.add(new ArrayList<>(layout.settings));
    }

    void undo() {
        if (!canUndo())
            return;
        final List<byte[]> before = m_undo.remove(m_undo.size() - 1);
        layout.settings.clear();
        layout.settings.addAll(before);
    }

    // From the left and the top of the screen, 0 to 1. Stays on the screen
    void move(int control, float left, float top) {
        for (int i : controls.get(control))
            layout.settings.set(i, TouchLayout.moved(layout.settings.get(i), left, top));
    }

    // Only a stick that is not a camera has a size
    boolean hasSize(int control) {
        final byte[] setting = control < 0 ? null : main(control);
        return setting != null && TouchLayout.isStick(setting) && !TouchLayout.isCamera(setting);
    }

    void resize(int control, float factor) {
        if (!hasSize(control))
            return;
        for (int i : controls.get(control))
            layout.settings.set(i, TouchLayout.resized(layout.settings.get(i), factor, MIN_REACH, MAX_REACH));
    }

    void select(int step) {
        if (controls.isEmpty())
            return;
        selected = selected < 0 ? 0 : (selected + step + controls.size()) % controls.size();
    }
}
