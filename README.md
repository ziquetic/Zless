# Zless

**Zless** is an Android browser prototype by Ziquetic, being developed with an under-18 safer-browsing goal.

## Current version: 0.2 development prototype

- Native Android Kotlin application
- WebView-based browsing
- Browser intent registration for HTTP and HTTPS links
- Google SafeSearch parameter appended to searches made through the address bar
- Android WebView Safe Browsing enabled
- JavaScript and DOM storage disabled by default
- File and content access disabled
- Back, forward, reload and home controls
- Dark Zless home screen

## Protection status — important

Zless is **not yet a strict adult-content filtering browser** and must not be relied on as the only safety measure for a child. The current domain blocklist is empty. WebView Safe Browsing is intended to help detect certain dangerous sites; it does not classify or block all adult content. The Google SafeSearch URL parameter is not a guarantee that every search provider or direct URL is filtered.

Before any child-facing release, Zless needs a reputable and regularly updated age-category filtering provider, enforcement across top-level navigation and redirects, handling for embedded/subresource content, independent security testing, and clear parent/guardian controls. We must test false positives and missed sites. Do not display a “strict protection active” claim until this is implemented and verified.

## Build

Open this repository in Android Studio on a supported desktop computer and sync Gradle. Project configuration:
- Android Gradle Plugin 8.7.3
- Kotlin 2.0.21
- Java 17
- compile SDK 35
- minimum SDK 26 (Android 8.0)

## Package

`com.ziquetic.zless`

## Brand

Zless — by Ziquetic
