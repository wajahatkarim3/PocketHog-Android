<div align="center"><img src=".github/readme/hero.webp" alt="PocketHog on three phones: a dashboard, a session replay and the home screen in dark mode" width="100%"/></div>
<h1 align="center">🦔 PocketHog</h1>
<h4 align="center">Your PostHog project, in your pocket.<br/>A read-only Android app for dashboards, session replays, errors and events. Free and open source.</h4>
<p align="center"><a href="https://shipkaro.dev/pockethog"><b>🌐 shipkaro.dev/pockethog</b></a> &nbsp;·&nbsp; <a href="#-installation"><b>📦 Install</b></a> &nbsp;·&nbsp; <a href="#-connect-your-project"><b>🔌 Connect</b></a> &nbsp;·&nbsp; <a href="PRIVACY.md"><b>🔒 Privacy</b></a> &nbsp;·&nbsp; <a href="https://github.com/sponsors/wajahatkarim3"><b>💖 Sponsor</b></a></p>
<div align="center"><a href="https://twitter.com/intent/tweet?url=https%3A%2F%2Fgithub.com%2Fwajahatkarim3%2FPocketHog-Android&text=PocketHog%3A%20dashboards%2C%20session%20replays%20and%20errors%20from%20PostHog%20on%20your%20Android%20phone.%20Read-only%2C%20free%20and%20open%20source&hashtags=android%2Cposthog%2Copensource">
        <img src="https://img.shields.io/twitter/url/http/shields.io.svg?style=social"/>
    </a> <a href="https://twitter.com/WajahatKarim">
        <img src="https://img.shields.io/twitter/follow/WajahatKarim?style=social"/>
    </a>
</div>
<br/>

<div align="center">
    <a href="https://github.com/wajahatkarim3/PocketHog-Android/actions/workflows/build.yml">
        <img src="https://github.com/wajahatkarim3/PocketHog-Android/actions/workflows/build.yml/badge.svg" alt="Build status"/>
    </a>
    <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="MIT license"/>
    <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg?logo=android&logoColor=white" alt="Android 8.0 or newer"/>
    <img src="https://img.shields.io/badge/Kotlin-2.2-7F52FF.svg?logo=kotlin&logoColor=white" alt="Kotlin 2.2"/>
    <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4.svg?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose with Material 3"/>
    <a href="#-how-to-contribute">
        <img src="https://img.shields.io/badge/PRs-welcome-brightgreen.svg" alt="PRs welcome"/>
    </a>
    <a href="https://github.com/sponsors/wajahatkarim3">
        <img src="https://img.shields.io/badge/Sponsor-%E2%9D%A4-EA4AAA.svg?logo=githubsponsors&logoColor=white" alt="Sponsor"/>
    </a>
</div>

<div align="center">
  <sub>Built with ❤︎ by
  <a href="https://twitter.com/WajahatKarim">Wajahat Karim</a> and
  <a href="https://github.com/wajahatkarim3/PocketHog-Android/graphs/contributors">
    contributors
  </a>
</div>
<br/>
<br/>

Check how your product is doing without opening a laptop. Sign in with PostHog, pick a project, and your
dashboards, replays and errors are on your phone.

- **Read-only.** PocketHog can't change anything in your PostHog project.
- **No server, no tracking.** Your phone talks straight to PostHog, and nothing is sent to me.
- **Nothing to copy or paste.** Sign in through your browser. API keys work too.
- **Free.** No account of its own, no ads, no paid tier.
- **Try it first.** The demo runs on made-up data, with no PostHog account.

<br/>

## ✨ Features

### Watch what people did

<div align="center"><img src=".github/readme/replay.gif" alt="A web session replay playing in PocketHog, with the event timeline following along" width="300"/></div>

- **Web and mobile app recordings**, played by PostHog's own replay player.
- **An event timeline** that follows the video. Tap an event to jump to it.
- **Up to 8x speed**, idle skipping and full screen.
- **Find the interesting ones:** newest, most active, longest or most errors.

### Your dashboards, redrawn for a phone

<img src=".github/readme/dashboards.webp" alt="The home overview, a dashboard with retention and countries, and a dashboard with lifecycle and a funnel" width="100%"/>

