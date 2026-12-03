import type { CapacitorConfig } from "@capacitor/cli";

const config: CapacitorConfig = {
  appId: "com.lingorain.app",
  appName: "Lingorain",
  webDir: "www",
  // Start on the bundled branded loading screen, then reveal the live site automatically.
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
