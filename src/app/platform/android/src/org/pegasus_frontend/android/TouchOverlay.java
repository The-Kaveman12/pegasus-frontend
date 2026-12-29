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

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;


// Over the game: a small bubble with a menu, and the names of the controls where
// they touch. Nothing here is redrawn while nothing changes
final class TouchOverlay {
    interface Listener {
        void toggle();
        void open();
    }

    private static final int ACCENT = Color.parseColor("#3cc3f2");
    private static final int SURFACE = Color.parseColor("#22364c");
    private static final int BACK = Color.parseColor("#17263a");
    private static final int TEXT = Color.parseColor("#dbe7f2");
    private static final int TEXT_ON = Color.parseColor("#0b1420");
    private static final float RADIUS = 20; // of the bubble, in dp

    private final Context m_context;
    private final WindowManager m_windows;
    private final RazerStore.Memory m_memory;
    private final TouchLayout m_layout;
    private final Listener m_listener;
    private final float m_density;

    private View m_bubble, m_menu, m_controls;
    private WindowManager.LayoutParams m_bubble_params;
    private boolean m_touches;

    TouchOverlay(Context context, RazerStore.Memory memory, TouchLayout layout, Listener listener) {
        m_context = context;
        m_windows = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        m_memory = memory;
        m_layout = layout;
        m_listener = listener;
        m_density = context.getResources().getDisplayMetrics().density;
    }

    static boolean isAllowed(Context context) {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(context);
    }

    private int dp(float value) {
        return Math.round(value * m_density);
    }

    private Point screen() {
        final Point size = new Point();
        m_windows.getDefaultDisplay().getRealSize(size);
        return size;
    }

    private WindowManager.LayoutParams window(int width, int height, int flags) {
        final int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
        final WindowManager.LayoutParams out = new WindowManager.LayoutParams(width, height, type,
            // the game keeps the buttons of a controller and the keyboard
            flags | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        out.gravity = Gravity.TOP | Gravity.LEFT;
        // places count from the edge of the screen, also next to the camera
        if (Build.VERSION.SDK_INT >= 28)
            out.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (Build.VERSION.SDK_INT >= 30)
            out.setFitInsetsTypes(0);
        return out;
    }

    private boolean add(View view, WindowManager.LayoutParams params) {
        try {
            m_windows.addView(view, params);
            return true;
        }
        catch (RuntimeException e) {
            // not allowed any more; the game goes on without it
            Log.w("TouchLayout", "could not show the bubble", e);
            return false;
        }
    }

    private void remove(View view) {
        try {
            if (view != null)
                m_windows.removeViewImmediate(view);
        }
        catch (RuntimeException e) {
            Log.w("TouchLayout", "already gone", e);
        }
    }

    // Shows everything, or changes what is there
    void show(boolean touches) {
        m_touches = touches;
        closeMenu();
        updateControls();
        if (m_bubble == null) {
            final Bubble bubble = new Bubble(m_context);
            m_bubble_params = window(dp(2 * RADIUS), dp(2 * RADIUS), 0);
            final float[] place = TouchBubble.place(m_memory);
            final Point size = screen();
            put(place[0] * size.x, place[1] * size.y);
            if (add(bubble, m_bubble_params))
                m_bubble = bubble;
        }
        else {
            m_bubble.invalidate();
        }
    }

    void hide() {
        closeMenu();
        remove(m_bubble);
        remove(m_controls);
        m_bubble = m_controls = null;
    }

    // The screen was turned
    void screenChanged() {
        if (m_bubble == null)
            return;
        closeMenu();
        final float[] place = TouchBubble.place(m_memory);
        final Point size = screen();
        put(place[0] * size.x, place[1] * size.y);
        m_windows.updateViewLayout(m_bubble, m_bubble_params);
        updateControls();
    }

    // The middle of the bubble, or the closest free place
    private void put(float x, float y) {
        final Point size = screen();
        final float[] free = TouchBubble.free(m_layout, x, y, size.x, size.y, dp(RADIUS), dp(RADIUS + 10));
        m_bubble_params.x = Math.round(free[0]) - dp(RADIUS);
        m_bubble_params.y = Math.round(free[1]) - dp(RADIUS);
    }

    private void updateControls() {
        final Point size = screen();
        // the places are for a screen turned to the side
        final boolean wanted = m_touches && TouchBubble.showsControls(m_memory) && size.x > size.y;
        remove(m_controls);
        m_controls = null;
        if (!wanted)
            return;
        final WindowManager.LayoutParams params = window(size.x, size.y, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        params.alpha = TouchBubble.strength(m_memory) / 100f;
        final View controls = new Controls(m_context);
        if (add(controls, params))
            m_controls = controls;
    }


    // ---- Menu ----

    private Button item(String label, Runnable action) {
        final Button view = new Button(m_context);
        final int[] pressed = { android.R.attr.state_pressed };
        final StateListDrawable back = new StateListDrawable();
        back.addState(pressed, box(ACCENT, 22));
        back.addState(new int[0], box(SURFACE, 22));
        view.setBackground(back);
        view.setTextColor(new ColorStateList(new int[][] { pressed, {} }, new int[] { TEXT_ON, TEXT }));
        view.setText(label);
        view.setTextSize(15);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setAllCaps(false);
        view.setStateListAnimator(null);
        view.setMinWidth(0);
        view.setMinimumWidth(0);
        view.setPadding(dp(16), 0, dp(16), 0);
        view.setOnClickListener(v -> action.run());
        return view;
    }

    private GradientDrawable box(int color, float radius) {
        final GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private void row(LinearLayout menu, Button... items) {
        final LinearLayout row = new LinearLayout(m_context);
        for (Button item : items) {
            final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(44), 1);
            params.setMargins(dp(4), dp(4), dp(4), dp(4));
            row.addView(item, params);
        }
        menu.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void closeMenu() {
        remove(m_menu);
        m_menu = null;
    }

    private void openMenu() {
        closeMenu();
        final boolean controls = TouchBubble.showsControls(m_memory);
        final LinearLayout menu = new LinearLayout(m_context);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setBackground(box(BACK, 28));
        menu.setPadding(dp(8), dp(8), dp(8), dp(8));
        row(menu, item(m_touches ? "Use normal buttons" : "Use touches", () -> {
            closeMenu();
            m_listener.toggle();
        }));
        if (m_touches) {
            row(menu, item(controls ? "Hide controls" : "Show controls", () -> {
                TouchBubble.setShowsControls(m_memory, !controls);
                updateControls();
                openMenu();
            }));
            if (controls)
                row(menu, item("Fainter", () -> changeStrength(-10)), item("Stronger", () -> changeStrength(10)));
        }
        row(menu, item("Open Pegasus", () -> {
            closeMenu();
            m_listener.open();
        }));
        row(menu, item("Hide bubble", this::hide), item("Close", this::closeMenu));
        final WindowManager.LayoutParams params = window(dp(300), ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH);
        params.gravity = Gravity.CENTER;
        menu.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() != MotionEvent.ACTION_OUTSIDE)
                return true;
            closeMenu();
            return true;
        });
        if (add(menu, params))
            m_menu = menu;
    }

