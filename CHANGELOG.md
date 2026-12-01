# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.0.0-beta.1] - 2026-12-01

First public beta.

### Added

- Automatic recording of both sides of incoming and outgoing phone calls on Android 13+, with no root, no Shizuku and no computer after setup
- One-time pairing with Wireless debugging by typing a 6-digit code into Sada's notification
- Persistent recording engine started as `shell`, restarted automatically after a reboot or when Wi-Fi connects
- Per-channel voice balancing so both voices have a similar loudness
- Stereo AAC `.m4a` files with your voice on the left and theirs on the right
- Recordings list grouped by day, with contact names from the call log and Arabic-aware search
- Player with 1x, 1.5x and 2x speeds
- Who-spoke-when timeline and listening to one side only; "Both" plays each side through both speakers, so neither voice is stuck in the quiet earpiece
- Who-talked-more percentage
- Sada Monthly: a shareable card with your month in numbers (hours, calls, longest and average call, chattiest day), with no names or phone numbers
- Import of earlier recordings from `Recordings/Sada`, for example after reinstalling the app
- Free space shown as the hours of calls it can still hold
- Marathon badge on calls of an hour or more
- Milestones at 10, 50, 100, 250, 500 and 1,000 recordings
- Animated splash screen
- Optional fingerprint lock with `FLAG_SECURE`
- Quick Settings tile to toggle auto-recording
- Material You themed icon
- English and Arabic UI, with a language picker in Settings
- Fully offline operation: no analytics, no accounts, files stay in `Recordings/Sada`. The `INTERNET` permission is used only to talk to the phone's own `adbd`

[Unreleased]: https://github.com/yousef-aman/sada-call-recorder/compare/v1.0.0-beta.1...HEAD
[1.0.0-beta.1]: https://github.com/yousef-aman/sada-call-recorder/releases/tag/v1.0.0-beta.1