- **Trends, funnels, retention, stickiness, lifecycle, paths and SQL** insights.
- **Drag across a chart** to read any day, or scroll down for the table behind it.
- **Change the period** to 7, 30 or 90 days without touching the saved insight.

### From an error to the replay

<img src=".github/readme/errors.webp" alt="The error list, an error's stack trace and latest occurrences, and feature flags" width="100%"/>

- **Error tracking** with stack traces that show your own code first.
- **One tap to the replay** of the session where it happened.
- **Feature flags** with their rollout, conditions and variants.

### Events, people and web analytics

<img src=".github/readme/activity.webp" alt="Web analytics, the event list and the sign-in screen" width="100%"/>

- **Every event** with all its properties, and what each person did.
- **Visitors, sessions and bounce rate**, plus top pages, referrers, countries, devices and browsers.
- **Light and dark theme**, large text and landscape replays.

<br/>

## 📦 Installation

There is no release to download yet. Until then, build it yourself. You need JDK 17 and the Android SDK (API 36).

```bash
git clone https://github.com/wajahatkarim3/PocketHog-Android.git
cd PocketHog-Android
./gradlew installDebug
```

PocketHog runs on Android 8.0 and newer. The [changelog](CHANGELOG.md) lists what is new.

<br/>

## 🔌 Connect Your Project

1. Open PocketHog and tap **Connect PostHog**.
2. Pick **US Cloud**, **EU Cloud** or **Self-hosted**.
3. Tap **Sign in with PostHog**, approve read-only access in your browser, and pick a project.

PostHog may call PocketHog an unverified app on its approval page. That means PostHog hasn't reviewed who makes it.

<details>
<summary><b>Use an API key instead</b></summary>
<br/>

This helps when a self-hosted server doesn't offer sign-in. In PostHog, open **Settings → Personal API keys** and make a key with only these scopes:

`user:read` `organization:read` `project:read` `query:read` `insight:read` `dashboard:read` `session_recording:read` `error_tracking:read` `person:read` `feature_flag:read`

</details>

<details>
<summary><b>Why don't the numbers match PostHog exactly?</b></summary>
<br/>

- **Home compares the last 7 or 30 days, counted back from this moment.** PostHog's web analytics starts at midnight, so a busy day can fall inside one window and outside the other.
- **Lifecycle insights skip anonymous visitors.** PostHog does this on the web too.
- **Answers are saved on your phone** for up to an hour, depending on the data. Pull down to refresh.

</details>

<br/>

## 🔒 Privacy and Security

- **Read-only twice over.** The sign-in only asks for read access, and [`ReadOnlyPolicy`](app/src/main/java/com/wajahatkarim/pockethog/net/ApiRequest.kt) refuses any request that could change your project before it leaves the phone.
- **Encrypted.** Your sign-in or key is encrypted with the Android Keystore and left out of backups.
- **Signing out really signs out.** It deletes the saved data and ends PocketHog's access in PostHog.

Read the [privacy policy](PRIVACY.md) and the [security policy](SECURITY.md).

<br/>

## 🏗️ How It Works

Kotlin, Jetpack Compose, OkHttp and kotlinx.serialization, in one Gradle module.

| Folder | What is in it |
|---|---|
| [`net`](app/src/main/java/com/wajahatkarim/pockethog/net) | API requests, the read-only rule, sign-in calls and saved responses |
| [`data`](app/src/main/java/com/wajahatkarim/pockethog/data) | Every PostHog query, and the code that turns its answers into models |
| [`demo`](app/src/main/java/com/wajahatkarim/pockethog/demo) | Made-up data in PostHog's JSON format, so the demo runs the real code |
| [`ui`](app/src/main/java/com/wajahatkarim/pockethog/ui) | Screens, charts, theme and the replay player's Android side |
| [`replay-player`](replay-player) | PostHog's replay player and the script that bundles it |

<details>
<summary><b>Sign-in without a server</b></summary>
<br/>

