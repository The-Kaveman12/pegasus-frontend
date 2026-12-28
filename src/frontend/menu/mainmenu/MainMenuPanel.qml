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


import "../../ui"
import "qrc:/qmlutils" as PegasusUtils
import QtQuick 2.15


FocusScope {
    id: root

    width: vpx(400)
    height: parent.height
    visible: x < parent.width && 0 < x + width
    enabled: focus

    signal close
    signal showSettingsScreen
    signal showHelpScreen

    signal requestShutdown
    signal requestSuspend
    signal requestReboot
    signal requestQuit

    Keys.onPressed: {
        if (event.isAutoRepeat)
            return;

        if (api.keys.isCancel(event) || api.keys.isMenu(event)) {
            event.accepted = true;
            root.close();
        }
    }


    MouseArea {
        anchors.fill: parent
        acceptedButtons: Qt.LeftButton | Qt.RightButton
        onClicked: root.close()
    }

    Rectangle {
        id: card
        color: global.look.panel
        radius: vpx(36)
        anchors.fill: parent
        anchors.topMargin: vpx(22)
        anchors.bottomMargin: vpx(22)
        anchors.rightMargin: vpx(40)

        MouseArea {
            anchors.fill: parent
        }
    }

    Text {
        id: title
        anchors.left: card.left
        anchors.leftMargin: vpx(34)
        anchors.top: card.top
        anchors.topMargin: vpx(26)
        text: "Pegasus"
        color: global.look.text
        font { family: global.fonts.menu; pixelSize: vpx(36); bold: true }
    }

    Column {
        anchors.left: card.left
        anchors.right: card.right
        anchors.margins: vpx(20)
        anchors.top: title.bottom
        anchors.topMargin: vpx(24)
        spacing: vpx(10)

        PrimaryMenuItem {
            id: mbSettings
            text: qsTr("Settings") + api.tr
            onActivated: {
                focus = true;
                root.showSettingsScreen();
            }
            selected: focus

            enabled: Internal.meta.allowSettings
            visible: enabled

            KeyNavigation.down: mbHelp
        }
        PrimaryMenuItem {
            id: mbHelp
            text: qsTr("Help") + api.tr
            onActivated: {
                focus = true;
                root.showHelpScreen();
            }
            selected: focus

            KeyNavigation.down: mbQuickExit.callable ? mbQuickExit : scopeQuit
        }
        PrimaryMenuItem {
            id: mbQuickExit
            text: scopeQuit.name

            enabled: callable
            visible: callable
            readonly property bool callable: mbQuitExit.callable
                && [mbQuitShutdown, mbQuitSuspend, mbQuitReboot].every(elem => !elem.callable)

            Component.onCompleted: {
                // the first entry, so that a quick press does not quit
                if (callable)
                    (Internal.meta.allowSettings ? mbSettings : mbHelp).focus = true;
            }

            onActivated: requestQuit()
            selected: focus
        }
        RollableMenuItem {
            id: scopeQuit
            name: qsTr("Quit") + api.tr

            enabled: callable
            visible: callable
            readonly property bool callable: !mbQuickExit.callable
                && [mbQuitShutdown, mbQuitSuspend, mbQuitReboot, mbQuitExit].some(e => e.callable);

            Component.onCompleted: {
                if (!callable)
                    return;
                const first_callable = [mbQuitShutdown, mbQuitSuspend, mbQuitReboot, mbQuitExit].find(e => e.callable);
                if (first_callable) {
                    first_callable.focus = true;
                    scopeQuit.focus = true;
                } else {
                    mbHelp.focus = true;
                }
            }

            entries: [
                SecondaryMenuItem {
                    id: mbQuitShutdown
                    text: qsTr("Shutdown") + api.tr
                    onActivated: requestShutdown()

                    readonly property bool callable: Internal.meta.allowShutdown
                    enabled: callable
                    visible: callable

                    KeyNavigation.down: mbQuitSuspend
                },
                SecondaryMenuItem {
                    id: mbQuitSuspend
                    text: qsTr("Suspend") + api.tr
                    onActivated: { close(); requestSuspend() }

                    readonly property bool callable: Internal.meta.allowSuspend
                    enabled: callable
                    visible: callable

                    KeyNavigation.down: mbQuitReboot
                },
                SecondaryMenuItem {
                    id: mbQuitReboot
                    text: qsTr("Reboot") + api.tr
                    onActivated: requestReboot()

                    readonly property bool callable: Internal.meta.allowReboot
                    enabled: callable
                    visible: callable

                    KeyNavigation.down: mbQuitExit
                },
                SecondaryMenuItem {
                    id: mbQuitExit
                    text: qsTr("Exit Pegasus") + api.tr
                    onActivated: requestQuit()

                    readonly property bool callable: Internal.meta.allowAppClose
                    enabled: callable
                    visible: callable

                    KeyNavigation.down: mbQuitShutdown
                }
            ]
        }
    }

    PegasusUtils.HorizontalSwipeArea {
        anchors.fill: parent
        onSwipeRight: close()
    }

    ButtonHints {
        anchors.horizontalCenter: card.horizontalCenter
        anchors.bottom: card.bottom
        anchors.bottomMargin: vpx(20)
        hints: [
            { key: "A", label: qsTr("Choose") + api.tr },
            { key: "B", label: qsTr("Back") + api.tr },
        ]
        onTapped: {
            if (key === "B") root.close();
            else if (mbSettings.focus) mbSettings.activated();
            else if (mbHelp.focus) mbHelp.activated();
            else if (mbQuickExit.focus) mbQuickExit.activated();
        }
    }
}
