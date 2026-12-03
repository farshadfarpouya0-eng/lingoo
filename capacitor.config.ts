import type { CapacitorConfig } from "@capacitor/cli";

const config: CapacitorConfig = {
  appId: "com.lingorain.app",
  appName: "Lingorain",
  webDir: "www",
  // Keep the live Lingorain website inside the app WebView instead of launching a browser.
  server: {
    allowNavigation: ["lingorain.vercel.app"],
  },
  // Start on the bundled branded loading screen, then open the live site in the same WebView.
  android: {
    allowMixedContent: false,
    captureInput: true,
    webContentsDebuggingEnabled: false,
  },
  plugins: {
    SplashScreen: {
      launchShowDuration: 1200,
      launchAutoHide: true,
      backgroundColor: "#fffdf7",
      showSpinner: false,
    },
    StatusBar: {
      style: "DARK",
      backgroundColor: "#fffdf7",
    },
  },
};

export default config;
