import QtQuick 2.15
import QtGraphicalEffects 1.0
import QtMultimedia 5.8
import "sgdb-key.js" as Sgdb

FocusScope {
    id: root

    // ---- Customize here ----------------------------------
    property int columns: 6
    property int rows: 3
    property bool startDark: true    // look until the LT button is first used
    component Look: QtObject {
        property color accent; property color accentText       // highlight, and text on it
        property color bgTop; property color bgBottom
        property color text; property color faintText
        property color surface                               // tiles, title and bars
        property color panel; property color dim             // edit panel, and the grid behind it
        property color well; property color keyOn            // preview box, and Shift when it is on
        property color stripe; property color bubbleA; property color bubbleB
        property color shadow; property color line; property color empty
        property color dot; property color shine
    }
    Look {
        id: light
        accent: "#22b5e8"; accentText: "#ffffff"
        bgTop: "#ffffff"; bgBottom: "#dce6ee"
        text: "#4a525c"; faintText: "#7a838e"
        surface: "#ffffff"
        panel: "#f4f8fb"; dim: "#90304050"
        well: "#e3eaf0"; keyOn: "#bfe6f5"
        stripe: "#0b5a7896"; bubbleA: "#55ffffff"; bubbleB: "#1422b5e8"
        shadow: "#1c23405a"; line: "#22000000"; empty: "#14000000"
        dot: "#33000000"; shine: "#55ffffff"
    }
    Look {
        id: midnight
        accent: "#3cc3f2"; accentText: "#0b1420"
        bgTop: "#17263a"; bgBottom: "#0b1420"
        text: "#dbe7f2"; faintText: "#9fb0c2"
        surface: "#22364c"
        panel: "#142133"; dim: "#b0050a12"
        well: "#0d1826"; keyOn: "#2f5f7c"
        stripe: "#0996bee6"; bubbleA: "#09ffffff"; bubbleB: "#1222b5e8"
        shadow: "#59000000"; line: "#1effffff"; empty: "#0cffffff"
        dot: "#3dffffff"; shine: "#2cffffff"
    }
    property real circleZoom: 1.29  // how far round icons are enlarged to fill a tile
    property real musicVolume: 0   // menu music, 0 (off) to 1
    property real moveVolume: 0.6    // cursor sound, 0 (off) to 1
    property real selectVolume: 0.8  // start sound, 0 (off) to 1
    property bool showStatus: false  // set to true to troubleshoot missing art
    // ------------------------------------------------------

    // Light or dark, remembered between starts. Colors fade from one to the other
    property bool dark: startDark
    property bool ready: false
    property real night: dark ? 1 : 0
    Behavior on night { enabled: root.ready; NumberAnimation { duration: 350; easing.type: Easing.InOutQuad } }
    function mix(a, b) {
        var n = night;
        return Qt.rgba(a.r + (b.r - a.r) * n, a.g + (b.g - a.g) * n, a.b + (b.b - a.b) * n, a.a + (b.a - a.a) * n);
    }
    function toggleDark() {
        dark = !dark; console.log("TT dark", dark);
        api.memory.set("dark", dark);
        if (moveVolume > 0) moveSound.play();
    }
    property color accent: mix(light.accent, midnight.accent)
    property color accentText: mix(light.accentText, midnight.accentText)
    property color bgTop: mix(light.bgTop, midnight.bgTop)
    property color bgBottom: mix(light.bgBottom, midnight.bgBottom)
    property color textColor: mix(light.text, midnight.text)
    property color faintText: mix(light.faintText, midnight.faintText)
    property color surface: mix(light.surface, midnight.surface)
    property color panelColor: mix(light.panel, midnight.panel)
    property color dimColor: mix(light.dim, midnight.dim)
    property color wellColor: mix(light.well, midnight.well)
    property color keyOnColor: mix(light.keyOn, midnight.keyOn)
    property color stripeColor: mix(light.stripe, midnight.stripe)
    property color bubbleA: mix(light.bubbleA, midnight.bubbleA)
    property color bubbleB: mix(light.bubbleB, midnight.bubbleB)
    property color shadowColor: mix(light.shadow, midnight.shadow)
    property color lineColor: mix(light.line, midnight.line)
    property color emptyColor: mix(light.empty, midnight.empty)
    property color dotColor: mix(light.dot, midnight.dot)
    property color shineColor: mix(light.shine, midnight.shine)

    // Put a rounded font named font.ttf next to this file to use it
    FontLoader { id: customFont; source: "font.ttf" }
    property string fontName: customFont.status === FontLoader.Ready ? customFont.name : "sans-serif"
    property bool launching: false

    // Sounds: replace the files in the sounds folder to change them
    // One player can not repeat a sound before it has ended, which swallowed
    // clicks on quick moves. So several players take turns
    Repeater {
        id: movePlayers
        model: root.moveVolume > 0 ? 14 : 0
        Item {
            property alias sound: player
            property bool warm: false
            SoundEffect {
                id: player
                source: "sounds/move.wav"
                volume: warm ? root.moveVolume : 0
            }
            // The first play is slow, so do it silently while the menu opens
            Timer {
                interval: 100 + index * 30
                running: player.status === SoundEffect.Ready && !warm
                onTriggered: { player.play(); settle.start(); }
            }
            Timer { id: settle; interval: 400; onTriggered: warm = true }
        }
    }
    QtObject {
        id: moveSound
        property int turn: 0
        function play() {
            if (!movePlayers.count) return;
            turn = (turn + 1) % movePlayers.count;
            movePlayers.itemAt(turn).sound.play();
        }
    }
    SoundEffect { id: selectSound; source: "sounds/select.wav"; volume: root.selectVolume }
    // Menu music: fades out when a game starts, and is stopped in the background
    SoundEffect {
        id: music
        source: root.musicVolume > 0 ? "sounds/music.wav" : ""
        loops: SoundEffect.Infinite
        volume: root.musicVolume * root.musicFade
        onStatusChanged: root.syncMusic()
    }
    property bool inBackground: appState === Qt.ApplicationSuspended || appState === Qt.ApplicationHidden
    property real musicFade: launching ? 0 : 1
    Behavior on musicFade { NumberAnimation { duration: 700 } }
    onMusicFadeChanged: syncMusic()
    onInBackgroundChanged: syncMusic()
    function syncMusic() {
        var want = music.status === SoundEffect.Ready && musicFade > 0 && !inBackground;
        if (want && !music.playing) music.play();
        else if (!want && music.playing) music.stop();
    }
    function goTo(pos) {
        if (launching || picker.open || pos === current || pos < 0 || pos >= shown.length) return;
        current = pos;
        if (moveVolume > 0) moveSound.play();
    }
    property bool showArt: false

    // ---- SteamGridDB art -----------------------------------
    property string heroUrl: ""
    property string logoUrl: ""
    property string artState: "starting"
    property bool artReady: false
    property bool artBusy: false      // a lookup is still running
    property var storeArt: []         // Google Play pictures, the last resort
    function plain(t) { return t.toLowerCase().replace(/[^a-z0-9]/g, ""); }
    function get(url, headers, done, failed) {
        var xhr = new XMLHttpRequest();
        xhr.onreadystatechange = function() {
            if (xhr.readyState !== XMLHttpRequest.DONE) return;
            if (xhr.status === 200) { done(xhr.responseText); return; }
            failed(xhr.status === 0 ? "cannot connect"
                : xhr.status === 401 ? "API key rejected (401)" : "server error " + xhr.status);
        };
        xhr.open("GET", url);
        for (var h in headers) xhr.setRequestHeader(h, headers[h]);
        xhr.send();
    }
    function sgdb(path, done, failed) {
        get("http://10.0.2.2:8000/" + path, { "Authorization": "Bearer " + Sgdb.key },
            function(text) { done(JSON.parse(text).data || []); }, failed);
    }
    property string lookingFor: ""
    property int lookup: 0
    // Prefers the 1920 wide size, which downloads quicker
    function bestHero(list) {
        for (var k = 0; k < list.length; k++) if (list[k].width === 1920) return list[k];
        return list[0] || null;
    }
    function findHero() {
        var g = gameAt(current);
        if (!g || lookingFor === g.title) return;
        var title = g.title;
        var saved = api.memory.get("art3:" + title) || api.memory.get("art2:" + title);
        if (saved) {
            logoUrl = saved.logo || "";
            storeArt = saved.store || [];
            heroUrl = saved.hero || "";
            artState = "saved art for " + title;
            return;
        }
        lookingFor = title;
        artBusy = true;
        var mine = ++lookup, source = sources[title];
        function sourceKey(x) { return x ? x.id + "|" + (x.hero || "") : ""; }
        var found = { hero: "", logo: "", store: [] };
        function active() { return mine === root.lookup && root.lookingFor === title; }
        function finish(text, keep) {
            if (keep && sourceKey(sources[title]) === sourceKey(source)) api.memory.set("art3:" + title, found);
            if (!active()) return;
            artState = text;
            lookingFor = "";
            artBusy = false;
        }
        function tryStore(why, keep) {
            var file = g.files ? g.files.get(0) : null;
            var id = file ? String(file.path || file.uri).replace(/^android:/, "") : "";
            if (!/^[\w.]+$/.test(id)) { finish(why, keep); return; }
            get("https://play.google.com/store/apps/details?id=" + id, {}, function(html) {
                var rx = /https:\/\/play-lh\.googleusercontent\.com\/[\w\-]+=w(\d+)-h(\d+)/g, m;
                while ((m = rx.exec(html)) && found.store.length < 2) {
                    var url = m[0].replace(/=w\d+-h\d+$/, "=w1920-h1080");
                    if (m[1] > 400 && found.store.indexOf(url) < 0) found.store.push(url);
                }
                if (active()) storeArt = found.store;
                finish(why + ", Play Store pictures: " + found.store.length, keep);
            }, function() { finish(why, false); });
        }
        if (!Sgdb.key) { tryStore("no API key in sgdb-key.js", false); return; }
        artState = "searching " + title;
        function failed(why) { tryStore(why, false); }
        if (source) { useGame(source); return; }
        sgdb("search/autocomplete/" + encodeURIComponent(title), function(games) {
            var want = plain(title), match = null;
            // exact name first, then a longer edition name; never a random result
            for (var i = 0; i < games.length && !match; i++)
                if (plain(games[i].name) === want) match = games[i];
            for (var j = 0; j < games.length && !match; j++)
                if (want.length > 3 && plain(games[j].name).indexOf(want) === 0) match = games[j];
            if (match) useGame(match);
            else tryStore("no match for " + title, true);
        }, failed);
        function useGame(match) {
            var query = "?nsfw=false&humor=false&epilepsy=false&types=static";
            var waiting = 2, ok = true;
            function part() {
                if (--waiting > 0) return;
                if (found.hero) finish((found.logo ? "hero and logo for " : "hero, no logo, for ") + title, ok);
                else tryStore("no hero for " + title, ok);
            }
            function partFailed() { ok = false; part(); }
            // the picture and the logo load side by side
            if (match.hero) {          // the player picked this exact picture
                found.hero = match.hero;
                heroUrl = match.hero;
                part();
            } else sgdb("heroes/game/" + match.id + query, function(list) {
                var best = bestHero(list);
                if (best) found.hero = best.url;
                if (active()) heroUrl = found.hero;
                part();
            }, partFailed);
            sgdb("logos/game/" + match.id + query, function(list) {
                if (list.length) found.logo = list[0].url;
                if (active()) logoUrl = found.logo;
                part();
            }, partFailed);
        }
    }
    Timer { id: heroDelay; interval: 400; onTriggered: root.findHero() }
    onCurrentChanged: forgetArt()
    onShownChanged: heroDelay.restart()
    property real selectedZoom: 1.0
    // Names and SteamGridDB games chosen by the player, by original title
    property var names: ({})
    property var sources: ({})
    function nameOf(g) { return g ? (names[g.title] || g.title) : ""; }
    function changed(map, title, value) {
        var all = {};
        for (var t in map) if (t !== title) all[t] = map[t];
        if (value) all[title] = value;
        return all;
    }
    function setName(title, name) {
        name = name.trim();
        var at = shown[current];
        names = changed(names, title, name === title ? "" : name);
        api.memory.set("names", names);
        rebuild();                                  // keeps the grid in alphabetical order
        current = Math.max(0, shown.indexOf(at));
    }
    function setSource(title, source) {
        sources = changed(sources, title, source);
        api.memory.set("sources", sources);
        ["art3:", "art2:"].forEach(function(k) { if (api.memory.has(k + title)) api.memory.unset(k + title); });
        var g = gameAt(current);
        if (g && g.title === title) forgetArt();
    }
    function forgetArt() {
        heroUrl = ""; logoUrl = ""; storeArt = []; lookingFor = ""; artBusy = false;
        heroDelay.restart();
    }

    // Pictures chosen by the player, by game title
    property var icons: ({})
    function stockIcon(g) {
        return g ? String(g.assets.tile || g.assets.boxFront || g.assets.poster || g.assets.logo
            || g.assets.steam || g.assets.banner || "") : "";
    }
    function setIcon(title, url) {
        icons = changed(icons, title, url);
        api.memory.set("icons", icons);
    }
    // A picture from the phone is copied to a file by the app, and picked up here
    function askPhone(title) {
        var file = String(Qt.resolvedUrl("icons/" + Qt.md5(title) + "-" + Date.now() + ".png"));
        api.memory.set("pendingIcon", { title: title, file: file });
        var path = decodeURIComponent(file.replace(/^file:\/\//, ""));
        return Qt.openUrlExternally("pegasus-pick-icon://pick?dest=" + encodeURIComponent(path));
    }
    function checkPhone() {
        var p = api.memory.get("pendingIcon");
        if (p && p.file) { probe.title = p.title; probe.source = p.file; }
    }
    Image {
        id: probe
        property string title
        visible: false
        asynchronous: true
        onStatusChanged: {
            if (status !== Image.Ready && status !== Image.Error) return;
            if (status === Image.Ready) {
                root.setIcon(title, String(source));
                picker.close();
            }
            api.memory.set("pendingIcon", {});
            source = "";
        }
    }

    property var zooms: ({})
    property var newZooms: ({})
    function rememberZoom(title, round) { newZooms[title] = round; zoomSave.restart(); }
    Timer {
        id: zoomSave
        interval: 60
        onTriggered: {
            var all = {};
            for (var a in root.zooms) all[a] = root.zooms[a];
            for (var b in root.newZooms) all[b] = root.newZooms[b];
            root.newZooms = {};
            root.zooms = all;
            api.memory.set("roundIcons", all);
        }
    }
    property real edge: unit * 9      // keeps corners and camera hole clear

    property int perPage: columns * rows
    property var shown: []          // indexes into api.allGames
    property var hidden: []         // titles of hidden apps
    property bool showHidden: false
    property int current: 0
    property int page: Math.floor(current / perPage)
    property int pages: Math.max(1, Math.ceil(shown.length / perPage))
    property real unit: height / 100

    function gameAt(i) {
        return (i >= 0 && i < shown.length) ? api.allGames.get(shown[i]) : null;
    }
    function rebuild() {
        var list = [];
        for (var i = 0; i < api.allGames.count; i++) {
            var isHidden = hidden.indexOf(api.allGames.get(i).title) !== -1;
            if (isHidden === showHidden) list.push(i);
        }
        if (Object.keys(names).length) {
            var label = {};
            list.forEach(function(n) { label[n] = nameOf(api.allGames.get(n)).toLowerCase(); });
            list.sort(function(a, b) { return label[a].localeCompare(label[b]) || a - b; });
        }
        shown = list;
        current = Math.max(0, Math.min(current, list.length - 1));
    }
    function move(step) {
        goTo(current + step);
    }
    function turnPage(dir) {
        var p = page + dir;
        if (p >= 0 && p < pages)
            goTo(Math.min(current + dir * perPage, shown.length - 1));
    }
    function start() {
        if (launching || picker.open || !gameAt(current)) return;
        api.memory.set("current", current);
        launching = true;
        if (selectVolume > 0) selectSound.play();
        poke(current);
        heroDelay.stop();
        if (!heroUrl) findHero();
        artDelay.start();
        giveUp.start();
    }
    signal poke(int pos)       // makes a tile react to being pressed
    function present() {
        if (!launching || showArt) return;
        giveUp.stop();
        showArt = true;
        launchDelay.restart();
    }
    onArtReadyChanged: if (artReady && !artDelay.running) present()
    Timer { id: artDelay; interval: 700; onTriggered: if (root.artReady) root.present() }
    Timer { id: giveUp; interval: 6000; onTriggered: root.present() }
    Timer {
        id: launchDelay
        interval: 2000
        onTriggered: {
            var g = root.gameAt(root.current);
            if (g) g.launch();
            recover.start();
        }
    }
    Timer {
        id: recover
        interval: 5000
        onTriggered: root.reset()
    }
    // The game covers the menu. Coming back from it returns to the grid
    function reset() {
        recover.stop();
        launching = false;
        showArt = false;
    }
    property bool wasAway: false
    property bool snap: false
    property int appState: Qt.application.state
    onAppStateChanged: {
        if (appState === Qt.ApplicationActive) {
            if (wasAway && launching && recover.running) reset();
            if (wasAway) checkPhone();
            wasAway = snap = false;
            return;
        }
        wasAway = true;
        if (appState === Qt.ApplicationSuspended && recover.running) {
            snap = true;     // already hidden, so go straight back to the grid
            reset();
        }
    }
    function toggleHidden() {
        var g = gameAt(current);
        if (!g) return;
        var list = hidden.slice();
        var at = list.indexOf(g.title);
        if (at === -1) list.push(g.title); else list.splice(at, 1);
        hidden = list;
        api.memory.set("hidden", list);
        rebuild();
    }

    Component.onCompleted: {
        if (api.memory.has("dark")) dark = api.memory.get("dark") === true;
        ready = true;
        zooms = api.memory.get("roundIcons") || {};
        icons = api.memory.get("icons") || {};
        names = api.memory.get("names") || {};
        sources = api.memory.get("sources") || {};
        checkPhone();
        hidden = api.memory.get("hidden") || [];
        current = api.memory.get("current") || 0;
        rebuild();
    }

    // LT and RT can report many presses in one pull. Only the first one counts
    property var pulls: ({ LT: { held: false, at: 0 }, RT: { held: false, at: 0 } })
    function pull(trigger) {
        var t = pulls[trigger], quiet = Date.now() - t.at; console.log("TT raw press");
        t.at = Date.now();
        if (quiet < 250 || t.held && quiet < 1500) return false;
        t.held = true;
        return true;
    }
    Keys.onReleased: {
        var trigger = api.keys.isPageUp(event) ? "LT" : api.keys.isPageDown(event) ? "RT" : "";
        if (!trigger || event.isAutoRepeat || !pulls[trigger].held) return;
        pulls[trigger].held = false;
        pulls[trigger].at = Date.now();
    }

    focus: true
    Keys.onLeftPressed: move(-1)
    Keys.onRightPressed: move(1)
    Keys.onUpPressed: move(-columns)
    Keys.onDownPressed: move(columns)
    Keys.onPressed: {
        if (event.isAutoRepeat || launching) return;
        if (api.keys.isAccept(event)) { event.accepted = true; start(); }
        else if (api.keys.isNextPage(event)) { event.accepted = true; turnPage(1); }
        else if (api.keys.isPrevPage(event)) { event.accepted = true; turnPage(-1); }
        else if (api.keys.isPageDown(event)) { event.accepted = true; if (pull("RT")) picker.show(); }
        else if (api.keys.isPageUp(event)) { event.accepted = true; if (pull("LT")) toggleDark(); }
        else if (api.keys.isDetails(event)) { event.accepted = true; toggleHidden(); }
        else if (api.keys.isFilters(event)) {
            event.accepted = true;
            showHidden = !showHidden;
            current = 0;
            rebuild();
        }
    }

    Rectangle {
        anchors.fill: parent
        gradient: Gradient {
            GradientStop { position: 0.0; color: root.bgTop }
            GradientStop { position: 1.0; color: root.bgBottom }
        }
    }
    // Fine horizontal stripes
    Repeater {
        model: 70
        Rectangle { width: root.width; height: root.height / 140; y: index * height * 2; color: root.stripeColor }
    }
    // Soft bubbles drifting upward
    Repeater {
        model: 9
        Rectangle {
            id: bubble
            width: root.unit * (10 + (index * 7) % 19)
            height: width
            radius: width / 2
            x: root.width * ((index * 0.37) % 1) - width / 2
            color: index % 2 ? root.bubbleB : root.bubbleA
            NumberAnimation on y {
                from: root.height
                to: -bubble.width
                duration: 26000 + (index * 4700) % 19000
                loops: Animation.Infinite
                running: Qt.application.state === Qt.ApplicationActive
            }
        }
    }

    // Title in a speech bubble
    Item {
        id: titleBubble
        anchors { top: parent.top; topMargin: unit * 3; horizontalCenter: parent.horizontalCenter }
        width: Math.min(heading.implicitWidth + unit * 10, parent.width * 0.6)
        height: unit * 9
        Behavior on width { NumberAnimation { duration: 260; easing.type: Easing.OutBack } }

        Rectangle {
            width: unit * 2.6; height: width
            rotation: 45
            color: root.surface
            anchors { horizontalCenter: parent.horizontalCenter; verticalCenter: parent.bottom }
        }
        Rectangle {
            anchors.fill: parent
            radius: height / 2
            color: root.surface
        }
        Text {
            id: heading
            anchors.centerIn: parent
            width: parent.width - unit * 4
            horizontalAlignment: Text.AlignHCenter
            elide: Text.ElideRight
            color: root.textColor
            font { family: root.fontName; pixelSize: unit * 4.8; bold: true }
            text: {
                var g = root.gameAt(root.current);
                return g ? root.nameOf(g) : (root.showHidden ? "No hidden apps" : "No apps found");
            }
            onTextChanged: bubblePop.restart()
        }
        SequentialAnimation {
            id: bubblePop
            NumberAnimation { target: titleBubble; property: "scale"; from: 0.9; to: 1.05; duration: 110 }
            NumberAnimation { target: titleBubble; property: "scale"; to: 1; duration: 140 }
        }
    }

    Item {
        id: grid
        anchors.centerIn: parent
        width: parent.width
        height: tile * root.rows + spacing * (root.rows - 1)
        property real spacing: unit * 3
        property real tile: Math.min((root.width * 0.84 - spacing * (root.columns - 1)) / root.columns,
                                     (root.height * 0.64 - spacing * (root.rows - 1)) / root.rows)

        Row {
            x: -root.page * root.width
            Behavior on x { NumberAnimation { duration: 480; easing.type: Easing.OutBack; easing.overshoot: 0.7 } }

            Repeater {
                model: root.pages
                Item {
                    id: sheet
                    property int number: index
                    width: root.width
                    height: grid.height
                    visible: Math.abs(number - root.page) <= 1   // skip drawing far pages

                    Grid {
                        anchors.centerIn: parent
                        columns: root.columns
                        spacing: grid.spacing

                        Repeater {
                            model: root.perPage
                            Item {
                                id: slot
                                width: grid.tile
                                height: grid.tile
                                property int pos: sheet.number * root.perPage + index
                                property var game: root.shown.length >= 0 ? root.gameAt(pos) : null
                                property bool selected: game !== null && pos === root.current
                                property string stock: root.stockIcon(game)
                                property string chosen: game ? (root.icons[game.title] || "") : ""
                                property bool broken: false     // could not load, e.g. offline
                                onChosenChanged: broken = false
                                property bool custom: chosen !== "" && !broken
                                property string art: custom ? chosen : stock
                                property var known: game ? root.zooms[game.title] : undefined
                                property real zoom: !custom && known ? root.circleZoom : 1
                                property real entrance: 0

                                z: selected ? 1 : 0
                                Binding {
                                    target: root; property: "selectedZoom"
                                    value: slot.zoom; when: slot.selected
                                }
                                // Gentle bob while selected
                                property real bob: 0
                                property real pop: 1
                                transform: [
                                    Scale {
                                        origin.x: slot.width / 2; origin.y: slot.height / 2
                                        xScale: slot.pop; yScale: slot.pop
                                    },
                                    Translate { y: slot.selected && !root.launching ? slot.bob : 0 }
                                ]
                                Connections {
                                    target: root
                                    function onPoke(pos) { if (pos === slot.pos) popAnim.restart(); }
                                }
                                SequentialAnimation {
                                    id: popAnim
                                    NumberAnimation { target: slot; property: "pop"; to: 0.82; duration: 80; easing.type: Easing.OutQuad }
                                    NumberAnimation { target: slot; property: "pop"; to: 1; duration: 380; easing.type: Easing.OutBack; easing.overshoot: 3 }
                                }
                                SequentialAnimation on bob {
                                    running: slot.selected
                                    loops: Animation.Infinite
                                    NumberAnimation { to: -root.unit * 0.7; duration: 750; easing.type: Easing.InOutSine }
                                    NumberAnimation { to: 0; duration: 750; easing.type: Easing.InOutSine }
                                }
                                // Soft drop shadow
                                Rectangle {
                                    visible: slot.game !== null
                                    width: parent.width; height: parent.height
                                    y: root.unit * (slot.selected ? 1.8 : 0.8)
                                    radius: width * 0.18
                                    color: root.shadowColor
                                }
                                opacity: entrance * (root.launching && !selected ? 0.45 : 1)
                                Behavior on opacity { enabled: slot.entrance === 1; NumberAnimation { duration: 200 } }
                                scale: (0.7 + 0.3 * entrance)
                                    * (tap.pressed ? 0.92 : selected ? 1.08 : 1.0)
                                Behavior on scale { NumberAnimation { duration: 240; easing.type: Easing.OutBack } }

                                SequentialAnimation {
                                    running: true
                                    PauseAnimation { duration: (index % root.columns + Math.floor(index / root.columns)) * 40 }
                                    NumberAnimation { target: slot; property: "entrance"; to: 1; duration: 220; easing.type: Easing.OutCubic }
                                }

                                // Pulsing glow behind the selected tile
                                Rectangle {
                                    anchors.centerIn: parent
                                    width: parent.width + unit * 2.4
                                    height: width
                                    radius: width * 0.21
                                    color: root.accent
                                    visible: slot.selected
                                    SequentialAnimation on opacity {
                                        running: slot.selected
                                        loops: Animation.Infinite
                                        NumberAnimation { from: 1; to: 0.45; duration: 700; easing.type: Easing.InOutSine }
                                        NumberAnimation { from: 0.45; to: 1; duration: 700; easing.type: Easing.InOutSine }
                                    }
                                }
                                // Launch glow, with rings spreading out from the tile
                                RectangularGlow {
                                    id: halo
                                    anchors.fill: parent
                                    visible: slot.selected && root.launching
                                    color: root.accent
                                    cornerRadius: parent.width * 0.18 + glowRadius
                                    spread: 0.35
                                    SequentialAnimation on glowRadius {
                                        running: halo.visible
                                        loops: Animation.Infinite
                                        NumberAnimation { from: root.unit * 3; to: root.unit * 8; duration: 380; easing.type: Easing.OutQuad }
                                        NumberAnimation { to: root.unit * 4; duration: 380; easing.type: Easing.InOutQuad }
                                    }
                                }
                                Repeater {
                                    model: slot.selected && root.launching ? 2 : 0
                                    Rectangle {
                                        id: ring
                                        property real grow: 0
                                        anchors.centerIn: parent
                                        width: slot.width + root.unit * (2 + 16 * grow)
                                        height: width
                                        radius: width * 0.2
                                        color: "transparent"
                                        border.color: root.accent
                                        border.width: root.unit * 1.1
                                        opacity: 1 - grow
                                        SequentialAnimation {
                                            running: true
                                            PauseAnimation { duration: index * 380 }
                                            NumberAnimation {
                                                target: ring; property: "grow"; from: 0; to: 1
                                                duration: 760; loops: Animation.Infinite; easing.type: Easing.OutQuad
                                            }
                                        }
                                    }
                                }
                                Rectangle {
                                    anchors.fill: parent
                                    radius: width * 0.18
                                    color: slot.game ? root.surface : root.emptyColor
                                    border.width: 1
                                    border.color: root.lineColor
                                }

                                // Artwork, clipped to a rounded square
                                Item {
                                    id: artBox
                                    anchors.fill: parent
                                    anchors.margins: parent.width * 0.045
                                    visible: slot.game !== null
                                    layer.enabled: true
                                    layer.effect: OpacityMask {
                                        maskSource: Rectangle {
                                            width: artBox.width
                                            height: artBox.height
                                            radius: width * 0.16
                                        }
                                    }
                                    Image {
                                        id: picture
                                        anchors.centerIn: parent
                                        width: parent.width * slot.zoom
                                        height: parent.height * slot.zoom
                                        source: slot.art
                                        onStatusChanged: if (status === Image.Error && slot.custom) slot.broken = true
                                        fillMode: Image.PreserveAspectCrop
                                        asynchronous: true
                                        smooth: true
                                    }
                                }

                                Rectangle {
                                    visible: slot.game !== null
                                    anchors { fill: artBox; bottomMargin: artBox.height * 0.55 }
                                    radius: artBox.width * 0.16
                                    gradient: Gradient {
                                        GradientStop { position: 0; color: root.shineColor }
                                        GradientStop { position: 1; color: "#08ffffff" }
                                    }
                                }

                                // Checks one corner pixel: transparent means a round icon.
                                // The result is remembered, so each icon is measured once
                                Loader {
                                    active: slot.game !== null && !slot.custom && slot.known === undefined
                                        && picture.status === Image.Ready
                                    sourceComponent: Canvas {
                                        width: 40
                                        height: 40
                                        opacity: 0
                                        property string url: slot.stock
                                        function check() {
                                            if (!url || !available) return;
                                            if (isImageLoaded(url)) requestPaint();
                                            else loadImage(url);
                                        }
                                        Component.onCompleted: check()
                                        onAvailableChanged: check()
                                        onImageLoaded: requestPaint()
                                        onPaint: {
                                            if (!url || !slot.game || !isImageLoaded(url)) return;
                                            var ctx = getContext("2d");
                                            ctx.clearRect(0, 0, 40, 40);
                                            ctx.drawImage(url, 0, 0, 40, 40);
                                            root.rememberZoom(slot.game.title, ctx.getImageData(4, 4, 1, 1).data[3] < 40);
                                        }
                                    }
                                }

                                Text {
                                    anchors.centerIn: parent
                                    visible: slot.game !== null && picture.status !== Image.Ready
                                    text: slot.game ? root.nameOf(slot.game).charAt(0).toUpperCase() : ""
                                    color: root.accent
                                    font { family: root.fontName; pixelSize: parent.height * 0.45; bold: true }
                                }
                                MouseArea {
                                    id: tap
                                    anchors.fill: parent
                                    enabled: slot.game !== null
                                    onPressAndHold: { root.goTo(slot.pos); root.poke(slot.pos); picker.show(); }
                                    onClicked: {
                                        if (slot.selected) root.start();
                                        else { root.goTo(slot.pos); root.poke(slot.pos); }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    Repeater {
        model: [-1, 1]
        Rectangle {
            id: arrow
            property real gridWidth: grid.tile * root.columns + grid.spacing * (root.columns - 1)
            property real nudge: 0
            width: unit * 8; height: width; radius: width / 2
            color: root.surface
            anchors.verticalCenter: grid.verticalCenter
            x: root.width / 2 + modelData * (gridWidth / 2 + unit * 7) - width / 2 + modelData * nudge
            visible: modelData < 0 ? root.page > 0 : root.page < root.pages - 1
            SequentialAnimation on nudge {
                loops: Animation.Infinite
                running: arrow.visible
                NumberAnimation { to: root.unit; duration: 600; easing.type: Easing.InOutSine }
                NumberAnimation { to: 0; duration: 600; easing.type: Easing.InOutSine }
            }
            Text {
                anchors.centerIn: parent
                anchors.verticalCenterOffset: -unit * 0.6
                text: modelData < 0 ? "\u2039" : "\u203a"
                color: root.accent
                font { family: root.fontName; pixelSize: unit * 8; bold: true }
            }
            MouseArea {
                anchors.fill: parent
                anchors.margins: -unit * 2
                onClicked: root.turnPage(modelData)
            }
        }
    }

    Row {
        anchors { top: grid.bottom; topMargin: unit * 3; horizontalCenter: parent.horizontalCenter }
        spacing: unit * 1.8
        Repeater {
            model: root.pages
            Rectangle {
                width: index === root.page ? unit * 4 : unit * 1.6
                height: unit * 1.6; radius: height / 2
                color: index === root.page ? root.accent : root.dotColor
                Behavior on width { NumberAnimation { duration: 250; easing.type: Easing.OutBack } }
            }
        }
    }

    // Button legend
    Rectangle {
        anchors { left: parent.left; leftMargin: root.edge; bottom: parent.bottom; bottomMargin: unit * 3 }
        width: legend.width + unit * 4
        height: unit * 7
        radius: height / 2
        color: root.surface
        Row {
            id: legend
            anchors.centerIn: parent
            spacing: unit * 2.5
            Repeater {
                model: [
                    { key: "A", tint: "#3ba935", label: "Start" },
                    { key: "B", tint: "#e0433c", label: "Menu" },
                    { key: "X", tint: "#1f87d8", label: root.showHidden ? "Unhide" : "Hide" },
                    { key: "Y", tint: "#e5a50a", label: root.showHidden ? "Back" : "Hidden" },
                    { key: "RT", tint: "#6b7683", label: "Edit" }
                ]
                Row {
                    spacing: unit
                    Rectangle {
                        width: unit * (modelData.key.length > 1 ? 7 : 4.6); height: unit * 4.6; radius: height / 2
                        gradient: Gradient {
                            GradientStop { position: 0; color: Qt.lighter(modelData.tint, 1.25) }
                            GradientStop { position: 1; color: modelData.tint }
                        }
                        Text {
                            anchors.centerIn: parent
                            text: modelData.key
                            color: "white"
                            font { family: root.fontName; pixelSize: unit * 3; bold: true }
                        }
                    }
                    Text {
                        anchors.verticalCenter: parent.verticalCenter
                        text: modelData.label
                        color: root.textColor
                        font { family: root.fontName; pixelSize: unit * 2.8 }
                    }
                }
            }
        }
    }

    // Light and dark switch: LT, or a tap
    Rectangle {
        anchors { right: clockPill.left; rightMargin: unit * 2; verticalCenter: clockPill.verticalCenter }
        width: switchRow.width + unit * 4
        height: unit * 7
        radius: height / 2
        color: root.surface
        scale: switchTap.pressed ? 0.92 : 1
        Row {
            id: switchRow
            anchors.centerIn: parent
            spacing: unit * 1.2
            Rectangle {
                width: unit * 7; height: unit * 4.6; radius: height / 2
                gradient: Gradient {
                    GradientStop { position: 0; color: Qt.lighter("#6b7683", 1.25) }
                    GradientStop { position: 1; color: "#6b7683" }
                }
                Text {
                    anchors.centerIn: parent
                    text: "LT"
                    color: "white"
                    font { family: root.fontName; pixelSize: unit * 3; bold: true }
                }
            }
            // A sun that turns into a moon
            Item {
                width: unit * 4.6; height: width
                Repeater {
                    model: 8
                    Item {
                        anchors.fill: parent
                        rotation: index * 45
                        opacity: 1 - root.night
                        Rectangle {
                            anchors.horizontalCenter: parent.horizontalCenter
                            width: unit * 0.55; height: unit * 0.9; radius: width / 2
                            color: root.textColor
                        }
                    }
                }
                Rectangle {
                    id: disc
                    anchors.centerIn: parent
                    width: unit * (2.3 + 1.7 * root.night); height: width; radius: width / 2
                    color: root.textColor
                }
                Rectangle {
                    width: disc.width * 0.85; height: width; radius: width / 2
                    x: disc.x + disc.width * 0.42; y: disc.y - disc.width * 0.12
                    scale: root.night
                    color: root.surface
                }
            }
        }
        MouseArea { id: switchTap; anchors.fill: parent; anchors.margins: -unit; onClicked: root.toggleDark() }
    }

    Rectangle {
        id: clockPill
        anchors { right: parent.right; rightMargin: root.edge; bottom: parent.bottom; bottomMargin: unit * 3 }
        width: clock.width + unit * 5
        height: unit * 7
        radius: height / 2
        color: root.surface
        Text {
            id: clock
            anchors.centerIn: parent
            color: root.textColor
            font { family: root.fontName; pixelSize: unit * 3.4; bold: true }
            Timer {
                interval: 5000; running: true; repeat: true; triggeredOnStart: true
                onTriggered: clock.text = Qt.formatTime(new Date(), "h:mm AP")
            }
        }
    }

    // Status line for troubleshooting
    Text {
        visible: root.showStatus
        anchors { right: parent.right; rightMargin: root.edge; top: parent.top; topMargin: unit * 2 }
        width: parent.width * 0.18
        horizontalAlignment: Text.AlignRight
        wrapMode: Text.Wrap
        color: root.textColor
        font.pixelSize: unit * 2.2
        text: "v1.15 art: " + root.artState + (root.artReady ? " (ready)" : "")
    }

    // Blocks touches while a game is starting
    MouseArea { anchors.fill: parent; enabled: root.launching; z: 9 }

    // Full screen art. Order: your own file in art/, then Play Store images
    Rectangle {
        id: splash
        anchors.fill: parent
        color: root.bgBottom
        z: 10
        opacity: root.showArt ? 1 : 0
        visible: opacity > 0
        Behavior on opacity { enabled: !root.snap; NumberAnimation { duration: 350 } }

        property var game: root.gameAt(root.current)
        property string icon: game ? (root.icons[game.title] || root.stockIcon(game)) : ""
        property var candidates: listArt(game)
        property int best: -1
        property bool hasArt: best >= 0
        onHasArtChanged: root.artReady = hasArt
        onCandidatesChanged: { best = -1; Qt.callLater(pick); }
        function pick() {
            var found = -1;
            for (var i = 0; i < arts.count && found < 0; i++)
                if (arts.itemAt(i) && arts.itemAt(i).good) found = i;
            best = found;
        }

        Timer {
            interval: 150; repeat: true; running: root.launching
            onTriggered: {
                splash.pick();
                // nothing left to wait for, so do not keep the player waiting
                if (!artDelay.running && !root.artReady && !root.artBusy && !splash.loading())
                    root.present();
            }
        }
        function loading() {
            for (var i = 0; i < arts.count; i++)
                if (arts.itemAt(i) && arts.itemAt(i).status === Image.Loading) return true;
            return false;
        }

        function listArt(g) {
            if (!g) return [];
            var name = g.title.toLowerCase().replace(/[^a-z0-9]/g, "");
            var list = [String(Qt.resolvedUrl("art/" + name + ".jpg")),
                        String(Qt.resolvedUrl("art/" + name + ".png"))];
            if (root.heroUrl) list.push(root.heroUrl);
            list = list.concat(root.storeArt);
            var web = [g.assets.screenshot, g.assets.background];
            for (var i = 0; i < web.length; i++)
                if (web[i])   // ask Google for a larger copy
                    list.push(String(web[i]).replace(/=w\d+-h\d+.*$/, "=w1920-h1080"));
            return list;
        }

        // Fallback: the icon springs to the middle
        Column {
            anchors.centerIn: parent
            visible: !splash.hasArt
            spacing: unit * 4
            scale: root.showArt ? 1 : 0.35
            Behavior on scale { NumberAnimation { duration: 460; easing.type: Easing.OutBack } }
            Item {
                id: bigBox
                width: unit * 36; height: width
                anchors.horizontalCenter: parent.horizontalCenter
                layer.enabled: true
                layer.effect: OpacityMask {
                    maskSource: Rectangle { width: bigBox.width; height: bigBox.height; radius: width * 0.16 }
                }
                Image {
                    anchors.centerIn: parent
                    width: parent.width * root.selectedZoom
                    height: width
                    fillMode: Image.PreserveAspectCrop
                    source: splash.icon
                }
            }
            Text {
                anchors.horizontalCenter: parent.horizontalCenter
                text: root.nameOf(splash.game)
                color: root.textColor
                font { family: root.fontName; pixelSize: unit * 5; bold: true }
            }
        }

        Repeater {
            id: arts
            model: splash.candidates
            Image {
                property string url: modelData
                property bool own: url.indexOf("/art/") !== -1
                // skip square icons and tall phone shots from the web
                property bool good: status === Image.Ready
                    && (own || implicitWidth > implicitHeight * 1.3)
                onGoodChanged: splash.pick()
                onStatusChanged: {
                    if (status === Image.Error && url === root.heroUrl)
                        root.artState = "hero image failed to load";
                }
                anchors.fill: parent
                visible: splash.best === index
                fillMode: Image.PreserveAspectCrop
                asynchronous: true
                source: url
                scale: root.showArt ? 1.07 : 1.0      // slow zoom
                Behavior on scale { NumberAnimation { duration: 2400 } }
            }
        }

        // Game logo (or title) on top of web art. Your own art is left as is
        Item {
            id: overlay
            anchors.fill: parent
            visible: splash.hasArt && splash.candidates[splash.best].indexOf("/art/") === -1

            Rectangle {
                anchors { left: parent.left; right: parent.right; bottom: parent.bottom }
                height: parent.height * 0.6
                gradient: Gradient {
                    GradientStop { position: 0; color: "#00000000" }
                    GradientStop { position: 1; color: "#b0000000" }
                }
            }
            Image {
                id: logoArt
                anchors { horizontalCenter: parent.horizontalCenter; bottom: parent.bottom; bottomMargin: unit * 8 }
                width: parent.width * 0.5
                height: parent.height * 0.38
                fillMode: Image.PreserveAspectFit
                asynchronous: true
                source: root.logoUrl
            }
            Text {
                anchors { horizontalCenter: parent.horizontalCenter; bottom: parent.bottom; bottomMargin: unit * 10 }
                visible: logoArt.status !== Image.Ready
                text: root.nameOf(splash.game)
                color: "white"
                style: Text.Outline
                styleColor: "#80000000"
                font { family: root.fontName; pixelSize: unit * 10; bold: true }
            }
        }
    }

    // Edit panel: icon, name and key art of a game
    FocusScope {
        id: picker
        anchors.fill: parent
        z: 8
        property bool open: false
        property string title
        property string stock
        property string note
        property string mode: "icon"   // "icon", "name" or "art"
        property string artNote
        property var games: []         // key art choices, the first one is automatic
        property int gameRequest: 0
        property var previews: ({})    // SteamGridDB game id -> list of pictures
        property int artIndex: 0       // the picture shown for the highlighted game
        readonly property var artGame: games[results.currentIndex] || null
        readonly property var artList: artGame && artGame.id ? previews[artGame.id] || null : null
        readonly property var source: root.sources[title] || null
        property string typed          // text in the field
        property bool typing: false    // the on-screen keyboard is open
        readonly property var hintList: {
            var a = { key: "A", tint: "#3ba935" }, b = { key: "B", tint: "#e0433c" };
            var x = { key: "X", tint: "#1f87d8" }, y = { key: "Y", tint: "#e5a50a" };
            function h(k, label) { k.label = label; return k; }
            if (typing) {
                var keys = [h(a, "Type"), h(x, "Delete"), h(y, "Space"),
                    { key: "RT", tint: "#6b7683", label: mode === "name" ? "Save" : "Search" }, h(b, "Back")];
                if (mode === "name") keys.push({ key: "LB", tint: "#6b7683", label: "Original name" });
                return keys;
            }
            if (mode === "art") {
                var some = [h(a, "Choose")];
                if (artList && artList.length > 1) some.push({ key: "LB", tint: "#6b7683", label: "" }, { key: "RB", tint: "#6b7683", label: "Other art" });
                return some.concat([h(x, "Search"), h(b, "Back")]);
            }
            var list = [h(a, "Choose"), h(x, "Rename"), h(y, "Key art"), h(b, "Close")];
            if (matches.length > 1) list.push({ key: "LB", tint: "#6b7683", label: "" }, { key: "RB", tint: "#6b7683", label: "Other matches" });
            return list;
        }

        function setMode(m) {
            mode = m;
            typing = false;
            gameRequest++;
            if (m === "icon") { choices.forceActiveFocus(); return; }
            typed = m === "name" ? (root.names[title] || title) : source ? source.name : title;
            if (m === "name") { type(); return; }
            results.forceActiveFocus();
            findGames();
        }
        function type() {
            typing = true;
            keyboard.start();
        }
        function submit() {
            if (mode === "name") { saveName(typed); return; }
            typing = false;
            results.forceActiveFocus();
            findGames();
        }
        function addText(t) { if (typed.length < 60) typed += t; keyboard.autoCaps(); }
        function deleteText() { typed = typed.slice(0, -1); keyboard.autoCaps(); }
        function saveName(name) {
            var t = title;
            close();
            root.setName(t, name);
            root.poke(root.current);
        }
        function findGames() {
            var mine = ++gameRequest, text = typed.trim();
            var auto = [{ id: 0, name: "Automatic" }];
            games = source ? auto.concat([source]) : auto;
            results.currentIndex = games.length - 1;
            if (!Sgdb.key) { artNote = "Add your SteamGridDB key to sgdb-key.js first"; return; }
            if (!text) { artNote = "Type a game to search for"; return; }
            artNote = "Searching SteamGridDB\u2026";
            root.sgdb("search/autocomplete/" + encodeURIComponent(text), function(list) {
                if (mine !== gameRequest) return;
                var at = results.currentIndex;
                games = games.concat(list.filter(function(g) { return !source || g.id !== source.id; }).slice(0, 20)
                    .map(function(g) {
                        var year = g.release_date ? new Date(g.release_date * 1000).getFullYear() : 0;
                        return { id: g.id, name: g.name, year: year || 0 };
                    }));
                results.currentIndex = at;
                artNote = list.length ? "Choose the game whose art to show" : "Nothing found, try another name";
            }, function(why) { if (mine === gameRequest) artNote = "SteamGridDB: " + why; });
        }
        function chooseGame(n) {
            var g = games[n];
            if (!g) return;
            var art = n === results.currentIndex && artList ? artList[artIndex] : null;
            root.setSource(title, g.id ? { id: g.id, name: g.name, year: g.year || 0, hero: art ? art.url : g.hero || "" } : null);
            close();
            root.poke(root.current);
        }
        function loadPreview() {
            var g = artGame;
            if (!open || mode !== "art" || !g || !g.id) return;
            if (previews[g.id] !== undefined) { firstArt(); return; }
            root.sgdb("heroes/game/" + g.id + "?nsfw=false&humor=false&epilepsy=false&types=static", function(list) {
                // starts with the one that is used when nothing is picked
                var best = root.bestHero(list);
                var sorted = best ? [best].concat(list.filter(function(e) { return e !== best; })) : [];
                previews = root.changed(previews, g.id, sorted.map(function(e) { return { url: e.url, thumb: e.thumb || e.url }; }));
                if (artGame && artGame.id === g.id) firstArt();
            }, function(why) { if (artGame && artGame.id === g.id) artNote = "SteamGridDB: " + why; });
        }
        function firstArt() {          // the picked picture, if there is one
            var at = 0, list = artList || [];
            for (var i = 0; i < list.length; i++) if (artGame.hero && list[i].url === artGame.hero) at = i;
            artIndex = at;
        }
        function turnArt(step) {
            var n = artList ? artList.length : 0;
            if (n < 2) return;
            artIndex = (artIndex + step + n) % n;
            if (root.moveVolume > 0) moveSound.play();
        }
        Timer { id: previewDelay; interval: 300; onTriggered: picker.loadPreview() }

        function act(key) {
            if (typing) {
                if (key === "A") keyboard.press();
                else if (key === "X") deleteText();
                else if (key === "Y") addText(" ");
                else if (key === "RT") submit();
                else if (key === "LB" && mode === "name") saveName("");
                else if (key === "B" && mode === "name") setMode("icon");
                else if (key === "B") { typing = false; results.forceActiveFocus(); }
            } else if (mode === "art") {
                if (key === "A") chooseGame(results.currentIndex);
                else if (key === "LB") turnArt(-1);
                else if (key === "RB") turnArt(1);
                else if (key === "X") type();
                else if (key === "B") setMode("icon");
            } else {
                if (key === "A") choose(choices.currentIndex);
                else if (key === "X") setMode("name");
                else if (key === "Y") setMode("art");
                else if (key === "LB") load(match - 1);
                else if (key === "RB") load(match + 1);
                else if (key === "B") close();
            }
        }
        property var items: []
        property var matches: []
        property int match: 0
        property var bad: ({})         // pictures that did not load
        property int request: 0        // answers to older questions are ignored
        visible: opacity > 0
        opacity: open ? 1 : 0
        Behavior on opacity { NumberAnimation { duration: 180 } }

        function show() {
            var g = root.gameAt(root.current);
            if (!g || root.launching || open) return;
            title = g.title; console.log("TT panel opened");
            stock = root.stockIcon(g);
            matches = [];
            open = true;
            forceActiveFocus();
            setMode("icon");
            clear();
            if (!Sgdb.key) { note = "Add your SteamGridDB key to sgdb-key.js to see more icons"; return; }
            search([title, title.replace(/\s*[:(\u2013\u2014|].*$|\s+-\s.*$/, "")]);
        }
        function close() {
            request++;
            gameRequest++;
            typing = false;
            open = false;
            focus = false;
            root.forceActiveFocus();
        }
        function clear() {
            request++;
            items = [{ kind: "own" }, { kind: "stock", url: stock }];
            choices.currentIndex = 0;
        }
        function search(names) {
            var mine = request, name = names[0];
            note = "Searching SteamGridDB\u2026";
            root.sgdb("search/autocomplete/" + encodeURIComponent(name), function(games) {
                if (mine !== request) return;
                if (!games.length && names.length > 1 && names[1] && names[1] !== name) { search([names[1]]); return; }
                if (!games.length && !source) { note = "SteamGridDB does not know this game"; return; }
                // same name first, then names that start the same, then the rest
                var want = root.plain(name);
                function rank(g) {
                    var p = root.plain(g.name);
                    return p === want ? 0 : want && p.indexOf(want) === 0 ? 1 : 2;
                }
                var sorted = [0, 1, 2].map(function(r) { return games.filter(function(g) { return rank(g) === r; }); });
                var all = sorted[0].concat(sorted[1], sorted[2]);
                if (source) all = [source].concat(all.filter(function(g) { return g.id !== source.id; }));
                matches = all.slice(0, 10);
                load(0);
            }, function(why) { if (mine === request) note = "SteamGridDB: " + why; });
        }
        function load(n) {
            if (n < 0 || n >= matches.length) return;
            match = n;
            clear();
            var mine = request, waiting = 2, problem = "";
            var name = matches[n].name + (matches.length > 1 ? "  (" + (n + 1) + " of " + matches.length + ")" : "");
            note = "Loading " + name + "\u2026";
            function add(list) {
                if (mine !== request) return;
                var more = list.map(function(e) {
                    var big = !e.width || Math.max(e.width, e.height) > 512;
                    return { kind: "web", url: big && e.thumb ? e.thumb : e.url, thumb: e.thumb || e.url };
                });
                var at = choices.currentIndex;
                items = items.concat(more);
                choices.currentIndex = at;
                done();
            }
            function failed(why) { if (mine === request) { problem = why; done(); } }
            function done() {
                if (--waiting > 0) return;
                note = items.length > 2 ? name : problem ? "SteamGridDB: " + problem : "No icons for " + name;
            }
            var query = "?nsfw=false&humor=false&epilepsy=false&types=static";
            var id = matches[n].id;
            root.sgdb("grids/game/" + id + query + "&dimensions=512x512,1024x1024", add, failed);
            root.sgdb("icons/game/" + id + query, add, failed);
        }
        function choose(n) {
            var item = items[n];
            if (!item || bad[item.url]) return;
            if (item.kind === "own") {
                if (!root.askPhone(title)) note = "This needs the newer Pegasus app";
                return;
            }
            root.setIcon(title, item.kind === "stock" ? "" : item.url);
            close();
            root.poke(root.current);
        }

        Keys.onPressed: {
            var k = api.keys;
            if (typing) {
                // a real keyboard works too
                if (event.key === Qt.Key_Backspace) { event.accepted = true; deleteText(); return; }
                if (event.text.length === 1 && event.text.charCodeAt(0) >= 32) { event.accepted = true; addText(event.text); return; }
                var step = event.key === Qt.Key_Left ? [-1, 0] : event.key === Qt.Key_Right ? [1, 0]
                    : event.key === Qt.Key_Up ? [0, -1] : event.key === Qt.Key_Down ? [0, 1] : null;
                if (step) { event.accepted = true; keyboard.move(step[0], step[1]); return; }
            }
            var key = k.isCancel(event) || event.key === Qt.Key_Back ? "B" : k.isAccept(event) ? "A"
                : k.isDetails(event) ? "X" : k.isFilters(event) ? "Y" : typing && k.isPageDown(event) && root.pull("RT") ? "RT"
                : k.isNextPage(event) ? "RB" : k.isPrevPage(event) ? "LB" : "";
            if (key) { event.accepted = true; if (!event.isAutoRepeat || typing && key === "X") act(key); }
            else if (mode === "art" && (event.key === Qt.Key_Left || event.key === Qt.Key_Right)) {
                event.accepted = true;
                turnArt(event.key === Qt.Key_Left ? -1 : 1);
            }
            else if (k.isPageUp(event) || k.isPageDown(event)
                     || event.key === Qt.Key_Up || event.key === Qt.Key_Down
                     || event.key === Qt.Key_Left || event.key === Qt.Key_Right) event.accepted = true;
        }

        Rectangle { anchors.fill: parent; color: root.dimColor }
        MouseArea { anchors.fill: parent; onClicked: picker.close() }

        Rectangle {
            id: panel
            anchors.centerIn: parent
            width: Math.min(parent.width - root.edge * 2, unit * 170)
            height: unit * 88
            radius: unit * 5
            color: root.panelColor
            scale: picker.open ? 1 : 0.9
            Behavior on scale { NumberAnimation { duration: 240; easing.type: Easing.OutBack } }
            MouseArea { anchors.fill: parent }   // keeps taps from closing the panel

            Text {
                id: pickerTitle
                anchors { left: parent.left; top: parent.top; margins: unit * 4 }
                width: parent.width - unit * 22
                text: picker.mode === "name" ? "Rename " + picker.title
                    : (picker.mode === "art" ? "Key art for " : "Icon for ") + (root.names[picker.title] || picker.title)
                elide: Text.ElideRight
                color: root.textColor
                font { family: root.fontName; pixelSize: unit * 5; bold: true }
            }
            Text {
                anchors { left: pickerTitle.left; top: pickerTitle.bottom; topMargin: unit * 0.5 }
                width: pickerTitle.width
                text: picker.mode === "icon" ? picker.note : picker.mode === "art" ? picker.artNote
                    : "The new name is only used here in Pegasus"
                elide: Text.ElideRight
                color: root.faintText
                font { family: root.fontName; pixelSize: unit * 3 }
            }
            Rectangle {
                anchors { right: parent.right; top: parent.top; margins: unit * 3 }
                width: unit * 9; height: width; radius: width / 2
                color: root.surface
                Text { anchors.centerIn: parent; text: "\u00d7"; color: root.accent; font { pixelSize: unit * 7; bold: true } }
                MouseArea { anchors.fill: parent; onClicked: picker.close() }
            }

            // Shared text field: the new name, or the game to search for
            Rectangle {
                id: fieldBox
                visible: picker.mode !== "icon"
                anchors { left: parent.left; right: parent.right; top: parent.top; leftMargin: unit * 4; rightMargin: unit * 4; topMargin: unit * 17 }
                height: unit * 10
                radius: height / 2
                color: picker.typing ? root.accent : root.lineColor
                Rectangle { anchors { fill: parent; margins: unit * 0.6 } radius: height / 2; color: root.surface }
                Item {
                    anchors { fill: parent; leftMargin: unit * 5; rightMargin: unit * 5 }
                    clip: true
                    Text {
                        id: fieldText
                        anchors.verticalCenter: parent.verticalCenter
                        x: Math.min(0, parent.width - width - unit)      // keeps the end in view
                        text: picker.typed
                        textFormat: Text.PlainText
                        color: root.textColor
                        font { family: root.fontName; pixelSize: unit * 4.4 }
                    }
                    Rectangle {
                        width: unit * 0.4; height: unit * 5.5
                        anchors.verticalCenter: parent.verticalCenter
                        x: fieldText.x + fieldText.width + unit * 0.2
                        color: root.accent
                        visible: picker.typing
                        SequentialAnimation on opacity {
                            running: picker.typing
                            loops: Animation.Infinite
                            PauseAnimation { duration: 450 }
                            PropertyAction { value: 0 }
                            PauseAnimation { duration: 450 }
                            PropertyAction { value: 1 }
                        }
                    }
                }
                MouseArea { anchors.fill: parent; enabled: !picker.typing; onClicked: picker.type() }
            }

            // On-screen keyboard, for the D-pad and for touch
            Item {
                id: keyboard
                visible: picker.typing
                anchors { left: fieldBox.left; right: fieldBox.right; top: fieldBox.bottom; bottom: hints.top; topMargin: unit * 1.5; bottomMargin: unit * 1.5 }
                property bool caps: false
                property int at: 0
                // [label or character, first column, columns wide]; ten columns per row
                readonly property var keys: {
                    var list = [];
                    ["1234567890", "qwertyuiop", "asdfghjkl'", "zxcvbnm-:&", ".,!?()+/#*"].forEach(function(row) {
                        for (var i = 0; i < 10; i++) list.push({ ch: row.charAt(i), row: list.length / 10 | 0, col: i, span: 1 });
                    });
                    list.push({ go: "shift", row: 5, col: 0, span: 2 }, { go: "space", row: 5, col: 2, span: 4 },
                              { go: "delete", row: 5, col: 6, span: 2 }, { go: "done", row: 5, col: 8, span: 2 });
                    return list;
                }
                function find(row, col) {
                    for (var i = 0; i < keys.length; i++)
                        if (keys[i].row === row && col >= keys[i].col && col < keys[i].col + keys[i].span) return i;
                    return at;
                }
                function start() { forceActiveFocus(); at = find(1, 0); autoCaps(); }
                function autoCaps() { caps = picker.typed === "" || picker.typed.slice(-1) === " "; }
                function move(dx, dy) {
                    var key = keys[at], next = at;
                    if (dx) next = find(key.row, (dx > 0 ? key.col + key.span : key.col + 9) % 10);
                    else if (key.row + dy >= 0 && key.row + dy <= 5) next = find(key.row + dy, key.col);
                    if (next === at) return;
                    at = next;
                    if (root.moveVolume > 0) moveSound.play();
                }
                function press() {
                    var key = keys[at];
                    if (key.ch) picker.addText(caps ? key.ch.toUpperCase() : key.ch);
                    else if (key.go === "shift") caps = !caps;
                    else if (key.go === "space") picker.addText(" ");
                    else if (key.go === "delete") picker.deleteText();
                    else picker.submit();
                }
                Repeater {
                    model: keyboard.keys
                    Rectangle {
                        property bool selected: index === keyboard.at
                        x: modelData.col * keyboard.width / 10 + unit * 0.4
                        y: modelData.row * keyboard.height / 6 + unit * 0.4
                        width: modelData.span * keyboard.width / 10 - unit * 0.8
                        height: keyboard.height / 6 - unit * 0.8
                        radius: unit * 2
                        color: selected ? root.accent : modelData.go === "shift" && keyboard.caps ? root.keyOnColor : root.surface
                        scale: keyTap.pressed ? 0.92 : 1
                        Text {
                            anchors.centerIn: parent
                            text: modelData.ch ? (keyboard.caps ? modelData.ch.toUpperCase() : modelData.ch)
                                : modelData.go === "shift" ? "Shift" : modelData.go === "space" ? "Space"
                                : modelData.go === "delete" ? "Delete" : picker.mode === "name" ? "Save" : "Search"
                            textFormat: Text.PlainText
                            color: parent.selected ? root.accentText : root.textColor
                            font { family: root.fontName; pixelSize: unit * (modelData.ch ? 4 : 3.2); bold: true }
                        }
                        MouseArea {
                            id: keyTap
                            anchors.fill: parent
                            onClicked: { keyboard.at = index; keyboard.press(); }
                        }
                    }
                }
            }

            // Games to take the key art from
            ListView {
                id: results
                visible: picker.mode === "art" && !picker.typing
                anchors { left: parent.left; top: fieldBox.bottom; bottom: hints.top; leftMargin: unit * 4; topMargin: unit * 2; bottomMargin: unit * 2 }
                width: parent.width * 0.5
                clip: true
                model: picker.games
                highlightMoveDuration: 120
                onCurrentIndexChanged: {
                    picker.artIndex = 0;
                    previewDelay.restart();
                    if (picker.open && activeFocus && root.moveVolume > 0) moveSound.play();
                }
                onModelChanged: previewDelay.restart()
                delegate: Item {
                    width: results.width
                    height: unit * 9
                    property bool used: picker.source ? modelData.id === picker.source.id : modelData.id === 0
                    Rectangle {
                        anchors { fill: parent; margins: unit * 0.5 }
                        radius: height / 2
                        color: parent.ListView.isCurrentItem ? root.accent : root.surface
                    }
                    Text {
                        anchors { left: parent.left; right: parent.right; verticalCenter: parent.verticalCenter; leftMargin: unit * 4; rightMargin: unit * 4 }
                        text: (parent.used ? "\u2713 " : "") + modelData.name + (modelData.year ? "  (" + modelData.year + ")" : "")
                            + (modelData.id ? "" : ": match by name")
                        elide: Text.ElideRight
                        color: parent.ListView.isCurrentItem ? root.accentText : root.textColor
                        font { family: root.fontName; pixelSize: unit * 3.4; bold: parent.used }
                    }
                    MouseArea {      // first tap previews, second tap chooses
                        anchors.fill: parent
                        onClicked: {
                            results.forceActiveFocus();
                            if (results.currentIndex === index) picker.chooseGame(index);
                            else results.currentIndex = index;
                        }
                    }
                }
            }
            Rectangle {
                id: previewBox
                visible: picker.mode === "art" && !picker.typing
                anchors { left: results.right; right: parent.right; top: results.top; leftMargin: unit * 3; rightMargin: unit * 4 }
                height: width * 0.45
                color: root.wellColor
                clip: true
                property var art: picker.artList ? picker.artList[picker.artIndex] || null : null
                Image {
                    id: heroPreview
                    anchors.fill: parent
                    source: previewBox.art ? previewBox.art.thumb : ""
                    fillMode: Image.PreserveAspectCrop
                    asynchronous: true
                }
                Image {      // loads the next one ahead of time
                    visible: false
                    asynchronous: true
                    source: picker.artList && picker.artList.length > 1
                        ? picker.artList[(picker.artIndex + 1) % picker.artList.length].thumb : ""
                }
                Text {
                    anchors { fill: parent; margins: unit * 2 }
                    visible: heroPreview.status !== Image.Ready
                    horizontalAlignment: Text.AlignHCenter
                    verticalAlignment: Text.AlignVCenter
                    wrapMode: Text.Wrap
                    text: !picker.artGame || !picker.artGame.id ? "Uses the game with the same name"
                        : picker.artList && !picker.artList.length ? "This game has no key art"
                        : heroPreview.status === Image.Error ? "This picture did not load" : "Loading\u2026"
                    color: root.faintText
                    font { family: root.fontName; pixelSize: unit * 3 }
                }
                MouseArea { anchors.fill: parent; onClicked: picker.turnArt(1) }
            }
            Text {
                visible: previewBox.visible && picker.artList !== null && picker.artList.length > 1
                anchors { horizontalCenter: previewBox.horizontalCenter; top: previewBox.bottom; topMargin: unit * 1.2 }
                text: picker.artList ? "\u2039  " + (picker.artIndex + 1) + " of " + picker.artList.length + "  \u203a" : ""
                color: root.textColor
                font { family: root.fontName; pixelSize: unit * 3.2; bold: true }
            }

            GridView {
                id: choices
                visible: picker.mode === "icon"
                anchors {
                    left: parent.left; right: parent.right; top: parent.top; bottom: hints.top
                    leftMargin: unit * 4; rightMargin: unit * 2; topMargin: unit * 17; bottomMargin: unit * 2
                }
                clip: true
                focus: true
                property int across: Math.max(3, Math.floor(width / (unit * 21)))
                cellWidth: Math.floor(width / across)
                cellHeight: cellWidth
                cacheBuffer: cellHeight
                model: picker.items
                onCurrentIndexChanged: if (picker.open && activeFocus && root.moveVolume > 0) moveSound.play()
                delegate: Item {
                    id: choice
                    width: choices.cellWidth
                    height: choices.cellHeight
                    property bool selected: GridView.isCurrentItem
                    Rectangle {      // highlight ring
                        anchors { fill: parent; margins: unit * 0.3 }
                        radius: width * 0.18
                        color: root.accent
                        visible: choice.selected
                    }
                    Rectangle {
                        anchors { fill: parent; margins: unit * 1.2 }
                        radius: width * 0.16
                        color: root.surface
                        Image {
                            id: preview
                            anchors { fill: parent; margins: parent.width * 0.1; bottomMargin: parent.width * (caption.text ? 0.26 : 0.1) }
                            source: modelData.thumb || modelData.url || ""
                            sourceSize { width: 256; height: 256 }
                            onStatusChanged: if (status === Image.Error && modelData.kind === "web") picker.bad[modelData.url] = true
                            fillMode: Image.PreserveAspectFit
                            asynchronous: true
                        }
                        Text {
                            anchors.centerIn: preview
                            visible: preview.status !== Image.Ready
                            text: modelData.kind === "own" ? "+" : preview.status === Image.Error ? "?" : "\u2026"
                            color: root.accent
                            font { family: root.fontName; pixelSize: unit * 9; bold: true }
                        }
                        Text {
                            id: caption
                            anchors { horizontalCenter: parent.horizontalCenter; bottom: parent.bottom; bottomMargin: parent.width * 0.07 }
                            text: modelData.kind === "own" ? "From phone" : modelData.kind === "stock" ? "Original" : ""
                            color: root.textColor
                            font { family: root.fontName; pixelSize: unit * 2.5; bold: true }
                        }
                    }
                    MouseArea {
                        anchors.fill: parent
                        onClicked: { choices.currentIndex = index; picker.choose(index); }
                    }
                }
            }

            Row {
                id: hints
                anchors { horizontalCenter: parent.horizontalCenter; bottom: parent.bottom; bottomMargin: unit * 2.5 }
                height: unit * 6
                spacing: unit * 4
                Repeater {
                    model: picker.hintList
                    Row {
                        spacing: unit
                        anchors.verticalCenter: parent.verticalCenter
                        Rectangle {
                            width: unit * (modelData.key.length > 1 ? 7 : 4.6); height: unit * 4.6; radius: height / 2
                            color: modelData.tint
                            Text { anchors.centerIn: parent; text: modelData.key; color: "white"; font { family: root.fontName; pixelSize: unit * 3; bold: true } }
                        }
                        Text {
                            anchors.verticalCenter: parent.verticalCenter
                            text: modelData.label
                            color: root.textColor
                            font { family: root.fontName; pixelSize: unit * 2.8 }
                        }
                        TapHandler { margin: unit; onTapped: picker.act(modelData.key) }
                    }
                }
            }
        }
    }
}
