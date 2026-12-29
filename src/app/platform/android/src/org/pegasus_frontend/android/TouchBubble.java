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


// What is remembered about the bubble in games, and where it may be. It must not
// cover a control, as it would get the touches of the controller there
final class TouchBubble {
    static final String ON = "bubble";
    private static final String PLACE = "bubble_place";
    private static final String CONTROLS = "bubble_controls";
    private static final String STRENGTH = "bubble_strength";
    // Android stops touches that go through something more solid than 80 %
    static final int MAX_STRENGTH = 75;
    static final int MIN_STRENGTH = 15;

    private TouchBubble() {}

    static boolean isOn(RazerStore.Memory memory) {
        return !memory.get(ON).isEmpty();
    }

    static boolean showsControls(RazerStore.Memory memory) {
        return !memory.get(CONTROLS).equals("0");
    }

    static void setShowsControls(RazerStore.Memory memory, boolean on) {
        memory.set(CONTROLS, on ? "1" : "0");
    }

    // In percent
    static int strength(RazerStore.Memory memory) {
        try {
            return Math.max(MIN_STRENGTH, Math.min(MAX_STRENGTH, Integer.parseInt(memory.get(STRENGTH).trim())));
        }
        catch (NumberFormatException e) {
            return 45;
        }
    }

    static void setStrength(RazerStore.Memory memory, int percent) {
        memory.set(STRENGTH, Integer.toString(Math.max(MIN_STRENGTH, Math.min(MAX_STRENGTH, percent))));
    }

    // From the left and the top of the screen, 0 to 1
    static float[] place(RazerStore.Memory memory) {
        final String[] parts = memory.get(PLACE).trim().split(" ");
        try {
            final float left = Float.parseFloat(parts[0]), top = Float.parseFloat(parts[1]);
            if (left >= 0 && left <= 1 && top >= 0 && top <= 1)
                return new float[] { left, top };
        }
        catch (RuntimeException e) {
            // none yet
        }
        return new float[] { .5f, .06f };
    }

    static void setPlace(RazerStore.Memory memory, float left, float top) {
        memory.set(PLACE, String.format(Locale.ROOT, "%.4f %.4f", left, top));
    }

    private static boolean isFree(TouchLayout layout, float x, float y, int width, int height, float distance) {
        for (byte[] setting : layout.settings) {
            if (Math.hypot(TouchLayout.left(setting) * width - x, TouchLayout.top(setting) * height - y) < distance)
                return false;
        }
        return true;
    }

    // The closest place for the middle of the bubble that is on the screen and not
    // on a control. All in pixels
    static float[] free(TouchLayout layout, float x, float y, int width, int height, float radius, float distance) {
        final float start_x = Math.max(radius, Math.min(width - radius, x));
        final float start_y = Math.max(radius, Math.min(height - radius, y));
        final float step = Math.max(1, radius / 4);
        for (float away = 0; away < Math.max(width, height); away += step) {
            for (int i = 0; i < (away == 0 ? 1 : 32); i++) {
                final float try_x = start_x + (float) Math.cos(i * Math.PI / 16) * away;
                final float try_y = start_y + (float) Math.sin(i * Math.PI / 16) * away;
                if (try_x >= radius && try_x <= width - radius && try_y >= radius && try_y <= height - radius
                    && isFree(layout, try_x, try_y, width, height, distance))
                    return new float[] { try_x, try_y };
            }
        }
        return new float[] { start_x, start_y };
    }
}
