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


Rectangle {
    id: root

    property alias text: label.text
    readonly property bool highlighted: focus || mouseArea.containsMouse

    signal activated

    height: vpx(48)
    radius: height / 2
    color: highlighted ? global.look.accent : global.look.surface

    Keys.onPressed: {
        if (api.keys.isAccept(event) && !event.isAutoRepeat) {
            event.accepted = true;
            root.activated();
        }
    }

    Text {
        id: label
        anchors.centerIn: parent
        color: root.highlighted ? global.look.accentText : global.look.text
        font { family: global.fonts.menu; pixelSize: vpx(21); bold: true }
    }
    MouseArea {
        id: mouseArea
        anchors.fill: parent
        hoverEnabled: true
        onClicked: root.activated()
    }
}
