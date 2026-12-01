# Ehssan's Stunden

Personal work-hours tracker for Android.

- Daily entry: arrival, departure, break minutes, a comment, with the worked duration computed
  automatically (handles an overnight shift).
- Weekly table view with week navigation, and a Reports screen with Week / Month / Year totals.
- **Live two-device pairing**: one phone is the "recorder" and types in the hours; a second phone
  can join as a read-only "viewer" using a short pairing code and sees every new entry appear
  immediately, without being able to edit anything. Powered by Firebase Firestore (free Spark
  plan — no Storage, no billing account).
- Automatic local backup: a daily background job writes a dated JSON snapshot of all entries to
  the app's own storage (kept: last 10), independent of the Firestore sync. A manual "back up now"
  / "share latest backup" pair is also available in Settings.

`app/google-services.json` in this repo is a placeholder until a real Firebase project's config
is dropped in — see git history for other apps in this account for the exact replacement step.
