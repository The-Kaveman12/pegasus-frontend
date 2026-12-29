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


// Talks to the controller in the common 90 byte format of Razer devices. Only
// the commands below can be sent, everything else is refused
final class RazerTalk {
    interface Channel {
        // both return the number of bytes, or a negative number
        int send(byte[] message);
        int receive(byte[] message);
        void pause(int ms) throws InterruptedException;
    }

    static final int NORMAL_PROFILE = 1;
    static final int TOUCH_PROFILE = 3;

    private static final int READ_BUTTON = 0x028c;
    private static final int WRITE_BUTTON = 0x020c;
    private static final int READ_PROFILE = 0x0584;
    private static final int USE_PROFILE = 0x0504;
    private static final int READ_PAGE = 0x028a;
    // Seen to give the settings of a stick. The one for writing follows from
    // it, as it does for the buttons (8c and 0c) and the profiles (84 and 04)
    private static final int READ_STICK = 0x0c89;
    private static final int WRITE_STICK = 0x0c09;
    private static final int TRIES = 15;
    // Razer's own software waits this long. With less, some controllers stop
    // answering for a while
    private static final int REST = 30;

    // The buttons of the touch profile that can be touches. The other two, 2b and
    // 32, stay normal buttons there, so those are left alone
    static final int[] BUTTONS = { 0x20, 0x21, 0x22, 0x23, 0x30, 0x31, 0x26, 0x27, 0x28, 0x29,
        0x2c, 0x2d, 0x2e, 0x2f, 0x2a, 0x3b, 0x10, 0x11 };
    static final int SETTING_SIZE = 10;
    static final int LEFT_STICK = 1;
    static final int RIGHT_STICK = 2;
    static final int STICK_SIZE = 17;
    // Settings of the second kind: while the button is held, the right stick aims
    // around its touch. Razer's app was seen to write them for A
    static final int AIM_LAYER = 2;
    static final int AIM_BUTTON = 0x20;
    static final int MAX_X = 2048; // of the phone held upright
    static final int MAX_Y = 4096;

    private RazerTalk() {}

    private static int checksum(byte[] data) {
        int sum = 0;
        for (int i = 2; i < 88; i++)
            sum ^= data[i] & 0xff;
        return sum;
    }

    private static int command(byte[] message) {
        return (message[6] & 0xff) << 8 | message[7] & 0xff;
    }

    private static byte[] message(int command, int size, int... values) {
        final byte[] out = new byte[RazerReply.SIZE];
        out[5] = (byte) size;
        out[6] = (byte) (command >> 8);
        out[7] = (byte) command;
        for (int i = 0; i < values.length; i++)
            out[8 + i] = (byte) values[i];
        out[88] = (byte) checksum(out);
        return out;
    }

    static byte[] readButton(int profile, int button) {
        return message(READ_BUTTON, 10, profile, button);
    }

    static byte[] readStick(int stick) {
        return message(READ_STICK, STICK_SIZE, TOUCH_PROFILE, stick);
    }

    static byte[] readAim(boolean stick) {
        return stick ? message(READ_STICK, STICK_SIZE, TOUCH_PROFILE, RIGHT_STICK, AIM_LAYER)
            : message(READ_BUTTON, SETTING_SIZE, TOUCH_PROFILE, AIM_BUTTON, AIM_LAYER);
    }

    // Other values of a stick, seen to be answered. What they mean is not known,
    // but one of them (82) is 50 for both sticks, as if it was a sensitivity
    static final int[] STICK_VALUES = { 0x81, 0x82, 0x85 };

    static byte[] readStickValue(int id, int stick) {
        return message(0x0c00 | id, 4, TOUCH_PROFILE, stick);
    }

    // How fast the camera turns to the side, in percent: this followed the slider
    // of Razer's app from 4 to 50 and back. The app writes it with 0c/02
    static final int CAMERA_VALUE = 0x15;
    private static final int WRITE_CAMERA = 0x0c02;
    // The only two that may be written until it is known how the controller takes it
    static final int CAMERA_SLOW = 4;
    static final int CAMERA_FAST = 20;

    static byte[] writeCameraValue(int value) {
        return message(WRITE_CAMERA, 3, TOUCH_PROFILE, CAMERA_VALUE, value);
    }

    static byte[] readCameraValue() {
        return message(0x0c82, 4, TOUCH_PROFILE, CAMERA_VALUE);
    }

    // Nine records, starting with the given one
    static byte[] readPage(int first) {
        return message(READ_PAGE, 80, TOUCH_PROFILE, first);
    }

