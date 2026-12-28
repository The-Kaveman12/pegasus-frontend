// Pegasus Frontend
// Copyright (C) 2017  Mátyás Mustoha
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


import "../../../ui"
import QtQuick 2.15


FocusScope {
    id: root

    function activateFromHint() { if (enabled) root.activate(); }

    property alias label: label.text
    property alias value: value.text

    property int fontSize: vpx(22)
    property int horizontalPadding: vpx(30)

    signal activate()


    width: parent.width
    height: vpx(68)

    Keys.onPressed: {
        if (api.keys.isAccept(event) && !event.isAutoRepeat) {
            event.accepted = true;
            root.activate();
        }
    }


    RowPill {
        highlighted: root.focus || mouseArea.containsMouse
    }

    Text {
        id: label

        anchors.left: parent.left
        anchors.leftMargin: horizontalPadding
        anchors.verticalCenter: parent.verticalCenter

        color: global.look.text
        font.pixelSize: fontSize
        font.family: global.fonts.menu
    }

    Text {
        id: chevron
        anchors.right: parent.right
        anchors.rightMargin: horizontalPadding
        anchors.verticalCenter: parent.verticalCenter
        anchors.verticalCenterOffset: vpx(-3)
        text: "\u203a"
        color: global.look.accent
        font { family: global.fonts.menu; pixelSize: vpx(32); bold: true }
    }

    Text {
        id: value

        anchors.right: chevron.left
        anchors.rightMargin: vpx(12)
        anchors.verticalCenter: parent.verticalCenter

        color: global.look.faintText
        font.pixelSize: fontSize
        font.family: global.fonts.menu
    }

    MouseArea {
        id: mouseArea
        anchors.fill: parent
        hoverEnabled: true
        onClicked: activate()
        cursorShape: Qt.PointingHandCursor
    }
}
