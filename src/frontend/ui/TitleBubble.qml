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


// Screen title in a speech bubble
Item {
    id: root

    property alias text: title.text

    width: Math.min(title.implicitWidth + vpx(72), parent.width * 0.7)
    height: vpx(60)

    Rectangle {
        width: vpx(18); height: width
        rotation: 45
        color: global.look.surface
        anchors.horizontalCenter: parent.horizontalCenter
        anchors.verticalCenter: parent.bottom
    }
    Rectangle {
        anchors.fill: parent
        radius: height / 2
        color: global.look.surface
    }
    Text {
        id: title
        anchors.centerIn: parent
        width: parent.width - vpx(30)
        horizontalAlignment: Text.AlignHCenter
        elide: Text.ElideRight
        color: global.look.text
        font.pixelSize: vpx(32)
        font.family: global.fonts.menu
        font.bold: true
    }
}