    // Profile, stick, layer, type, size, x (2), y (2), 250, how far it reaches in
    // x (2) and y (2), and 2 for a camera that starts again at the edge
    static byte[] stickSetting(int stick, int x, int y, int reach_x, int reach_y, boolean camera) {
        return new byte[] { TOUCH_PROFILE, (byte) stick, 0, 0x13, 12,
            (byte) (x >> 8), (byte) x, (byte) (y >> 8), (byte) y, (byte) 0xfa,
            (byte) (reach_x >> 8), (byte) reach_x, (byte) (reach_y >> 8), (byte) reach_y,
            (byte) (camera ? 2 : 0), 0, 0 };
    }

    private static int number(byte[] data, int at) {
        return (data[at] & 0xff) << 8 | data[at + 1] & 0xff;
    }

    // A setting is: profile, button, layer, type, size, x (2), y (2), 250
    static byte[] touchSetting(int button, int x, int y) {
        return new byte[] { TOUCH_PROFILE, (byte) button, 0, 0x13, 5,
            (byte) (x >> 8), (byte) x, (byte) (y >> 8), (byte) y, (byte) 0xfa };
    }

    // The message that writes the setting of a button or a stick
    static byte[] writeSetting(byte[] setting) {
        final int[] values = new int[setting.length];
        for (int i = 0; i < setting.length; i++)
            values[i] = setting[i];
        return message(setting.length == STICK_SIZE ? WRITE_STICK : WRITE_BUTTON, setting.length, values);
    }

    // Only in the touch profile, and only a touch (13). The controller refuses
    // to write an unused one (00). The size (5 or 12) counts what comes after it
    static boolean isWritable(byte[] s) {
        final boolean stick = s.length == STICK_SIZE;
        if (!stick && s.length != SETTING_SIZE || s[0] != TOUCH_PROFILE || s[2] != 0 && s[2] != AIM_LAYER || s[3] != 0x13 || s[4] != s.length - 5
            || number(s, 5) > MAX_X || number(s, 7) > MAX_Y || (s[9] & 0xff) != 0xfa)
            return false;
        final boolean aim = s[2] == AIM_LAYER;
        if (stick) {
            // never more than Razer's app was seen to use: half of the screen
            return (s[1] == LEFT_STICK && !aim || s[1] == RIGHT_STICK)
                && number(s, 10) >= 1 && number(s, 10) <= MAX_X / 2
                && number(s, 12) >= 1 && number(s, 12) <= MAX_Y / 2
                && (s[14] == 0 || s[14] == 2 && !aim) && s[15] == (aim ? AIM_BUTTON : 0) && s[16] == 0;
        }
        if (aim)
            return s[1] == AIM_BUTTON;
        boolean known = false;
        for (int button : BUTTONS)
            known |= s[1] == button;
        return known;
    }

    static byte[] readProfile() {
        return message(READ_PROFILE, 1);
    }

    // Same size as seen from Razer's app
    static byte[] useProfile(int profile) {
        return message(USE_PROFILE, 80, profile);
    }

    static boolean isAllowed(byte[] m) {
        if (m.length != RazerReply.SIZE || (m[88] & 0xff) != checksum(m) || m[89] != 0)
            return false;
        for (int i = 0; i < 5; i++) {
            if (m[i] != 0)
                return false;
        }
        final int size, used;
        switch (command(m)) {
            case READ_BUTTON:
                if (m[8] < 1 || m[8] > 3)
                    return false;
                size = 10;
                used = m[8] == TOUCH_PROFILE && m[9] == AIM_BUTTON && m[10] == AIM_LAYER ? 3 : 2;
                break;
            case READ_STICK:
                if (m[8] != TOUCH_PROFILE || m[9] != LEFT_STICK && m[9] != RIGHT_STICK)
                    return false;
                size = STICK_SIZE;
                used = m[9] == RIGHT_STICK && m[10] == AIM_LAYER ? 3 : 2;
                break;
            case 0x0c81:
            case 0x0c82:
            case 0x0c85:
                if (m[8] != TOUCH_PROFILE || m[9] != LEFT_STICK && m[9] != RIGHT_STICK
                    && !(m[9] == CAMERA_VALUE && command(m) == 0x0c82))
                    return false;
                size = 4;
                used = 2;
                break;
            case WRITE_CAMERA:
                if (m[8] != TOUCH_PROFILE || m[9] != CAMERA_VALUE || m[10] != CAMERA_SLOW && m[10] != CAMERA_FAST)
                    return false;
                size = used = 3;
                break;
            case READ_PAGE:
                if (m[8] != TOUCH_PROFILE || m[9] < 0 || m[9] > 19)
                    return false;
                size = 80;
                used = 2;
                break;
            case WRITE_BUTTON:
            case WRITE_STICK:
                size = used = command(m) == WRITE_STICK ? STICK_SIZE : SETTING_SIZE;
                if (!isWritable(java.util.Arrays.copyOfRange(m, 8, 8 + size)))
                    return false;
                break;
            case READ_PROFILE:
                size = 1;
                used = 0;
                break;
            case USE_PROFILE:
                if (m[8] != NORMAL_PROFILE && m[8] != TOUCH_PROFILE)
                    return false;
                size = 80;
                used = 1;
                break;
            default:
                return false;
        }
        if (m[5] != size)
            return false;
        for (int i = 8 + used; i < 88; i++) {
            if (m[i] != 0)
                return false;
        }
        return true;
    }

