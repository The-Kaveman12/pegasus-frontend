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


// The backdrop of the menus: soft gradient, fine stripes and drifting bubbles
Rectangle {
    id: root

    property bool active: true

    clip: true
    gradient: Gradient {
        GradientStop { position: 0.0; color: global.look.menuTop }
        GradientStop { position: 1.0; color: global.look.menuBottom }
    }

    Repeater {
        model: 70
        Rectangle {
            width: root.width
            height: root.height / 140
            y: index * height * 2
            color: global.look.stripe
        }
    }
    Repeater {
        model: 9
        Rectangle {
            id: bubble
            width: root.height / 100 * (10 + (index * 7) % 19)
            height: width
            radius: width / 2
            x: root.width * ((index * 0.37) % 1) - width / 2
            color: index % 2 ? global.look.bubbleB : global.look.bubbleA
            NumberAnimation on y {
                from: root.height
                to: -bubble.width
                duration: 26000 + (index * 4700) % 19000
                loops: Animation.Infinite
                running: root.active && Qt.application.state === Qt.ApplicationActive
            }
        }
    }
}
