# Security Policy

## Reporting a Problem

Please don't open a public issue for a security problem. [Report it privately on GitHub](https://github.com/wajahatkarim3/PocketHog-Android/security/advisories/new) instead, with the steps to reproduce it. Leave out real keys, tokens and data about your users.

Fixes go into the latest version only.

## How PocketHog Protects Your Data

- **Read-only access.** Sign-in asks for `:read` scopes only, and `ReadOnlyPolicy` refuses any project request that could write.
- **Encrypted sign-in.** Tokens and API keys are encrypted with AES-GCM and an Android Keystore key, and left out of backups.
- **HTTPS only.** Unencrypted connections are turned off.
- **OAuth with PKCE.** Redirects that don't match the sign-in you started are ignored.
- **Contained replays.** Recorded pages can't run scripts, and the player page never sees your token.

Saved PostHog answers are in the app's private storage and are not encrypted by the app. Android's own storage encryption protects them.

## If You Lose Your Phone

Remove PocketHog's access in your PostHog account, or delete the API key you gave it.
