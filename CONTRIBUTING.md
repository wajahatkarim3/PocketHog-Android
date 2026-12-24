# Contributing to PocketHog

Thank you for wanting to help. For anything bigger than a small fix, open an issue first, so we can agree on it before you spend your time.

## How Do I Set Up the Repo?

You need JDK 17 and the Android SDK (API 36). Open the folder in Android Studio, or run:

```bash
./gradlew installDebug
./gradlew testDebugUnitTest lintDebug
```

You don't need a PostHog account. Tap **Try the demo** in the app: it runs the same code on made-up data.

## The Read-Only Rule

PocketHog never changes anything in PostHog, so please don't add features that write. PostHog runs its queries over POST, and `ReadOnlyPolicy` lists the few POST endpoints the app may call. If you need another one, say in your PR why it only reads, and add it to `ReadOnlyPolicyTest`.

## Adding Data From PostHog

1. Add the request to `PostHogRepository`, with how long its answer may be reused.
2. Turn the JSON into a model in `Models.kt`. PostHog's answers change, so a missing field must not crash the app.
3. Add made-up data in the same format to `DemoTransport`, and cover it in `RepositoryTest`.
4. Put anything the user typed in the query's `values`, never in the SQL text.

Keep requests few and small: they count against the user's PostHog limits.

## Please Leave Out

- Real API keys, tokens, and screenshots with data about real people. Use the demo for screenshots.
- Analytics, ads and crash reporting.
- Code from HogLite. It is GPL-3.0, and PocketHog is MIT.
- Changes to `replay-player/vendor`. That is PostHog's code, copied as it is.
