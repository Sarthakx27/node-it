# Node it

An Android app for couples. Draw a note, send it, and it appears on your partner's home screen.

Two people are two nodes, and every note is part of the thread between them.

## What it does

- **Draw** with a pencil and eraser of any size, opacity, any colour and S Pen pressure. Change the page colour or put a photo behind the drawing at any time without losing it. Unfinished drawings are saved by themselves.
- **Send** to your partner. Notes made offline wait and go out later. You see when a note is sent, on their widget, and opened.
- **Home screen widget** with your partner's newest note.
- **Feed** of every note, with favourites and a calendar.
- **Draw back** on top of a note you received.
- **Updates** inside the app, from this repository's releases.

## How it is built

Kotlin and Jetpack Compose, with a custom `View` for low-latency drawing. The phone keeps every note in SQLite and files; `NoteSync` exchanges them with the server and can stop and repeat at any point.

| Part | Uses |
| --- | --- |
| Sign-in | Google, through Credential Manager |
| Notes and pairing | Supabase Postgres and Storage. Row-level security limits each couple to its own notes |
| Instant delivery | A Supabase Edge Function wakes the partner's phone through Firebase Cloud Messaging |
| Tests | JUnit, Robolectric and Compose UI tests |

## Building it

1. Create a Supabase project, run the SQL in `supabase/migrations`, and turn on Google sign-in.
2. Create a Firebase project with an Android app, and put its `google-services.json` in `app/`.
3. Put your own project's address, key and Google client ID at the top of `SupabaseCoupleService.kt`.
4. Store the Firebase service account as the secret `FIREBASE_SERVICE_ACCOUNT` and deploy `supabase/functions/notify-partner`.
5. Run `./gradlew assembleDebug`.

The Baloo 2 font is used under the SIL Open Font License, see `licenses/`.
