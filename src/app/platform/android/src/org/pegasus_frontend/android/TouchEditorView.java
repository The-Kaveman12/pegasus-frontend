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
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.Rect;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;


// The whole screen with the controls of a layout where they touch it. They can
// be dragged, or chosen with L1 and R1 and moved with the D-pad
final class TouchEditorView extends View {
    interface Listener {
        void changed();
        void dragging(boolean on);
    }

    private final TouchEdit m_edit;
    private final Listener m_listener;
    private final int m_accent, m_color_on, m_back;
    private final float m_density;
    private final Paint m_paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect m_area = new Rect();
    private final int[] m_place = new int[2];
    private final Point m_screen = new Point();
    private Bitmap m_picture;

    private boolean m_dragging = false;
    private float m_down_x, m_down_y, m_offset_x, m_offset_y;

    TouchEditorView(Context context, TouchEdit edit, int accent, int color_on, int back, Listener listener) {
        super(context);
        m_edit = edit;
        m_accent = accent;
        m_color_on = color_on;
        m_back = back;
        m_listener = listener;
        m_density = getResources().getDisplayMetrics().density;
        setFocusable(true);
        setFocusableInTouchMode(true);
        if (android.os.Build.VERSION.SDK_INT >= 26)
            setDefaultFocusHighlightEnabled(false);
    }

    void setPicture(Bitmap picture) {
        m_picture = picture;
        invalidate();
    }

    private float dp(float value) {
        return value * m_density;
    }

    // The controller counts on the whole screen, also if this view is smaller
    private void measureScreen() {
        getDisplay().getRealSize(m_screen);
        getLocationOnScreen(m_place);
    }

    private float x(byte[] setting) {
        return TouchLayout.left(setting) * m_screen.x - m_place[0];
    }

    private float y(byte[] setting) {
        return TouchLayout.top(setting) * m_screen.y - m_place[1];
    }

    private float radius(byte[] setting) {
        if (!TouchLayout.isStick(setting))
            return dp(18);
        // the reach of a camera is most of the screen
        return TouchLayout.isCamera(setting) ? dp(32) : Math.max(dp(24), TouchLayout.reach(setting) * m_screen.y);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        measureScreen();
        canvas.drawColor(m_back);
        if (m_picture != null) {
            m_area.set(-m_place[0], -m_place[1], m_screen.x - m_place[0], m_screen.y - m_place[1]);
            m_paint.setColor(Color.WHITE);
            canvas.drawBitmap(m_picture, null, m_area, m_paint);
        }
        m_paint.setTextAlign(Paint.Align.CENTER);
        m_paint.setTextSize(dp(12));
        // the chosen one last, so that it is on top
        for (int i = 0; i < m_edit.controls.size(); i++) {
            if (i != m_edit.selected)
                draw(canvas, i);
        }
        if (m_edit.selected >= 0)
            draw(canvas, m_edit.selected);
    }

    private void draw(Canvas canvas, int control) {
        final byte[] setting = m_edit.main(control);
        final boolean stick = TouchLayout.isStick(setting), chosen = control == m_edit.selected;
        final float x = x(setting), y = y(setting), radius = radius(setting);
        // dark below, so that it can be seen on any picture
        m_paint.setStyle(Paint.Style.FILL);
        m_paint.setColor(stick ? 0x66000000 : chosen ? m_accent : 0xcc000000);
        canvas.drawCircle(x, y, radius, m_paint);
        m_paint.setStyle(Paint.Style.STROKE);
        m_paint.setStrokeWidth(dp(chosen ? 4 : 2));
        m_paint.setColor(chosen ? m_accent : Color.WHITE);
        canvas.drawCircle(x, y, radius, m_paint);
        m_paint.setStyle(Paint.Style.FILL);
        m_paint.setColor(chosen && !stick ? m_color_on : Color.WHITE);
        canvas.drawText(name(setting), x, y + dp(4), m_paint);
    }

    static String name(byte[] setting) {
        if (TouchLayout.isCamera(setting))
            return "Camera";
        final String name = TouchLayout.name(TouchLayout.key(setting));
        return name.equals("Small left") ? "\u2022\u2022\u2022" : name.equals("Small right") ? "\u2261" : name;
    }

    // The closest one in reach of a finger, compared to its size, as a button can
    // be inside of the circle of a stick
    private int find(float x, float y) {
        int best = -1;
        float closest = 1;
        for (int i = 0; i < m_edit.controls.size(); i++) {
            final byte[] setting = m_edit.main(i);
            final float distance = (float) Math.hypot(x - x(setting), y - y(setting)) / Math.max(dp(28), radius(setting));
            if (distance < closest) {
                closest = distance;
                best = i;
            }
        }
        return best;
    }

    private void move(float x, float y) {
        m_edit.move(m_edit.selected, (x + m_place[0]) / m_screen.x, (y + m_place[1]) / m_screen.y);
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        measureScreen();
        final float x = event.getX(), y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                requestFocus();
                m_edit.selected = find(x, y);
                m_dragging = false;
                if (m_edit.selected >= 0) {
                    final byte[] setting = m_edit.main(m_edit.selected);
                    m_down_x = x;
                    m_down_y = y;
                    m_offset_x = x(setting) - x;
                    m_offset_y = y(setting) - y;
                }
                invalidate();
                m_listener.changed();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (m_edit.selected < 0)
                    return true;
                // choosing one must not move it
                if (!m_dragging && Math.hypot(x - m_down_x, y - m_down_y) > dp(6)) {
                    m_dragging = true;
                    m_edit.remember();
                    m_listener.dragging(true);
                }
                if (m_dragging)
                    move(x + m_offset_x, y + m_offset_y);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (m_dragging) {
                    if (event.getActionMasked() == MotionEvent.ACTION_UP)
                        move(x + m_offset_x, y + m_offset_y);
                    m_dragging = false;
                    m_listener.dragging(false);
                    m_listener.changed();
                }
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent event) {
        int x = 0, y = 0;
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_L1:
            case KeyEvent.KEYCODE_BUTTON_R1:
                if (!m_dragging) {
                    m_edit.select(code == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1);
                    invalidate();
                    m_listener.changed();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: x = -1; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: x = 1; break;
            case KeyEvent.KEYCODE_DPAD_UP: y = -1; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: y = 1; break;
            default: return super.onKeyDown(code, event);
        }
        if (m_edit.selected < 0 || m_dragging)
            return super.onKeyDown(code, event);
        measureScreen();
        if (event.getRepeatCount() == 0)
            m_edit.remember();
        // slow at first, to place it exactly
        final int step = event.getRepeatCount() < 10 ? 2 : 12;
        final byte[] setting = m_edit.main(m_edit.selected);
        move(x(setting) + x * step, y(setting) + y * step);
        m_listener.changed();
        return true;
    }
}
