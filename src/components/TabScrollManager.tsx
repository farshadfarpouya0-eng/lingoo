"use client";

import { useLayoutEffect, useRef } from "react";
import { usePathname, useSearchParams } from "next/navigation";

/**
 * Next.js preserves scroll for same-path navigations. Dashboard tabs are
 * query-string navigations, so swapping a long tab for a short one can clamp
 * the old scroll position to the new document bottom before the new content
 * settles. Reset only when the active tab changes; leave filters, hashes and
 * normal browser history behavior alone.
 */
export default function TabScrollManager() {
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const query = searchParams.toString();
  const previous = useRef({ pathname, tab: searchParams.get("tab") });

  useLayoutEffect(() => {
    const nextTab = new URLSearchParams(query).get("tab");
    const old = previous.current;

    const routeChanged = old.pathname !== pathname;
    const dashboardTabChanged =
      old.pathname === pathname &&
      old.tab !== nextTab &&
      (old.tab !== null || nextTab !== null);

    // Reset after every in-app route change and same-route dashboard tab
    // change. Doing it in a layout effect prevents the old scroll offset from
    // being painted against the destination page's shorter loading state.
    if (routeChanged || dashboardTabChanged) {
      window.scrollTo({ top: 0, left: 0, behavior: "instant" });
      document.documentElement.scrollTop = 0;
      document.body.scrollTop = 0;
    }

    previous.current = { pathname, tab: nextTab };
  }, [pathname, query]);

  return null;
}
