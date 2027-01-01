# Sync server

What the app needs on Firebase to keep camps the same on several devices. Syncing is not released: `RELEASED_PROJECT` in
`sync/firebase/FirebaseProject.kt` is null, so the app shows none of it and connects to nothing.

- `firestore.rules`: the documents, and who may read and write them.
- `firestore.indexes.json`: no search index for the plans, which nobody searches.
- `firebase.json`: the local emulator. It needs Java and [firebase-tools](https://firebase.google.com/docs/cli) 14 or later.

Only the package `sync.firebase` knows about Firebase; everything else uses `CampCloud`. Another server needs another
implementation of that interface.

## Names of people

`SealedNames.kt` encrypts the names of the people at a camp (AES-GCM) before they reach any `CampCloud`. Each group, and everybody's
own devices, has its own key. The server only knows which key it is (`keyId`). People pass the key on themselves: it is the
second half of an invitation, after the colon, and a code in the app for their next device. A device without it shows `•••`,
sends no names and can't add a camp with people. When all devices with the key are lost, so are the names.

A group keeps its key when somebody is taken out; the access rules then give them nothing any more. Not encrypted are tent names,
notes, the rest of the plan, and the account names of the members.

## Few accesses

Firestore counts every document that is read or written, whatever its size. So a camp with all its tents is one document, and one
listener serves everything that follows a group. Changes of single fields still merge on the server. `CampSync` collects
changes; its constants at the end of the file say for how long:

- Nobody else has the camp open: they are sent once the user has stopped for 2 minutes, or leaves or closes the app.
- Another device opens the camp: what is waiting is sent at once, and from then on every 3 seconds if something changed.
- A camp that isn't open is fetched at most every 5 minutes, and only if it changed.

Without changes nothing is sent, except that devices with the same camp open say every 20 minutes that they are still there.

## Trying it out

In this folder, start the emulator:

    firebase emulators:start --project demo-lager

Then start the desktop app with `LAGERPLANER_SYNC=emulator:Anna`. It signs in as Anna without Google. For a second device,
start it again with another home folder (`-Duser.home=…`) and the same name, or another name for somebody else.

## Test version

`.github/workflows/test-app.yml` builds "Lagerplaner Test" for macOS and Android. It uses a Firebase project of its own
(`TEST_PROJECT`), never the one for releases. On Android its package name ends in `.test`. On the desktop it keeps its camps in
`Lagerplaner Test` in the user's home folder, and looks for no updates, so the installed app and its camps stay as they are.
Signing in there asks for the file `client_secret_….json` that Google offers when a desktop client is made. That file belongs
neither in this repository nor in a build.

## Tests

`CampSyncTest` runs with all other tests, on a server in memory. `FirebaseCloudTest` checks the real libraries and the rules
and needs the emulator. In this folder:

    firebase emulators:exec --project demo-lager "cd .. && ./gradlew :composeApp:jvmTest --tests '*FirebaseCloudTest*'"
