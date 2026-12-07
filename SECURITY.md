# Zless security and child-safety status

## Current safeguards
- Only HTTP and HTTPS URLs are accepted by the address-bar navigation path.
- WebView file access and content access are disabled.
- JavaScript and DOM storage are disabled by default.
- Android WebView Safe Browsing is enabled.
- Search text submitted through the address bar uses Google's `safe=active` query parameter.

## Important limitations
These safeguards do not constitute comprehensive adult-content filtering. Safe Browsing is not an adult-content category filter. Search query parameters cannot enforce filtering on direct URLs or every search provider. The current in-app blocked-host set is empty, so it does not block adult domains.

## Requirements before a child-facing release
1. Integrate a reputable, regularly updated domain/category classification provider.
2. Enforce decisions on main-frame navigations, redirects, and relevant embedded content.
3. Prevent untrusted pages from opening external intents or bypassing the browser policy.
4. Add parent/guardian-protected settings and prevent children from disabling protection.
5. Define safe handling for downloads, pop-ups, external apps, and unsupported URL schemes.
6. Test false positives, bypass attempts, performance, privacy, and data retention.
7. Clearly communicate limitations and obtain appropriate guardian consent where required.

Never market the prototype as fully protective until these requirements are implemented and independently tested.
