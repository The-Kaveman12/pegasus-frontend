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

import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import java.io.IOException;


// The part of the controller that takes commands, over USB
final class RazerUsb implements RazerTalk.Channel, java.io.Closeable {
    static final int VENDOR = 0x1532;

    private static final int FEATURE = 0x03;
    private static final int TYPE = UsbConstants.USB_TYPE_CLASS | 0x01; // to or from an interface

    private final UsbDeviceConnection m_link;
    private final UsbInterface m_part;

    // The connected controller, or null
    static UsbDevice find(UsbManager manager) {
        if (manager == null)
            return null;
        for (UsbDevice device : manager.getDeviceList().values()) {
            if (device.getVendorId() == VENDOR)
                return device;
        }
        return null;
    }

    private static UsbInterface commandPart(UsbDevice device) {
        for (int i = 0; i < device.getInterfaceCount(); i++) {
            final UsbInterface part = device.getInterface(i);
            if (part.getId() == 3 && part.getInterfaceClass() == UsbConstants.USB_CLASS_HID)
                return part;
        }
        return null;
    }

    RazerUsb(UsbManager manager, UsbDevice device) throws IOException {
        m_part = commandPart(device);
        if (m_part == null)
            throw new IOException("this controller has no known command part");
        m_link = manager.openDevice(device);
        if (m_link == null)
            throw new IOException("could not open the controller");
        if (!m_link.claimInterface(m_part, true)) {
            m_link.close();
            throw new IOException("in use by another app, force stop Razer Cortex and try again");
        }
    }

    @Override
    public int send(byte[] message) {
        // The only place that sends anything to the controller
        final int SET_REPORT = 0x09;
        if (!RazerTalk.isAllowed(message))
            return -1;
        return m_link.controlTransfer(UsbConstants.USB_DIR_OUT | TYPE, SET_REPORT, FEATURE << 8, m_part.getId(),
            message, message.length, 500);
    }

    @Override
    public int receive(byte[] message) {
        final int GET_REPORT = 0x01;
        return m_link.controlTransfer(UsbConstants.USB_DIR_IN | TYPE, GET_REPORT, FEATURE << 8, m_part.getId(),
            message, message.length, 1000);
    }

    // Lets another app use the command part. After this, only peek() works
    void release() {
        m_link.releaseInterface(m_part);
    }

    // Reads the last answer again, which may be one to another app, and lets go
    // right away. Negative if that app is using the command part just now
    int peek(byte[] message) {
        if (!m_link.claimInterface(m_part, true))
            return -2;
        try {
            return receive(message);
        }
        finally {
            release();
        }
    }

    // Waits for something that the controller sends by itself. This asks for
    // nothing, and returns the number of bytes, or a negative number
    int listen(byte[] report, int ms) {
        for (int i = 0; i < m_part.getEndpointCount(); i++) {
            if (m_part.getEndpoint(i).getDirection() == UsbConstants.USB_DIR_IN)
                return m_link.bulkTransfer(m_part.getEndpoint(i), report, report.length, ms);
        }
        return -1;
    }

    @Override
    public void pause(int ms) throws InterruptedException {
        Thread.sleep(ms);
    }

    @Override
    public void close() {
        m_link.releaseInterface(m_part);
        m_link.close();
    }
}
