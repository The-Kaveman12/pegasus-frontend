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


// Background of a row in a list, with a ring around the selected one
Rectangle {
    property bool highlighted: false

    anchors.fill: parent
    anchors.topMargin: vpx(5)
    anchors.bottomMargin: vpx(5)
    radius: Math.min(height / 2, vpx(28))
    color: global.look.surface
    border.width: highlighted ? vpx(4) : 0
    border.color: global.look.accent
}
