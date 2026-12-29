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


// Where the buttons and sticks touch the screen in one game. Saved as text, one
// control in each line, exactly as the controller stores it
final class TouchLayout {
    private static final String HEAD = "pegasus-touch-layout 1";
    static final String AIM = " aim";

    // Off: kept, but not used when the game starts
    boolean enabled = true;
    // Only settings that may be written, see RazerTalk.isWritable
    final List<byte[]> settings = new ArrayList<>();
    // Buttons and sticks without a touch, by the same names as in key()
    final List<String> unused = new ArrayList<>();

    static boolean isStick(byte[] setting) {
        return setting.length == RazerTalk.STICK_SIZE;
    }

    // A stick and a button can have the same number
    static String key(boolean stick, int id) {
        return (stick ? "stick " : "button ") + Integer.toHexString(id);
    }

    // Aiming around a button is set in addition to the usual settings
    static String key(byte[] setting) {
        return key(isStick(setting), setting[1]) + (isAim(setting) ? AIM : "");
    }

    static boolean isAim(byte[] setting) {
        return setting[2] == RazerTalk.AIM_LAYER;
    }

    static byte[] bytes(String hex) {
        final byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++)
            out[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        return out;
    }

    static String name(String key) {
        switch (key) {
            case "stick 1": return "Left stick";
            case "stick 2": return "Right stick";
            case "button 20": return "A";
            case "button 20 aim": return "A";
            case "stick 2 aim": return "Aiming with A";
            case "button 21": return "B";
            case "button 22": return "X";
            case "button 23": return "Y";
            case "button 2c": return "Up";
            case "button 2d": return "Down";
            case "button 2e": return "Left";
            case "button 2f": return "Right";
            case "button 30": return "L1";
            case "button 31": return "R1";
            case "button 26": return "L2";
            case "button 27": return "R2";
            case "button 28": return "L3";
            case "button 29": return "R3";
            case "button 10": return "M1";
            case "button 11": return "M2";
            case "button 3b": return "Small left";
            case "button 2a": return "Small right";
            default: return key;
        }
    }

    private static int number(byte[] data, int at) {
        return (data[at] & 0xff) << 8 | data[at + 1] & 0xff;
    }

    // From the left edge of the screen turned to the side, 0 to 1. The controller
    // counts on the phone held upright
    static float left(byte[] setting) {
        return number(setting, 7) / (float) RazerTalk.MAX_Y;
    }

    static float top(byte[] setting) {
        return 1 - number(setting, 5) / (float) RazerTalk.MAX_X;
    }

    // The same setting in another place, never outside of the screen
    static byte[] moved(byte[] setting, float left, float top) {
        final byte[] out = setting.clone();
        final int x = Math.round((1 - Math.max(0, Math.min(1, top))) * RazerTalk.MAX_X);
        final int y = Math.round(Math.max(0, Math.min(1, left)) * RazerTalk.MAX_Y);
        out[5] = (byte) (x >> 8);
        out[6] = (byte) x;
        out[7] = (byte) (y >> 8);
        out[8] = (byte) y;
        return out;
    }

    // The same stick with another reach, as wide compared to its height as before
    static byte[] resized(byte[] setting, float factor, int min, int max) {
        if (!isStick(setting))
            return setting;
        final int x = number(setting, 10), y = number(setting, 12);
        final float low = min / (float) Math.min(x, y), high = max / (float) Math.max(x, y);
        // one that is already outside of the limits is only changed towards them
        final float use = factor < 1 ? Math.min(1, Math.max(low, factor)) : Math.max(1, Math.min(high, factor));
        final int new_x = Math.round(x * use), new_y = Math.round(y * use);
        final byte[] out = setting.clone();
        out[10] = (byte) (new_x >> 8);
        out[11] = (byte) new_x;
        out[12] = (byte) (new_y >> 8);
        out[13] = (byte) new_y;
        return out;
    }

    static boolean isCamera(byte[] setting) {
        return isStick(setting) && setting[14] == 2;
    }

    // How far a stick moves the touch, as a part of the height of the screen
    static float reach(byte[] setting) {
        return isStick(setting) ? number(setting, 10) / (float) RazerTalk.MAX_X : 0;
    }

    // To start with, if there is no other: the usual places of a game with a camera
    static TouchLayout basic() {
        final TouchLayout out = new TouchLayout();
        out.settings.add(moved(RazerTalk.stickSetting(RazerTalk.LEFT_STICK, 0, 0, 283, 283, false), .14f, .72f));
        out.settings.add(moved(RazerTalk.stickSetting(RazerTalk.RIGHT_STICK, 0, 0, RazerTalk.MAX_X / 2, RazerTalk.MAX_Y / 2, true), .62f, .45f));
        final float[][] places = {
            { 0x20, .90f, .82f }, { 0x21, .955f, .64f }, { 0x22, .845f, .64f }, { 0x23, .90f, .46f },
            { 0x30, .06f, .12f }, { 0x26, .06f, .28f }, { 0x31, .94f, .12f }, { 0x27, .94f, .28f },
            { 0x2c, .33f, .68f }, { 0x2d, .33f, .92f }, { 0x2e, .275f, .80f }, { 0x2f, .385f, .80f },
            { 0x28, .22f, .40f }, { 0x29, .78f, .88f }, { 0x3b, .40f, .27f }, { 0x2a, .50f, .27f },
        };
        for (float[] place : places) {
            final byte[] setting = moved(RazerTalk.touchSetting((int) place[0], 0, 0), place[1], place[2]);
            out.settings.add(setting);
            if (setting[1] != RazerTalk.AIM_BUTTON)
                continue;
            // A can be set in either of two ways, and only the one that is already in
            // use in the controller can be written
            final byte[] aim = setting.clone();
            aim[2] = RazerTalk.AIM_LAYER;
            out.settings.add(aim);
        }
        out.unused.add(key(false, 0x10));
        out.unused.add(key(false, 0x11));
        return out;
    }

    String toText() {
        final StringBuilder out = new StringBuilder(HEAD).append('\n');
        out.append("enabled ").append(enabled ? 1 : 0).append('\n');
        for (byte[] setting : settings)
            out.append("set ").append(RazerReply.hex(setting, setting.length)).append('\n');
        for (String key : unused)
            out.append("unused ").append(key).append('\n');
        return out.toString();
    }

    // Null if this is not a layout, or if anything in it may not be written
    static TouchLayout parse(String text) {
        final String[] lines = text.trim().split("\\r?\\n");
        if (!lines[0].equals(HEAD))
            return null;
        final TouchLayout out = new TouchLayout();
        final List<String> seen = new ArrayList<>();
        for (int i = 1; i < lines.length; i++) {
            final int space = lines[i].indexOf(' ');
            final String word = space < 0 ? lines[i] : lines[i].substring(0, space);
            final String value = lines[i].substring(space + 1).trim().toLowerCase(Locale.ROOT);
            switch (word) {
                case "enabled":
                    out.enabled = !value.equals("0");
                    break;
                case "unused":
                    // only names that are known here
                    if (!name(value).equals(value))
                        out.unused.add(value);
                    break;
                case "set":
                    if (!value.matches("([0-9a-f]{2})+"))
                        return null;
                    final byte[] setting = bytes(value);
                    if (!RazerTalk.isWritable(setting) || seen.contains(key(setting)))
                        return null;
                    seen.add(key(setting));
                    out.settings.add(setting);
                    break;
                default:
                    break; // from a newer version
            }
        }
        return out.settings.isEmpty() ? null : out;
    }
}
