import type { MetadataRoute } from "next";

export default function manifest(): MetadataRoute.Manifest {
  return {
    id: "/",
    name: "Lingorain — English Learning",
    short_name: "Lingorain",
    description: "Your personal English learning space.",
    start_url: "/",
    scope: "/",
    display: "standalone",
    display_override: ["standalone", "minimal-ui"],
    background_color: "#ffffff",
    theme_color: "#143e37",
    orientation: "portrait-primary",
    lang: "en",
    categories: ["education", "learning"],
    icons: [
      {
        src: "/lingorain-logo.png",
        sizes: "any",
        type: "image/png",
        purpose: "any",
      },
    ],
  };
}
