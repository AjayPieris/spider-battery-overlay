# spider-battery-overlay

Native Kotlin Android app (`com.devbyajay.spiderbattery`) that renders an animated chibi Spider-Man battery overlay near the top-right status bar area.

## Features
- Touch-passthrough system overlay (`TYPE_APPLICATION_OVERLAY`, `FLAG_NOT_FOCUSABLE`, `FLAG_NOT_TOUCHABLE`, `FLAG_LAYOUT_IN_SCREEN`)
- Android 13+ notification permission & Android 14/15 `specialUse` foreground service support
- Live battery & charging telemetry with screen-off drawing pause (`0%` animation CPU when screen is off)
- 4 Canvas-drawn Spider-Man states:
  - **High / Full (`80%–100%`)**: Short taut web perch with idle breathing bounce
  - **Medium (`21%–79%`)**: Proportional web length with upside-down pendulum swing
  - **Low (`<= 20%`)**: Tension shiver, web snap, tumble fall & fade, and calm 6s rest loop
  - **Charging**: Hand-over-hand web climb with glowing energy sparks
- Live calibration controls (`X/Y` offsets, `0.60x–1.50x` scale, `40%–100%` opacity, auto-hide in landscape) and **Preview & Test Mode**

## CI Build
Built automatically via [build-apk.yml](.github/workflows/build-apk.yml) (`gradle assembleDebug`), producing the `spider-battery-debug-apk` artifact.
