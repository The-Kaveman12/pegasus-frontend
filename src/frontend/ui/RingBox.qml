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


// Rounded box with a ring around it when highlighted. The ring is a box of its
// own, as the borders of rounded rectangles are drawn with gaps
Item {
    id: root

    property bool highlighted: false
    property real radius: vpx(20)
    property real ring: vpx(4)
    property color color: global.look.surface
    property color ringColor: global.look.accent

    Rectangle {
        anchors.fill: parent
        radius: root.radius
        color: root.highlighted ? root.ringColor : root.color
    }
    Rectangle {
        anchors.fill: parent
        anchors.margins: root.ring
        radius: Math.max(0, root.radius - root.ring)
        color: root.color
        visible: root.highlighted
    }
}