    // Sends the message and waits for its answer. The first `same` values of
    // the answer have to be the same as in the message
    static boolean ask(Channel channel, byte[] message, int same, byte[] data) throws InterruptedException {
        if (!isAllowed(message))
            throw new IllegalStateException("this command is not allowed");
        channel.pause(REST);
        if (channel.send(message) < 0)
            return false;
        for (int i = 0; i < TRIES; i++) {
            channel.pause(i < 5 ? 5 : 20);
            if (channel.receive(data) != RazerReply.SIZE)
                continue;
            // the previous answer stays until the new one is ready
            boolean match = (data[0] & 0xff) >= 2 && command(data) == command(message);
            for (int j = 0; j < same; j++)
                match &= data[8 + j] == message[8 + j];
            if (match)
                return true;
        }
        return false;
    }

    // The setting of a button or a stick in the touch profile, or null
    static byte[] currentSetting(Channel channel, boolean stick, int id) throws InterruptedException {
        final byte[] data = new byte[RazerReply.SIZE];
        // three values, as the previous answer can be of the other kind
        if (!ask(channel, stick ? readStick(id) : readButton(TOUCH_PROFILE, id), 3, data) || data[0] != 2)
            return null;
        return java.util.Arrays.copyOfRange(data, 8, 8 + (stick ? STICK_SIZE : SETTING_SIZE));
    }

    // The same for aiming. If there is none, it is one that is not writable
    static byte[] currentAim(Channel channel, boolean stick) throws InterruptedException {
        final byte[] data = new byte[RazerReply.SIZE];
        if (!ask(channel, readAim(stick), 3, data))
            return null;
        final int size = stick ? STICK_SIZE : SETTING_SIZE;
        if (data[0] == 2)
            return java.util.Arrays.copyOfRange(data, 8, 8 + size);
        if (data[0] != 4)
            return null;
        final byte[] none = new byte[size];
        System.arraycopy(data, 8, none, 0, 3);
        return none;
    }

    // The setting that is now in the place of the given one
    static byte[] currentSetting(Channel channel, byte[] like) throws InterruptedException {
        if (like[2] == AIM_LAYER)
            return currentAim(channel, like.length == STICK_SIZE);
        return currentSetting(channel, like.length == STICK_SIZE, like[1]);
    }

    // The status of the answer (2 is good), or 0 if there was none
    static int send(Channel channel, byte[] setting) throws InterruptedException {
        final byte[] data = new byte[RazerReply.SIZE];
        return ask(channel, writeSetting(setting), 3, data) ? data[0] & 0xff : 0;
    }

    // Writes the setting and reads it again
    static boolean write(Channel channel, byte[] setting) throws InterruptedException {
        return send(channel, setting) == 2
            && java.util.Arrays.equals(setting, currentSetting(channel, setting));
    }

    // The sensitivity of the camera in the touch profile, or -1
    static int cameraValue(Channel channel) throws InterruptedException {
        final byte[] data = new byte[RazerReply.SIZE];
        return ask(channel, readCameraValue(), 2, data) && data[0] == 2 ? data[10] & 0xff : -1;
    }

    // Writes the sensitivity and reads it again
    static boolean writeCamera(Channel channel, int value) throws InterruptedException {
        final byte[] data = new byte[RazerReply.SIZE];
        return ask(channel, writeCameraValue(value), 3, data) && data[0] == 2 && cameraValue(channel) == value;
    }

    // The number of the profile in use, or -1
    static int currentProfile(Channel channel) throws InterruptedException {
        final byte[] data = new byte[RazerReply.SIZE];
        return ask(channel, readProfile(), 0, data) && data[0] == 2 ? data[8] : -1;
    }

    static boolean switchTo(Channel channel, int profile) throws InterruptedException {
        final byte[] data = new byte[RazerReply.SIZE];
        return ask(channel, useProfile(profile), 1, data) && data[0] == 2;
    }
}
