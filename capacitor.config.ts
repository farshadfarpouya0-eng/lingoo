import type { CapacitorConfig } from "@capacitor/cli";

const config: CapacitorConfig = {
  appId: "com.lingorain.app",
  appName: "Lingorain",
  webDir: "www",
  server: {
    // Load the real English Lingorain website directly inside the native app.
    url: "https://lingorain.vercel.app",
    cleartext: false,
    allowNavigation: ["lingorain.vercel.app"],
  },
  android: {
    allowMixedContent: false,
    captureInput: true,
    webContentsDebuggingEnabled: false,
  },
  plugins: {
    SplashScreen: {
      launchShowDuration: 2200,
      launchAutoHide: true,
      backgroundColor: "#e8e3d2",
      showSpinner: false,
    },
    StatusBar: {
      style: "DARK",
      backgroundColor: "#e8e3d2",
    },
  },
};

export default config;
