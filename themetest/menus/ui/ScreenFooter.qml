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


import QtQuick 2.15


// Button hints at the bottom of a screen, over a fading backdrop
Item {
    property alias hints: buttons.hints
    signal tapped(string key)

    width: parent.width
    height: vpx(90)
    anchors.bottom: parent.bottom

    Rectangle {
        anchors.fill: parent
        gradient: Gradient {
            GradientStop { position: 0; color: Qt.rgba(global.look.menuBottom.r, global.look.menuBottom.g, global.look.menuBottom.b, 0) }
            GradientStop { position: 0.35; color: global.look.menuBottom }
        }
    }
    ButtonHints {
        id: buttons
        anchors.left: parent.left
        anchors.leftMargin: vpx(65)
        anchors.bottom: parent.bottom
        anchors.bottomMargin: vpx(22)
        onTapped: parent.tapped(key)
    }
}
