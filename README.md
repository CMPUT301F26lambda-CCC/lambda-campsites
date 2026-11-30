# Lambda Campsite

> AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
> write this README on November 30, 2026, and took its screenshots from
> the app running on a phone and an emulator. Sashreek Addanki reviewed it.

Lambda Campsite is an Android app for booking popular campsites fairly.
Instead of a race to book the moment a season opens, owners run a
lottery. Campers join a campsite's waiting list while registration is
open, the app draws winners at random when it closes, and the winners
then book their nights first come, first served.

We built it as our term project for CMPUT 301 at the University of
Alberta in Fall 2026. It's written in Kotlin with Jetpack Compose and
runs on Firebase.

## What you can do

Every install gets its own account the first time it opens, with no
sign-up. A profile can be an entrant, an owner, an admin or more than
one of these, and the Profile tab switches between them.

### Entrants

- Search campsites by name or place, filter them by location, dates and
  guests, or find ones nearby on a map.
- Open a campsite to see its photos, amenities, rules, season, ratings
  and reviews, or scan its QR code to open it.
- Join a lottery's waiting list, and leave it any time before
  registration closes.
- Get a notice and a push notification when you win or lose a draw.
- After a win, pick your nights and book them.
- See active and past reservations, message the owner, download a
  reservation as a CSV file and cancel before check-in.
- Rate and review campsites.

### Owners

- List campsites with photos, a map location, a season, a nightly price
  and rules.
- Run lotteries for one or more campsites, with a number of winners and
  an optional limit on the waiting list.
- Let the draw run when registration closes, or close registration and
  draw straight away.
- Message everyone on a waiting list and see who won.
- See active, past and cancelled reservations and a calendar of booked
  dates, and chat with guests.
- Share each campsite's QR code.

### Admins

- Browse and remove campsites, profiles and images.
- Remove ratings and reviews.
- Read the logs of every notification and message the app has sent.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/images/screenshots/home.png" width="200" alt="Home screen with featured campsites, search and filters"><br>Home</td>
    <td align="center"><img src="docs/images/screenshots/campsite.png" width="200" alt="Miquelon Lake Campground details with its photo, rating and amenities"><br>Campsite</td>
    <td align="center"><img src="docs/images/screenshots/lottery.png" width="200" alt="Lottery details with registration and stay dates"><br>Lottery</td>
    <td align="center"><img src="docs/images/screenshots/reservations.png" width="200" alt="Entrant's active reservations with campsite photos"><br>Reservations</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/screenshots/inbox.png" width="200" alt="Notifications with unread ones first"><br>Notifications</td>
    <td align="center"><img src="docs/images/screenshots/owner-home.png" width="200" alt="Owner home with messages and reservations"><br>Owner home</td>
    <td align="center"><img src="docs/images/screenshots/booked-dates.png" width="200" alt="Owner's booked dates calendar for May 2027"><br>Booked dates</td>
    <td align="center"><img src="docs/images/screenshots/admin-logs.png" width="200" alt="Admin logs of sent notifications"><br>Admin logs</td>
  </tr>
</table>

## Setup

### What you need

- A recent Android Studio. Its bundled JDK works. The build needs JDK 17
  or newer, and CI uses JDK 25.
- An Android phone or emulator on Android 8.0 (API 26) or newer, with
  Google Play services.
- A Google Maps API key for Maps SDK for Android. Team members get the
  team's key from the team chat.

### Run the app

1. Clone the repository, open the folder in Android Studio and let
   Gradle sync.
2. Add the Maps key to `local.properties` in the project root, which
   Android Studio creates, on its own line:

   ```
   MAPS_API_KEY=your-key
   ```

   Without it the app still builds, but the maps show grey tiles.
   [CONTRIBUTING.md](docs/CONTRIBUTING.md) has more on the key. Never
   commit it.
3. Pick a phone or emulator and press Run, or run `./gradlew installDebug`
   from a terminal.

The app connects to the team's Firebase project through
`app/google-services.json`, which is in the repository, so there's
nothing else to set up.

### Run the tests

- Unit tests need no emulator or internet. Run
  `./gradlew testDebugUnitTest`, or right-click `app/src/test` in
  Android Studio and choose Run Tests.
- UI, intent and security rules tests run on an Android emulator
  against the Firebase emulators.
- The Cloud Functions tests in `functions/tests` run with pytest
  against the Firebase emulators.

[docs/testing.md](docs/testing.md) explains how to set up the Firebase
emulators and run each kind of test. CI builds the app and runs the
unit tests on every pull request to `main`.

### Cloud Functions

The server code, like the lottery draw and push notifications, is in
`functions/` and written in Python. Team members with access to the
Firebase project deploy it with `firebase deploy --only functions`.

## Documentation

- [Architecture](docs/architecture.md): how the app is built and why.
- [Testing](docs/testing.md): the kinds of tests and how to run them.
- [Accessibility](docs/accessibility.md): how we keep screens usable
  with TalkBack.
- [Contributing](docs/CONTRIBUTING.md): branches, commits, issues and
  pull requests.
- [Code reference](https://cmput301f26lambda-ccc.github.io/lambda-campsites/):
  the KDoc site, rebuilt from `main`.

## Contributors

<table>
  <tr>
    <td align="center"><a href="https://github.com/Sashreek007"><img src="https://github.com/Sashreek007.png" width="80" alt=""><br>Sashreek Addanki</a><br>Sashreek007</td>
    <td align="center"><a href="https://github.com/RaghavSethi006"><img src="https://github.com/RaghavSethi006.png" width="80" alt=""><br>Raghav Sethi</a><br>RaghavSethi006</td>
    <td align="center"><a href="https://github.com/Vigorous27"><img src="https://github.com/Vigorous27.png" width="80" alt=""><br>Lalith Valluru</a><br>Vigorous27</td>
    <td align="center"><a href="https://github.com/Herman151001"><img src="https://github.com/Herman151001.png" width="80" alt=""><br>Harmanjoth Kaur</a><br>Herman151001</td>
    <td align="center"><a href="https://github.com/Aarushb"><img src="https://github.com/Aarushb.png" width="80" alt=""><br>Aarush Bhat</a><br>Aarushb</td>
    <td align="center"><a href="https://github.com/sreeman7"><img src="https://github.com/sreeman7.png" width="80" alt=""><br>Sreeman Reddy Gokula</a><br>sreeman7</td>
  </tr>
</table>

## License

Lambda Campsite is under the Apache License 2.0. See [LICENSE](LICENSE).
