# Zless

**Zless** is an Android browser by Ziquetic for users under 18. Black, grey and white.

## Features (0.3.0)

- Email and password login. One account, stored only on the phone (salted PBKDF2 hash).
- Home screen with search and quick links, address bar, up to 8 tabs
- Browsing and search history saved only on the phone; clearing it needs the password
- 18+ protection (see below)
- Downloads, camera, microphone, location and links into other apps are turned off

## How blocking works

1. Local rules: adult/gambling domain endings and words, some platforms that carry 18+ content
   (Reddit, X, Tumblr), web proxies, IP addresses and look-alike address tricks.
2. Every other domain is checked with Cloudflare 1.1.1.1 for Families (adult content and malware)
   over DNS over HTTPS. If the check cannot run, the page does **not** open.
3. Search always uses `safe.duckduckgo.com` (strict). Google searches are moved there, and other
   search engines are blocked. YouTube Restricted Mode is switched on through a cookie.

Domain names are sent to Cloudflare for the check and searches go to DuckDuckGo.

To edit the local lists, see `app/src/main/java/com/ziquetic/zless/filter/UrlPolicy.kt`.

## Limits

No filter is perfect. See [SECURITY.md](SECURITY.md).

## Build

GitHub Actions runs the unit tests and builds a debug APK (artifact `zless-debug-apk`).
Each CI debug APK may be signed with a different key, so uninstall the old app before installing.

AGP 8.7.3, Kotlin 2.0.21, Java 17, compile SDK 35, minimum Android 8.0.

## Package

`com.ziquetic.zless`
