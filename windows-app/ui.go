package main

import _ "embed"

// App icon shown in the header, About card and channel promo dialog.
//
//go:embed icon.png
var iconPNG []byte

// Full UI (home / servers / settings, particle ring, FA/EN/RU, light/dark)
// matching the Android app; served locally into the native WebView2 window.
//
//go:embed ui.html
var indexHTML string
