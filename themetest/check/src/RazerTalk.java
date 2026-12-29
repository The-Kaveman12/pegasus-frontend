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
    static final int READ_LIST = 0x0284;
    static final int READ_PAGE = 0x028a;
    static final int READ_OTHER_PAGE = 0x028e;
    private static final int TRIES = 15;
    // Razer's own software waits this long. With less, some controllers stop
    // answering for a while
    private static final int REST = 30;

    // The one button that can be written: A, in the touch profile
    static final int BUTTON_A = 0x20;
    static final int SETTING_SIZE = 10;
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

    // A setting is: profile, button, layer, type, size, x (2), y (2), 250
    static byte[] touchSetting(int x, int y) {
        return new byte[] { TOUCH_PROFILE, BUTTON_A, 0, 0x13, 5,
            (byte) (x >> 8), (byte) x, (byte) (y >> 8), (byte) y, (byte) 0xfa };
    }

    static byte[] writeButton(byte[] setting) {
        final int[] values = new int[SETTING_SIZE];
        for (int i = 0; i < SETTING_SIZE; i++)
            values[i] = setting[i];
        return message(WRITE_BUTTON, SETTING_SIZE, values);
    }

    // Only a touch (13) or an unused touch (00) for A in the touch profile
    static boolean isWritable(byte[] s) {
        return s.length == SETTING_SIZE && s[0] == TOUCH_PROFILE && s[1] == BUTTON_A && s[2] == 0
            && (s[3] == 0x13 || s[3] == 0) && s[4] == 5
            && ((s[5] & 0xff) << 8 | s[6] & 0xff) <= MAX_X
            && ((s[7] & 0xff) << 8 | s[8] & 0xff) <= MAX_Y
            && (s[9] & 0xff) == 0xfa;
    }

    static byte[] scanQuestion(int command, int size, int profile, int second, int third) {
        return message(command, size, profile, second, third);
    }

    // Only the questions that this controller is known to answer. Do not try
    // unknown ones, even if they only read: some commands of these controllers
    // are said to reset them or turn them off
    private static boolean isScanQuestion(byte[] m) {
        final int command = command(m);
        if ((command != READ_LIST && command != READ_PAGE && command != READ_OTHER_PAGE) || m[5] != 80)
            return false;
        if (m[8] < 1 || m[8] > 3)
            return false;
        for (int i = 11; i < 88; i++) {
            if (m[i] != 0)
                return false;
        }
        return true;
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
        if (isScanQuestion(m))
            return true;
        final int size, used;
        switch (command(m)) {
            case READ_BUTTON:
                if (m[8] < 1 || m[8] > 3)
                    return false;
                size = 10;
                used = 2;
                break;
            case WRITE_BUTTON:
                if (!isWritable(java.util.Arrays.copyOfRange(m, 8, 8 + SETTING_SIZE)))
                    return false;
                size = SETTING_SIZE;
                used = SETTING_SIZE;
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

    // For questions with an unknown answer. If it does not repeat the first two
    // values, it could still be the answer to the question before, so it has to
    // be there for a while
    static boolean askLoosely(Channel channel, byte[] message, byte[] data) throws InterruptedException {
        if (!isAllowed(message))
            throw new IllegalStateException("this command is not allowed");
        channel.pause(REST);
        if (channel.send(message) < 0)
            return false;
        for (int i = 0; i < TRIES; i++) {
            channel.pause(i < 6 ? 5 : 15);
            if (channel.receive(data) != RazerReply.SIZE || (data[0] & 0xff) < 2 || command(data) != command(message))
                continue;
            if (i >= 7 || data[8] == message[8] && data[9] == message[9] && data[5] == message[5])
                return true;
        }
        return false;
    }

    // The setting of A in the touch profile, or null
    static byte[] currentSetting(Channel channel) throws InterruptedException {
        final byte[] data = new byte[RazerReply.SIZE];
        if (!ask(channel, readButton(TOUCH_PROFILE, BUTTON_A), 2, data) || data[0] != 2)
            return null;
        return java.util.Arrays.copyOfRange(data, 8, 8 + SETTING_SIZE);
    }

    // Writes the setting and reads it again
    static boolean write(Channel channel, byte[] setting) throws InterruptedException {
        final byte[] data = new byte[RazerReply.SIZE];
        return ask(channel, writeButton(setting), 2, data) && data[0] == 2
            && java.util.Arrays.equals(setting, currentSetting(channel));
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
