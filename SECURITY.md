# Zless security and child-safety status

## Safeguards
- Page, frame, image, script and service-worker requests pass the local rules and the family DNS check
- Fails closed: no safety check means no page
- Strict safe search; other search engines blocked
- HTTPS only; no file or content access; no downloads, camera, microphone or location
- Passwords are stored only as salted PBKDF2 hashes; app data is excluded from backup

## Known limits
- Filtering is mostly by domain. Adult material on an otherwise allowed site can get through.
- Cloudflare's categories can miss sites or block good ones.
- WebSockets, and redirects of images and scripts, are not checked.
- YouTube Restricted Mode via cookie is best effort and not officially supported for apps.
- A child can use another browser, clear the app's data or uninstall it. Use device-level parental
  controls (for example Google Family Link) to prevent that.
- There is no separate parent account or parent PIN yet, and no password recovery.

## Before a public release
- Test on real devices, including bypass attempts and false blocks
- Check the terms of the services used (Cloudflare, DuckDuckGo) for app use
- Publish a privacy policy and follow Play Store rules and Indian law on children's data
- Sign with your own release key

Do not advertise Zless as 100% safe.