PocketHog uses OAuth with PKCE and has no client secret. For each sign-in it registers itself with your PostHog instance through [dynamic client registration](https://www.rfc-editor.org/rfc/rfc7591), limited to the read-only scopes above.

If you fork the app, change `applicationId`, the scheme in `AndroidManifest.xml` and `OAuthClient.REDIRECT_URI`. There is nothing else to set up.

</details>

<details>
<summary><b>API use</b></summary>
<br/>

Home makes five requests when nothing is saved yet. At most three run at once, dashboards ask for PostHog's cached results first, and nothing runs in the background.

</details>

<details>
<summary><b>Rebuild the replay player</b></summary>
<br/>

You only need this to update it. The result is `app/src/main/assets/replay/player.html`, and [`UPSTREAM_COMMIT`](replay-player/vendor/UPSTREAM_COMMIT) says which PostHog version it comes from.

```bash
cd replay-player
npm ci
npm run build
```

</details>

<br/>

## 💖 Support & Sponsorship

PocketHog is an independent, 100% free open-source project. If it saves you a trip to your laptop, here is how you can help:

- **[Star the repo](https://github.com/wajahatkarim3/PocketHog-Android)**: it really helps more people find it.
- **[Share it on X](https://twitter.com/intent/tweet?url=https%3A%2F%2Fgithub.com%2Fwajahatkarim3%2FPocketHog-Android&text=PocketHog%3A%20dashboards%2C%20session%20replays%20and%20errors%20from%20PostHog%20on%20your%20Android%20phone.%20Read-only%2C%20free%20and%20open%20source)** with your team or your followers.
- **[Sponsor me on GitHub](https://github.com/sponsors/wajahatkarim3)**: monthly or one time.
- **[Ask me on X](https://twitter.com/WajahatKarim)** if you have a question about sponsoring.

### 🌟 Official Sponsors

<p align="center">
  <a href="https://kit.shipkaro.dev"><img src=".github/readme/sponsor-nowkit.png" alt="NowKit" width="64" height="64"/></a>
  &nbsp;&nbsp;
  <a href="https://heysole.app"><img src=".github/readme/sponsor-sole.png" alt="sole" width="64" height="64"/></a>
  &nbsp;&nbsp;
  <a href="https://github.com/sponsors/wajahatkarim3"><img src=".github/readme/sponsor-add.png" alt="Become a sponsor" title="Become a sponsor" width="64" height="64"/></a>
</p>

- **[NowKit](https://kit.shipkaro.dev)**: Mobile app starter kits.
- **[sole](https://heysole.app)**: A to-do app that lives in your MacBook's notch.

<br/>

## 👨 Developed By

<a href="https://twitter.com/WajahatKarim" target="_blank">
  <img src="https://avatars.githubusercontent.com/u/8867121?v=4" width="70" align="left">
</a>

**Wajahat Karim**, Google Developer Expert for Android

[![Twitter](https://img.shields.io/badge/-twitter-grey?logo=twitter)](https://twitter.com/WajahatKarim)
[![Web](https://img.shields.io/badge/-web-grey?logo=appveyor)](https://wajahatkarim.com/)
[![Medium](https://img.shields.io/badge/-medium-grey?logo=medium)](https://wajahatkarim.medium.com/)
[![Linkedin](https://img.shields.io/badge/-linkedin-grey?logo=linkedin)](https://www.linkedin.com/in/wajahatkarim/)

<br/>

## 👍 How to Contribute

Bug reports, ideas and PRs are all welcome. [CONTRIBUTING.md](CONTRIBUTING.md) explains the setup, the read-only rule and how to test without a PostHog account.

1. Fork it
2. Create your feature branch (git checkout -b my-new-feature)
3. Run `./gradlew testDebugUnitTest lintDebug`
4. Commit your changes (git commit -am 'Add some feature')
5. Push to the branch (git push origin my-new-feature)
6. Create new Pull Request

Found a bug or missing something? [Open an issue](https://github.com/wajahatkarim3/PocketHog-Android/issues/new/choose).

<br/>

## 🙏 Credits

- [HogLite](https://github.com/JS00001/hog-lite), the PostHog client that inspired this one.
- [PostHog](https://github.com/PostHog/posthog), for the MIT-licensed replay player and an API that makes this possible.

PocketHog is an independent project. It is not made, endorsed or supported by PostHog, and PostHog is a trademark of its owner.

<br/>

## 📃 License

    Copyright 2026 Wajahat Karim

    Licensed under the MIT License. See the LICENSE file for details.

The code in [`replay-player/vendor`](replay-player/vendor) belongs to PostHog, under the [MIT license](replay-player/vendor/LICENSE)
in that folder. The NowKit and sole logos in `.github/readme` are not covered by the MIT license: all rights reserved.
