# Lingorain Android app

This is a standalone Android wrapper project. It is intentionally isolated under `android-app/` on branch `android-app-shell`; it does not change the production branch, Vercel settings, deployment configuration, domain, or environment variables.

## Build
Open this directory in Android Studio (JDK 17; Android Gradle Plugin 8.6.1) and build the `:app` debug or release variant.

The launcher artwork is pending the final user-provided logo. Do not ship the temporary launcher asset as the final app icon.
