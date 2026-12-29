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

import java.util.Map;
import java.util.TreeMap;


// The layouts of all games as one text: a line with the game, then its layout
final class TouchBackup {
    private static final String HEAD = "pegasus-touch-backup 1";
    private static final String GAME = "game ";

    private TouchBackup() {}

    static String toText(Map<String, TouchLayout> layouts) {
        final StringBuilder out = new StringBuilder(HEAD).append('\n');
        for (Map.Entry<String, TouchLayout> entry : layouts.entrySet())
            out.append(GAME).append(entry.getKey()).append('\n').append(entry.getValue().toText());
        return out.toString();
    }

    // Null if this is not a backup, or if any part of it is broken
    static Map<String, TouchLayout> parse(String text) {
        final String[] lines = text.trim().split("\\r?\\n");
        if (!lines[0].equals(HEAD))
            return null;
        final Map<String, TouchLayout> out = new TreeMap<>();
        String game = null;
        StringBuilder layout = new StringBuilder();
        for (int i = 1; i <= lines.length; i++) {
            final boolean next = i == lines.length || lines[i].startsWith(GAME);
            if (!next) {
                if (game == null)
                    return null;
                layout.append(lines[i]).append('\n');
                continue;
            }
            if (game != null) {
                final TouchLayout found = TouchLayout.parse(layout.toString());
                if (found == null || !TouchLayoutStore.isPackage(game) || out.put(game, found) != null)
                    return null;
            }
            if (i < lines.length) {
                game = lines[i].substring(GAME.length()).trim();
                layout = new StringBuilder();
            }
        }
        return out.isEmpty() ? null : out;
    }
}