    private void changeStrength(int by) {
        TouchBubble.setStrength(m_memory, TouchBubble.strength(m_memory) + by);
        updateControls();
        openMenu(); // stays on top
    }


    // ---- Views ----

    private final class Bubble extends View {
        private final Paint m_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float m_down_x, m_down_y;
        private int m_from_x, m_from_y;
        private boolean m_dragging;

        Bubble(Context context) {
            super(context);
            setContentDescription("Pegasus touch layout");
            setAlpha(.6f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float middle = getWidth() / 2f;
            m_paint.setStyle(Paint.Style.FILL);
            m_paint.setColor(BACK);
            canvas.drawCircle(middle, middle, middle, m_paint);
            m_paint.setStyle(Paint.Style.STROKE);
            m_paint.setStrokeWidth(dp(2));
            // filled in the middle while the controller sends touches
            m_paint.setColor(m_touches ? ACCENT : TEXT);
            canvas.drawCircle(middle, middle, middle - dp(5), m_paint);
            if (m_touches) {
                m_paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(middle, middle, dp(6), m_paint);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    m_down_x = event.getRawX();
                    m_down_y = event.getRawY();
                    m_from_x = m_bubble_params.x;
                    m_from_y = m_bubble_params.y;
                    m_dragging = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    final float x = event.getRawX() - m_down_x, y = event.getRawY() - m_down_y;
                    m_dragging |= Math.hypot(x, y) > dp(8);
                    if (m_dragging) {
                        m_bubble_params.x = m_from_x + Math.round(x);
                        m_bubble_params.y = m_from_y + Math.round(y);
                    }
                    if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                        if (!m_dragging) {
                            performClick();
                            return true;
                        }
                        put(m_bubble_params.x + dp(RADIUS), m_bubble_params.y + dp(RADIUS));
                        final Point size = screen();
                        TouchBubble.setPlace(m_memory, (m_bubble_params.x + dp(RADIUS)) / (float) size.x,
                            (m_bubble_params.y + dp(RADIUS)) / (float) size.y);
                    }
                    if (m_dragging && m_bubble == this)
                        m_windows.updateViewLayout(this, m_bubble_params);
                    break;
                default:
                    break;
            }
            return true;
        }

        @Override
        public boolean performClick() {
            super.performClick();
            if (m_menu != null)
                closeMenu();
            else
                openMenu();
            return true;
        }
    }

    // Only to look at: touches go through it to the game
    private final class Controls extends View {
        private final Paint m_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TouchEdit m_all = new TouchEdit(m_layout);

        Controls(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final int[] place = new int[2];
            getLocationOnScreen(place);
            final Point size = screen();
            m_paint.setTextAlign(Paint.Align.CENTER);
            m_paint.setTextSize(dp(11));
            for (int i = 0; i < m_all.controls.size(); i++) {
                final byte[] setting = m_all.main(i);
                final float x = TouchLayout.left(setting) * size.x - place[0], y = TouchLayout.top(setting) * size.y - place[1];
                final boolean stick = TouchLayout.isStick(setting);
                final float radius = !stick ? dp(15) : TouchLayout.isCamera(setting) ? dp(26)
                    : Math.max(dp(20), TouchLayout.reach(setting) * size.y);
                m_paint.setStyle(Paint.Style.FILL);
                m_paint.setColor(stick ? 0x30000000 : 0xb0000000);
                canvas.drawCircle(x, y, radius, m_paint);
                m_paint.setStyle(Paint.Style.STROKE);
                m_paint.setStrokeWidth(dp(1.5f));
                m_paint.setColor(Color.WHITE);
                canvas.drawCircle(x, y, radius, m_paint);
                m_paint.setStyle(Paint.Style.FILL);
                canvas.drawText(TouchEditorView.name(setting), x, y + dp(4), m_paint);
            }
        }
    }
}
