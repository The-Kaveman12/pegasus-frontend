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


// What the controller buttons do. The hints can be tapped too
Rectangle {
    id: root

    // list of { key, label }
    property var hints: []
    readonly property var tints: ({ "A": "#3ba935", "B": "#e0433c", "X": "#1f87d8", "Y": "#e5a50a" })

    signal tapped(string key)

    width: row.width + vpx(28)
    height: vpx(50)
    radius: height / 2
    color: global.look.surface

    MouseArea { anchors.fill: parent }

    Row {
        id: row
        anchors.centerIn: parent
        spacing: vpx(18)

        Repeater {
            model: root.hints
            Row {
                spacing: vpx(8)

                Rectangle {
                    width: vpx(33); height: width; radius: width / 2
                    gradient: Gradient {
                        GradientStop { position: 0; color: Qt.lighter(root.tints[modelData.key], 1.25) }
                        GradientStop { position: 1; color: root.tints[modelData.key] }
                    }
                    Text {
                        anchors.centerIn: parent
                        text: modelData.key
                        color: "white"
                        font { family: global.fonts.menu; pixelSize: vpx(21); bold: true }
                    }
                }
                Text {
                    anchors.verticalCenter: parent.verticalCenter
                    text: modelData.label
                    color: global.look.text
                    font { family: global.fonts.menu; pixelSize: vpx(20) }
                }
                TapHandler { margin: vpx(8); onTapped: root.tapped(modelData.key) }
            }
        }
    }
}
