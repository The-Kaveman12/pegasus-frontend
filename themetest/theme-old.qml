import QtQuick 2.8
import QtGraphicalEffects 1.0
import "sgdb-key.js" as Sgdb

FocusScope {
    id: root

    // ---- Customize here ----------------------------------
    property int columns: 6
    property int rows: 3
    property color accent: "#22b5e8"
    property color bgTop: "#ffffff"
    property color bgBottom: "#dce6ee"
    property color textColor: "#4a525c"
    property real circleZoom: 1.29  // how far round icons are enlarged to fill a tile
    // ------------------------------------------------------

    // Put a rounded font named font.ttf next to this file to use it
    FontLoader { id: customFont; source: "font.ttf" }
    property string fontName: customFont.status === FontLoader.Ready ? customFont.name : "sans-serif"
    property bool launching: false
    property bool showArt: false

    // ---- SteamGridDB art -----------------------------------
    property string heroUrl: ""
    property string logoUrl: ""
    property string artState: "starting"
    property bool artReady: false
    function plain(t) { return t.toLowerCase().replace(/[^a-z0-9]/g, ""); }
    function sgdb(path, done) {
        var xhr = new XMLHttpRequest();
        xhr.onreadystatechange = function() {
            if (xhr.readyState !== XMLHttpRequest.DONE) return;
            if (xhr.status !== 200) {
                root.artState = xhr.status === 0 ? "cannot connect"
                    : xhr.status === 401 ? "API key rejected (401)" : "server error " + xhr.status;
                return;
            }
            var reply = JSON.parse(xhr.responseText);
            if (reply.success && reply.data) done(reply.data);
        };
        xhr.open("GET", "https://www.steamgriddb.com/api/v2/" + path);
        xhr.setRequestHeader("Authorization", "Bearer " + Sgdb.key);
        xhr.send();
    }
    function findHero() {
        var g = gameAt(current);
        if (!g) return;
        var title = g.title;
        var saved = api.memory.get("art2:" + title);
        if (saved) {
            logoUrl = saved.logo; heroUrl = saved.hero;
            artState = "saved art for " + title;
            return;
        }
        if (!Sgdb.key) { artState = "no API key in sgdb-key.js"; return; }
        artState = "searching " + title;
        sgdb("search/autocomplete/" + encodeURIComponent(title), function(games) {
            var want = plain(title), match = null;
            // exact name first, then a longer edition name; never a random result
            for (var i = 0; i < games.length && !match; i++)
                if (plain(games[i].name) === want) match = games[i];
            for (var j = 0; j < games.length && !match; j++)
                if (want.length > 3 && plain(games[j].name).indexOf(want) === 0) match = games[j];
            if (!match) { artState = "no match for " + title; return; }
            var query = "?nsfw=false&humor=false&epilepsy=false&types=static";
            function show(hero, logo) {
                var now = gameAt(current);
                if (now && now.title === title) { logoUrl = logo; heroUrl = hero; }
            }
            function withLogo(hero) {
                sgdb("logos/game/" + match.id + query, function(logos) {
                    var logo = logos.length ? logos[0].url : "";
                    api.memory.set("art2:" + title, { hero: hero, logo: logo });
                    artState = (logo ? "hero and logo for " : "hero, no logo, for ") + title;
                    show(hero, logo);
                });
            }
            // the 1920 wide size downloads much faster; fall back to any size
            sgdb("heroes/game/" + match.id + query + "&dimensions=1920x620", function(small) {
                if (small.length) { withLogo(small[0].url); return; }
                sgdb("heroes/game/" + match.id + query, function(any) {
                    if (any.length) withLogo(any[0].url);
                    else root.artState = "no hero for " + title;
                });
            });
        });
    }
    Timer { id: heroDelay; interval: 400; onTriggered: root.findHero() }
    onCurrentChanged: { heroUrl = ""; logoUrl = ""; heroDelay.restart(); }
    onShownChanged: heroDelay.restart()
    property real selectedZoom: 1.0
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
        shown = list;
        current = Math.max(0, Math.min(current, list.length - 1));
    }
    function move(step) {
        var next = current + step;
        if (next >= 0 && next < shown.length) current = next;
    }
    function turnPage(dir) {
        var p = page + dir;
        if (p >= 0 && p < pages)
            current = Math.min(current + dir * perPage, shown.length - 1);
    }
    function start() {
        if (launching || !gameAt(current)) return;
        api.memory.set("current", current);
        launching = true;
        heroDelay.stop();
        if (!heroUrl) findHero();
        artDelay.start();
        giveUp.start();
    }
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
        interval: 1200
        onTriggered: { root.launching = false; root.showArt = false; }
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

    onLaunchingChanged: console.log("TT launching", launching)
    onShowArtChanged: console.log("TT showArt", showArt)
    onArtStateChanged: console.log("TT art", artState)
    Component.onDestruction: console.log("TT theme destroyed")
    Component.onCompleted: {
        console.log("TT theme ready, apps", api.allGames.count);
        hidden = api.memory.get("hidden") || [];
        current = api.memory.get("current") || 0;
        rebuild();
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
    // Fine horizontal stripes, drawn once
    Canvas {
        anchors.fill: parent
        onPaint: {
            var ctx = getContext("2d");
            ctx.clearRect(0, 0, width, height);
            ctx.fillStyle = "rgba(90,120,150,0.045)";
            var step = Math.max(4, Math.round(height / 140));
            for (var y = 0; y < height; y += step) ctx.fillRect(0, y, width, step / 2);
        }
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
            color: index % 2 ? "#1422b5e8" : "#55ffffff"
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
            color: "white"
            anchors { horizontalCenter: parent.horizontalCenter; verticalCenter: parent.bottom }
        }
        Rectangle {
            anchors.fill: parent
            radius: height / 2
            color: "white"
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
                return g ? g.title : (root.showHidden ? "No hidden apps" : "No apps found");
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
                                property string art: game ? String(game.assets.tile || game.assets.boxFront
                                    || game.assets.poster || game.assets.logo || game.assets.steam
                                    || game.assets.banner || "") : ""
                                property real zoom: 1.0
                                property real entrance: 0

                                z: selected ? 1 : 0
                                Binding {
                                    target: root; property: "selectedZoom"
                                    value: slot.zoom; when: slot.selected
                                }
                                // Gentle bob while selected
                                property real bob: 0
                                transform: Translate { y: slot.selected ? slot.bob : 0 }
                                SequentialAnimation on bob {
                                    running: slot.selected
                                    loops: Animation.Infinite
                                    NumberAnimation { to: -root.unit * 0.7; duration: 750; easing.type: Easing.InOutSine }
                                    NumberAnimation { to: 0; duration: 750; easing.type: Easing.InOutSine }
                                }
                                // Blue glow when launching
                                RectangularGlow {
                                    id: halo
                                    anchors.fill: parent
                                    visible: slot.selected && root.launching
                                    color: root.accent
                                    cornerRadius: parent.width * 0.18 + glowRadius
                                    glowRadius: root.unit
                                    spread: 0.25
                                    SequentialAnimation on glowRadius {
                                        running: halo.visible
                                        loops: Animation.Infinite
                                        NumberAnimation { from: root.unit; to: root.unit * 4.5; duration: 350; easing.type: Easing.OutQuad }
                                        NumberAnimation { to: root.unit * 2; duration: 350; easing.type: Easing.InOutQuad }
                                    }
                                }
                                // Soft drop shadow
                                Rectangle {
                                    visible: slot.game !== null
                                    width: parent.width; height: parent.height
                                    y: root.unit * (slot.selected ? 1.8 : 0.8)
                                    radius: width * 0.18
                                    color: "#1c23405a"
                                }
                                opacity: entrance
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
                                Rectangle {
                                    anchors.fill: parent
                                    radius: width * 0.18
                                    color: slot.game ? "white" : "#14000000"
                                    border.width: 1
                                    border.color: "#22000000"
                                }

                                // Artwork, clipped to a rounded square
                                Item {
                                    id: artBox
                                    anchors.fill: parent
                                    anchors.margins: parent.width * 0.045
                                    visible: slot.game !== null
                                    layer.enabled: true
                                    layer.smooth: true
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
                                        fillMode: Image.PreserveAspectCrop
                                        asynchronous: true
                                        smooth: true
                                        mipmap: true
                                    }
                                }

                                Rectangle {
                                    visible: slot.game !== null
                                    anchors { fill: artBox; bottomMargin: artBox.height * 0.55 }
                                    radius: artBox.width * 0.16
                                    gradient: Gradient {
                                        GradientStop { position: 0; color: "#55ffffff" }
                                        GradientStop { position: 1; color: "#08ffffff" }
                                    }
                                }

                                // Checks one corner pixel: transparent means a round icon
                                Canvas {
                                    width: 40
                                    height: 40
                                    opacity: 0
                                    property string url: slot.art
                                    function check() {
                                        if (!url) return;
                                        if (isImageLoaded(url)) requestPaint();
                                        else loadImage(url);
                                    }
                                    onUrlChanged: check()
                                    onAvailableChanged: if (available) check()
                                    onImageLoaded: requestPaint()
                                    onPaint: {
                                        if (!url || !isImageLoaded(url)) return;
                                        var ctx = getContext("2d");
                                        ctx.clearRect(0, 0, 40, 40);
                                        ctx.drawImage(url, 0, 0, 40, 40);
                                        var alpha = ctx.getImageData(4, 4, 1, 1).data[3];
                                        slot.zoom = alpha < 40 ? root.circleZoom : 1.0;
                                    }
                                }

                                Text {
                                    anchors.centerIn: parent
                                    visible: slot.game !== null && picture.status !== Image.Ready
                                    text: slot.game ? slot.game.title.charAt(0).toUpperCase() : ""
                                    color: root.accent
                                    font { family: root.fontName; pixelSize: parent.height * 0.45; bold: true }
                                }
                                MouseArea {
                                    id: tap
                                    anchors.fill: parent
                                    enabled: slot.game !== null
                                    onClicked: {
                                        if (slot.selected) root.start();
                                        else root.current = slot.pos;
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
            color: "white"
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
                color: index === root.page ? root.accent : "#33000000"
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
        color: "white"
        Row {
            id: legend
            anchors.centerIn: parent
            spacing: unit * 2.5
            Repeater {
                model: [
                    { key: "A", tint: "#3ba935", label: "Start" },
                    { key: "B", tint: "#e0433c", label: "Menu" },
                    { key: "X", tint: "#1f87d8", label: root.showHidden ? "Unhide" : "Hide" },
                    { key: "Y", tint: "#e5a50a", label: root.showHidden ? "Back" : "Hidden" }
                ]
                Row {
                    spacing: unit
                    Rectangle {
                        width: unit * 4.6; height: width; radius: width / 2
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

    Rectangle {
        anchors { right: parent.right; rightMargin: root.edge; bottom: parent.bottom; bottomMargin: unit * 3 }
        width: clock.width + unit * 5
        height: unit * 7
        radius: height / 2
        color: "white"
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

    // Temporary status line for troubleshooting
    Text {
        anchors { right: parent.right; rightMargin: root.edge; top: parent.top; topMargin: unit * 2 }
        width: parent.width * 0.18
        horizontalAlignment: Text.AlignRight
        wrapMode: Text.Wrap
        color: root.textColor
        font.pixelSize: unit * 2.2
        text: "v1.7 art: " + root.artState + (root.artReady ? " (ready)" : "")
    }

    // Blocks touches while a game is starting
    MouseArea { anchors.fill: parent; enabled: root.launching; z: 9 }

    // Full screen art. Order: your own file in art/, then Play Store images
    Rectangle {
        id: splash
        anchors.fill: parent
        color: "white"
        z: 10
        opacity: root.showArt ? 1 : 0
        visible: opacity > 0
        Behavior on opacity { NumberAnimation { duration: 350 } }

        property var game: root.gameAt(root.current)
        property string icon: game ? String(game.assets.tile || game.assets.boxFront
            || game.assets.poster || game.assets.logo || "") : ""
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
            onTriggered: splash.pick()
        }

        function listArt(g) {
            if (!g) return [];
            var name = g.title.toLowerCase().replace(/[^a-z0-9]/g, "");
            var list = [String(Qt.resolvedUrl("art/" + name + ".jpg")),
                        String(Qt.resolvedUrl("art/" + name + ".png"))];
            if (root.heroUrl) list.push(root.heroUrl);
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
                text: splash.game ? splash.game.title : ""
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
                layer.enabled: true
                layer.effect: DropShadow {
                    radius: 16; samples: 25; color: "#cc000000"; verticalOffset: 4
                }
            }
            Text {
                anchors { horizontalCenter: parent.horizontalCenter; bottom: parent.bottom; bottomMargin: unit * 10 }
                visible: logoArt.status !== Image.Ready
                text: splash.game ? splash.game.title : ""
                color: "white"
                style: Text.Outline
                styleColor: "#80000000"
                font { family: root.fontName; pixelSize: unit * 10; bold: true }
            }
        }
    }
}
