# Flow 25 — Admin removes campsites, profiles, images and owner access

Last updated: November 29, 2026.

Scope: [Flow 25 #205](https://github.com/CMPUT301F26lambda-CCC/lambda-campsites/issues/205),
[campsite removal #41](https://github.com/CMPUT301F26lambda-CCC/lambda-campsites/issues/41),
[profile removal #42](https://github.com/CMPUT301F26lambda-CCC/lambda-campsites/issues/42),
[image removal #43](https://github.com/CMPUT301F26lambda-CCC/lambda-campsites/issues/43),
and [owner removal #47](https://github.com/CMPUT301F26lambda-CCC/lambda-campsites/issues/47).

## User paths

| Story | Path and behavior | Verification |
| --- | --- | --- |
| Remove a campsite | Open a campsite from the admin Campsites tab, choose Remove, and confirm. The screen warns about linked reservations and lotteries; cleanup handles the related records and notices. | Existing `AdminCampsiteModerationControllerTest` and `AdminCampsiteModerationScreenTest` from the earlier campsite moderation work. |
| Remove a profile | Open a profile from the admin Profiles tab and choose Remove profile. The confirmation warns when the owner has active campsites. The profile is marked removed, then disappears from the admin list. A removed user's app shows an access block and lets them start a new profile. | `AdminProfileModerationControllerTest`, `AdminProfileModerationScreenTest`, `RemovedProfileScreenTest`, `ProfileControllerTest`, and the Firestore profile repository tests. |
| Remove an image | Open the admin Images tab and remove an image after confirmation. The result remains visible even if the list becomes empty. Storage and owner references are cleaned by the existing backend trigger. | `AdminImageListControllerTest` and `AdminImageListScreenTest`, including the last-image case. |
| Remove Owner access | Open an Owner profile, choose Remove owner role, and confirm. The update sets the owner ban and removes the Owner role together. Entrant access remains; the backend removes the owner's campsites. | `AdminProfileModerationControllerTest`, `AdminProfileModerationScreenTest`, and the Firestore profile repository tests. |

The profile document stays as a removed tombstone until the user starts a new profile. This prevents the same Firebase account from recreating the old profile during cleanup. The existing Firestore rules refuse normal writes to a removed profile and refuse owner acquisition while the ban is set.

## Local verification

- `./gradlew :app:testDebugUnitTest --offline` passed.
- `RemovedProfileScreenTest`, `AdminProfileModerationScreenTest`, and `AdminImageListScreenTest` passed on a local Android emulator.
- The Firestore profile repository removal and owner-ban tests passed against local Firebase Auth and Firestore emulators.
- The cleanup backend is maintained in the team's separate backend PR; its merge and final integration checks are needed before Flow 25 is merged.
