# Diver Push for Android

Register your app's push tokens and report notification opens with
[Diver Push](https://push.usediver.com), so the campaigns you send from the
console reach your users and you can see who opened them.

The library does not touch Firebase. Your app keeps its own
`FirebaseMessagingService` — permission, the token, delivery — and this is
the few calls that tell Diver about it. Kotlin, coroutines,
`HttpURLConnection`, nothing else; it is a plain JVM jar, so it needs no
Android SDK to build and brings no Android dependency.

## Setup

1. In the push console, open your app's **Device tokens** card and **Create
   app key**. It starts with `pk_` and is safe to ship inside your build:
   it can register tokens and report opens for this one app, and nothing
   else. (Never ship a `dk_` CI key; the constructor refuses one.)
2. Add the dependency and construct a client once, with the organization
   and app ids from the console's URL:

```kotlin
// build.gradle.kts
implementation("com.usediver:push:0.1.0")
```

```kotlin
import com.usediver.push.DiverPush

val diverPush = DiverPush(
    appKey = "pk_…",
    orgId = "<organization id>",
    appId = "<app id>",
    // baseUrl = "https://api-dev.usediver.com", // staging
)
```

Every call is a `suspend` function that does its I/O on `Dispatchers.IO`,
so it is safe to call from the main thread inside a coroutine.

## Register the token

Once you have an FCM token, register it under your own id for the user or
install — the `externalId` — and the tags campaigns target. Register again
whenever FCM refreshes the token; the same `externalId` replaces its entry.

```kotlin
class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val userId = Session.current?.userId ?: return
        scope.launch { diverPush.register(externalId = userId, token = token, tags = listOf("pro")) }
    }
}

// And once at sign-in, with the token you already hold:
val token = FirebaseMessaging.getInstance().token.await()
diverPush.register(externalId = userId, token = token, tags = listOf("pro"))
```

On sign-out, forget it, so the next campaign does not land on a device
nobody is signed in on:

```kotlin
diverPush.unregister(userId)
```

## Report the tap

A tapped notification reaches your app two ways, and `handleTap` takes
both: `RemoteMessage.data` in `onMessageReceived` when the app was in the
foreground and you posted the notification yourself, and the launching
activity's `intent.extras` when the system tray showed it — FCM copies the
data keys into the intent. It answers `null` for anything that is not a
Diver campaign, so your other notifications fall through untouched;
otherwise it reports the open and answers the link the campaign carried,
for you to open.

```kotlin
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch { openCampaignLink(intent) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        lifecycleScope.launch { openCampaignLink(intent) }
    }

    private suspend fun openCampaignLink(intent: Intent) {
        val data = intent.extras?.let { extras -> extras.keySet().associateWith { extras.getString(it) } }
        val uri = diverPush.handleTap(data, externalId = currentUserId) ?: return
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
    }
}
```

Reporting is best effort: the user is waiting on the link, so a report that
fails (offline, mostly) is handed to `onError` and the link is still
answered. One open is counted per recipient per campaign, so a second tap
or a retry changes nothing.

## What is sent

Three routes on the Diver API, each with `Authorization: Bearer pk_…`:

| Call | Route |
| --- | --- |
| `register` | `POST /organizations/{org}/apps/{app}/push/tokens` with one `{externalId, token, platform, tags}` entry |
| `unregister` | `DELETE …/push/tokens/{externalId}` |
| `reportOpen` / `handleTap` | `POST …/push/campaigns/{campaignId}/opens` with `{externalId}` |

`platform` is `android` unless you pass another. A refusal throws
`DiverPushException` carrying the server's own sentence.
