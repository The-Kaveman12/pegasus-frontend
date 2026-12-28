// Pegasus Frontend
// Copyright (C) 2017-2018  Mátyás Mustoha
// Modified 2026: light text-only splash screen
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
    anchors.fill: parent
    gradient: Gradient {
        GradientStop { position: 0.0; color: global.look.bgTop }
        GradientStop { position: 1.0; color: global.look.bgBottom }
    }

    property real progress: 0
    property bool showDataProgressText: true
    property alias stage: gameCounter.text

    // Stays false until the intro has had time to play
    property bool introDone: false

    Behavior on progress { NumberAnimation {} }

    FontLoader { id: nunito; source: "assets/Nunito-Splash.ttf" }

    Timer {
        interval: 1000
        running: root.visible
        onTriggered: root.introDone = true
    }

    Row {
        id: word
        anchors.centerIn: parent
        anchors.verticalCenterOffset: vpx(-30)
        spacing: vpx(4)

        Repeater {
            model: ["P", "e", "g", "a", "s", "u", "s"]

            Item {
                width: letter.width
                height: letter.height

                Text {
                    id: letter
                    text: modelData
                    color: global.look.text
                    font.family: nunito.name
                    font.pixelSize: vpx(120)
                    opacity: 0
                    y: vpx(40)
                    scale: 0.6

                    SequentialAnimation {
                        running: root.visible
                        PauseAnimation { duration: 40 * index }
                        ParallelAnimation {
                            NumberAnimation { target: letter; property: "opacity"; to: 1; duration: 180 }
                            NumberAnimation { target: letter; property: "scale"; to: 1; duration: 320; easing.type: Easing.OutBack }
                            NumberAnimation { target: letter; property: "y"; to: 0; duration: 320; easing.type: Easing.OutBack }
                        }
                        // a quick accent-colored ripple once the word is in
                        PauseAnimation { duration: 80 }
                        ColorAnimation { target: letter; property: "color"; to: global.look.accent; duration: 100 }
                        ColorAnimation { target: letter; property: "color"; to: global.look.text; duration: 220 }
                    }
                }
            }
        }
    }

    Rectangle {
        id: track
        anchors.top: word.bottom
        anchors.topMargin: vpx(24)
        anchors.horizontalCenter: parent.horizontalCenter
        width: word.width
        height: vpx(10)
        radius: height / 2
        color: global.look.line

        Rectangle {
            height: parent.height
            radius: height / 2
            color: global.look.accent
            width: Math.max(height, parent.width * Math.min(1, root.progress))
        }
    }

    Text {
        id: gameCounter
        visible: showDataProgressText

        color: global.look.faintText
        font.pixelSize: vpx(18)
        font.family: nunito.name

        anchors.top: track.bottom
        anchors.topMargin: vpx(12)
        anchors.horizontalCenter: parent.horizontalCenter
    }
}
