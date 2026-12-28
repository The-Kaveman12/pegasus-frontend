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


// Colors shared by the menus and the loading screen. They follow the light or
// dark choice of the current theme, which is saved in its memory as "dark"
QtObject {
    property bool dark: true

    readonly property color accent: dark ? "#3cc3f2" : "#22b5e8"
    readonly property color accentText: dark ? "#0b1420" : "#ffffff"
    readonly property color bgTop: dark ? "#17263a" : "#ffffff"
    readonly property color bgBottom: dark ? "#0b1420" : "#dce6ee"
    readonly property color menuTop: dark ? "#17263a" : "#e9eff4"
    readonly property color menuBottom: dark ? "#0b1420" : "#d3dee7"
    readonly property color text: dark ? "#dbe7f2" : "#4a525c"
    readonly property color faintText: dark ? "#9fb0c2" : "#66707b"
    readonly property color surface: dark ? "#22364c" : "#ffffff"
    readonly property color panel: dark ? "#142133" : "#f4f8fb"
    readonly property color well: dark ? "#0d1826" : "#e3eaf0"
    readonly property color line: dark ? "#30ffffff" : "#22000000"
    readonly property color stripe: dark ? "#0996bee6" : "#0b5a7896"
    readonly property color bubbleA: dark ? "#09ffffff" : "#55ffffff"
    readonly property color bubbleB: dark ? "#1222b5e8" : "#1422b5e8"
    readonly property color add: dark ? "#4cb846" : "#3ba935"
    readonly property color remove: dark ? "#ec5a53" : "#e0433c"

    readonly property color shade: dark ? "#050a12" : "#304050"
    readonly property real shadeOpacity: dark ? 0.7 : 0.55
}
