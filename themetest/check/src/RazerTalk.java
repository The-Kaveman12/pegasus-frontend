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

    // The one button that can be written: A, in the touch profile
    static final int BUTTON_A = 0x20;
    static final int SETTING_SIZE = 10;
    // The one stick that can be written, in the touch profile
    static final int LEFT_STICK = 1;
    static final int RIGHT_STICK = 2;
    static final int STICK_SIZE = 17;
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

    // Nine records, starting with the given one
    static byte[] readPage(int first) {
        return message(READ_PAGE, 80, TOUCH_PROFILE, first);
    }

    // The same stick setting, at another place
    static byte[] stickAt(byte[] setting, int x, int y) {
        final byte[] out = setting.clone();
        out[5] = (byte) (x >> 8);
        out[6] = (byte) x;
        out[7] = (byte) (y >> 8);
        out[8] = (byte) y;
        return out;
    }

    // A setting is: profile, button, layer, type, size, x (2), y (2), 250
    static byte[] touchSetting(int x, int y) {
        return new byte[] { TOUCH_PROFILE, BUTTON_A, 0, 0x13, 5,
            (byte) (x >> 8), (byte) x, (byte) (y >> 8), (byte) y, (byte) 0xfa };
    }

    // The message that writes the setting of A or of the left stick
    static byte[] writeSetting(byte[] setting) {
        final int[] values = new int[setting.length];
        for (int i = 0; i < setting.length; i++)
            values[i] = setting[i];
        return message(setting.length == STICK_SIZE ? WRITE_STICK : WRITE_BUTTON, setting.length, values);
    }

    // Only for A or the left stick in the touch profile: a touch (13), and for A
    // also an unused touch (00). The size (5 or 12) counts what comes after it
    static boolean isWritable(byte[] s) {
        final boolean stick = s.length == STICK_SIZE;
        return (stick || s.length == SETTING_SIZE) && s[0] == TOUCH_PROFILE
            && s[1] == (stick ? LEFT_STICK : BUTTON_A) && s[2] == 0
            && (s[3] == 0x13 || s[3] == 0 && !stick) && s[4] == s.length - 5
            && ((s[5] & 0xff) << 8 | s[6] & 0xff) <= MAX_X
            && ((s[7] & 0xff) << 8 | s[8] & 0xff) <= MAX_Y
            && (s[9] & 0xff) == 0xfa;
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
                used = 2;
                break;
            case READ_STICK:
                if (m[8] != TOUCH_PROFILE || m[9] != LEFT_STICK && m[9] != RIGHT_STICK)
                    return false;
                size = STICK_SIZE;
                used = 2;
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

    // The setting of A (size 10) or the left stick (size 17) in the touch
    // profile, or null
    static byte[] currentSetting(Channel channel, int size) throws InterruptedException {
        final byte[] data = new byte[RazerReply.SIZE];
        final byte[] question = size == STICK_SIZE ? readStick(LEFT_STICK) : readButton(TOUCH_PROFILE, BUTTON_A);
        if (!ask(channel, question, 2, data) || data[0] != 2)
            return null;
        return java.util.Arrays.copyOfRange(data, 8, 8 + size);
    }

    // The status of the answer (2 is good), or 0 if there was none
    static int send(Channel channel, byte[] setting) throws InterruptedException {
        final byte[] data = new byte[RazerReply.SIZE];
        return ask(channel, writeSetting(setting), 2, data) ? data[0] & 0xff : 0;
    }

    // Writes the setting and reads it again
    static boolean write(Channel channel, byte[] setting) throws InterruptedException {
        return send(channel, setting) == 2
            && java.util.Arrays.equals(setting, currentSetting(channel, setting.length));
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
