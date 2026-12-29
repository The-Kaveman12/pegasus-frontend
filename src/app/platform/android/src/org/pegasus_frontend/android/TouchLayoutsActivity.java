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
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


// The touch layouts of the games: takes them from the controller, shows where
// the buttons are, and turns them on and off. Opened from the settings through
// pegasus-touch-layouts://open?dark=<0 or 1>
public class TouchLayoutsActivity extends Activity {
    private static final String PERMISSION = "org.pegasus_frontend.android.TOUCH_LAYOUTS_PAGE_USB";

    private static class Game {
        String app;
        String label;
        boolean is_game;
    }

    private interface Work {
        boolean run(TouchSession session) throws InterruptedException;
    }

    private TouchLayoutStore m_store;
    private UsbManager m_usb;
    private BroadcastReceiver m_permission;
    private Runnable m_after_permission;
    private boolean m_busy = false;
    private boolean m_all = false;
    private Game m_open; // null: the list
    private String m_focus = "";
    private List<Game> m_games = new ArrayList<>();
    private LinearLayout m_page;

    private int m_color, m_faint, m_surface, m_accent, m_color_on;


    // ---- Look, the same colors as ui/Look.qml ----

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

    private Button button(String label, Runnable action) {
        final Button view = new Button(this);
        final int[] focused = { android.R.attr.state_focused };
        final int[] pressed = { android.R.attr.state_pressed };
        final StateListDrawable back = new StateListDrawable();
        back.addState(pressed, box(m_accent, 24));
        back.addState(focused, box(m_accent, 24));
        back.addState(new int[0], box(m_surface, 24));
        view.setBackground(back);
        view.setTextColor(new ColorStateList(
            new int[][] { pressed, focused, {} }, new int[] { m_color_on, m_color_on, m_color }));
        view.setText(label);
        view.setTextSize(15);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setAllCaps(false);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setStateListAnimator(null);
        view.setMinimumWidth(0);
        view.setMinWidth(0);
        view.setPadding(dp(20), 0, dp(20), 0);
        view.setOnClickListener(v -> action.run());
        final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
        params.setMarginStart(dp(8));
        view.setLayoutParams(params);
        return view;
    }

    private Button wide(String label, Runnable action) {
        final Button view = button(label, action);
        view.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        params.topMargin = dp(8);
        view.setLayoutParams(params);
        return view;
    }

    private LinearLayout bar(String name) {
        final LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        final TextView title = text(name, 22, m_color);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return bar;
    }

    // A small screen with the places of the buttons on it
    private class Preview extends View {
        private final TouchLayout m_layout;
        private final Paint m_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float m_ratio;

        Preview(Context context, TouchLayout layout) {
            super(context);
            m_layout = layout;
            final android.graphics.Point size = new android.graphics.Point();
            getWindowManager().getDefaultDisplay().getRealSize(size);
            m_ratio = Math.min(size.x, size.y) / (float) Math.max(size.x, size.y);
        }

