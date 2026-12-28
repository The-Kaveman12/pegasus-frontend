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


Item {
    id: root

    property bool checked: false

    width: height * 1.8


    function toggle() {
        checked = !checked;
    }

    Keys.onPressed: {
        if (api.keys.isAccept(event) && !event.isAutoRepeat) {
            event.accepted = true;
            root.toggle();
        }
    }


    MouseArea {
        id: mouseArea

        anchors.fill: parent
        onClicked: toggle();
    }

    Rectangle {
        id: track

        anchors.fill: parent
        radius: height * 0.5
        color: root.checked ? global.look.accent : global.look.line
        Behavior on color { ColorAnimation { duration: 175 } }
    }

    Rectangle {
        id: thumb

        readonly property real gap: parent.height * 0.12

        width: height
        height: parent.height - 2 * gap
        radius: height * 0.5
        color: "white"

        anchors.verticalCenter: parent.verticalCenter
        x: root.checked ? parent.width - width - gap : gap
        Behavior on x { NumberAnimation { duration: 175; easing.type: Easing.OutQuad } }
    }
}
