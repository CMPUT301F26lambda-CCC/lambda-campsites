# Flow 27 — Admin removes ratings and reviews

> AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
> this verification summary; human review is pending.
>
> Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
> Addanki update the #113 notes after #113 merged, on November 28, 2026.
> Sashreek Addanki reviewed it.

Last updated: November 28, 2026.

Scope: [Flow 27 #207](https://github.com/CMPUT301F26lambda-CCC/lambda-campsites/issues/207),
[US 03.09.01 #195](https://github.com/CMPUT301F26lambda-CCC/lambda-campsites/issues/195)
and [US 03.10.01 #196](https://github.com/CMPUT301F26lambda-CCC/lambda-campsites/issues/196).
The story author and issue assignments remain unchanged.

## Acceptance and implementation

| Requirement | Implementation | Verification |
| --- | --- | --- |
| The admin can view the ratings of a campsite | `CampsiteRatingRepository.ratings()` lists `campsites/{id}/ratings/{uid}` live; `AdminCampsiteModerationScreen` shows every rating with its stars and date. The tab's list watches every campsite through the admins-only `allCampsites()` query. | `CampsiteRatingRulesTest` and the emulator REST check confirm admins read ratings, including on unpublished campsites; `AdminCampsiteModerationScreenTest` checks the rows render. |
| The admin can select a rating and remove it | Remove opens a confirmation dialog; `AdminCampsiteModerationController.onRemovalConfirmed` deletes the rating document. Rules allow only `isAdmin()`. | `CampsiteRatingRulesTest` covers admin allowed, entrant refused, removed admin refused. `AdminCampsiteModerationControllerTest` covers confirm, dismiss, failure and retry. |
| A removed rating no longer counts toward the average | The `updateRatingStats` Cloud Function recomputes `ratingCount`/`ratingSum` in a transaction whenever a rating is written, changed or deleted, and the campsite's listeners refresh every screen's average. | `test_update_rating_stats.py` covers create, change, delete, out-of-range stars, deleted campsite and repeated delivery; `AdminCampsiteModerationControllerTest` checks the live average update. |
| The admin can view the reviews of a campsite | The moderation screen lists the existing `campsites/{id}/reviews` collection. | `CampsiteReviewRulesTest` and the emulator REST check confirm reads stay open to signed-in users. |
| The admin can select a review and remove it | `CampsiteReviewRepository.remove()` deletes the review; rules allow only `isAdmin()`. | `CampsiteReviewRulesTest` covers admin allowed, entrant and removed admin refused. |
| A removed review no longer appears on the campsite details screen | `CampsiteScreen`'s review section listens live, so the deleted review disappears on its own, as does the moderation screen's row. | `AdminCampsiteModerationScreenTest` checks the row vanishes after removal; the live-list behaviour is the same `liveSnapshots()` flow the entrant screen uses. |

## Backend slices this flow had to add

Flow 27 depends on ratings storage (#111), the #113 admin rules and Flow 24's
admin campsite details. When it started none of them were merged, so this
branch added the smallest working slice of each:

- `Rating`, `CampsiteRatingRepository` (+ Firestore version, `RatingFields`)
  and the ratings security rules: an entrant with a completed stay rates 1 to
  5 stars as themselves; only an admin deletes. The entrant's star-sheet UI
  stays with US 01.13.01 (#26).
- `updateRatingStats` in `functions/main.py`, which #111 lists as its third
  task and this flow extends to handle deletions.
- The admins' review delete. `isAdmin()` and the admins' campsite read
  (including unpublished) now come from #113 (PR #215), which merged first,
  along with the rest of the admin access and the clean-up functions.
- A minimal admin campsites tab (list of every campsite) and the
  `AdminCampsiteModerationScreen`, which Flow 24 (#44) can expand into the
  full browse screens.

## Local verification

- `.\gradlew :app:testDebugUnitTest`: 311 tests, no failures (adds
  `RatingFieldsTest`, `AdminCampsiteListControllerTest`,
  `AdminCampsiteModerationControllerTest`).
- `.\gradlew :app:compileDebugKotlin` and
  `:app:compileDebugAndroidTestKotlin` pass; the debug APK assembles.
- `pytest` inside `functions/` against the Firestore emulator: 47 passed of
  48. The one failure, `test_callable_accepts_auth_emulator_token`, also
  fails on unmodified `main` in the same environment (auth-token
  verification, unrelated to this flow); the eight new
  `test_update_rating_stats.py` tests all pass.
- Security rules were additionally verified through the Firestore emulator's
  REST API with real Auth-emulator tokens: a completed guest rates 4 stars
  (allowed, with the server-set `ratedAt`), 6 stars / a forged timestamp /
  another guest's stay / no stay are refused with `PERMISSION_DENIED`, only
  an active admin deletes a rating or review, only an admin reads an
  unpublished campsite or runs the unfiltered campsites query, and a removed
  admin regains no powers.
- The rules and screen Compose tests (`CampsiteRatingRulesTest`,
  `CampsiteReviewRulesTest`, `AdminCampsiteListScreenTest`,
  `AdminCampsiteModerationScreenTest`) compile but could not be launched on
  this machine: the Android emulator aborts at startup with "too many
  emulator instances" even after clearing its locks. They need one run on a
  machine whose emulator starts, per `docs/testing.md`.
- Team review and passing CI are required before merge, per
  `docs/CONTRIBUTING.md`.
