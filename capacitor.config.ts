import type { CapacitorConfig } from "@capacitor/cli";

// The APK workflow injects the approved production URL at build time.
// This is an app-only setting; it does not modify the website or its database.
const appUrl = process.env.LINGORAIN_APP_URL?.trim();

const config: CapacitorConfig = {
  appId: "com.lingorain.app",
  appName: "Lingorain",
  webDir: "www",
  server: appUrl ? { url: appUrl, cleartext: false, androidScheme: "https" } : undefined,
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
      backgroundColor: "#f1f7ed",
    },
  },
};

export default config;
