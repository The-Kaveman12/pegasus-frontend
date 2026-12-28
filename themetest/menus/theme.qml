import QtQuick 2.15
import QtQuick.Window 2.2
import "ui"
FocusScope {
    id: root
    focus: true
    property int step: 0
    QtObject {
        id: global
        readonly property real winScale: Math.min(root.width / 1280.0, root.height / 720.0)
        property QtObject fonts: QtObject { property string mono: "monospace"; property string menu: "sans-serif" }
        property Look look: Look { dark: true }
    }
    function vpx(value) { return global.winScale * value; }
    MenuBackground { anchors.fill: parent; id: bg }
    Loader { id: main; anchors.fill: parent; source: "MenuLayer.qml"; focus: true; onLoaded: { item.focus = true; } 
        onStatusChanged: console.log("TT menu status", status) }
    Connections { target: main.item; function onClose() { console.log("TT closed"); main.item.focus = true; } function onRequestQuit() { console.log("TT quit"); } }
    Loader { id: extra; anchors.fill: parent; z: 5; onLoaded: { item.focus = true; } onStatusChanged: console.log("TT extra", source, status) }
    Connections { target: extra.item; ignoreUnknownSignals: true
        function onCancel() { console.log("TT cancel"); extra.source = ""; main.focus = true; }
        function onAccept() { console.log("TT accept"); extra.source = ""; main.focus = true; }
        function onClose() { console.log("TT close"); extra.source = ""; main.focus = true; } }
    Keys.priority: Keys.BeforeItem
    Keys.onPressed: {
        if (event.key === Qt.Key_1) { event.accepted = true; global.look.dark = !global.look.dark; }
        if (event.key === Qt.Key_2) { event.accepted = true; extra.source = "dialogs/ShutdownDialog.qml"; extra.focus = true; }
        if (event.key === Qt.Key_3) { event.accepted = true; extra.setSource("dialogs/GenericOkDialog.qml", { title: "Error", message: "Could not start the game. The app may have been removed." }); extra.focus = true; }
        if (event.key === Qt.Key_4) { event.accepted = true; extra.source = "SplashLayer.qml"; }
        if (event.key === Qt.Key_5) { event.accepted = true; extra.source = "messages/ThemeError.qml"; }
        if (event.key === Qt.Key_6) { event.accepted = true; extra.source = ""; main.focus = true; }
    }
}
