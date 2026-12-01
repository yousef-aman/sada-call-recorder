# Security Policy

## Reporting a vulnerability

Please do not open a public issue for security problems.

Report them privately with GitHub's private vulnerability reporting: go to the [Security tab](https://github.com/yousef-aman/sada-call-recorder/security) of this repository and choose **Report a vulnerability**.

Include what you found, the steps to reproduce it, the Android version and device, and the impact you expect. You will get an acknowledgement as soon as the author can, and the report will be handled privately until a fix is released.

## Scope

Sada runs a recording engine as the `shell` identity and talks to it over Binder. Issues that let another app command the engine, read recordings, or bypass the fingerprint lock are in scope.

## Supported versions

Only the latest release receives fixes.
