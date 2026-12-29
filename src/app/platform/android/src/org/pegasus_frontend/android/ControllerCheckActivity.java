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

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.hardware.input.InputManager;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;


// Shows what the connected controller reports to Android, and records how that
// changes while the page is open, also when another app is on the screen. It
// answers one question: does the controller ever act as a touchscreen? Nothing
// is sent anywhere, and serial numbers are left out. Opened from the settings
// through pegasus-controller-check://open?dark=<0 or 1>.
public class ControllerCheckActivity extends Activity {
    private final Runnable m_refresh = this::refresh;
    private final Handler m_handler = new Handler(Looper.getMainLooper());
    private Recorder m_recorder;
    private TextView m_verdict;
    private TextView m_details;
    private boolean m_dark = true;


    // ---- What is connected right now ----

    private static String hex(int value) {
        return String.format(Locale.ROOT, "%04x", value & 0xffff);
    }

    private static boolean isTouchscreen(InputDevice device) {
        return device.supportsSource(InputDevice.SOURCE_TOUCHSCREEN);
    }

    private static boolean isExternal(InputDevice device) {
        final String name = String.valueOf(device.getName()).toLowerCase(Locale.ROOT);
        return device.getVendorId() == RazerUsb.VENDOR || name.contains("razer") || name.contains("kishi")
            || Build.VERSION.SDK_INT >= 29 && device.isExternal();
    }

    private static String sourceNames(int sources) {
        final int[] flags = {
            InputDevice.SOURCE_KEYBOARD, InputDevice.SOURCE_DPAD, InputDevice.SOURCE_GAMEPAD,
            InputDevice.SOURCE_JOYSTICK, InputDevice.SOURCE_TOUCHSCREEN, InputDevice.SOURCE_MOUSE,
            InputDevice.SOURCE_STYLUS, InputDevice.SOURCE_TOUCHPAD, InputDevice.SOURCE_TOUCH_NAVIGATION,
        };
        final String[] names = {
            "keyboard", "dpad", "gamepad", "joystick", "TOUCHSCREEN", "mouse", "stylus", "touchpad", "touch navigation",
        };
        final StringBuilder out = new StringBuilder();
        for (int i = 0; i < flags.length; i++) {
            if ((sources & flags[i]) == flags[i])
                out.append(out.length() > 0 ? ", " : "").append(names[i]);
        }
        return (out.length() > 0 ? out.toString() : "other") + " (0x" + Integer.toHexString(sources) + ")";
    }

    private static String describeInputs() {
        final StringBuilder outside = new StringBuilder();
        final StringBuilder inside = new StringBuilder();
        for (int id : InputDevice.getDeviceIds()) {
            final InputDevice device = InputDevice.getDevice(id);
            if (device == null)
                continue;
            final String title = device.getName() + " [" + hex(device.getVendorId()) + ":" + hex(device.getProductId()) + "]";
            if (!isExternal(device)) {
                inside.append("  ").append(title).append(isTouchscreen(device) ? " TOUCHSCREEN" : "").append('\n');
                continue;
            }
            outside.append("  ").append(title).append('\n');
            outside.append("    acts as: ").append(sourceNames(device.getSources())).append('\n');
            for (InputDevice.MotionRange range : device.getMotionRanges()) {
                outside.append("    ").append(MotionEvent.axisToString(range.getAxis()))
                    .append(' ').append(range.getMin()).append(" to ").append(range.getMax())
                    .append(" (").append(sourceNames(range.getSource())).append(")\n");
            }
        }
        return "Input devices outside the phone:\n" + (outside.length() > 0 ? outside : "  none\n")
            + "Built into the phone:\n" + (inside.length() > 0 ? inside : "  none\n");
    }

    private static String endpointName(UsbEndpoint point) {
        final String[] types = { "control", "isochronous", "bulk", "interrupt" };
        return types[point.getType() & 3] + (point.getDirection() == UsbConstants.USB_DIR_IN ? " in " : " out ")
            + point.getMaxPacketSize();
    }

    // Reading this list needs no permission and does not disturb the controller
    private static String describeUsb(Context context) {
        final StringBuilder out = new StringBuilder("USB:\n");
        final UsbManager manager = (UsbManager) context.getSystemService(USB_SERVICE);
        final Map<String, UsbDevice> devices = manager != null ? manager.getDeviceList() : null;
        if (devices == null || devices.isEmpty())
            return out + "  nothing connected\n";
        for (UsbDevice device : devices.values()) {
            out.append("  ").append(device.getManufacturerName()).append(' ').append(device.getProductName())
                .append(" [").append(hex(device.getVendorId())).append(':').append(hex(device.getProductId()))
                .append("] version ").append(device.getVersion()).append('\n');
            for (int i = 0; i < device.getInterfaceCount(); i++) {
                final UsbInterface part = device.getInterface(i);
                out.append("    part ").append(part.getId());
                if (part.getAlternateSetting() != 0)
                    out.append('.').append(part.getAlternateSetting());
                out.append(": class ").append(part.getInterfaceClass())
                    .append('/').append(part.getInterfaceSubclass())
                    .append('/').append(part.getInterfaceProtocol());
                switch (part.getInterfaceClass()) {
                    case UsbConstants.USB_CLASS_HID: out.append(" HID"); break;
                    case UsbConstants.USB_CLASS_AUDIO: out.append(" audio"); break;
                    case UsbConstants.USB_CLASS_VENDOR_SPEC: out.append(" vendor specific"); break;
                    default: break;
                }
                for (int j = 0; j < part.getEndpointCount(); j++)
                    out.append(", ").append(endpointName(part.getEndpoint(j)));
                out.append('\n');
            }
        }
        return out.toString();
    }


    // ---- History ----

    // Lives as long as the page is open, and survives a restart of the process
    private static class Recorder implements InputManager.InputDeviceListener {
        private static final int MAX_STATES = 12;
        private static final int MAX_EVENTS = 24;
        private static final int MAX_LAYOUTS = 8;
        private static Recorder s_instance;

        final Context m_context;
        final SharedPreferences m_saved;
        final Handler m_handler = new Handler(Looper.getMainLooper());
        final List<String> m_states = new ArrayList<>();
        final Map<String, String> m_events = new LinkedHashMap<>();
        final Runnable m_snapshot = this::snapshot;
        boolean m_listening = false;
        boolean m_paused = false;
        String m_test;
        final List<String> m_layouts = new ArrayList<>();
        boolean m_touch_device;
        boolean m_touch_event;
        Runnable m_on_change;

        static Recorder get(Context context) {
            if (s_instance == null)
                s_instance = new Recorder(context.getApplicationContext());
            return s_instance;
        }

