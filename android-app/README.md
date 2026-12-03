# Lingorain Android app

This branch restores the original Capacitor-based Android app rather than the
temporary minimal WebView shell.

- Application ID remains `com.lingorain.app`.
- The original branded launch screen is kept and hands off to
  `https://lingorain.vercel.app/`.
- Launcher icons are generated from the official `public/lingorain-logo.png`.
- Adaptive icon resources explicitly use `@mipmap/ic_launcher_foreground`,
  avoiding the default Android robot foreground.
- Android SDK 24+ is supported.

The app build is isolated on this branch. It does not change the production
Vercel settings or the `main` branch.

Build dependency: Capacitor Android Core 7.4.3 (`com.capacitorjs:core`).
