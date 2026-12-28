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


import "../../../ui"
import QtQuick 2.15


Item {
    property alias text: title.text

    width: parent.width
    height: vpx(100)

    // the list fades out below the title
    Rectangle {
        anchors.fill: parent
        gradient: Gradient {
            GradientStop { position: 0.75; color: global.look.menuTop }
            GradientStop { position: 1; color: Qt.rgba(global.look.menuTop.r, global.look.menuTop.g, global.look.menuTop.b, 0) }
        }
    }
    TitleBubble {
        id: title
        anchors.horizontalCenter: parent.horizontalCenter
        anchors.top: parent.top
        anchors.topMargin: vpx(18)
    }
}
