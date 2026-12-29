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
    private static final int RAZER = 0x1532;

    private final Runnable m_refresh = this::refresh;
    private final Handler m_handler = new Handler(Looper.getMainLooper());
    private Recorder m_recorder;
    private TextView m_verdict;
    private TextView m_details;
    private Button m_watch_button;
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
        return device.getVendorId() == RAZER || name.contains("razer") || name.contains("kishi")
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
        private static final int MAX_LAYOUTS = 4;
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
        String m_watched;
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
            m_watched = m_saved.getString("watched", "");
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
                .putString("watched", m_watched)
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
            if (Watcher.s_running != null)
                return; // it would fill the page again
            m_states.clear();
            m_events.clear();
            m_test = "";
            m_watched = "";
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
            if (!m_watched.isEmpty())
                out.append("\nWatched replies:\n").append(m_watched);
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
        m_watch_button = button("Watch", surface, accent, color, color_on, v -> toggleWatch());
        bar.addView(m_watch_button);
        bar.addView(button("Layout", surface, accent, color, color_on, v -> withController(this::readLayout)));
        bar.addView(button("Touch test", surface, accent, color, color_on, v -> withController(this::startTouchTest)));
        bar.addView(button("Move A", surface, accent, color, color_on, v -> withController(this::chooseSpot)));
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
            "1. In Razer Cortex, map A and both sticks of a touch game. Start it with Virtual Controller on and check that they work.\n"
            + "2. Force stop Cortex. Do not unplug the controller.\n"
            + "3. Come back here and choose Layout. Wait for the message that it is saved.\n"
            + "4. Choose Move A, and tap a place with your finger. Then press A on the controller a few times.\n"
            + "5. Choose Stop with your finger. Wait for the message that A is back in its old place, then choose Copy.", 15, color);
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
            final Watcher running = Watcher.s_running;
            if (running != null)
                running.finish();
            stopService(new Intent(this, WatchService.class));
            m_recorder.stop();
        }
        super.onDestroy();
    }

    private void refresh() {
        m_verdict.setText(m_recorder.verdict());
        m_details.setText(m_recorder.report());
        m_watch_button.setText(Watcher.s_running != null ? "Stop" : "Watch");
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

    private static UsbDevice findController(UsbManager manager) {
        for (UsbDevice device : manager.getDeviceList().values()) {
            if (device.getVendorId() == RAZER)
                return device;
        }
        return null;
    }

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
        final UsbDevice device = manager != null ? findController(manager) : null;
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
                    final UsbDevice found = findController(manager);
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

    // Checks the last reply over and over, also while another app is in front.
    // If the part for commands is in use, it is borrowed for a moment: many times
    // during the first seconds, as Razer's app sends its commands in short
    // bursts, and then once a second. No command is sent.
    private static class Watcher extends Thread {
        private static final long LIMIT_MS = 5 * 60 * 1000;
        static volatile Watcher s_running;

        private final UsbManager m_usb;
        private final Recorder m_recorder;
        private final ReplyLog m_log = new ReplyLog();
        private final long m_start = android.os.SystemClock.elapsedRealtime();
        private volatile boolean m_stop = false;
        private int m_touch_modes = 0;

        Watcher(UsbManager usb, Recorder recorder) {
            m_usb = usb;
            // the last run stays, to compare with
            final int cut = recorder.m_watched.indexOf("\n  earlier run\n");
            final String last = cut < 0 ? recorder.m_watched : recorder.m_watched.substring(0, cut + 1);
            m_before = last.isEmpty() ? "" : "\n  earlier run\n" + last;
            m_recorder = recorder;
        }

        private long elapsed() {
            return android.os.SystemClock.elapsedRealtime() - m_start;
        }

        private void publish(boolean save) {
            final String text = "  started at " + m_started + "\n" + m_log.text() + m_before;
            m_recorder.m_handler.post(() -> {
                m_recorder.m_watched = text;
                if (save)
                    m_recorder.save();
            });
        }
        private final String m_started = Recorder.now();
        private final String m_before;

        private void tell(String message) {
            m_recorder.m_handler.post(() ->
                Toast.makeText(m_recorder.m_context, message, Toast.LENGTH_LONG).show());
        }

        void finish() {
            m_stop = true;
        }

        @Override
        public void run() {
            final byte[] data = new byte[RazerReply.SIZE];
            long published = 0;
            long found = -1000;
            long borrowed = 0;
            long blocked_since = -1;
            boolean missing = false;
            UsbDevice device = null;
            try {
                // Android's own driver holds this part, although it has no use
                // for it. It gets it back at the end
                final UsbDevice first = findController(m_usb);
                if (first != null)
                    peek(first, data, true);

                while (!m_stop && elapsed() < LIMIT_MS) {
                    // looking for the controller takes time too, so not every round
                    if (device == null || elapsed() - found >= 1000) {
                        found = elapsed();
                        device = findController(m_usb);
                        if (device == null || !m_usb.hasPermission(device)) {
                            if (!missing)
                                m_log.note(elapsed(), device == null ? "controller gone" : "no access after reconnecting");
                            missing = true;
                            device = null;
                            sleep(200);
                            continue;
                        }
                        missing = false;
                    }

                    int length = peek(device, data, false);
                    if (length == BLOCKED) {
                        final long now = elapsed();
                        m_log.blocked(now);
                        if (blocked_since < 0)
                            blocked_since = now;
                        final long pause = now - blocked_since < BURST_MS ? CLOSE_MS : 1000;
                        if (now - borrowed >= pause) {
                            length = peek(device, data, true);
                            borrowed = elapsed();
                        }
                    }
                    if (length == GONE) {
                        device = null;
                    }
                    else if (length != BLOCKED) {
                        if (m_log.reply(elapsed(), data, length) && ReplyLog.isTouchMode(data, length)) {
                            m_touch_modes++;
                            tell("Touch mode is on. Press A five times, then go back to Controller check");
                        }
                        // a burst goes on for as long as the part keeps getting used
                        if (elapsed() - borrowed > BURST_MS)
                            blocked_since = -1;
                    }
                    sleep(4);

                    if (elapsed() - published > 2000) {
                        published = elapsed();
                        publish(true);
                    }
                }
            }
            catch (InterruptedException | RuntimeException e) {
                m_log.note(elapsed(), "stopped: " + e);
            }
            giveBack();
            m_log.note(elapsed(), "end, touch mode seen " + m_touch_modes + " time(s)");
            tell(m_touch_modes > 0 ? "This run worked" : "Touch mode never came on, try this run again");
            s_running = null;
            publish(true);
        }

        private static final int BLOCKED = -1000;
        private static final int GONE = -1001;
        private static final int BURST_MS = 3000;
        private static final int CLOSE_MS = 25; // leaves most of the time to the other app

        private int peek(UsbDevice device, byte[] data, boolean take) {
            final UsbInterface part = commandPart(device);
            android.hardware.usb.UsbDeviceConnection link = null;
            try {
                link = part != null ? m_usb.openDevice(device) : null;
            }
            catch (RuntimeException e) {
                // unplugged in the meantime
            }
            if (link == null)
                return GONE;
            try {
                return link.claimInterface(part, take) ? getReply(link, part, data) : BLOCKED;
            }
            finally {
                link.close(); // also lets go of the part, so that others can use it
            }
        }

        private void giveBack() {
            final UsbDevice device = findController(m_usb);
            if (device == null || !m_usb.hasPermission(device))
                return;
            final UsbInterface part = commandPart(device);
            final android.hardware.usb.UsbDeviceConnection link = part != null ? m_usb.openDevice(device) : null;
            if (link == null)
                return;
            if (link.claimInterface(part, false))
                link.releaseInterface(part);
            link.close();
        }
    }

    private void toggleWatch() {
        final Watcher running = Watcher.s_running;
        if (running != null) {
            running.finish();
            return;
        }
        withController((manager, device) -> {
            startWatch(manager);
        });
    }

    private void startWatch(UsbManager manager) {
        if (m_reading || Watcher.s_running != null || TouchTest.s_running != null)
            return;
        Watcher.s_running = new Watcher(manager, m_recorder);
        Watcher.s_running.start();
        say("Watching. Now open Razer Cortex");
        refresh();
    }

    private static UsbInterface commandPart(UsbDevice device) {
        for (int i = 0; i < device.getInterfaceCount(); i++) {
            final UsbInterface part = device.getInterface(i);
            if (part.getId() == 3 && part.getInterfaceClass() == UsbConstants.USB_CLASS_HID)
                return part;
        }
        return null;
    }

    // The standard request for reading a message (GET_REPORT)
    private static int getReply(android.hardware.usb.UsbDeviceConnection link, UsbInterface part, byte[] data) {
        final int GET_REPORT = 0x01;
        final int FEATURE = 0x03;
        final int CLASS_FROM_INTERFACE = UsbConstants.USB_DIR_IN | UsbConstants.USB_TYPE_CLASS | 0x01;
        return link.controlTransfer(CLASS_FROM_INTERFACE, GET_REPORT, FEATURE << 8, part.getId(), data, data.length, 1000);
    }

    private void readLayout(UsbManager manager, UsbDevice device) {
        if (m_reading || Watcher.s_running != null || TouchTest.s_running != null)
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
                say("Layout " + m_recorder.m_layouts.size() + " saved");
            });
            m_handler.postDelayed(() -> {
                m_reading = false;
                m_recorder.m_paused = false;
                m_recorder.snapshot();
            }, 1500);
        }).start();
    }

    // The part of the controller that takes commands
    private static class CommandPart implements RazerTalk.Channel, java.io.Closeable {
        private final android.hardware.usb.UsbDeviceConnection m_link;
        private final UsbInterface m_part;

        CommandPart(UsbManager manager, UsbDevice device) throws java.io.IOException {
            m_part = commandPart(device);
            if (m_part == null)
                throw new java.io.IOException("this controller has no known command part");
            m_link = manager.openDevice(device);
            if (m_link == null)
                throw new java.io.IOException("could not open the controller");
            if (!m_link.claimInterface(m_part, true)) {
                m_link.close();
                throw new java.io.IOException("in use by another app, force stop Razer Cortex and try again");
            }
        }

        @Override
        public int send(byte[] message) {
            // The only place that sends anything to the controller
            final int SET_REPORT = 0x09;
            final int FEATURE = 0x03;
            final int CLASS_TO_INTERFACE = UsbConstants.USB_DIR_OUT | UsbConstants.USB_TYPE_CLASS | 0x01;
            if (!RazerTalk.isAllowed(message))
                return -1;
            return m_link.controlTransfer(CLASS_TO_INTERFACE, SET_REPORT, FEATURE << 8, m_part.getId(),
                message, message.length, 500);
        }

        @Override
        public int receive(byte[] message) {
            return getReply(m_link, m_part, message);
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

    private static String storedLayout(UsbManager manager, UsbDevice device) throws InterruptedException {
        try (CommandPart part = new CommandPart(manager, device)) {
            return RazerLayout.read(part);
        }
        catch (java.io.IOException e) {
            return "  " + e.getMessage() + "\n";
        }
    }


    // ---- Touch test ----

    // Switches the controller to the profile with the touch layout, and always
    // back to the normal one: when stopped, when the page goes away, after a
    // while, and if all of that failed, the next time the page opens
    private static class TouchTest extends Thread {
        interface Opener {
            RazerTalk.Channel open() throws java.io.IOException;
        }
        interface Listener {
            void started(boolean ok);
            void ended(boolean normal);
        }

        static final String PENDING = "touch_test_pending";
        // what A was set to before, and what the test set it to
        static final String OLD_SETTING = "old_setting";
        static final String NEW_SETTING = "new_setting";
        private static final long LIMIT_S = 30;
        static volatile TouchTest s_running;

        private final Opener m_opener;
        private final Recorder m_recorder;
        private final Listener m_listener;
        private final boolean m_only_back;
        private final byte[] m_setting; // null to leave the layout alone
        private final java.util.concurrent.CountDownLatch m_stop = new java.util.concurrent.CountDownLatch(1);
        private final StringBuffer m_log = new StringBuffer("  at " + Recorder.now() + "\n");
        private int m_touches = 0;

        TouchTest(Opener opener, Recorder recorder, Listener listener, boolean only_back, byte[] setting) {
            m_setting = setting;
            m_opener = opener;
            m_recorder = recorder;
            m_listener = listener;
            m_only_back = only_back;
        }

        void finish() {
            m_stop.countDown();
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
        private boolean change(int profile) throws InterruptedException {
            RazerTalk.Channel channel = null;
            try {
                channel = m_opener.open();
                final int before = RazerTalk.currentProfile(channel);
                final boolean accepted = RazerTalk.switchTo(channel, profile);
                final int after = RazerTalk.currentProfile(channel);
                note("switch to profile " + profile + ": " + (accepted ? "accepted" : "not accepted")
                    + ", in use before " + before + ", after " + after);
                return accepted;
            }
            catch (java.io.IOException | RuntimeException e) {
                note("switch to profile " + profile + ": " + e.getMessage());
                return false;
            }
            finally {
                close(channel);
            }
        }

        private static byte[] fromHex(String text) {
            final byte[] out = new byte[text.length() / 2];
            for (int i = 0; i < out.length; i++)
                out[i] = (byte) Integer.parseInt(text.substring(2 * i, 2 * i + 2), 16);
            return out;
        }

        private static String show(byte[] setting) {
            return setting == null ? "no answer" : RazerReply.hex(setting, setting.length);
        }

        // Moves A, but only if its old setting is known and can be written back
        private boolean moveButton() throws InterruptedException {
            RazerTalk.Channel channel = null;
            try {
                channel = m_opener.open();
                final byte[] old = RazerTalk.currentSetting(channel);
                note("A was set to " + show(old));
                if (old == null || !RazerTalk.isWritable(old)) {
                    note("not moved, as the old setting could not be put back");
                    return false;
                }
                if (!m_recorder.m_saved.edit().putString(OLD_SETTING, show(old))
                        .putString(NEW_SETTING, show(m_setting)).commit()) {
                    note("not moved, as the old setting could not be saved");
                    return false;
                }
                final boolean ok = RazerTalk.write(channel, m_setting);
                note("A moved to " + show(m_setting) + ": " + (ok ? "accepted, reads back the same" : "NOT accepted"));
                return ok;
            }
            catch (java.io.IOException | RuntimeException e) {
                note("moving A: " + e.getMessage());
                return false;
            }
            finally {
                close(channel);
            }
        }

        // True if there is nothing (more) to put back
        private boolean putBack() throws InterruptedException {
            final String old = m_recorder.m_saved.getString(OLD_SETTING, "");
            if (old.isEmpty())
                return true;
            RazerTalk.Channel channel = null;
            boolean done = false;
            try {
                channel = m_opener.open();
                final String now = show(RazerTalk.currentSetting(channel));
                if (now.equals(old)) {
                    note("A has its old setting " + old);
                    done = true;
                }
                else if (now.equals(m_recorder.m_saved.getString(NEW_SETTING, ""))) {
                    done = RazerTalk.write(channel, fromHex(old));
                    note("A back to " + old + ": " + (done ? "accepted, reads back the same" : "NOT accepted"));
                }
                else if (!now.equals(show(null))) {
                    note("A is set to " + now + " by something else, left alone");
                    done = true;
                }
            }
            catch (java.io.IOException | RuntimeException e) {
                note("putting A back: " + e.getMessage());
            }
            finally {
                close(channel);
            }
            if (done)
                m_recorder.m_saved.edit().remove(OLD_SETTING).remove(NEW_SETTING).commit();
            return done;
        }

        private void pending(boolean on) {
            // written right away, as the app can be closed at any time
            m_recorder.m_saved.edit().putBoolean(PENDING, on).commit();
        }

        @Override
        public void run() {
            boolean normal = false;
            try {
                if (!m_only_back) {
                    pending(true);
                    // something may be left from an earlier test
                    final boolean ok = (m_setting == null || putBack() && moveButton()) && change(RazerTalk.TOUCH_PROFILE);
                    m_recorder.m_handler.post(() -> m_listener.started(ok));
                    if (ok && !m_stop.await(LIMIT_S, java.util.concurrent.TimeUnit.SECONDS))
                        note("time is up");
                }
            }
            catch (InterruptedException e) {
                note("interrupted");
            }
            try {
                for (int i = 0; i < 5 && !normal; i++) {
                    if (i > 0)
                        sleep(300);
                    normal = change(RazerTalk.NORMAL_PROFILE);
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

    private android.widget.FrameLayout m_root;
    private TouchPad m_pad;

    // Shows where the touches land
    private class TouchPad extends android.widget.FrameLayout {
        private final android.graphics.Paint m_paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final List<float[]> m_dots = new ArrayList<>(); // x, y, 1 if from the controller
        private final TextView m_text;
        private float[] m_target;

        // The finger, where there is no button
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (m_choosing != null && event.getActionMasked() == MotionEvent.ACTION_DOWN)
                spotChosen(event.getRawX(), event.getRawY());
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
            box.addView(button("Stop", surface, accent, color, color_on, v -> stopTouchTest()));
            addView(box, new LayoutParams(dp(520), LayoutParams.WRAP_CONTENT, Gravity.CENTER));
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
            if (m_target != null) {
                m_paint.setStyle(android.graphics.Paint.Style.STROKE);
                m_paint.setStrokeWidth(dp(3));
                m_paint.setColor(Color.parseColor("#22b5e8"));
                canvas.drawCircle(m_target[0] - at[0], m_target[1] - at[1], dp(26), m_paint);
                m_paint.setStyle(android.graphics.Paint.Style.FILL);
            }
            for (float[] dot : m_dots) {
                m_paint.setColor(Color.parseColor(dot[2] > 0 ? "#3ba935" : "#8a97a5"));
                canvas.drawCircle(dot[0] - at[0], dot[1] - at[1], dp(dot[2] > 0 ? 16 : 8), m_paint);
            }
        }
    }

    private void startTouchTest(UsbManager manager, UsbDevice device) {
        beginTouchTest(() -> new CommandPart(manager, device), false, null);
    }

    // Picks the new place for A first, by tapping on it
    private TouchTest.Opener m_choosing;

    private void chooseSpot(UsbManager manager, UsbDevice device) {
        chooseSpot(() -> new CommandPart(manager, device));
    }

    private void chooseSpot(TouchTest.Opener opener) {
        if (m_reading || Watcher.s_running != null || TouchTest.s_running != null || m_pad != null)
            return;
        m_pad = m_new_pad.get();
        m_pad.m_text.setText("Tap the place where A should go.\nThis is only for the test, the old place comes back after it.");
        m_root.addView(m_pad);
        m_choosing = opener;
    }

    private void spotChosen(float x, float y) {
        final TouchTest.Opener opener = m_choosing;
        m_choosing = null;
        final android.graphics.Point size = new android.graphics.Point();
        getWindowManager().getDefaultDisplay().getRealSize(size);
        final byte[] setting = settingFor(x / size.x, y / size.y, getWindowManager().getDefaultDisplay().getRotation());
        m_pad.m_target = new float[] { x, y };
        m_pad.m_text.setText("Moving A...");
        m_pad.invalidate();
        beginTouchTest(opener, false, setting);
        final TouchTest test = TouchTest.s_running;
        if (test != null)
            test.note(String.format(Locale.ROOT, "aimed at %.1f%% from the left, %.1f%% from the top", 100 * x / size.x, 100 * y / size.y));
    }

    // The controller counts from the top left of the phone held upright
    private static byte[] settingFor(float x, float y, int rotation) {
        final float up_x, up_y;
        switch (rotation) {
            case android.view.Surface.ROTATION_90: up_x = 1 - y; up_y = x; break;
            case android.view.Surface.ROTATION_180: up_x = 1 - x; up_y = 1 - y; break;
            case android.view.Surface.ROTATION_270: up_x = y; up_y = 1 - x; break;
            default: up_x = x; up_y = y; break;
        }
        return RazerTalk.touchSetting(
            Math.max(0, Math.min(RazerTalk.MAX_X, Math.round(up_x * RazerTalk.MAX_X))),
            Math.max(0, Math.min(RazerTalk.MAX_Y, Math.round(up_y * RazerTalk.MAX_Y))));
    }

    private void beginTouchTest(TouchTest.Opener opener, boolean only_back, byte[] setting) {
        if (m_reading || Watcher.s_running != null || TouchTest.s_running != null)
            return;
        if (!only_back && m_pad == null) {
            m_pad = m_new_pad.get();
            m_root.addView(m_pad);
        }
        m_recorder.m_paused = true;
        final TouchTest test = new TouchTest(opener, m_recorder, new TouchTest.Listener() {
            private boolean m_started = only_back;

            @Override
            public void started(boolean ok) {
                m_started = ok;
                if (ok && m_pad != null)
                    m_pad.m_text.setText((setting != null ? "A moved. Press A a few times.\n" : "Touch mode is on. Press A a few times.\n")
                        + "Green dots are touches from the controller.\nThis stops by itself after 30 seconds.");
            }

            @Override
            public void ended(boolean normal) {
                if (m_pad != null)
                    m_root.removeView(m_pad);
                m_pad = null;
                m_recorder.m_paused = false;
                m_recorder.snapshot();
                Toast.makeText(m_recorder.m_context, normal ? (!m_started ? "The test could not start, the report says why" : setting != null ? "Back to normal, and A is back in its old place" : "The controller is back to normal")
                    : "Could not switch back. Unplug the controller, connect it again and open this page",
                    Toast.LENGTH_LONG).show();
            }
        }, only_back, setting);
        TouchTest.s_running = test;
        test.start();
    }

    private void stopTouchTest() {
        if (m_choosing != null) {
            m_choosing = null;
            m_root.removeView(m_pad);
            m_pad = null;
        }
        final TouchTest running = TouchTest.s_running;
        if (running != null)
            running.finish();
    }

    // If an earlier test could not switch back
    private void backToNormal() {
        final UsbManager manager = (UsbManager) getSystemService(USB_SERVICE);
        if (manager == null || TouchTest.s_running != null 
            || !m_recorder.m_saved.getBoolean(TouchTest.PENDING, false) && !m_recorder.m_saved.contains(TouchTest.OLD_SETTING))
            return;
        final UsbDevice device = findController(manager);
        if (device != null)
            withController((usb, found) -> beginTouchTest(() -> new CommandPart(usb, found), true, null));
    }

    private interface PadMaker {
        TouchPad get();
    }
    private PadMaker m_new_pad;


    // ---- Live presses and touches ----

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        final TouchTest test = TouchTest.s_running;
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

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        logMotion(event, "touch");
        final TouchTest test = TouchTest.s_running;
        final int action = event.getActionMasked();
        if (test != null && m_pad != null && (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN)) {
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
        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        logMotion(event, "motion");
        return super.dispatchGenericMotionEvent(event);
    }
}
