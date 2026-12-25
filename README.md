# No Battery Effects (ColorOS 17)
[LSPosed module](https://github.com/Xposed-Modules-Repo/eu.pbg4444.nobatteryeffects)

An Xposed module that turns off ColorOS's battery nagging:

- **No low battery popup**: neither the dialog, nor its notification in fullscreen apps, nor the Fluid Cloud card.
- **No yellow or red battery**: the status bar battery keeps its normal color in Power saving mode and at 20% or less. Charging colors stay.
- **No battery sounds**: silent when a charger is connected and when the battery is low or critically low. The charging vibration stays.

You get no warning at all before the battery runs out, so keep an eye on the percentage.

libxposed API 102 - Android SDK 37

Written against ColorOS 17.0.1.202 EU (System UI 17.99.02, Battery 1.3.7)

## Setup

Enable the module in an API 102 framework such as Vector with the scope it asks for (System UI and Battery), then reboot.

Each feature logs `hooked` or `not hooked` under the `NoBatteryEffects` tag.

## Not covered

- The battery of old third-party themes (Android 14 era), which is drawn by separate code.
- The cover screen dialog of foldables.

## Build

`gradle assembleRelease` with JDK 17 or 21 and Android SDK 37, or the GitHub Actions workflow.
