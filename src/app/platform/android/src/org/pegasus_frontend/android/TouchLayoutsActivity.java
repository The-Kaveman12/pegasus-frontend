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

    private static final int PICK_PICTURE = 1;
    private static final int SAVE_BACKUP = 2;
    private static final int OPEN_BACKUP = 3;
    private static final int MAX_BACKUP = 1 << 20;
    // Only while a layout is changed
    private TouchEdit m_edit;
    private TouchEditorView m_editor;
    private LinearLayout m_tools;
    private Button m_smaller, m_larger, m_undo;

    private boolean m_dark;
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
                if (TouchLayout.isStick(setting) && TouchLayout.isAim(setting))
                    continue; // the button in its middle has the name
                canvas.drawText(TouchEditorView.name(setting), x, y + dp(3), m_paint);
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

        m_dark = dark;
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
        hideBars();

        show();
        restore(state);
        new Thread(() -> {
            final List<Game> games = findGames();
            runOnUiThread(() -> {
                m_games = games;
                if (m_open == null)
                    show();
            });
        }).start();
    }

    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    // They come back when another app was in front, such as the one to choose a file
    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused)
            hideBars();
    }

    @Override
    protected void onDestroy() {
        if (m_permission != null)
            unregisterReceiver(m_permission);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (m_editor != null) {
            askLeave();
            return;
        }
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
        final boolean bubble = TouchBubble.isOn(m_store) && TouchOverlay.isAllowed(this);
        bar.addView(button(bubble ? "Bubble: on" : "Bubble: off", () -> setBubble(!bubble)));
        bar.addView(button("Backup", this::askBackup));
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
        // only needed to find problems, so it is at the end
        if (!m_games.isEmpty()) {
            final TextView title = text("If something does not work", 14, m_faint);
            title.setPadding(0, dp(24), 0, 0);
            content.addView(title);
            content.addView(wide("Check what the controller reports...", () -> startActivity(
                new Intent(this, ControllerCheckActivity.class).setData(Uri.parse("pegasus-controller-check://open?dark=" + (m_dark ? 1 : 0))))));
        }
        return bar;
    }

    private View showGame(LinearLayout content, Game game) {
        final TouchLayout layout = m_store.load(game.app);
        final LinearLayout bar = bar(game.label);
        final Button take = button(layout == null ? "Take from controller" : "Take again", () -> askTake(game));
        final Button edit = button("Edit", () -> edit(game, m_store.load(game.app)));
        (layout == null ? take : edit).setTag("focus");
        if (layout != null)
            bar.addView(edit);
        bar.addView(take);
        if (layout == null) {
            bar.addView(button("Basic layout", () -> {
                if (!m_store.save(game.app, TouchLayout.basic()))
                    say("The layout could not be saved");
                show();
            }));
            bar.addView(button("Copy from a game", () -> askCopy(game)));
            bar.addView(button("Back", this::onBackPressed));
            final TextView steps = text(
                "This game has no touch layout yet.\n\n"
                + "Choose Basic layout or copy the one of another game, then move the buttons to their places with Edit.\n\n"
                + "Or take one that you made with Razer Cortex:\n"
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


    // ---- Editor ----

    private void askCopy(Game game) {
        final List<Game> from = new ArrayList<>();
        for (Game other : m_games) {
            if (m_store.load(other.app) != null)
                from.add(other);
        }
        if (from.isEmpty()) {
            say("No other game has a layout yet");
            return;
        }
        final String[] names = new String[from.size()];
        for (int i = 0; i < names.length; i++)
            names[i] = from.get(i).label;
        new AlertDialog.Builder(this)
            .setTitle("Copy the layout of")
            .setItems(names, (dialog, which) -> {
                final TouchLayout layout = m_store.load(from.get(which).app);
                say(layout != null && m_store.save(game.app, layout) ? "Layout copied" : "The layout could not be copied");
                show();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void edit(Game game, TouchLayout layout) {
        if (layout == null)
            return;
        m_edit = new TouchEdit(layout);
        m_editor = new TouchEditorView(this, m_edit, m_accent, m_color_on, Color.parseColor("#0b1420"), new TouchEditorView.Listener() {
            @Override
            public void changed() {
                updateTools();
            }

            @Override
            public void dragging(boolean on) {
                // the place below the buttons can be used too
                m_tools.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
            }
        });
        m_tools = new LinearLayout(this);
        m_tools.setGravity(Gravity.CENTER_VERTICAL);
        m_tools.setBackground(box(0xb0000000, 32));
        m_tools.setPadding(0, dp(8), dp(8), dp(8));
        m_smaller = button("Smaller", () -> resize(1 / 1.1f));
        m_larger = button("Larger", () -> resize(1.1f));
        m_undo = button("Undo", () -> {
            m_edit.undo();
            m_editor.invalidate();
            updateTools();
        });
        m_tools.addView(button("Save", this::saveEdit));
        m_tools.addView(m_undo);
        m_tools.addView(m_smaller);
        m_tools.addView(m_larger);
        m_tools.addView(button("Picture", this::pickPicture));
        // for a control that is below this bar
        m_tools.addView(button("\u2195", () -> placeTools(((android.widget.FrameLayout.LayoutParams) m_tools.getLayoutParams()).gravity
            == (Gravity.TOP | Gravity.CENTER_HORIZONTAL))));
        m_tools.addView(button("Cancel", this::askLeave));

        final android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        frame.addView(m_editor, new android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        frame.addView(m_tools);
        placeTools(false);
        setContentView(frame);
        updateTools();
        m_editor.requestFocus();
        loadPicture(game.app);
        say("Drag to move. Or L1 and R1 to choose, D-pad to move, X for the menu");
    }

    private void placeTools(boolean below) {
        final android.widget.FrameLayout.LayoutParams params = new android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            (below ? Gravity.BOTTOM : Gravity.TOP) | Gravity.CENTER_HORIZONTAL);
        params.topMargin = params.bottomMargin = dp(12);
        m_tools.setLayoutParams(params);
    }

    private void updateTools() {
        final int size = m_edit.hasSize(m_edit.selected) ? View.VISIBLE : View.GONE;
        // a hidden or disabled button can not keep the focus
        if (size == View.GONE && (m_smaller.isFocused() || m_larger.isFocused()) || !m_edit.canUndo() && m_undo.isFocused())
            m_editor.requestFocus();
        m_smaller.setVisibility(size);
        m_larger.setVisibility(size);
        m_undo.setEnabled(m_edit.canUndo());
        m_undo.setAlpha(m_edit.canUndo() ? 1 : 0.4f);
    }

    private void resize(float factor) {
        m_edit.remember();
        m_edit.resize(m_edit.selected, factor);
        m_editor.invalidate();
        updateTools();
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        // between the controls and the buttons
        if (m_editor != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_BUTTON_X) {
            if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0)
                (m_editor.isFocused() ? m_tools.getChildAt(0) : m_editor).requestFocus();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void saveEdit() {
        // read again, so that nothing is saved that could not be used later
        if (TouchLayout.parse(m_edit.layout.toText()) == null || !m_store.save(m_open.app, m_edit.layout)) {
            say("The layout could not be saved");
            return;
        }
        say("Saved. It is used the next time you start the game from Pegasus");
        leaveEditor();
    }

    private void askLeave() {
        if (!m_edit.isChanged()) {
            leaveEditor();
            return;
        }
        new AlertDialog.Builder(this)
            .setMessage("Leave without saving your changes?")
            .setPositiveButton("Leave", (dialog, which) -> leaveEditor())
            .setNegativeButton("Stay", null)
            .show();
    }

    private void leaveEditor() {
        m_edit = null;
        m_editor = null;
        m_tools = null;
        setContentView(m_page);
        show();
    }

    private void pickPicture() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), PICK_PICTURE);
            say("Choose a screenshot of the game");
        }
        catch (android.content.ActivityNotFoundException e) {
            say("There is no app to choose a picture");
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null)
            return;
        final Uri from = data.getData();
        if (request == SAVE_BACKUP)
            saveBackup(from);
        else if (request == OPEN_BACKUP)
            openBackup(from);
        if (request != PICK_PICTURE || m_open == null)
            return;
        final String app = m_open.app;
        new Thread(() -> {
            String problem = null;
            try {
                final android.graphics.Bitmap picture = readPicture(from);
                if (picture == null)
                    problem = "This picture could not be read";
                else if (picture.getWidth() <= picture.getHeight())
                    problem = "This picture is upright. Choose a screenshot taken while the game was open";
                else if (!m_store.savePicture(app, picture))
                    problem = "The picture could not be saved";
            }
            catch (IOException | RuntimeException e) {
                problem = "This picture could not be read";
            }
            final String text = problem;
            runOnUiThread(() -> {
                if (text != null)
                    say(text);
                else
                    loadPicture(app);
            });
        }).start();
    }

    // Not larger than needed for the screen
    private android.graphics.Bitmap readPicture(Uri from) throws IOException {
        final android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (java.io.InputStream in = getContentResolver().openInputStream(from)) {
            android.graphics.BitmapFactory.decodeStream(in, null, options);
        }
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 3200)
            options.inSampleSize *= 2;
        try (java.io.InputStream in = getContentResolver().openInputStream(from)) {
            return android.graphics.BitmapFactory.decodeStream(in, null, options);
        }
    }

    private void loadPicture(String app) {
        new Thread(() -> {
            final java.io.File file = m_store.picture(app);
            final android.graphics.Bitmap picture = file != null && file.isFile()
                ? android.graphics.BitmapFactory.decodeFile(file.getPath()) : null;
            runOnUiThread(() -> {
                if (picture != null && m_editor != null && m_open != null && m_open.app.equals(app))
                    m_editor.setPicture(picture);
            });
        }).start();
    }

    // Android can close this page while a picture is chosen
    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (m_editor == null)
            return;
        state.putString("app", m_open.app);
        state.putString("label", m_open.label);
        state.putString("layout", m_edit.layout.toText());
    }

    private void restore(Bundle state) {
        final String text = state != null ? state.getString("layout") : null;
        final TouchLayout layout = text != null ? TouchLayout.parse(text) : null;
        if (layout == null)
            return;
        m_open = new Game();
        m_open.app = state.getString("app");
        m_open.label = state.getString("label");
        m_focus = m_open.app;
        edit(m_open, layout);
        m_edit.setSaved(m_store.load(m_open.app));
    }


    // ---- Bubble ----

    private void setBubble(boolean on) {
        if (!m_store.set(TouchBubble.ON, on ? "1" : "")) {
            say("Could not be saved");
            return;
        }
        show();
        if (!on || TouchOverlay.isAllowed(this))
            return;
        new AlertDialog.Builder(this)
            .setMessage("The bubble is shown over your games while their touch layout is used. It can show where the buttons are, "
                + "switch to normal buttons and open Pegasus.\n\nAndroid has to allow this: choose Pegasus in the list and allow it to be displayed over other apps.")
            .setPositiveButton("Open settings", (dialog, which) -> {
                try {
                    startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
                }
                catch (android.content.ActivityNotFoundException e) {
                    say("Android has no such page. Look for \"Display over other apps\" in its settings");
                }
            })
            .setNegativeButton("Not now", null)
            .show();
    }

    // Back from the settings of Android
    @Override
    protected void onRestart() {
        super.onRestart();
        if (m_editor == null && m_open == null)
            show();
    }


    // ---- Backup ----

    private void askBackup() {
        new AlertDialog.Builder(this)
            .setTitle("Backup of all layouts")
            .setItems(new String[] { "Save to a file", "Bring back from a file" }, (dialog, which) -> {
                final boolean save = which == 0;
                if (save && m_store.all().isEmpty()) {
                    say("There are no layouts yet");
                    return;
                }
                final Intent intent = new Intent(save ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType(save ? "text/plain" : "*/*");
                if (save)
                    intent.putExtra(Intent.EXTRA_TITLE, "pegasus-touch-layouts.txt");
                try {
                    startActivityForResult(intent, save ? SAVE_BACKUP : OPEN_BACKUP);
                }
                catch (android.content.ActivityNotFoundException e) {
                    say("There is no app to choose a file");
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void saveBackup(Uri to) {
        new Thread(() -> {
            String result;
            final java.util.Map<String, TouchLayout> layouts = m_store.all();
            // with "wt" nothing stays of a longer file that was there before
            try (java.io.OutputStream out = getContentResolver().openOutputStream(to, "wt")) {
                out.write(TouchBackup.toText(layouts).getBytes("UTF-8"));
                result = "Saved the layouts of " + games(layouts.size()) + ". The pictures are not part of it";
            }
            catch (IOException | RuntimeException e) {
                result = "The backup could not be saved";
            }
            final String text = result;
            runOnUiThread(() -> say(text));
        }).start();
    }

    private static String games(int count) {
        return count + (count == 1 ? " game" : " games");
    }

    private void openBackup(Uri from) {
        new Thread(() -> {
            java.util.Map<String, TouchLayout> found = null;
            try (java.io.InputStream in = getContentResolver().openInputStream(from)) {
                final java.io.ByteArrayOutputStream text = new java.io.ByteArrayOutputStream();
                final byte[] buffer = new byte[4096];
                int count;
                while (text.size() <= MAX_BACKUP && (count = in.read(buffer)) > 0)
                    text.write(buffer, 0, count);
                if (text.size() <= MAX_BACKUP)
                    found = TouchBackup.parse(text.toString("UTF-8"));
            }
            catch (IOException | RuntimeException e) {
                // told below
            }
            final java.util.Map<String, TouchLayout> layouts = found;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed())
                    return;
                if (layouts == null)
                    say("This is not a backup of touch layouts, or it is damaged");
                else
                    askRestore(layouts);
            });
        }).start();
    }

    private void askRestore(java.util.Map<String, TouchLayout> layouts) {
        int replaced = 0;
        for (String app : layouts.keySet()) {
            if (m_store.load(app) != null)
                replaced++;
        }
        new AlertDialog.Builder(this)
            .setMessage("Bring back the layouts of " + games(layouts.size()) + "?"
                + (replaced > 0 ? " This replaces the layouts you have now for " + games(replaced) + "." : ""))
            .setPositiveButton("Bring back", (dialog, which) -> {
                int failed = 0;
                for (java.util.Map.Entry<String, TouchLayout> entry : layouts.entrySet()) {
                    if (!m_store.save(entry.getKey(), entry.getValue()))
                        failed++;
                }
                say(failed == 0 ? "The layouts are back" : "Could not be saved for " + games(failed));
                show();
            })
            .setNegativeButton("Cancel", null)
            .show();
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
