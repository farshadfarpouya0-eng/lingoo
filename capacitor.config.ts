import type { CapacitorConfig } from "@capacitor/cli";

// The app starts from its own bundled interface. Learning and account actions
// open the existing Lingorain deployment without changing the website or DB.
const config: CapacitorConfig = {
  appId: "com.lingorain.app",
  appName: "Lingorain",
  webDir: "www",
  android: {
    allowMixedContent: false,
    captureInput: true,
    webContentsDebuggingEnabled: false,
  },
  plugins: {
    SplashScreen: {
      launchShowDuration: 1800,
      launchAutoHide: true,
      backgroundColor: "#143e37",
      showSpinner: false,
    },
    StatusBar: {
      style: "DARK",
      backgroundColor: "#143e37",
    },
  },
};

export default config;
