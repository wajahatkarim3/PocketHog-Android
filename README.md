# PocketHog

A read-only PostHog client for Android. Check dashboards, watch session replays and follow errors from your phone.

![Home, a dashboard, a session replay and an error in PocketHog](docs/screenshots.png)

## What it shows

- **Home:** users, sessions and events next to the period before, top events, errors and the latest replays
- **Dashboards and insights:** trends, funnels, retention, stickiness, lifecycle, paths and SQL, each with its data table
- **Session replay:** web and mobile recordings, with an event timeline, speed control and idle skipping
- **Activity and people:** events with all their properties, and what each person did
- **Error tracking:** issues, stack traces and a link to the replay
- **Web analytics and feature flags**

Tap **Try the demo** to look around with made-up data and no account.

## Connect your project

Pick US Cloud, EU Cloud or your own server, then tap **Sign in with PostHog**. Your browser opens PostHog, you approve read-only access, and you land back in the app. Nothing to copy or paste.

You can also use a personal API key, for example when a self-hosted server doesn't offer sign-in. Make one in PostHog under **Settings → Personal API keys** with these scopes: `user:read`, `organization:read`, `project:read`, `query:read`, `insight:read`, `dashboard:read`, `session_recording:read`, `error_tracking:read`, `person:read`, `feature_flag:read`.

### How sign-in works

PocketHog uses OAuth with PKCE and has no client secret. For each sign-in it registers itself with your PostHog instance through [dynamic client registration](https://www.rfc-editor.org/rfc/rfc7591), limited to the read-only scopes above. That is why forks work without any setup: change `applicationId`, the scheme in `AndroidManifest.xml` and `OAuthClient.REDIRECT_URI`. PostHog labels apps registered this way as unverified on its approval page.

## Privacy

- PocketHog has no server and no tracking. Your phone talks only to your PostHog host. Recorded web pages can load their own images, styles and fonts from the sites they came from.
- Tokens and keys are encrypted with the Android Keystore and left out of backups. Signing out also ends the access in PostHog.
- PostHog runs its queries over POST. [`ReadOnlyPolicy`](app/src/main/java/com/wajahatkarim/pockethog/net/ApiRequest.kt) lists the few POST endpoints that only read, and refuses every other project request before it leaves the phone. Signing in and out are the only other calls.

## API use

Answers are saved on the phone for 1 to 60 minutes, depending on the data, and at most three requests run at once. Dashboards ask for PostHog's cached results first. A cold start of Home makes five requests. Nothing runs in the background.

## Build

You need JDK 17 and the Android SDK (API 36).

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest lintDebug
```

The replay player is PostHog's own, bundled into `app/src/main/assets/replay/player.html`. To rebuild it, run `npm ci && npm run build` in `replay-player`.

## Credits

Inspired by [HogLite](https://github.com/JS00001/hog-lite). Replays use [PostHog's](https://github.com/PostHog/posthog) MIT-licensed player.

PocketHog is an independent project, not made or endorsed by PostHog. [MIT license](LICENSE).
