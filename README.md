# Car Home

A landscape home screen for a phone that is mirrored to a car head unit (800x420 picture area).
Big tiles, plain Android views, no tracking, no ads.

- **Dashboard:** GPS speedometer, top speed, average, trip distance and moving time, plus RPM and coolant when OBD2 is connected.
- **Car data (OBD2):** live values and fault codes from an ELM327 Bluetooth adapter (classic Bluetooth serial).
- **Music:** play, pause, next, previous, volume, song title (after switching on notification access once).
- **Phone:** keypad, contacts, recent calls.
- **Weather:** current and 3-day forecast from Open-Meteo, saved for offline.
- **Apps:** every app on the phone; hold an app to pin it to the home screen (Headunit Reloaded, Waze and Google Maps are pinned by default if installed).
- **Themes:** auto day/night, always day, always night, or black.

## Install

Every push builds the app on GitHub. Open the **Releases** page of this repository on the phone and download
`CarHome.apk` from "Car Home (latest build)". Because every build uses the same signing key, a new APK installs over the old one.

The signing key is committed on purpose (this is a personal app). Do not treat it as secret.
