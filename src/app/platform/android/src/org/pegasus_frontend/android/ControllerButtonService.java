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

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Intent;
import android.hardware.input.InputManager;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;


// Opens Pegasus when the home button of a connected controller is pressed.
// It asks for key presses only while a controller is attached, reacts to a
// single button, and never reads the content of the screen.
public class ControllerButtonService extends AccessibilityService
    implements InputManager.InputDeviceListener
{
    private InputManager m_input;

    @Override
    protected void onServiceConnected() {
        m_input = (InputManager) getSystemService(INPUT_SERVICE);
        m_input.registerInputDeviceListener(this, null);
        updateListening();
    }

    @Override
    public void onDestroy() {
        if (m_input != null)
            m_input.unregisterInputDeviceListener(this);
        super.onDestroy();
    }

    private static boolean controllerAttached() {
        for (int id : InputDevice.getDeviceIds()) {
            final InputDevice device = InputDevice.getDevice(id);
            if (device != null && !device.isVirtual() && device.supportsSource(InputDevice.SOURCE_GAMEPAD))
                return true;
        }
        return false;
    }

    private void updateListening() {
        final AccessibilityServiceInfo info = getServiceInfo();
        if (info == null)
            return;

        final int flag = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        final int flags = controllerAttached() ? (info.flags | flag) : (info.flags & ~flag);
        if (flags != info.flags) {
            info.flags = flags;
            setServiceInfo(info);
        }
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event.getKeyCode() != KeyEvent.KEYCODE_BUTTON_MODE)
            return false;

        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            final Intent intent = new Intent(this, MainActivity.class);
            intent.setAction(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        }
        return true;
    }

    @Override public void onInputDeviceAdded(int id) { updateListening(); }
    @Override public void onInputDeviceRemoved(int id) { updateListening(); }
    @Override public void onInputDeviceChanged(int id) { updateListening(); }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
}