        private Recorder(Context context) {
            m_context = context;
            m_saved = context.getSharedPreferences("controller_check", MODE_PRIVATE);
            m_test = m_saved.getString("test", "");
            m_touch_device = m_saved.getBoolean("touch_device", false);
            m_touch_event = m_saved.getBoolean("touch_event", false);
            try {
                final JSONArray states = new JSONArray(m_saved.getString("states", "[]"));
                for (int i = 0; i < states.length(); i++)
                    m_states.add(states.getString(i));
                final JSONArray replies = new JSONArray(m_saved.getString("layouts", "[]"));
                for (int i = 0; i < replies.length(); i++)
                    m_layouts.add(replies.getString(i));
                final JSONArray events = new JSONArray(m_saved.getString("events", "[]"));
                for (int i = 0; i + 1 < events.length(); i += 2)
                    m_events.put(events.getString(i), events.getString(i + 1));
            }
            catch (org.json.JSONException e) {
                m_states.clear();
                m_events.clear();
            }
        }

        private void save() {
            final JSONArray events = new JSONArray();
            for (Map.Entry<String, String> entry : m_events.entrySet())
                events.put(entry.getKey()).put(entry.getValue());
            m_saved.edit()
                .putString("states", new JSONArray(m_states).toString())
                .putString("events", events.toString())
                .putString("test", m_test)
                .putString("layouts", new JSONArray(m_layouts).toString())
                .putBoolean("touch_device", m_touch_device)
                .putBoolean("touch_event", m_touch_event)
                .apply();
            if (m_on_change != null)
                m_on_change.run();
        }

        void start() {
            if (!m_listening) {
                m_listening = true;
                ((InputManager) m_context.getSystemService(INPUT_SERVICE)).registerInputDeviceListener(this, m_handler);
            }
            snapshot();
        }

        void stop() {
            if (m_listening)
                ((InputManager) m_context.getSystemService(INPUT_SERVICE)).unregisterInputDeviceListener(this);
            m_listening = false;
            m_handler.removeCallbacks(m_snapshot);
        }

        void clear() {
            m_states.clear();
            m_events.clear();
            m_test = "";
            m_layouts.clear();
            m_touch_device = false;
            m_touch_event = false;
            snapshot();
            save();
        }

        static String now() {
            return new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
        }

        void snapshot() {
            if (m_paused)
                return;
            for (int id : InputDevice.getDeviceIds()) {
                final InputDevice device = InputDevice.getDevice(id);
                if (device != null && isExternal(device) && isTouchscreen(device))
                    m_touch_device = true;
            }
            final String state = describeUsb(m_context) + describeInputs();
            final String last = m_states.isEmpty() ? "" : m_states.get(m_states.size() - 1);
            if (last.endsWith("\n" + state))
                return;
            if (m_states.size() >= MAX_STATES)
                m_states.remove(1); // keeps the first one to compare with
            m_states.add("at " + now() + "\n" + state);
            save();
        }

        // One line for each kind of event, with the latest values
        void event(InputDevice device, int device_id, int source, String kind, String values) {
            final boolean outside = device != null && isExternal(device);
            final String name = device != null ? device.getName() + (outside ? "" : " (phone)") : "software, device " + device_id;
            final String key = name + ", " + sourceNames(source) + ", " + kind;
            if (outside && (source & InputDevice.SOURCE_TOUCHSCREEN) == InputDevice.SOURCE_TOUCHSCREEN)
                m_touch_event = true;
            if (!m_events.containsKey(key) && m_events.size() >= MAX_EVENTS)
                return;
            m_events.put(key, values + " at " + now());
            // sticks send a lot of these
            m_handler.removeCallbacks(m_save);
            m_handler.postDelayed(m_save, 250);
        }
        private final Runnable m_save = this::save;

        // Several changes tend to come at once
        private void changed() {
            snapshot();
            m_handler.removeCallbacks(m_snapshot);
            m_handler.postDelayed(m_snapshot, 700);
        }
        @Override public void onInputDeviceAdded(int id) { changed(); }
        @Override public void onInputDeviceRemoved(int id) { changed(); }
        @Override public void onInputDeviceChanged(int id) { changed(); }

        void addLayout(String layout) {
            if (m_layouts.size() >= MAX_LAYOUTS)
                m_layouts.remove(0);
            if (!m_layouts.isEmpty()) {
                final String changes = RazerLayout.changes(m_layouts.get(m_layouts.size() - 1), layout);
                layout += "  changed since the layout before:" + (changes.isEmpty() ? " nothing\n" : "\n" + changes);
            }
            m_layouts.add("at " + now() + "\n" + layout);
            save();
        }

        String verdict() {
            if (m_touch_event)
                return "Yes: the controller sent touches, like a touchscreen.";
            if (m_touch_device)
                return "Yes: the controller showed up as a touchscreen.";
            return "Not so far: no touchscreen from the controller yet.";
        }

        String report() {
            final StringBuilder out = new StringBuilder("Pegasus controller check\n");
            out.append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(", Android ").append(Build.VERSION.RELEASE).append('\n');
            out.append(verdict()).append("\n");
            out.append("\nPresses and touches seen on this page:\n");
            for (Map.Entry<String, String> entry : m_events.entrySet())
                out.append("  ").append(entry.getKey()).append(": ").append(entry.getValue()).append('\n');
            if (m_events.isEmpty())
                out.append("  none\n");
            if (!m_test.isEmpty())
                out.append("\nTouch test:\n").append(m_test);
            if (!m_layouts.isEmpty())
                out.append("\nButton settings stored in the controller:\n");
            for (int i = 0; i < m_layouts.size(); i++)
                out.append("  ").append(i + 1).append(". ").append(m_layouts.get(i)).append('\n');
            // the newest ones and the first one tell enough
            for (int i = m_states.size() - 1; i >= 0; i = i > 0 && i <= m_states.size() - 2 ? 0 : i - 1)
                out.append("\n#").append(i + 1).append(' ').append(m_states.get(i));
            return out.toString();
        }
    }


    // Android pauses apps in the background. This keeps the recorder awake while
    // a game is on the screen, and shows a notification for as long as it runs
    public static class WatchService extends Service {
        private static final long LIMIT_MS = 30 * 60 * 1000;
        private final Handler m_handler = new Handler(Looper.getMainLooper());

