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

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import java.io.IOException;
import java.util.Arrays;


// Reads the last message that the controller has answered, also one of another
// app. It sends no command. For looking at what other software does, through
// adb: only the shell and the system can call this, see the manifest
public class LastMessageReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        final Context app = context.getApplicationContext();
        final PendingResult result = goAsync();
        new Thread(() -> {
            String found;
            try {
                found = read((UsbManager) app.getSystemService(Context.USB_SERVICE));
            }
            catch (IOException | InterruptedException | RuntimeException e) {
                found = "error: " + e.getMessage();
            }
            result.setResultData(found);
            result.finish();
        }).start();
    }

    private static String read(UsbManager manager) throws IOException, InterruptedException {
        final UsbDevice device = RazerUsb.find(manager);
        if (device == null)
            return "no controller";
        if (!manager.hasPermission(device))
            return "no access";
        try (RazerUsb channel = new RazerUsb(manager, device)) {
            final byte[] data = new byte[RazerReply.SIZE];
            byte[] last = null;
            for (int i = 0; i < 12; i++) {
                // it can still be busy, so it has to be the same twice
                if (channel.receive(data) == RazerReply.SIZE && data[0] != 1) {
                    if (Arrays.equals(last, data))
                        return RazerReply.describeShort(data, data.length);
                    last = data.clone();
                }
                channel.pause(20);
            }
        }
        return "no message";
    }
}
