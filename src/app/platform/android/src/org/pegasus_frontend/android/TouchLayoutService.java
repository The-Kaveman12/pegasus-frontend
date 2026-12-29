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

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;


// Runs while a game with a touch layout is played. It puts the layout into the
// controller and switches it to touches, and back to normal buttons when Pegasus
// is on the screen again. In a process of its own, so that it stays small
public class TouchLayoutService extends Service {
    private static final String TAG = "TouchLayout";
    private static final String CHANNEL = "touch_layout";
    private static final String START = "start";
    private static final String STOP = "stop";
    private static final String TOGGLE = "toggle";
    private static final String PERMISSION = "org.pegasus_frontend.android.TOUCH_LAYOUT_USB";
    private static final String APP = "app";
    private static final String ASKED_FOR = "asked_for";
    private static final String NO_ACCESS =
        "Pegasus has no access to the controller. To try again, unplug it, connect it and allow access";
    // Until the game covers Pegasus, so that a question is not lost below it
    private static final int ASK_AFTER_MS = 2500;
    private static final int TRIES = 4;
    private static final int MAX_RECONNECTS = 5;

    private final Handler m_main = new Handler(Looper.getMainLooper());
    private HandlerThread m_thread;
    private Handler m_worker; // the only thread that talks to the controller
    private UsbManager m_usb;
    private TouchLayoutStore m_store;

    // These belong to the main thread
    private String m_app = "";
    private boolean m_wanted = false; // touches, not normal buttons
    private boolean m_stopping = false;
    private int m_order = 0; // answers to older orders are ignored
    private int m_reconnects = 0;
    private String m_text = "";
    private TouchOverlay m_overlay; // null: none


    // ---- Used by Pegasus ----

    private static void order(Context context, Intent intent) {
        try {
            if (Build.VERSION.SDK_INT >= 26)
                context.startForegroundService(intent);
            else
                context.startService(intent);
        }
        catch (RuntimeException e) {
            // a game has to start even if this does not work
            Log.w(TAG, "could not start", e);
        }
    }

    // Does nothing if the game has no layout, or if there is no controller
    static void gameStarts(Context context, String app) {
        final TouchLayout layout = new TouchLayoutStore(context).load(app);
        if (layout == null || !layout.enabled || RazerUsb.find((UsbManager) context.getSystemService(USB_SERVICE)) == null)
            return;
        order(context, new Intent(context, TouchLayoutService.class).setAction(START).putExtra(APP, app));
    }

    // Without a controller this waits until one is connected again
    static void gameEnds(Context context) {
        if (!new TouchLayoutStore(context).active().isEmpty()
            && RazerUsb.find((UsbManager) context.getSystemService(USB_SERVICE)) != null)
            order(context, new Intent(context, TouchLayoutService.class).setAction(STOP));
    }

    static void createChannel(Context context) {
        if (Build.VERSION.SDK_INT < 26)
            return;
        ((NotificationManager) context.getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(
            new NotificationChannel(CHANNEL, "Touch layout", NotificationManager.IMPORTANCE_LOW));
    }


    // ---- Service ----

    private final BroadcastReceiver m_receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(intent.getAction())) {
                if (RazerUsb.find(m_usb) == null)
                    show("The controller is not connected");
                return;
            }
            final UsbDevice device = RazerUsb.find(m_usb);
            if (device == null || m_app.isEmpty())
                return;
            if (PERMISSION.equals(intent.getAction())) {
                // asks the system, the content of the message is not trusted
                if (m_usb.hasPermission(device))
                    apply();
                else
                    failed(NO_ACCESS);
            }
            else if (m_reconnects++ < MAX_RECONNECTS) {
                apply();
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        m_usb = (UsbManager) getSystemService(USB_SERVICE);
        m_store = new TouchLayoutStore(this);
        m_thread = new HandlerThread("controller");
        m_thread.start();
        m_worker = new Handler(m_thread.getLooper());
        createChannel(this);
        final IntentFilter filter = new IntentFilter(PERMISSION);
        filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
        filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        registerReceiver(m_receiver, filter);
    }

    @Override
    public void onDestroy() {
        hideOverlay();
        unregisterReceiver(m_receiver);
        m_main.removeCallbacksAndMessages(null);
        m_thread.quitSafely();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        final String action = intent != null ? String.valueOf(intent.getAction()) : STOP;
        if (m_app.isEmpty())
            m_app = m_store.active();
        switch (action) {
            case START:
                m_app = String.valueOf(intent.getStringExtra(APP));
                m_wanted = true;
                m_stopping = false;
                m_reconnects = 0;
                hideOverlay(); // of another game
                // noted before anything is changed
                if (!m_store.setActive(m_app)) {
                    show("");
                    failed("The touch layout could not be started");
                    end();
                    return START_NOT_STICKY;
                }
                break;
            case TOGGLE:
                m_wanted = !m_wanted;
                break;
            default:
                hideOverlay();
                m_wanted = false;
                m_stopping = true;
                break;
        }
        show(m_stopping || !m_wanted ? "Switching to normal buttons" : "Switching to touches");
        apply();
        return START_NOT_STICKY;
    }

