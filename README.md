# Zless

**Zless** is an Android browser prototype by Ziquetic, designed around safer browsing for under-18 users.

## Current prototype
- Native Android Kotlin application
- WebView-based browsing
- HTTP/HTTPS browser intent registration
- Google SafeSearch parameter on search queries
- Android WebView Safe Browsing enabled
- Basic host-blocking hook
- JavaScript disabled by default
- Back, forward and home controls

## Important safety status
This repository is an early development prototype, **not yet suitable to be presented as a fully protective child-safety browser**.

The starter host list is intentionally not represented as a complete adult-content blocklist. A production strict mode needs a reputable, regularly updated domain/category classification source, redirect and subresource policy, search-provider testing, network protections where appropriate, and independent security testing. SafeSearch and WebView Safe Browsing do not block all adult content.

The app cannot force every third-party app to use it internally. Android users can select Zless as their default browser for supported web links in system settings.

## Build
Open this repository in Android Studio on a supported desktop computer and sync Gradle. The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Java 17, compile SDK 35 and minimum SDK 26.

## Package
com.ziquetic.zless
