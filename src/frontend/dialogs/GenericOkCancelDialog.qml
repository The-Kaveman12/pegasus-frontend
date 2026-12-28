// Pegasus Frontend
// Copyright (C) 2017-2019  Mátyás Mustoha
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


import "../ui"
import QtQuick 2.15


FocusScope {
    id: root

    property alias title: titleText.text
    property alias message: messageText.text
    property alias symbol: symbolText.text

    property int textSize: vpx(21)
    property int titleTextSize: vpx(30)

    signal accept()
    signal cancel()

    anchors.fill: parent
    visible: shade.opacity > 0

    onActiveFocusChanged: {
        state = activeFocus ? "open" : "";
        if (activeFocus)
            cancelButton.focus = true;
    }

    Keys.onPressed: {
        if (api.keys.isCancel(event) && !event.isAutoRepeat) {
            event.accepted = true;
            root.cancel();
        }
    }



    Shade {
        id: shade
        onCancel: root.cancel()
    }

    // actual dialog
    Rectangle {
        id: dialogBox

        width: Math.min(parent.width * 0.8, vpx(560))
        height: content.height + vpx(56)
        radius: vpx(32)
        color: global.look.panel
        anchors.centerIn: parent
        scale: 0.5
        opacity: 0

        Behavior on scale { NumberAnimation { duration: 180; easing.type: Easing.OutBack } }
        Behavior on opacity { NumberAnimation { duration: 125 } }

        MouseArea { anchors.fill: parent }

        Column {
            id: content
            anchors.centerIn: parent
            width: parent.width - vpx(64)
            spacing: vpx(18)

            Text {
                id: titleText
                width: parent.width
                color: global.look.text
                font { bold: true; pixelSize: root.titleTextSize; family: global.fonts.menu }

                Text {
                    id: symbolText
                    anchors.right: parent.right
                    color: global.look.accent
                    font: titleText.font
                }
            }

            Text {
                id: messageText
                width: parent.width
                wrapMode: Text.WordWrap
                color: global.look.text
                lineHeight: 1.15
                font { pixelSize: root.textSize; family: global.fonts.menu }
            }

            Row {
                width: parent.width
                spacing: vpx(16)

                PillButton {
                    id: okButton
                    width: (parent.width - parent.spacing) / 2
                    text: qsTr("Ok") + api.tr
                    onActivated: root.accept()
                }
                PillButton {
                    id: cancelButton
                    focus: true
                    width: okButton.width
                    text: qsTr("Cancel") + api.tr
                    KeyNavigation.left: okButton
                    onActivated: root.cancel()
                }
            }
        }
    }

    states: [
        State {
            name: "open"
            PropertyChanges { target: shade; opacity: global.look.shadeOpacity }
            PropertyChanges { target: dialogBox; scale: 1; opacity: 1 }
        }
    ]
}