    private void hideOverlay() {
        if (m_overlay != null)
            m_overlay.hide();
        m_overlay = null;
    }

    private void showOverlay(boolean touches) {
        if (m_overlay == null) {
            final TouchLayout layout = m_store.load(m_app);
            if (layout == null || !TouchBubble.isOn(m_store) || !TouchOverlay.isAllowed(this))
                return;
            m_overlay = new TouchOverlay(this, m_store, layout, new TouchOverlay.Listener() {
                @Override
                public void toggle() {
                    startService(new Intent(TouchLayoutService.this, TouchLayoutService.class).setAction(TOGGLE));
                }

                @Override
                public void open() {
                    try {
                        startActivity(openPegasus());
                    }
                    catch (RuntimeException e) {
                        Log.w(TAG, "could not open Pegasus", e);
                    }
                }
            });
        }
        m_overlay.show(touches);
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        if (m_overlay != null)
            m_overlay.screenChanged();
    }

    private Intent openPegasus() {
        return new Intent(this, MainActivity.class)
            .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    private void end() {
        stopForeground(true);
        stopSelf();
    }

    private void failed(String text) {
        Log.w(TAG, text);
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
        if (m_stopping)
            end(); // the next time that Pegasus is opened, it tries again
        else
            show(text);
    }

    private void askForAccess(UsbDevice device) {
        // once for each connection, it would come back forever if it was refused
        if (m_store.get(ASKED_FOR).equals(device.getDeviceName()) || !m_store.set(ASKED_FOR, device.getDeviceName())) {
            failed(NO_ACCESS);
            return;
        }
        // The system adds its answer to this intent, so it has to be mutable
        final int mutable = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
        m_usb.requestPermission(device, PendingIntent.getBroadcast(
            this, 0, new Intent(PERMISSION).setPackage(getPackageName()), mutable));
    }

    // Brings the controller to the wanted state
    private void apply() {
        final int order = ++m_order;
        final UsbDevice device = RazerUsb.find(m_usb);
        if (device == null) {
            if (m_stopping)
                end(); // stays noted, for when it is connected again
            else
                show("The controller is not connected");
            return;
        }
        if (!m_usb.hasPermission(device)) {
            show("Waiting for access to the controller");
            m_main.postDelayed(() -> {
                if (order == m_order)
                    askForAccess(device);
            }, m_stopping ? 0 : ASK_AFTER_MS);
            return;
        }

        final boolean touches = m_wanted;
        final String app = m_app;
        m_worker.post(() -> {
            final List<String> notes = new ArrayList<>();
            final boolean ok = work(device, touches ? m_store.load(app) : null, touches, notes);
            m_main.post(() -> {
                if (order == m_order)
                    done(ok, touches, notes);
            });
        });
    }

    // On a connection of its own each time, so that a broken one does no harm
    private boolean work(UsbDevice device, TouchLayout layout, boolean touches, List<String> notes) {
        if (touches && layout == null) {
            notes.add("The layout of this game could not be read");
            return false;
        }
        for (int i = 0; i < TRIES; i++) {
            notes.clear();
            try {
                if (i > 0)
                    Thread.sleep(400);
                try (RazerUsb channel = new RazerUsb(m_usb, device)) {
                    final TouchSession session = new TouchSession(channel, m_store, notes);
                    if (touches ? session.start(layout) : session.stop())
                        return true;
                }
            }
            catch (IOException | RuntimeException e) {
                notes.add("Controller: " + e.getMessage());
            }
            catch (InterruptedException e) {
                return false;
            }
        }
        return false;
    }

    private void done(boolean ok, boolean touches, List<String> notes) {
        final StringBuilder text = new StringBuilder();
        for (String note : notes) {
            Log.i(TAG, note);
            text.append(text.length() > 0 ? ". " : "").append(note);
        }
        if (!ok) {
            failed(text.length() > 0 ? text.toString() : "The controller did not switch to its normal buttons");
            return;
        }
        if (m_stopping) {
            m_store.setActive("");
            end();
            return;
        }
        final String state = touches ? "Touch layout is on" : "Normal buttons are on";
        Toast.makeText(this, state, Toast.LENGTH_SHORT).show();
        showOverlay(touches);
        show(text.length() > 0 ? state + ". " + text : state);
    }

    private String label() {
        try {
            final PackageManager manager = getPackageManager();
            return manager.getApplicationLabel(manager.getApplicationInfo(m_app, 0)).toString();
        }
        catch (PackageManager.NameNotFoundException e) {
            return "Touch layout";
        }
    }

    private void show(String text) {
        m_text = text;
        final int immutable = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        final Intent toggle = new Intent(this, TouchLayoutService.class).setAction(TOGGLE);
        final Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        startForeground(2, builder
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle(label())
            .setContentText(m_text)
            .setStyle(new Notification.BigTextStyle().bigText(m_text))
            .setContentIntent(PendingIntent.getActivity(this, 0, openPegasus(), immutable))
            .addAction(new Notification.Action.Builder(0, m_wanted ? "Use normal buttons" : "Use touches",
                PendingIntent.getService(this, 1, toggle, immutable)).build())
            .build());
    }
}
