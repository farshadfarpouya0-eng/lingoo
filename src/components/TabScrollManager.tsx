"use client";

import { useEffect, useLayoutEffect, useRef } from "react";
import { usePathname, useSearchParams } from "next/navigation";

/**
 * Keep route changes at the top before Next.js swaps the page tree.
 *
 * Next's default Link scrolling can preserve the old position when it decides
 * that a shared layout element is still visible. On a long page this can make
 * the shorter destination briefly appear at its old (often bottom) offset.
 * The capture listener moves the viewport before the App Router starts that
 * transition; the layout effect is the fallback for programmatic navigation.
 */
export default function TabScrollManager() {
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const query = searchParams.toString();
  const previous = useRef({ pathname, query });

  useLayoutEffect(() => {
    // Let the App Router and this manager own route scrolling. Native browser
    // history restoration can otherwise briefly re-apply the previous page's
    // deep scroll offset while the destination is rendering.
    const previousRestoration = window.history.scrollRestoration;
    window.history.scrollRestoration = "manual";
    return () => {
      window.history.scrollRestoration = previousRestoration;
    };
  }, []);

  useEffect(() => {
    const onDocumentClick = (event: MouseEvent) => {
      if (
        event.defaultPrevented ||
        event.button !== 0 ||
        event.metaKey ||
        event.ctrlKey ||
        event.shiftKey ||
        event.altKey
      ) return;

      const target = event.target;
      if (!(target instanceof Element)) return;
      const anchor = target.closest<HTMLAnchorElement>("a[href]");
      if (!anchor || anchor.hasAttribute("download") || anchor.target === "_blank") return;

      let destination: URL;
      try {
        destination = new URL(anchor.href, window.location.href);
      } catch {
        return;
      }

      if (destination.origin !== window.location.origin) return;

      const current = new URL(window.location.href);
      const routeChanges =
        destination.pathname !== current.pathname ||
        destination.search !== current.search;

      // Leave pure in-page anchors alone; they should scroll to their target.
      if (!routeChanges) return;

      // Do this in capture phase, before Next's Link handler begins navigation.
      window.scrollTo({ top: 0, left: 0, behavior: "instant" });
    };

    document.addEventListener("click", onDocumentClick, true);
    return () => document.removeEventListener("click", onDocumentClick, true);
  }, []);

  useLayoutEffect(() => {
    const old = previous.current;
    const routeChanged = old.pathname !== pathname || old.query !== query;

    if (routeChanged) {
      window.scrollTo({ top: 0, left: 0, behavior: "instant" });
      document.documentElement.scrollTop = 0;
      document.body.scrollTop = 0;
    }

    previous.current = { pathname, query };
  }, [pathname, query]);

  return null;
}
