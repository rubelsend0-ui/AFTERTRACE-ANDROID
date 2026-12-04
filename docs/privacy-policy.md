# AFTERTRACE Privacy Policy

_Last updated: 4 December 2026_

## The short version

AFTERTRACE stores what you choose to save. It does not have an advertising SDK, does not build a profile of you, and does not sell or share your data. You can export everything and delete everything, at any time, from inside the app.

## What we collect

**On your device only (default):**

* The content you capture — links, text, images, PDFs, notes
* Metadata extracted from links — title, description, preview image, domain
* Tags, categories, summaries and collections you create or the AI generates
* Your app settings

**On our server (only if you create an account):**

* Your email address and a bcrypt hash of your password — never the password itself
* Your saved memories, so they can sync across your devices
* Session records (device label, creation time, expiry) so you can revoke devices
* Your settings, so they follow you between devices

**We never collect:** your contacts, location, phone number, advertising identifiers, installed-app list, clipboard contents, or the contents of any app other than AFTERTRACE.

## How content is processed

* **On-device AI (default):** summaries, categories, tags and similarity are computed on the phone. Nothing leaves the device.
* **Bring-your-own provider (optional):** if you add an API key, the text of the memory you ask about is sent to the provider you configured (for example OpenAI) under your own account and their terms. Your key is stored encrypted on the device and on our server only in encrypted form; it is never logged.
* **Link previews:** when you save a link without a title, AFTERTRACE requests the page once, like a browser would, with no cookies and no login. Pages that require authentication simply return nothing.
* **Private memories:** content is encrypted with a key held in your device's Android Keystore. We cannot decrypt it, and it is excluded from search results until you unlock the vault.

## Retention

* Local data stays until you delete it, or uninstall the app.
* Server data stays until you delete the memory, or delete your account.
* Deleting your account removes your user row and cascades to every memory, tag, collection, session and setting. There is no soft-delete grace period on the server.
* Access tokens expire in 30 minutes; refresh tokens in 30 days, and are revoked on logout or password change.

## Your rights

From Settings you can:

* **Export** everything as JSON (`Export JSON`)
* **Delete your account** and all server data (`Delete account`)
* **Sign out** of one or all devices
* **Turn off sync** entirely and use the app as a local-only notebook

If you are in the EU/UK (GDPR), India (DPDP Act) or California (CCPA), the export and delete functions satisfy the access, portability and erasure rights without needing to email anyone.

## Security

Transport is HTTPS-only. Passwords are hashed with bcrypt. Tokens live in encrypted storage. Private memories are encrypted with AES-256-GCM. Details and known limitations are in [`SECURITY.md`](../SECURITY.md).

## Children

AFTERTRACE is not directed at children under 13 (or the minimum age in your jurisdiction). We do not knowingly collect data from them.

## Analytics

No analytics SDK is bundled. If an opt-in flag is enabled in a future build, it will be off by default and limited to crash counts and feature usage counts — never content.

## Changes

Material changes will be announced in the app's Settings → About before they take effect.

## Contact

`privacy@aftertrace.app`
