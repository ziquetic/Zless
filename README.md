# Zless

**Zless** is an Android browser by Ziquetic for users under 18. Black, grey and white.

## Features (0.4.0)

- Email and password login. One account, stored only on the phone (salted PBKDF2 hash).
- Home screen with centred search and quick links, profile, address bar
- Tab switcher with previews and tab search, up to 8 tabs
- History, Downloads and Settings screens
- Downloads limited to PDF, pictures, documents, audio and video; apps (APK) are refused
- Browsing and search history saved only on the phone; clearing it needs the password
- 18+ protection (see below)
- Camera, microphone, location, AI chat and links into other apps are turned off

## How blocking works

1. Local rules: adult/gambling domain endings and words, some platforms that carry 18+ content
   (Reddit, X, Tumblr), web proxies, IP addresses and look-alike address tricks.
2. Every other domain is checked with Cloudflare 1.1.1.1 for Families (adult content and malware)
   over DNS over HTTPS. If the check cannot run, the page does **not** open.
3. Search always uses `safe.duckduckgo.com` (strict). Google searches are moved there, and other
   search engines are blocked. YouTube Restricted Mode is switched on through a cookie.

Domain names are sent to Cloudflare for the check and searches go to DuckDuckGo.

DuckDuckGo asks apps not to remove its header or ads from result pages, so Zless adds its own
name above the page and leaves DuckDuckGo's page as it is.

To edit the local lists, see `app/src/main/java/com/ziquetic/zless/filter/UrlPolicy.kt`.

## Limits

No filter is perfect. See [SECURITY.md](SECURITY.md).

## Build

GitHub Actions runs the unit tests and builds a debug APK (artifact `zless-debug-apk`).
Each CI debug APK may be signed with a different key, so uninstall the old app before installing.

AGP 8.7.3, Kotlin 2.0.21, Java 17, compile SDK 35, minimum Android 8.0.

## Package

`com.ziquetic.zless`
