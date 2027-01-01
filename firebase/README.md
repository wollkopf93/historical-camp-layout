# Sync server

What the app needs on Firebase to keep camps the same on several devices. `sync/firebase/FirebaseProject.kt` says which
project the app uses.

- `firestore.rules`: the documents, and who may read and write them.
- `firestore.indexes.json`: no search index for the plans, which nobody searches.
- `firebase.json`: the local emulator. It needs Java and [firebase-tools](https://firebase.google.com/docs/cli) 14 or later.

Only the package `sync.firebase` knows about Firebase; everything else uses `CampCloud`. Another server needs another
implementation of that interface.

## Names of people

`SealedNames.kt` encrypts the names of the people at a camp, of the tents and of their owners (AES-GCM) before they
reach any `CampCloud`, so nobody who looks at the camps in the Firebase console reads them by accident. Each group, and
everybody's own devices, has its own key, in `groups/{group}/keys/names`. Devices get it by themselves, and the access
rules give it only to members. Whoever runs the project can still decrypt the names with that key. So they are not
hidden from the admin, and no text may say so.

Not encrypted are notes, the rest of the plan, and the account names of the members.

## Invitation links

An invitation is a link to `docs/join.html` with the code behind the `#`. Android opens the app right away once
`https://wollkopf93.github.io/.well-known/assetlinks.json` names the app and its signing key. That address belongs to a repository
of its own, `wollkopf93.github.io`. Without it the page opens, and its button opens the app. The installed app for macOS
knows the button as well. On Windows and Linux, and in debug builds on a computer, the link is pasted under "Join group".

## The user's own devices

Everybody has a group of their own for their devices, with their account id as its id. Besides the camps it holds one document
named `crew`, which is no camp: the camp people, their tents and the tent types those need. `CrewSync` merges it, and the names in it are sealed like all others. Changes are collected for 5 seconds.

## Few accesses

Firestore counts every document that is read or written, whatever its size. So a camp with all its tents is one document, and one
listener serves everything that follows a group. Changes of single fields still merge on the server. `CampSync` collects
changes; its constants at the end of the file say for how long:

- Nobody else has the camp open: they are sent once the user has stopped for 2 minutes, or leaves or closes the app.
- Another device opens the camp: what is waiting is sent at once, and from then on every 5 seconds if something changed.
- A camp that isn't open is fetched at most every 5 minutes, and only if it changed.

Without changes nothing is sent, except that devices with the same camp open say every 20 minutes that they are still there.

What it costs, counted by Firestore's [rules](https://firebase.google.com/docs/firestore/pricing): access rules that look at the
group count as one more read, for a listener with every update.

| | Writes | Reads |
|---|---|---|
| Start of the app | 0 | groups + camps + up to 3 for each group |
| Opening a camp | 1 | 3 |
| Sending what was collected | 1 | 1, and 2 for each device of the group that has the app running |

The free plan has 50,000 reads and 20,000 writes a day for all users together. That is about 1,000 people who plan alone for a
while, or 20 hours in which two people plan at the same time. Beyond it, syncing waits until the next day; the camps
stay on the devices.

## Trying it out

In this folder, start the emulator:

    firebase emulators:start --project demo-lager

Then start the desktop app with `LAGERPLANER_SYNC=emulator:Anna`. It signs in as Anna without Google. For a second device,
start it again with another home folder (`-Duser.home=…`) and the same name, or another name for somebody else.

## Debug and release

| | Debug | Release |
|---|---|---|
| How | `:composeApp:run`, `:androidApp:assembleDebug` | installers, `:androidApp:assembleRelease` |
| Firebase project | `TEST_PROJECT` | `RELEASED_PROJECT` |
| Android package | `de.voculupo.historicalcamplayout.test` | `de.voculupo.historicalcamplayout` |
| Camps on the desktop | `Lagerplaner Test` in the home folder | `Lagerplaner` |

Both can be installed side by side and never see each other's camps. Signing in from a debug build on the desktop needs the file
`client_secret_….json` that Google offers when a desktop client is made: put it in `Lagerplaner Test`, or the app asks for it.
It does not belong in this repository. Installers get the secret of the released
project from the environment variable `GOOGLE_DESKTOP_SECRET`, a secret of this repository on GitHub. On Android, Google must know the SHA-1 of the debug key.

## Tests

`CampSyncTest` runs with all other tests, on a server in memory. `FirebaseCloudTest` checks the real libraries and the rules
and needs the emulator. In this folder:

    firebase emulators:exec --project demo-lager "cd .. && ./gradlew :composeApp:jvmTest --tests '*FirebaseCloudTest*'"