        @Override
        public int onStartCommand(Intent intent, int flags, int id) {
            final Notification.Builder builder;
            if (Build.VERSION.SDK_INT >= 26) {
                final NotificationChannel channel = new NotificationChannel(
                    "controller_check", "Controller check", NotificationManager.IMPORTANCE_LOW);
                ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);
                builder = new Notification.Builder(this, channel.getId());
            }
            else {
                builder = new Notification.Builder(this);
            }
            final Intent open = new Intent(this, ControllerCheckActivity.class);
            final int immutable = Build.VERSION.SDK_INT >= 23 ? android.app.PendingIntent.FLAG_IMMUTABLE : 0;
            startForeground(1, builder
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("Watching the controller")
                .setContentText("Tap to return to the controller check")
                .setContentIntent(android.app.PendingIntent.getActivity(this, 0, open, immutable))
                .build());
            Recorder.get(this).start();
            m_handler.removeCallbacksAndMessages(null);
            m_handler.postDelayed(this::stopSelf, LIMIT_MS);
            return START_NOT_STICKY;
        }

        @Override
        public void onDestroy() {
            m_handler.removeCallbacksAndMessages(null);
            Recorder.get(this).stop();
        }

        @Override
        public IBinder onBind(Intent intent) {
            return null;
        }
    }


    // ---- Page ----

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable box(int color, float radius) {
        final GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private TextView text(String content, float size, int color) {
        final TextView view = new TextView(this);
        view.setText(content);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private Button button(String label, int surface, int accent, int color, int color_on, View.OnClickListener action) {
        final Button view = new Button(this);
        final int[] focused = { android.R.attr.state_focused };
        final int[] pressed = { android.R.attr.state_pressed };
        final StateListDrawable back = new StateListDrawable();
        back.addState(pressed, box(accent, 24));
        back.addState(focused, box(accent, 24));
        back.addState(new int[0], box(surface, 24));
        view.setBackground(back);
        view.setTextColor(new android.content.res.ColorStateList(
            new int[][] { pressed, focused, {} }, new int[] { color_on, color_on, color }));
        view.setText(label);
        view.setTextSize(15);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setAllCaps(false);
        view.setStateListAnimator(null);
        view.setMinimumWidth(0);
        view.setMinWidth(0);
        view.setPadding(dp(20), 0, dp(20), 0);
        view.setOnClickListener(action);
        final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
        params.setMarginStart(dp(8));
        view.setLayoutParams(params);
        return view;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        final Uri asked = getIntent().getData();
        final SharedPreferences saved = getSharedPreferences("controller_check", MODE_PRIVATE);
        final String dark = asked != null ? asked.getQueryParameter("dark") : null;
        if (dark != null)
            saved.edit().putBoolean("dark", !dark.equals("0")).apply();
        m_dark = dark != null ? !dark.equals("0") : saved.getBoolean("dark", true);

        // Same colors as ui/Look.qml
        final int color = Color.parseColor(m_dark ? "#dbe7f2" : "#4a525c");
        final int faint = Color.parseColor(m_dark ? "#9fb0c2" : "#5b6570");
        final int surface = Color.parseColor(m_dark ? "#22364c" : "#ffffff");
        final int accent = Color.parseColor(m_dark ? "#3cc3f2" : "#22b5e8");
        final int color_on = Color.parseColor(m_dark ? "#0b1420" : "#ffffff");
        final int top = Color.parseColor(m_dark ? "#17263a" : "#e9eff4");
        final int bottom = Color.parseColor(m_dark ? "#0b1420" : "#d3dee7");

        final LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { top, bottom }));
        page.setPadding(dp(48), dp(16), dp(48), 0);

        final LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        final TextView title = text("Controller check", 22, color);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final Button copy = button("Copy", surface, accent, color, color_on, v -> copyReport());
        bar.addView(copy);
        bar.addView(button("Full test", surface, accent, color, color_on, v -> withController(this::startFullTest)));
        bar.addView(button("Layout", surface, accent, color, color_on, v -> withController(this::readLayout)));
        bar.addView(button("Test", surface, accent, color, color_on, v -> withController(this::startTouchTest)));
        bar.addView(button("Catch", surface, accent, color, color_on, v -> withController(this::startCatch)));
        bar.addView(button("Clear", surface, accent, color, color_on, v -> m_recorder.clear()));
        bar.addView(button("Close", surface, accent, color, color_on, v -> finish()));
        page.addView(bar);

        final LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(12), 0, dp(24));

        final LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(box(surface, 24));
        card.setPadding(dp(20), dp(16), dp(20), dp(16));
        card.addView(text("Does the controller act as a touchscreen?", 14, faint));
        m_verdict = text("", 18, color);
        m_verdict.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(m_verdict);
        content.addView(card);

        final TextView steps = text(
            "1. Choose Clear. In Razer Cortex, start a game with both sticks mapped, then force stop Cortex. Do not unplug the controller.\n"
            + "2. Choose Layout.\n"
            + "3. In Cortex, change one option of the right stick, for example its sensitivity. Start the game again, then force stop Cortex.\n"
            + "4. Choose Layout again. Repeat this for every option of the sticks that you find.\n"
            + "5. Choose Copy.", 15, color);
        steps.setLineSpacing(dp(3), 1);
        steps.setPadding(dp(20), dp(16), dp(20), dp(16));
        content.addView(steps);

        m_details = text("", 12, faint);
        m_details.setTypeface(Typeface.MONOSPACE);
        m_details.setPadding(dp(20), dp(4), dp(20), 0);
        content.addView(m_details);

        final ScrollView scroll = new ScrollView(this);
        scroll.setFocusable(true);
        if (Build.VERSION.SDK_INT >= 26)
            scroll.setDefaultFocusHighlightEnabled(false);
        scroll.setClipToPadding(false);
        scroll.addView(content);
        page.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        if (Build.VERSION.SDK_INT >= 28) {
            // Draw into the camera cutout, as the rest of Pegasus does
            final android.view.WindowManager.LayoutParams params = getWindow().getAttributes();
            params.layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(params);
        }
        m_root = new android.widget.FrameLayout(this);
        m_root.addView(page);
        setContentView(m_root);
        m_new_pad = () -> new TouchPad(bottom, surface, accent, color, color_on);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        copy.requestFocus();

        m_recorder = Recorder.get(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        m_recorder.m_on_change = () -> {
            m_handler.removeCallbacks(m_refresh);
            m_handler.post(m_refresh);
        };
        m_recorder.start();
        backToNormal();
        try {
            startService(new Intent(this, WatchService.class));
        }
        catch (IllegalStateException e) {
            android.util.Log.w("ControllerCheck", "not watching in the background", e);
        }
        refresh();
    }

    @Override
    protected void onPause() {
        stopTouchTest();
        m_recorder.m_on_change = null;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (m_permission != null) {
            unregisterReceiver(m_permission);
            m_permission = null;
        }
        if (isFinishing()) {
            stopService(new Intent(this, WatchService.class));
            m_recorder.stop();
        }
        super.onDestroy();
    }

    private void refresh() {
        m_verdict.setText(m_recorder.verdict());
        m_details.setText(m_recorder.report());
    }

    private void copyReport() {
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
            .setPrimaryClip(ClipData.newPlainText("Controller check", m_recorder.report()));
        Toast.makeText(this, "Report copied", Toast.LENGTH_SHORT).show();
    }


    // ---- Data formats of the controller ----

    private static final String PERMISSION = "org.pegasus_frontend.android.CONTROLLER_CHECK_USB";
    private android.content.BroadcastReceiver m_permission;
    private boolean m_reading = false;

    private void say(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private interface Task {
        void run(UsbManager manager, UsbDevice device);
    }
    private Task m_task;

    // Asks for access first, if needed
    private void withController(Task task) {
        m_task = task;
        final UsbManager manager = (UsbManager) getSystemService(USB_SERVICE);
        final UsbDevice device = manager != null ? RazerUsb.find(manager) : null;
        if (device == null) {
            say("No Razer controller found on USB");
            return;
        }
        if (manager.hasPermission(device)) {
            task.run(manager, device);
            return;
        }
        if (m_permission == null) {
            m_permission = new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    // asks the system again, the content of the message is not trusted
                    final UsbDevice found = RazerUsb.find(manager);
                    if (found != null && manager.hasPermission(found))
                        m_task.run(manager, found);
                    else
                        say("Android did not allow access to the controller");
                }
            };
            registerReceiver(m_permission, new android.content.IntentFilter(PERMISSION));
        }
        // The system adds its answer to this intent, so it has to be mutable
        final int mutable = Build.VERSION.SDK_INT >= 31 ? android.app.PendingIntent.FLAG_MUTABLE : 0;
        manager.requestPermission(device, android.app.PendingIntent.getBroadcast(
            this, 0, new Intent(PERMISSION).setPackage(getPackageName()), mutable));
    }

    private void readLayout(UsbManager manager, UsbDevice device) {
        if (m_reading || TouchTest.s_running != null)
            return;
        m_reading = true;
        m_recorder.m_paused = true;
        say("Reading, this takes a few seconds");
        new Thread(() -> {
            String result;
            try {
                result = storedLayout(manager, device);
            }
            catch (InterruptedException | RuntimeException e) {
                result = "  could not read: " + e + "\n";
            }
            final String text = result;
            m_handler.post(() -> {
                m_recorder.addLayout(text);
                // stays until it is closed, a short message is easy to miss
                if (!isFinishing() && !isDestroyed())
                    new android.app.AlertDialog.Builder(this).setMessage("Layout " + m_recorder.m_layouts.size() + " is saved.").setPositiveButton("OK", null).show();
            });
            m_handler.postDelayed(() -> {
                m_reading = false;
                m_recorder.m_paused = false;
                m_recorder.snapshot();
            }, 1500);
        }).start();
    }

    // Notes the answers that the controller gives to another app for a while. It
    // sends no command, and the page can be left meanwhile
    private void startCatch(UsbManager manager, UsbDevice device) {
        final int CATCH_MS = 120000;
        if (m_reading || TouchTest.s_running != null)
            return;
        m_reading = true;
        say("Watching for two minutes, start the other app now");
        final Recorder recorder = m_recorder;
        final Handler handler = m_handler;
        new Thread(() -> {
            final StringBuilder out = new StringBuilder("  caught at " + Recorder.now() + "\n");
            int polls = 0, in_use = 0, found = 0;
            try (RazerUsb part = new RazerUsb(manager, device)) {
                part.release();
                final long start = android.os.SystemClock.uptimeMillis();
                final byte[] data = new byte[RazerReply.SIZE];
                String last = "";
                while (android.os.SystemClock.uptimeMillis() - start < CATCH_MS) {
                    Thread.sleep(3);
                    polls++;
                    final int size = part.peek(data);
                    if (size == -2)
                        in_use++;
                    if (size != RazerReply.SIZE || data[0] < 2)
                        continue;
                    final String text = RazerReply.describeShort(data, size);
                    if (text.equals(last))
                        continue;
                    last = text;
                    final String line = (android.os.SystemClock.uptimeMillis() - start) + " " + text;
                    android.util.Log.i("ControllerCatch", line);
                    if (++found <= 400)
                        out.append("    ").append(line).append('\n');
                }
            }
            catch (java.io.IOException | RuntimeException | InterruptedException e) {
                out.append("    stopped: ").append(e.getMessage()).append('\n');
            }
            final String end = found + " messages, looked " + polls + " times, in use " + in_use + " times";
            android.util.Log.i("ControllerCatch", "end: " + end);
            out.append("    ").append(end).append('\n');
            handler.post(() -> {
                m_reading = false;
                recorder.m_test = out.toString();
                recorder.save();
            });
        }).start();
    }

    private static String storedLayout(UsbManager manager, UsbDevice device) throws InterruptedException {
        try (RazerUsb part = new RazerUsb(manager, device)) {
            return RazerLayout.read(part);
        }
        catch (java.io.IOException e) {
            return "  " + e.getMessage() + "\n";
        }
    }


    // ---- Touch test ----

    // Switches the controller to the profile with the touch layout, and always
    // back to the normal one: when stopped, when the page goes away, after a
    // while, and if all of that failed, the next time the page opens. The full
    // test also puts another layout there, and the old one back after it
    private static class TouchTest extends Thread {
        interface Opener {
            RazerTalk.Channel open() throws java.io.IOException;
        }
        interface Listener {
            void started(boolean ok);
            void stick(int number, boolean ok);
            void ended(boolean normal);
        }
        private interface Work {
            boolean run(RazerTalk.Channel channel) throws InterruptedException;
        }

        static final int ONLY_BACK = 0;
        static final int AS_IT_IS = 1;
        static final int FULL = 2;

        static final String PENDING = "touch_test_pending";
        private static final int STOP = -1;
        static volatile TouchTest s_running;

        final int m_kind;
        private final Opener m_opener;
        private final Recorder m_recorder;
        private final Listener m_listener;
        private final java.util.concurrent.LinkedBlockingQueue<Integer> m_orders = new java.util.concurrent.LinkedBlockingQueue<>();
        private final StringBuffer m_log = new StringBuffer("  at " + Recorder.now() + "\n");
        private int m_touches = 0;
        volatile List<Integer> m_unused = new ArrayList<>();

        TouchTest(Opener opener, Recorder recorder, Listener listener, int kind) {
            m_opener = opener;
            m_recorder = recorder;
            m_listener = listener;
            m_kind = kind;
        }

        void finish() {
            m_orders.offer(STOP);
        }

        // Another setting for the right stick
        void nextStick(int number) {
            m_orders.offer(number);
        }

        void note(String text) {
            m_log.append("    ").append(text).append('\n');
        }

        synchronized void touch(String text) {
            if (++m_touches <= 40)
                note(text);
        }

        private static void close(RazerTalk.Channel channel) {
            try {
                if (channel instanceof java.io.Closeable)
                    ((java.io.Closeable) channel).close();
            }
            catch (java.io.IOException | RuntimeException e) {
                // unplugged
            }
        }

        // Every step on its own connection, so that a broken one does no harm
        private boolean connected(String what, Work work) throws InterruptedException {
            RazerTalk.Channel channel = null;
            try {
                channel = m_opener.open();
                return work.run(channel);
            }
            catch (java.io.IOException | RuntimeException e) {
                note(what + ": " + e.getMessage());
                return false;
            }
            finally {
                close(channel);
            }
        }

        private boolean change(int profile, boolean quiet) throws InterruptedException {
            return connected("switch to profile " + profile, channel -> {
                final int before = RazerTalk.currentProfile(channel);
                final boolean accepted = RazerTalk.switchTo(channel, profile);
                final int after = RazerTalk.currentProfile(channel);
                if (!quiet || !accepted || after != profile)
                    note("switch to profile " + profile + ": " + (accepted ? "accepted" : "not accepted")
                        + ", in use before " + before + ", after " + after);
                return accepted;
            });
        }

        static boolean isLayoutChanged(Recorder recorder) {
            return new RazerStore(new Saved(recorder), new ArrayList<>()).isChanged();
        }

        private static class Saved implements RazerStore.Memory {
            private final Recorder m_recorder;

            Saved(Recorder recorder) {
                m_recorder = recorder;
            }

            @Override
            public String get(String key) {
                return m_recorder.m_saved.getString(key, "");
            }

            @Override
            public boolean set(String key, String value) {
                // written right away, as the app can be closed at any time
                return m_recorder.m_saved.edit().putString(key, value).commit();
            }
        }

        private interface StoreWork {
            boolean run(RazerStore store, RazerTalk.Channel channel) throws InterruptedException;
        }

        private boolean withStore(String what, StoreWork work) throws InterruptedException {
            final List<String> notes = new ArrayList<>();
            final boolean ok = connected(what, channel -> work.run(new RazerStore(new Saved(m_recorder), notes), channel));
            for (String text : notes)
                note(text);
            return ok;
        }

        private boolean putBack() throws InterruptedException {
            return !isLayoutChanged(m_recorder) || withStore("putting the layout back", RazerStore::putBack);
        }

        private boolean arrange() throws InterruptedException {
            return withStore("new layout", (store, channel) -> {
                if (!store.take(channel))
                    return false;
                m_unused = store.unused;
                for (int i = 0; i < RazerTalk.BUTTONS.length; i++) {
                    if (m_unused.contains(RazerTalk.BUTTONS[i]))
                        continue;
                    final int[] spot = Guide.toController(Guide.SPOTS[i]);
                    if (!store.put(channel, RazerTalk.touchSetting(RazerTalk.BUTTONS[i], spot[0], spot[1])))
                        return false;
                }
                final StringBuilder left_alone = new StringBuilder();
                for (int id : m_unused)
                    left_alone.append(' ').append(Integer.toHexString(id));
                note((RazerTalk.BUTTONS.length - m_unused.size()) + " buttons have a new place, not mapped and left alone:"
                    + (m_unused.isEmpty() ? " none" : left_alone));
                final int[] left = Guide.toController(Guide.LEFT);
                return store.put(channel, RazerTalk.stickSetting(RazerTalk.LEFT_STICK, left[0], left[1], 283, 283, false))
                    && store.put(channel, Guide.camera(0));
            });
        }

        // Notes what the command part sends by itself, for example for a button
        // that Android does not get. Until the end of the test
        private void listen(int ms) throws InterruptedException {
            connected("listening", channel -> {
                if (!(channel instanceof RazerUsb))
                    return false;
                final long end = android.os.SystemClock.uptimeMillis() + ms;
                final byte[] report = new byte[64];
                String last = "";
                int count = 0, broken = 0;
                while (m_orders.isEmpty() && android.os.SystemClock.uptimeMillis() < end) {
                    final long before = android.os.SystemClock.uptimeMillis();
                    final int size = ((RazerUsb) channel).listen(report, 200);
                    // an error comes at once, while nothing takes the full time
                    if (size < 0 && android.os.SystemClock.uptimeMillis() - before < 100) {
                        broken++;
                        Thread.sleep(50);
                    }
                    final String text = size > 0 ? RazerReply.hex(report, size) : last;
                    if (!text.equals(last) && ++count <= 60)
                        note("sent by itself: " + text);
                    last = text;
                }
                note("listened, " + count + " different reports, " + broken + " errors");
                return true;
            });
        }

        private void pending(boolean on) {
            m_recorder.m_saved.edit().putBoolean(PENDING, on).commit();
        }

        @Override
        public void run() {
            boolean normal = false;
            try {
                if (m_kind != ONLY_BACK) {
                    pending(true);
                    // something may be left from an earlier test
                    final boolean ok = (m_kind != FULL || putBack() && arrange()) && change(RazerTalk.TOUCH_PROFILE, false);
                    m_recorder.m_handler.post(() -> m_listener.started(ok));
                    if (ok && m_kind == AS_IT_IS) {
                        listen(30000);
                        m_orders.offer(STOP);
                    }
                    while (ok) {
                        final Integer order = m_orders.poll(m_kind == FULL ? 300 : 30, java.util.concurrent.TimeUnit.SECONDS);
                        if (order == null)
                            note("time is up");
                        if (order == null || order == STOP)
                            break;
                        final boolean done = change(RazerTalk.NORMAL_PROFILE, true)
                            && withStore("right stick", (store, channel) -> store.put(channel, Guide.camera(order)))
                            && change(RazerTalk.TOUCH_PROFILE, true);
                        m_recorder.m_handler.post(() -> m_listener.stick(order, done));
                        if (!done)
                            break;
                    }
                }
            }
            catch (InterruptedException e) {
                note("interrupted");
            }
            try {
                for (int i = 0; i < 5 && !normal; i++) {
                    if (i > 0)
                        sleep(300);
                    normal = change(RazerTalk.NORMAL_PROFILE, false);
                }
            }
            catch (InterruptedException e) {
                note("interrupted");
            }
            if (normal)
                pending(false);
            note(normal ? "back to normal" : "NOT back to normal");

            boolean put_back = false;
            try {
                for (int i = 0; i < 5 && !put_back; i++) {
                    if (i > 0)
                        sleep(300);
                    put_back = putBack();
                }
            }
            catch (InterruptedException e) {
                note("interrupted");
            }

            final boolean result = normal && put_back;
            m_recorder.m_handler.post(() -> {
                s_running = null;
                // the last three
                String text = m_log + m_recorder.m_test;
                int cut = -1;
                for (int i = 0; i < 3; i++)
                    cut = text.indexOf("\n  at ", cut + 1) < 0 ? text.length() - 1 : text.indexOf("\n  at ", cut + 1);
                m_recorder.m_test = text.substring(0, cut + 1);
                m_recorder.save();
                m_listener.ended(result);
            });
        }
    }


    // ---- Full test ----

    // Asks for the buttons one after another, then for the right stick with a few
    // settings, and notes what arrives
    private static class Guide {
        // From the left and from the top of the screen, in percent
        static final float[][] SPOTS = {
            { 8, 12 }, { 22, 12 }, { 36, 12 }, { 50, 12 }, { 64, 12 }, { 78, 12 }, { 92, 12 },
            { 8, 88 }, { 22, 88 }, { 36, 88 }, { 50, 88 }, { 64, 88 }, { 78, 88 }, { 92, 88 },
            { 8, 38 }, { 8, 63 }, { 92, 38 }, { 92, 63 },
        };
        static final float[] LEFT = { 18, 50 };
        static final float[] RIGHT = { 50, 50 };
        private static final String[] NAMES = {
            "A", "B", "X", "Y", "the left bumper, L1", "the right bumper, R1", "the left trigger, L2", "the right trigger, R2",
            "the left stick, pushed in like a button", "the right stick, pushed in like a button",
            "up on the D-pad", "down on the D-pad", "left on the D-pad", "right on the D-pad",
            "M1, the extra button at the top left", "M2, the extra button at the top right",
            "the small button on the left side", "the small button on the right side, not the Razer one",
        };
        // Reach in x and y as the controller counts, and 1 for a camera
        private static final int[][] CAMERAS = { { 1024, 2048, 1 }, { 512, 1024, 1 }, { 256, 512, 1 }, { 512, 1024, 0 } };
        private static final int HOLD_MS = 2500;

        final boolean[] m_done = new boolean[SPOTS.length];
        int m_name = 0;
        int m_camera = -1; // the first one comes after the buttons
        private final TouchTest m_test;
        private final List<float[]> m_path = new ArrayList<>(); // time, x, y, 1 if a new touch
        private boolean m_measured = false;

        Guide(TouchTest test) {
            m_test = test;
        }

        // The controller counts from the top left of the phone held upright. This
        // page is always sideways, with the top of the phone at one of two sides
        static volatile boolean s_turned_270 = false;

        static int[] toController(float[] spot) {
            final float x = spot[0] / 100, y = spot[1] / 100;
            return new int[] {
                Math.round((s_turned_270 ? y : 1 - y) * RazerTalk.MAX_X),
                Math.round((s_turned_270 ? 1 - x : x) * RazerTalk.MAX_Y),
            };
        }

        static byte[] camera(int number) {
            final int[] at = toController(RIGHT), kind = CAMERAS[number];
            return RazerTalk.stickSetting(RazerTalk.RIGHT_STICK, at[0], at[1], kind[0], kind[1], kind[2] == 1);
        }

        boolean isButtons() {
            return m_name < NAMES.length;
        }

        String text() {
            if (isButtons())
                return "Press " + NAMES[m_name] + ".\n" + (m_name + 1) + " of " + NAMES.length + ". Not mapped, or nothing happens? Choose Skip.";
            if (m_measured)
                return "Let go of the stick.";
            return "Camera " + (m_camera + 1) + " of " + CAMERAS.length + "\nPush the right stick all the way to the right and hold it there.";
        }

        void skip() {
            if (isButtons()) {
                m_test.note(NAMES[m_name] + ": skipped");
                m_name++;
            }
        }

        void normalButton(String key) {
            if (isButtons()) {
                m_test.note(NAMES[m_name] + ": normal button " + key);
                m_name++;
            }
        }

        // True if it was the answer to the question
        boolean press(float x, float y) {
            if (!isButtons())
                return false;
            for (int i = 0; i < SPOTS.length; i++) {
                if (Math.abs(SPOTS[i][0] - x) < 3 && Math.abs(SPOTS[i][1] - y) < 5) {
                    if (m_done[i])
                        return false; // the same button again
                    m_done[i] = true;
                    m_test.note(NAMES[m_name] + ": button " + Integer.toHexString(RazerTalk.BUTTONS[i]));
                    m_name++;
                    return true;
                }
            }
            return false;
        }

        void follow(long time, float x, float y, boolean new_touch) {
            if (m_path.isEmpty())
                m_start = time;
            m_path.add(new float[] { time - m_start, x, y, new_touch ? 1 : 0 });
        }
        private long m_start;

        boolean isFirst() {
            return m_path.isEmpty();
        }

        void measure() {
            m_measured = true;
            int touches = 0;
            float way = 0, moving = 0, from = 0, to = 0;
            for (int i = 0; i < m_path.size(); i++) {
                final float[] now = m_path.get(i), last = i > 0 ? m_path.get(i - 1) : null;
                if (now[3] == 1 || last == null) {
                    touches++;
                    if (touches == 1)
                        from = now[1];
                }
                else {
                    way += Math.abs(now[1] - last[1]);
                    if (Math.abs(now[1] - last[1]) > 0.05)
                        moving += now[0] - last[0];
                }
                to = Math.max(to, now[1]);
            }
            final int[] kind = CAMERAS[m_camera];
            m_test.note(String.format(Locale.ROOT, "camera %d (reach %d %d, %s): %d touches, from %.1f%% to %.1f%%, %.0f%% of the width in %.1f s, moving %.1f s",
                m_camera + 1, kind[0], kind[1], kind[2] == 1 ? "camera" : "stick", touches, from, to, way, HOLD_MS / 1000f, moving / 1000));
            final StringBuilder path = new StringBuilder("  path");
            final int step = Math.max(1, m_path.size() / 24);
            for (int i = 0; i < m_path.size(); i += step)
                path.append(String.format(Locale.ROOT, " %.0f:%s%.0f", m_path.get(i)[0], m_path.get(i)[3] == 1 ? "*" : "", m_path.get(i)[1]));
            m_test.note(path.toString());
        }

        // The number of the next setting, or -1
        int nextCamera() {
            return m_camera + 1 < CAMERAS.length ? m_camera + 1 : -1;
        }

        void startCamera(int number) {
            m_camera = number;
            m_measured = false;
            m_path.clear();
        }

        boolean isMeasured() {
            return m_measured;
        }
    }

    private android.widget.FrameLayout m_root;
    private TouchPad m_pad;
    private Guide m_guide;

    private void updateGuide() {
        if (m_pad == null || m_guide == null)
            return;
        m_pad.m_skip.setVisibility(m_guide.isButtons() ? View.VISIBLE : View.GONE);
        m_pad.invalidate();
        if (!m_guide.isButtons() && m_guide.m_camera < 0)
            m_guide.startCamera(0); // it has been there since the start
        m_pad.m_text.setText(m_guide.text());
    }

    private boolean m_wait_for_stick = false;
    private boolean m_touching = false;
    private long m_last_touch = 0;

    // Some time after the first touch of the right stick
    private final Runnable m_held = () -> {
        if (m_guide == null || m_pad == null || m_wait_for_stick)
            return;
        // a camera lifts for a short time at the edge
        if (!m_touching && android.os.SystemClock.uptimeMillis() - m_last_touch > 500) {
            m_guide.startCamera(m_guide.m_camera); // let go too early, once more
            return;
        }
        m_guide.measure();
        updateGuide();
        waitForLettingGo();
    };

    private void waitForLettingGo() {
        m_handler.postDelayed(m_letting_go, 200);
    }

    private final Runnable m_letting_go = () -> {
        final TouchTest test = TouchTest.s_running;
        if (test == null || m_guide == null || m_pad == null)
            return;
        if (m_touching || android.os.SystemClock.uptimeMillis() - m_last_touch < 700) {
            waitForLettingGo();
            return;
        }
        final int next = m_guide.nextCamera();
        if (next < 0) {
            test.note("all done");
            test.finish();
            return;
        }
        m_guide.startCamera(next);
        m_pad.m_text.setText("One moment...");
        m_wait_for_stick = true;
        test.nextStick(next);
    };

    private void guideTouch(MotionEvent event, float x, float y) {
        final int action = event.getActionMasked();
        final boolean down = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN;
        m_touching = action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL;
        m_last_touch = android.os.SystemClock.uptimeMillis();
        if (m_guide.isButtons()) {
            if (down && m_guide.press(x, y))
                updateGuide();
            return;
        }
        if (m_wait_for_stick || m_guide.isMeasured() || !down && action != MotionEvent.ACTION_MOVE)
            return;
        // the last button can still move, and the left stick is not asked for
        if (m_guide.isFirst() && (Math.abs(x - Guide.RIGHT[0]) > 12 || Math.abs(y - Guide.RIGHT[1]) > 25))
            return;
        if (m_guide.isFirst())
            m_handler.postDelayed(m_held, Guide.HOLD_MS);
        m_pad.add(x * screenSize().x / 100, y * screenSize().y / 100, true);
        m_guide.follow(event.getEventTime(), x, y, down);
    }

    // Shows where the touches land
    private class TouchPad extends android.widget.FrameLayout {
        private final android.graphics.Paint m_paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final List<float[]> m_dots = new ArrayList<>(); // x, y, 1 if from the controller
        private final TextView m_text;
        private final Button m_skip;

        // The finger, where there is no button
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            return true;
        }

        TouchPad(int background, int surface, int accent, int color, int color_on) {
            super(ControllerCheckActivity.this);
            setBackgroundColor(background);
            setWillNotDraw(false);
            final LinearLayout box = new LinearLayout(ControllerCheckActivity.this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            m_text = text("Switching to touch mode...", 18, color);
            m_text.setGravity(Gravity.CENTER);
            m_text.setPadding(0, 0, 0, dp(16));
            box.addView(m_text);
            final LinearLayout row = new LinearLayout(ControllerCheckActivity.this);
            m_skip = button("Skip", surface, accent, color, color_on, v -> {
                if (m_guide != null)
                    m_guide.skip();
                updateGuide();
            });
            m_skip.setVisibility(GONE);
            row.addView(m_skip);
            row.addView(button("Stop", surface, accent, color, color_on, v -> stopTouchTest()));
            box.addView(row, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
            addView(box, new LayoutParams(dp(440), LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        }

        void add(float x, float y, boolean controller) {
            if (m_dots.size() >= 60)
                m_dots.remove(0);
            m_dots.add(new float[] { x, y, controller ? 1 : 0 });
            invalidate();
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            final int[] at = new int[2];
            getLocationOnScreen(at);
            if (m_guide != null && m_guide.isButtons()) {
                final android.graphics.Point size = screenSize();
                m_paint.setStrokeWidth(dp(2));
                for (int i = 0; i < Guide.SPOTS.length; i++) {
                    if (m_guide.m_test.m_unused.contains(RazerTalk.BUTTONS[i]))
                        continue;
                    m_paint.setStyle(m_guide.m_done[i] ? android.graphics.Paint.Style.FILL : android.graphics.Paint.Style.STROKE);
                    m_paint.setColor(Color.parseColor(m_guide.m_done[i] ? "#3ba935" : "#8a97a5"));
                    canvas.drawCircle(Guide.SPOTS[i][0] * size.x / 100 - at[0], Guide.SPOTS[i][1] * size.y / 100 - at[1], dp(18), m_paint);
                }
                m_paint.setStyle(android.graphics.Paint.Style.FILL);
                return;
            }
            for (float[] dot : m_dots) {
                m_paint.setColor(Color.parseColor(dot[2] > 0 ? "#3ba935" : "#8a97a5"));
                canvas.drawCircle(dot[0] - at[0], dot[1] - at[1], dp(dot[2] > 0 ? 16 : 8), m_paint);
            }
        }
    }

    private android.graphics.Point screenSize() {
        final android.graphics.Point size = new android.graphics.Point();
        getWindowManager().getDefaultDisplay().getRealSize(size);
        return size;
    }

    private void startTouchTest(UsbManager manager, UsbDevice device) {
        beginTouchTest(() -> new RazerUsb(manager, device), TouchTest.AS_IT_IS);
    }

    private void startFullTest(UsbManager manager, UsbDevice device) {
        beginTouchTest(() -> new RazerUsb(manager, device), TouchTest.FULL);
    }

    private void beginTouchTest(TouchTest.Opener opener, int kind) {
        if (m_reading || TouchTest.s_running != null)
            return;
        final boolean only_back = kind == TouchTest.ONLY_BACK;
        if (!only_back && m_pad == null) {
            m_pad = m_new_pad.get();
            m_root.addView(m_pad);
        }
        m_recorder.m_paused = true;
        Guide.s_turned_270 = getWindowManager().getDefaultDisplay().getRotation() == android.view.Surface.ROTATION_270;
        final TouchTest test = new TouchTest(opener, m_recorder, new TouchTest.Listener() {
            private boolean m_started = only_back;

            @Override
            public void started(boolean ok) {
                m_started = ok;
                if (!ok || m_pad == null)
                    return;
                if (kind == TouchTest.FULL) {
                    m_guide = new Guide(TouchTest.s_running);
                    m_wait_for_stick = false;
                    updateGuide();
                    return;
                }
                m_pad.m_text.setText("Touch mode is on. Press the buttons you have mapped.\n"
                    + "Green dots are touches from the controller.\nThis stops by itself after 30 seconds.");
            }

            @Override
            public void stick(int number, boolean ok) {
                m_wait_for_stick = false;
                if (ok)
                    updateGuide();
            }

            @Override
            public void ended(boolean normal) {
                m_handler.removeCallbacks(m_held);
                m_handler.removeCallbacks(m_letting_go);
                m_guide = null;
                if (m_pad != null)
                    m_root.removeView(m_pad);
                m_pad = null;
                m_recorder.m_paused = false;
                m_recorder.snapshot();
                final String message = !normal ? "Could not put everything back. Unplug the controller, connect it again and open this page."
                    : !m_started ? "The test stopped early. Choose Copy, the report says why."
                    : kind == TouchTest.FULL ? "The controller is back to normal, with its old touch layout. Now choose Copy."
                    : "The controller is back to normal.";
                // stays until it is closed, a short message is easy to miss
                if (!only_back && !isFinishing() && !isDestroyed())
                    new android.app.AlertDialog.Builder(ControllerCheckActivity.this).setMessage(message).setPositiveButton("OK", null).show();
                else
                    Toast.makeText(m_recorder.m_context, message, Toast.LENGTH_LONG).show();
            }
        }, kind);
        if (kind == TouchTest.FULL && m_pad != null)
            m_pad.m_text.setText("Saving your layout and placing the buttons.\nThis takes about twenty seconds.");
        TouchTest.s_running = test;
        test.start();
    }

    private void stopTouchTest() {
        final TouchTest running = TouchTest.s_running;
        if (running != null)
            running.finish();
    }

    // If an earlier test could not switch back
    private void backToNormal() {
        final UsbManager manager = (UsbManager) getSystemService(USB_SERVICE);
        if (manager == null || TouchTest.s_running != null
            || !m_recorder.m_saved.getBoolean(TouchTest.PENDING, false) && !TouchTest.isLayoutChanged(m_recorder))
            return;
        final UsbDevice device = RazerUsb.find(manager);
        if (device != null)
            withController((usb, found) -> beginTouchTest(() -> new RazerUsb(usb, found), TouchTest.ONLY_BACK));
    }

    private interface PadMaker {
        TouchPad get();
    }
    private PadMaker m_new_pad;


    // ---- Live presses and touches ----

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        final TouchTest test = TouchTest.s_running;
        final boolean from_controller = event.getDevice() != null && isExternal(event.getDevice());
        if (m_pad != null && m_guide != null && from_controller) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                m_guide.normalButton(KeyEvent.keyCodeToString(event.getKeyCode()));
                updateGuide();
            }
            return true;
        }
        if (m_pad != null && KeyEvent.isGamepadButton(event.getKeyCode())) {
            if (test != null && event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                test.touch("normal button " + KeyEvent.keyCodeToString(event.getKeyCode()));
                m_pad.m_text.setText("That arrived as a normal button, so touch mode is not on. Choose Stop.");
            }
            return true;
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0
            && (event.getFlags() & KeyEvent.FLAG_FALLBACK) == 0) {
            m_recorder.event(event.getDevice(), event.getDeviceId(), event.getSource(), "button",
                KeyEvent.keyCodeToString(event.getKeyCode()) + " scan " + event.getScanCode());
        }
        return super.dispatchKeyEvent(event);
    }

    private void logMotion(MotionEvent event, String kind) {
        m_recorder.event(event.getDevice(), event.getDeviceId(), event.getSource(), kind,
            event.getPointerCount() + " pointer(s), x " + Math.round(event.getX() * 100) / 100f
            + ", y " + Math.round(event.getY() * 100) / 100f);
    }

    // The first place of a touch from the controller, and how far it went
    private float[] m_reach;

    private void followStick(TouchTest test, MotionEvent event, android.graphics.Point size) {
        final float x = 100 * event.getRawX() / size.x, y = 100 * event.getRawY() / size.y;
        final int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN)
            m_reach = new float[] { x, y, x, y, x, y };
        if (m_reach == null)
            return;
        m_reach[2] = Math.min(m_reach[2], x);
        m_reach[3] = Math.min(m_reach[3], y);
        m_reach[4] = Math.max(m_reach[4], x);
        m_reach[5] = Math.max(m_reach[5], y);
        if (action == MotionEvent.ACTION_MOVE)
            m_pad.add(event.getRawX(), event.getRawY(), true);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (m_reach[4] - m_reach[2] > 0.5 || m_reach[5] - m_reach[3] > 0.5)
                test.touch(String.format(Locale.ROOT, "  moved: from %.1f%% %.1f%%, left to %.1f%%, right to %.1f%%, up to %.1f%%, down to %.1f%%",
                    m_reach[0], m_reach[1], m_reach[2], m_reach[4], m_reach[3], m_reach[5]));
            m_reach = null;
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        logMotion(event, "touch");
        final TouchTest test = TouchTest.s_running;
        final int action = event.getActionMasked();
        if (m_guide != null && m_pad != null && event.getDevice() != null && isExternal(event.getDevice())) {
            // buttons and sticks can be touched at the same time
            final int index = event.getActionIndex();
            final android.graphics.Point size = screenSize();
            guideTouch(event, 100 * (event.getX(index) + event.getRawX() - event.getX()) / size.x,
                100 * (event.getY(index) + event.getRawY() - event.getY()) / size.y);
            return true;
        }
        if (test != null && m_guide == null && m_pad != null && (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN)) {
            final int index = event.getActionIndex();
            final float x = event.getX(index) + event.getRawX() - event.getX();
            final float y = event.getY(index) + event.getRawY() - event.getY();
            final boolean controller = event.getDevice() != null && isExternal(event.getDevice());
            final android.graphics.Point size = new android.graphics.Point();
            getWindowManager().getDefaultDisplay().getRealSize(size);
            m_pad.add(x, y, controller);
            test.touch(String.format(Locale.ROOT, "%s touch at %.1f%% from the left, %.1f%% from the top, screen turned %d",
                controller ? "controller" : "finger", 100 * x / size.x, 100 * y / size.y,
                getWindowManager().getDefaultDisplay().getRotation() * 90));
        }
        if (test != null && m_pad != null && event.getDevice() != null && isExternal(event.getDevice())) {
            final android.graphics.Point size = new android.graphics.Point();
            getWindowManager().getDefaultDisplay().getRealSize(size);
            followStick(test, event, size);
            return true; // only a finger can choose Stop
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        logMotion(event, "motion");
        return super.dispatchGenericMotionEvent(event);
    }
}
