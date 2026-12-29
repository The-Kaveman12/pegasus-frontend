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
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;


// The saved layouts, one file for each game, and what has to be remembered if
// the app is closed. These are files as more than one process uses them
final class TouchLayoutStore implements RazerStore.Memory {
    private static final String ACTIVE = "active_game";

    private final File m_dir;

    TouchLayoutStore(Context context) {
        m_dir = new File(context.getFilesDir(), "touch-layouts");
    }

    static boolean isPackage(String name) {
        return name != null && name.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*");
    }

    private File file(String app) {
        return new File(m_dir, app + ".layout");
    }

    private static String readText(File file) {
        if (!file.isFile())
            return "";
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (FileInputStream in = new FileInputStream(file)) {
            final byte[] buffer = new byte[4096];
            int count;
            while ((count = in.read(buffer)) > 0)
                out.write(buffer, 0, count);
            return out.toString("UTF-8");
        }
        catch (IOException e) {
            Log.w("TouchLayout", "could not read " + file, e);
            return "";
        }
    }

    // Complete or not at all, also if the app is closed in the middle of it
    private boolean writeText(File file, String text) {
        final File part = new File(file.getPath() + ".part");
        m_dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(part)) {
            out.write(text.getBytes("UTF-8"));
            out.getFD().sync();
        }
        catch (IOException e) {
            Log.w("TouchLayout", "could not write " + file, e);
            return false;
        }
        return part.renameTo(file);
    }

    // Null if there is none
    TouchLayout load(String app) {
        return isPackage(app) ? TouchLayout.parse(readText(file(app))) : null;
    }

    // By the name of the app
    java.util.Map<String, TouchLayout> all() {
        final java.util.Map<String, TouchLayout> out = new java.util.TreeMap<>();
        final String[] names = m_dir.list();
        for (String name : names != null ? names : new String[0]) {
            final String app = name.endsWith(".layout") ? name.substring(0, name.length() - 7) : "";
            final TouchLayout layout = load(app);
            if (layout != null)
                out.put(app, layout);
        }
        return out;
    }

    boolean save(String app, TouchLayout layout) {
        return isPackage(app) && writeText(file(app), layout.toText());
    }

    boolean remove(String app) {
        if (!isPackage(app) || !file(app).delete())
            return false;
        picture(app).delete();
        return true;
    }

    // A screenshot of the game, to be shown below its controls. May not exist
    File picture(String app) {
        return isPackage(app) ? new File(m_dir, app + ".jpg") : null;
    }

    // Complete or not at all, as above
    boolean savePicture(String app, android.graphics.Bitmap picture) {
        if (!isPackage(app))
            return false;
        final File part = new File(m_dir, app + ".jpg.part");
        m_dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(part)) {
            if (!picture.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, out))
                return false;
        }
        catch (IOException e) {
            Log.w("TouchLayout", "could not write " + part, e);
            return false;
        }
        return part.renameTo(picture(app));
    }

    @Override
    public String get(String key) {
        return readText(new File(m_dir, key + ".txt"));
    }

    @Override
    public boolean set(String key, String value) {
        final File file = new File(m_dir, key + ".txt");
        return value.isEmpty() ? !file.exists() || file.delete() : writeText(file, value);
    }

    // The game that the controller sends touches to, or an empty text. It stays
    // until the controller was really switched back to its normal buttons
    String active() {
        return get(ACTIVE);
    }

    boolean setActive(String app) {
        return set(ACTIVE, app);
    }
}
