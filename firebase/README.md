# Sync server

What the app needs on Firebase to keep camps the same on several devices. Syncing is not released: `RELEASED_PROJECT` in
`sync/firebase/FirebaseProject.kt` is null, so the app shows none of it and connects to nothing.

- `firestore.rules`: the documents, and who may read and write them.
- `firebase.json`: the local emulator. It needs Java and [firebase-tools](https://firebase.google.com/docs/cli) 14 or later.

Only the package `sync.firebase` knows about Firebase; everything else uses `CampCloud`. Another server needs another
implementation of that interface. The names of the people at a camp are sent along, so a shared camp
holds personal data of others.

## Trying it out

In this folder, start the emulator:

    firebase emulators:start --project demo-lager

Then start the desktop app with `LAGERPLANER_SYNC=emulator:Anna`. It signs in as Anna without Google. For a second device,
start it again with another home folder (`-Duser.home=…`) and the same name, or another name for somebody else.

## Tests

`CampSyncTest` runs with all other tests, on a server in memory. `FirebaseCloudTest` checks the real libraries and the rules
and needs the emulator. In this folder:

    firebase emulators:exec --project demo-lager "cd .. && ./gradlew :composeApp:jvmTest --tests '*FirebaseCloudTest*'"