        @Override
        protected void onMeasure(int width, int height) {
            final int w = MeasureSpec.getSize(width);
            setMeasuredDimension(w, Math.round(w * m_ratio));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), h = getHeight();
            m_paint.setStyle(Paint.Style.FILL);
            m_paint.setColor(m_surface);
            canvas.drawRoundRect(0, 0, w, h, dp(16), dp(16), m_paint);
            for (byte[] setting : m_layout.settings) {
                final boolean camera = TouchLayout.isCamera(setting);
                final float x = TouchLayout.left(setting) * w, y = TouchLayout.top(setting) * h;
                // the reach of a camera is most of the screen
                final float radius = !TouchLayout.isStick(setting) ? dp(11) : camera ? dp(22) : Math.max(dp(16), TouchLayout.reach(setting) * h);
                m_paint.setStyle(TouchLayout.isStick(setting) ? Paint.Style.STROKE : Paint.Style.FILL);
                m_paint.setStrokeWidth(dp(2));
                m_paint.setColor(m_accent);
                canvas.drawCircle(x, y, radius, m_paint);
                m_paint.setStyle(Paint.Style.FILL);
                m_paint.setColor(TouchLayout.isStick(setting) ? m_color : m_color_on);
                m_paint.setTextAlign(Paint.Align.CENTER);
                m_paint.setTextSize(dp(9));
                String name = TouchLayout.name(TouchLayout.key(setting));
                if (TouchLayout.isStick(setting) && TouchLayout.isAim(setting))
                    continue; // the button in its middle has the name
                if (TouchLayout.isStick(setting))
                    name = (setting[1] == RazerTalk.LEFT_STICK ? "L" : "R") + (camera ? " camera" : " stick");
                canvas.drawText(name, x, y + dp(3), m_paint);
            }
        }
    }


    // ---- Pages ----

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        m_store = new TouchLayoutStore(this);
        m_usb = (UsbManager) getSystemService(USB_SERVICE);
        // here and not when a game starts, as Android may ask about notifications
        TouchLayoutService.createChannel(this);

        final Uri asked = getIntent().getData();
        final SharedPreferences saved = getSharedPreferences("touch_layouts_page", MODE_PRIVATE);
        final String value = asked != null ? asked.getQueryParameter("dark") : null;
        if (value != null)
            saved.edit().putBoolean("dark", !value.equals("0")).apply();
        final boolean dark = value != null ? !value.equals("0") : saved.getBoolean("dark", true);

        m_color = Color.parseColor(dark ? "#dbe7f2" : "#4a525c");
        m_faint = Color.parseColor(dark ? "#9fb0c2" : "#5b6570");
        m_surface = Color.parseColor(dark ? "#22364c" : "#ffffff");
        m_accent = Color.parseColor(dark ? "#3cc3f2" : "#22b5e8");
        m_color_on = Color.parseColor(dark ? "#0b1420" : "#ffffff");
        final int top = Color.parseColor(dark ? "#17263a" : "#e9eff4");
        final int bottom = Color.parseColor(dark ? "#0b1420" : "#d3dee7");

        m_page = new LinearLayout(this);
        m_page.setOrientation(LinearLayout.VERTICAL);
        m_page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { top, bottom }));
        m_page.setPadding(dp(48), dp(16), dp(48), 0);
        if (Build.VERSION.SDK_INT >= 28) {
            // Draw into the camera cutout, as the rest of Pegasus does
            final android.view.WindowManager.LayoutParams params = getWindow().getAttributes();
            params.layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(params);
        }
        setContentView(m_page);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        show();
        new Thread(() -> {
            final List<Game> games = findGames();
            runOnUiThread(() -> {
                m_games = games;
                if (m_open == null)
                    show();
            });
        }).start();
    }

    @Override
    protected void onDestroy() {
        if (m_permission != null)
            unregisterReceiver(m_permission);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (m_open == null) {
            super.onBackPressed();
            return;
        }
        m_open = null;
        show();
    }

    private List<Game> findGames() {
        final PackageManager manager = getPackageManager();
        final Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        final Set<String> seen = new HashSet<>();
        final List<Game> out = new ArrayList<>();
        for (ResolveInfo info : manager.queryIntentActivities(launcher, 0)) {
            final ApplicationInfo app = info.activityInfo.applicationInfo;
            if (app.packageName.equals(getPackageName()) || !seen.add(app.packageName))
                continue;
            final Game game = new Game();
            game.app = app.packageName;
            game.label = String.valueOf(manager.getApplicationLabel(app));
            game.is_game = (app.flags & ApplicationInfo.FLAG_IS_GAME) != 0
                || Build.VERSION.SDK_INT >= 26 && app.category == ApplicationInfo.CATEGORY_GAME;
            out.add(game);
        }
        Collections.sort(out, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return out;
    }

    private void show() {
        m_page.removeAllViews();
        final LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(8), 0, dp(24));
        final ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.addView(content);

        m_page.addView(m_open == null ? showList(content) : showGame(content, m_open));
        m_page.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        final View focus = m_page.findViewWithTag("focus");
        if (focus != null)
            focus.requestFocus();
    }

    private View showList(LinearLayout content) {
        final LinearLayout bar = bar("Touch layouts");
        if (!m_store.get(TouchSession.FIRST).isEmpty())
            bar.addView(button("Put old layout back", this::askPutBack));
        bar.addView(button(m_all ? "Only games" : "All apps", () -> {
            m_all = !m_all;
            m_focus = "";
            show();
        }));
        bar.addView(button("Close", this::finish));

        content.addView(text(m_games.isEmpty() ? "Looking for games..."
            : "Choose a game. Its layout is used when you start the game from Pegasus.", 14, m_faint));
        final List<Game> sorted = new ArrayList<>();
        final List<String> states = new ArrayList<>();
        for (Game game : m_games) {
            final TouchLayout layout = m_store.load(game.app);
            if (layout != null) {
                sorted.add(states.size(), game);
                states.add(layout.enabled ? "on" : "off");
            }
        }
        for (Game game : m_games) {
            if (!sorted.contains(game) && (m_all || game.is_game))
                sorted.add(game);
        }
        for (int i = 0; i < sorted.size(); i++) {
            final Game game = sorted.get(i);
            final Button row = wide(game.label + (i < states.size() ? "  \u2022  layout " + states.get(i) : ""), () -> {
                m_open = game;
                m_focus = game.app;
                show();
            });
            if (m_focus.isEmpty() ? i == 0 : m_focus.equals(game.app))
                row.setTag("focus");
            content.addView(row);
        }
        return bar;
    }

    private View showGame(LinearLayout content, Game game) {
        final TouchLayout layout = m_store.load(game.app);
        final LinearLayout bar = bar(game.label);
        final Button take = button(layout == null ? "Take from controller" : "Take again", () -> askTake(game));
        take.setTag("focus");
        bar.addView(take);
        if (layout == null) {
            bar.addView(button("Back", this::onBackPressed));
            final TextView steps = text(
                "This game has no touch layout yet.\n\n"
                + "1. Start the game once with Razer Cortex, so that its layout is in the controller.\n"
                + "2. Force stop Cortex. Keep the controller connected.\n"
                + "3. Come back here and choose Take from controller.\n\n"
                + "Some online games do not allow mapped touches and could ban an account.", 15, m_color);
            steps.setLineSpacing(dp(3), 1);
            content.addView(steps);
            return bar;
        }

        bar.addView(button(layout.enabled ? "Turn off" : "Turn on", () -> {
            layout.enabled = !layout.enabled;
            if (!m_store.save(game.app, layout))
                say("Could not be saved");
            show();
        }));
        bar.addView(button("Remove", () -> new AlertDialog.Builder(this)
            .setMessage("Remove the touch layout of " + game.label + "?")
            .setPositiveButton("Remove", (dialog, which) -> {
                if (!m_store.remove(game.app))
                    say("Could not be removed");
                show();
            })
            .setNegativeButton("Cancel", null)
            .show()));
        bar.addView(button("Back", this::onBackPressed));

        final StringBuilder about = new StringBuilder(layout.enabled
            ? "On: used when you start this game from Pegasus." : "Off: the game gets the normal buttons.");
        final java.util.Set<String> used = new java.util.HashSet<>();
        for (byte[] setting : layout.settings) {
            used.add(TouchLayout.name(TouchLayout.key(setting)));
            if (TouchLayout.isStick(setting) && TouchLayout.isAim(setting))
                about.append(" While A is held, the right stick aims around it.");
        }
        final StringBuilder without = new StringBuilder();
        for (String key : layout.unused) {
            // most games have no aiming, and A can be set in either of two ways
            if (!key.endsWith(TouchLayout.AIM) && !used.contains(TouchLayout.name(key)))
                without.append(without.length() > 0 ? ", " : " ").append(TouchLayout.name(key));
        }
        if (without.length() > 0)
            about.append(" Without a touch:").append(without).append('.');
        final TextView info = text(about.toString(), 14, m_faint);
        info.setPadding(0, 0, 0, dp(8));
        content.addView(info);
        final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(480), ViewGroup.LayoutParams.WRAP_CONTENT);
        params.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(new Preview(this, layout), params);
        return bar;
    }


    // ---- Controller ----

    private void say(String message) {
        if (!isFinishing())
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void askTake(Game game) {
        if (m_store.load(game.app) == null) {
            take(game);
            return;
        }
        new AlertDialog.Builder(this)
            .setMessage("Replace the saved layout of " + game.label + " with the one that is in the controller now?")
            .setPositiveButton("Replace", (dialog, which) -> take(game))
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void take(Game game) {
        final TouchLayout[] found = { null };
        withController(session -> {
            found[0] = session.read();
            return found[0] != null;
        }, () -> {
            say(m_store.save(game.app, found[0]) ? "Layout saved" : "The layout could not be saved");
            show();
        });
    }

    private void askPutBack() {
        new AlertDialog.Builder(this)
            .setMessage("Put the layout back that was in the controller before Pegasus first changed it? The saved layouts of your games stay.")
            .setPositiveButton("Put back", (dialog, which) -> withController(TouchSession::putFirstBack, () -> {
                say("The old layout is back");
                show();
            }))
            .setNegativeButton("Cancel", null)
            .show();
    }

    // Asks for access first, if needed
    private void withController(Work work, Runnable then) {
        final UsbDevice device = RazerUsb.find(m_usb);
        if (device == null) {
            say("No Razer controller found on USB");
            return;
        }
        if (m_usb.hasPermission(device)) {
            run(device, work, then);
            return;
        }
        m_after_permission = () -> {
            // asks the system again, the content of the message is not trusted
            final UsbDevice now = RazerUsb.find(m_usb);
            if (now != null && m_usb.hasPermission(now))
                run(now, work, then);
            else
                say("Android did not allow access to the controller");
        };
        if (m_permission == null) {
            m_permission = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    final Runnable next = m_after_permission;
                    m_after_permission = null;
                    if (next != null)
                        next.run();
                }
            };
            registerReceiver(m_permission, new IntentFilter(PERMISSION));
        }
        // The system adds its answer to this intent, so it has to be mutable
        final int mutable = Build.VERSION.SDK_INT >= 31 ? android.app.PendingIntent.FLAG_MUTABLE : 0;
        m_usb.requestPermission(device, android.app.PendingIntent.getBroadcast(
            this, 1, new Intent(PERMISSION).setPackage(getPackageName()), mutable));
    }

    private void run(UsbDevice device, Work work, Runnable then) {
        if (m_busy)
            return;
        m_busy = true;
        say("Talking to the controller...");
        new Thread(() -> {
            final List<String> notes = new ArrayList<>();
            boolean ok = false;
            try (RazerUsb channel = new RazerUsb(m_usb, device)) {
                ok = work.run(new TouchSession(channel, m_store, notes));
            }
            catch (IOException | RuntimeException | InterruptedException e) {
                notes.add("Controller: " + e.getMessage());
            }
            final boolean result = ok;
            runOnUiThread(() -> {
                m_busy = false;
                if (isFinishing() || isDestroyed())
                    return;
                if (!notes.isEmpty())
                    new AlertDialog.Builder(this).setMessage(TextUtils.join("\n", notes)).setPositiveButton("OK", null).show();
                if (result)
                    then.run();
            });
        }).start();
    }
}
