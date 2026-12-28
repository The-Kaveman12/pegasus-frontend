// Pegasus Frontend
// Copyright (C) 2017-2018  Mátyás Mustoha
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

    signal activated

    readonly property bool highlighted: mouseArea.containsMouse || focus
    readonly property color colorOff: global.look.surface
    readonly property color colorOn: Qt.darker(global.look.remove, 1.5)
    readonly property color colorHover: global.look.remove
    property real activationPercent: 0.0

    Keys.onPressed: {
        if (api.keys.isAccept(event) && !event.isAutoRepeat) {
            event.accepted = true;
            root.startActivation();
        }
    }
    Keys.onReleased: {
        if (api.keys.isAccept(event) && !event.isAutoRepeat) {
            event.accepted = true;
            root.stopActivation();
        }
    }


    width: label.width + vpx(36)
    height: label.height
    radius: height / 2
    color: root.highlighted ? root.colorHover : root.colorOff
    
    Rectangle {
        width: root.activationPercent * parent.width
        height: parent.height
        radius: parent.radius
        color: root.colorOn
        visible: width > 0
    }

    Text {
        id: label
        text: qsTr("Reset") + api.tr
        color: root.highlighted ? "white" : global.look.text
        font.family: global.fonts.menu
        font.pixelSize: vpx(20)
        lineHeight: 1.6
        verticalAlignment: Text.AlignVCenter
        anchors.centerIn: parent
    }

    MouseArea {
        id: mouseArea
        anchors.fill: parent
        hoverEnabled: true
        onPressed: {
            root.forceActiveFocus();
            startActivation();
        }
        onReleased: stopActivation()
    }


    Timer {
        readonly property real step: interval / 1000

        id: activationTimer
        interval: 16
        repeat: true
        onTriggered: activationPercent += step
    }

    function startActivation() {
        activationPercent = 0.0;
        activationTimer.start();
    }
    function stopActivation() {
        activationTimer.stop();
        activationPercent = 0.0;
    }
    onActivationPercentChanged: {
        if (activationPercent < 1.0)
            return;

        stopActivation();
        root.activated();
    }
}
