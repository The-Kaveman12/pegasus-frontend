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
// the three commands below can be sent, everything else is refused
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
    private static final int READ_PROFILE = 0x0584;
    private static final int USE_PROFILE = 0x0504;
    private static final int TRIES = 15;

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
                if (m[8] < 1 || m[8] > 3 || m[9] < 0)
                    return false;
                size = 10;
                used = 2;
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
