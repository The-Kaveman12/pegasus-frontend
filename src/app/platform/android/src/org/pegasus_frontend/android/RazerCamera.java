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


// Tries another sensitivity of the camera, and puts the old one back the next time
final class RazerCamera {
    static final String OLD = "old_camera";

    private RazerCamera() {}

    // What was done, to be shown
    static String toggle(RazerTalk.Channel channel, RazerStore.Memory memory) throws InterruptedException {
        // only while the touch profile is not in use
        if (RazerTalk.currentProfile(channel) != RazerTalk.NORMAL_PROFILE)
            return "The controller is not on its normal buttons, so nothing was changed.";
        final int now = RazerTalk.cameraValue(channel);
        if (now < 0)
            return "The camera speed could not be read, so nothing was changed.";

        if (!memory.get(OLD).isEmpty() && now == RazerTalk.CAMERA_FAST) {
            if (!RazerTalk.writeCamera(channel, RazerTalk.CAMERA_SLOW))
                return "Going back to " + RazerTalk.CAMERA_SLOW + " FAILED, it is " + RazerTalk.cameraValue(channel) + " now.";
            memory.set(OLD, "");
            return "The camera speed is back at " + RazerTalk.CAMERA_SLOW + ".";
        }
        // anything else could not be put back
        if (now != RazerTalk.CAMERA_SLOW)
            return "The camera speed is " + now + ", which could not be put back, so nothing was changed.";
        // the same value first, which changes nothing
        if (!RazerTalk.writeCamera(channel, now))
            return "The controller did not accept the value it already has. It is " + RazerTalk.cameraValue(channel) + " now.";
        if (!memory.set(OLD, Integer.toString(now)))
            return "The old camera speed could not be saved, so nothing was changed.";
        if (RazerTalk.writeCamera(channel, RazerTalk.CAMERA_FAST))
            return "The camera speed was " + now + " and is " + RazerTalk.CAMERA_FAST + " now. Press Camera again to go back.";
        final boolean back = RazerTalk.writeCamera(channel, now);
        if (back)
            memory.set(OLD, "");
        return "The controller did not accept " + RazerTalk.CAMERA_FAST + (back ? ". It is " + now + " again." : ", and going back FAILED.");
    }
}
