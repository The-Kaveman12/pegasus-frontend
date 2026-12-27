import QtQuick 2.8

Item {
    id: h
    width: 1200
    height: 540
    property string hero: Qt.resolvedUrl("hero.png")
    property var names: ["Own Game", "Hero Game", "Plain Game"]
    property var store: ({ "art2:Hero Game": { hero: String(Qt.resolvedUrl("hero.png")), logo: "" } })
    property double t0: 0
    property var games: names.map(function(n) {
        return { title: n, assets: { tile: String(Qt.resolvedUrl("icon.png")) },
                 launch: function() { console.log("LAUNCH", n, Date.now() - h.t0, "ms") } };
    })
    property QtObject api: QtObject {
        property var allGames: ({ count: 3, get: function(i) { return h.games[i]; } })
        property var memory: ({ get: function(k) { return h.store[k]; },
                                set: function(k, v) { h.store[k] = v; } })
        property var keys: ({})
    }

    Loader { id: ld; anchors.fill: parent; source: "theme/theme.qml"; focus: true
        onStatusChanged: console.log("LOADER status", status) }

    // runs: each game twice
    property var runs: [0, 0, 1, 1, 2, 2]
    property int run: -1
    property bool shot: false
    Timer {
        id: next; interval: 1500; running: true
        onTriggered: {
            h.run++;
            if (h.run >= h.runs.length) { Qt.quit(); return; }
            ld.item.current = h.runs[h.run];
            begin.start();
        }
    }
    Timer {
        id: begin; interval: 900
        onTriggered: { h.t0 = Date.now(); h.shot = false; ld.item.start(); watch.start(); }
    }
    Timer {
        id: watch; interval: 200; repeat: true
        onTriggered: {
            var it = ld.item, ms = Date.now() - h.t0;
            console.log("T", h.run, ms, "launching", it.launching, "showArt", it.showArt,
                        "ready", it.artReady, "|", it.artState);
            if (it.showArt && !h.shot && h.run % 2 === 1) {
                h.shot = true;
                grab.name = "shot" + h.run; grab.start();
            }
            if (!it.launching) { stop(); next.restart(); }
        }
    }
    Timer {
        id: grab; interval: 900
        property string name
        onTriggered: ld.item.grabToImage(function(r) { r.saveToFile("/tmp/" + name + ".png"); })
    }
    Timer { interval: 90000; running: true; onTriggered: Qt.quit() }
}
