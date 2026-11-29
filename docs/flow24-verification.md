# Flow 24 — Admin browses campsites, profiles and images

> AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
> this verification summary; human review is pending.

Last updated: November 29, 2026.

Scope: [Flow 24 #204](https://github.com/CMPUT301F26lambda-CCC/lambda-campsites/issues/204),
[US 03.04.01 #44](https://github.com/CMPUT301F26lambda-CCC/lambda-campsites/issues/44),
[US 03.05.01 #45](https://github.com/CMPUT301F26lambda-CCC/lambda-campsites/issues/45)
and [US 03.06.01 #46](https://github.com/CMPUT301F26lambda-CCC/lambda-campsites/issues/46).
The story author and issue assignments remain unchanged.

## Acceptance and implementation

| Requirement | Implementation | Verification |
| --- | --- | --- |
| The admin has a screen listing every registered campsite, each showing its name, owner and location | The admin campsites tab (Flow 27) lists every campsite through the admins-only `allCampsites()` query; each row now names the campsite, the owner and the location, with the published state. `Campsite.ownerName` (#194) supplies the owner's name without extra reads, and a row with no name copy says "Unknown owner". | `AdminCampsiteListControllerTest` covers the live list; `AdminCampsiteListScreenTest` checks the owner line and the unknown-owner fallback. |
| The admin can open a campsite to view its full details | The Flow 27 moderation screen grew a details section: photo, name, owner, location, live average rating, published state, description, amenities, max occupancy, price and rules, kept current by the campsite listener. | `AdminCampsiteModerationScreenTest.theFullCampsiteDetailsShowAboveTheLists`; the ratings and reviews tests scroll past the section. |
| The list stays current with Firestore | The tab keeps its `allCampsites()` snapshot listener, so campsites added or removed elsewhere appear and leave on their own. | `AdminCampsiteListControllerTest.lists published and unpublished campsites live`; the same `liveSnapshots()` flow the entrant screens use. |
| The admin has a screen listing every profile, each showing the person's name and role | New `AdminProfileListController` and `AdminProfileListScreen` on the admin profiles tab. `ProfileRepository.allProfiles()` (new) runs the whole-collection query the rules allow only admins; rows show the name and the roles as "Entrant · Owner · Admin", sorted by name. | `AdminProfileListControllerTest` covers the live list, the sort and the retry; `AdminProfileListScreenTest` checks the rows, roles, empty and failed states. |
| The admin can open a profile to view its full details | New `AdminProfileDetailsController` and `AdminProfileDetailsScreen` at `admin/profiles/details/{deviceId}`, on the new `ProfileRepository.profile()` listener: name, photo (or initials), roles, status (active, removed, owner banned), email, phone, notifications and policy version. | `AdminProfileDetailsControllerTest` covers the load, live changes, a missing profile, the photo address and the retry; `AdminProfileDetailsScreenTest` checks the rows and states. |
| The profile list stays current with Firestore | `allProfiles()` sits on the same `liveSnapshots()` listener; profiles created or changed elsewhere join and update the list on their own. | `AdminProfileListControllerTest.lists every profile live`. |
| The admin has a screen showing every uploaded image, campsite promo and profile photos alike | New `AdminImageListController` and `AdminImageListScreen` on the admin images tab. `ImageRepository.allImages()` (new) listens to the `images` collection, which any signed-in user may read. Each row shows a Storage preview (or a placeholder) and the campsite or profile using it. | `AdminImageListControllerTest` covers the labels, the live list, the photo addresses and the retry; `AdminImageListScreenTest` checks the rows, the unused state and the empty and failed states. |
| Each image shows which campsite or profile it belongs to | Image documents only store `ownerId` (#113's note), so the controller looks every image ID up against the admins' `allCampsites()` and `allProfiles()` listeners and labels each row "Campsite · name" or "Profile · name". A replaced photo no owner points at any more reads "Not in use". | `AdminImageListControllerTest` covers the campsite, profile, unused and re-pointed cases, including when the owner drops the photo. |
| The admin can select an image to remove it | Each row has a Remove action; a confirmation dialog leads to `ImageRepository.remove()` (new), which only an admin may call. The `cleanUpImage` Cloud Function (#113) then deletes the file from Storage and clears `imageId` on the campsite or profile, which falls back to its placeholder. | `AdminImageListControllerTest` covers confirm, dismiss, failure and retry; `AdminImageListScreenTest` walks the dialog and the row vanishing. |
| The image view stays current as images are uploaded or removed | The list, the owner labels and the previews all sit on live listeners, so uploads appear and removals leave on their own, including on other phones. | `AdminImageListControllerTest.the list stays current as images are uploaded or removed elsewhere`. |

## Backend slices this flow had to add

#113 (admin rules and the clean-up functions) merged first, so the rules were
already in place: admins read every profile and campsite, including
unpublished ones, admins delete image documents, and `cleanUpImage` deletes
the file and clears the owner. This flow added the repository methods on top
of those rules:

- `ProfileRepository.allProfiles()` and `profile()`, with their Firestore
  versions — the whole-collection query and the single-document listener the
  profile browse screens need (US 03.05.01).
- `ImageRepository.allImages()` and `remove()`, with their Firestore versions
  — the live list and the admin-only delete for US 03.06.01.
- No rules, indexes or Cloud Function changes: the new queries are
  unfiltered collections the existing rules already cover, and image
  documents keep holding only `ownerId` — the belongs-to label comes from a
  lookup, not a new field.

## Local verification

- `.\gradlew :app:testDebugUnitTest`: 350 tests, no failures (adds
  `AdminProfileListControllerTest`, `AdminProfileDetailsControllerTest` and
  `AdminImageListControllerTest`).
- `.\gradlew :app:compileDebugKotlin` and
  `:app:compileDebugAndroidTestKotlin` pass; the debug APK assembles.
- Security rules are unchanged from #113 and Flow 27: the new queries
  (`profiles`, `images`) are covered by the admin-read and signed-in-read
  rules verified in `AdminRulesTest` and `ImageRulesTest`, which still
  compile and run against the emulator.
- The screen Compose tests (`AdminProfileListScreenTest`,
  `AdminProfileDetailsScreenTest`, `AdminImageListScreenTest`, the updated
  `AdminCampsiteListScreenTest` and `AdminCampsiteModerationScreenTest`)
  compile but could not be launched on this machine: the Android emulator
  aborts at startup, the same blocker Flow 27 recorded. They need one run on
  a machine whose emulator starts, per `docs/testing.md`.
- Team review and passing CI are required before merge, per
  `docs/CONTRIBUTING.md`.
