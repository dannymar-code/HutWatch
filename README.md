# Hut Watch

An Android app that alerts you when a Great Walk hut or campsite you want
opens up on the DOC booking system. It's already set up to watch
**Lake Mackenzie Campsite, 20–31 March 2027, 2 people**. You can change that in the app.

## How it works

Hut Watch doesn't stay running. Android wakes it with a silent alarm every
5 minutes. It checks DOC (about 1 second), sets the next alarm and goes back
to sleep. With nothing running between checks, there's nothing for Android to close.

- **Restarts:** after a restart or an update the alarm is set up again automatically.
- **Watchdog:** a backup job every 15 minutes restarts the alarm if it was ever lost.
- **Deep sleep:** if the phone sits untouched for a long time, Android may space checks
  out to about every 10 minutes. The "Recent checks" list in the app shows when checks really ran.
- **Alerts:** each opening alerts you once, with a **Book now** button that opens DOC.
  If it fills up and opens again, you get another alert.
- **Last checked:** a quiet notification always shows when the last check ran, so you
  can see it's still working.

## Install it on your phone

GitHub builds the app for you every time the code changes.

1. On your Pixel, open **https://github.com/dannymar-code/HutWatch/releases/latest**
2. Tap **HutWatch.apk** to download it, then open the download.
3. If Android asks, allow **Install unknown apps** for your browser, then tap **Install**.
   Afterwards you can turn that permission off again in
   Settings → Apps → Special app access → Install unknown apps.
4. If Google Play Protect warns about an unknown developer, choose **Install anyway**.
   That warning appears for any app that isn't from the Play Store.

### Building it yourself instead (optional)

Open this folder in Android Studio (free from https://developer.android.com/studio),
plug in the phone with USB debugging on, and press **▶ Run**.

## First launch on the phone
1. Tap **Allow** for notifications.
2. Tap **Set to Unrestricted** and allow it. This stops Android delaying checks.
3. Tap **Test alert** to see what an alert looks like.
4. Check that the watch is right, or tap it to change or delete it.
   Use **+ Add a watch** for more.

## Tips
- Swiping the app away from recent apps is fine. **Don't** use "Force stop" in the
  app's settings, because that cancels its alarms. If you do, just open the app again.
- **Alerts during Do Not Disturb:** open Settings → Notifications → Hut Watch →
  Spot alerts and allow it to override Do Not Disturb.
- **Check interval:** choose 5 minutes up to 4 hours in Settings. Longer intervals are gentler on DOC's server and your battery.
- **Battery:** expect roughly 2–5% a day at 5-minute checks. Check **Settings → Battery → Battery usage**
  after a day.
- **Updating:** each change to the code makes a new build on the Releases page. Install it over the old one; your watches are kept.

## App signing (why updates need the same key)

Every Android app is digitally signed. The build tool runs a fingerprint of every file in the
APK through a **private key**. The result (the signature) is stored inside the APK along with a
**certificate** holding the matching public key. When you install an update, Android checks
that it was signed with the **same key** as the version already on your phone. If not, it
refuses, so nobody else can push a fake "update" to your app.

- The key lives in a *keystore* file (`.jks`) protected by a password.
- GitHub gets the keystore as the `KEYSTORE_B64` secret (the file turned into text with base64)
  and the password as `KEYSTORE_PASSWORD`.
- `.github/workflows/build.yml` turns the secret back into a file for the build, and
  `app/build.gradle` (`signingConfigs { hutwatch { ... } }`) tells Gradle to sign with it.
- Without the secrets, each build gets a random temporary key. That's why such builds can't
  update each other.

The key was made with Java's `keytool`:

    keytool -genkeypair -keystore hutwatch.jks -alias hutwatch -keyalg RSA -keysize 2048 -validity 10000

## Look and feel

The app's look is modelled on doc.govt.nz: a yellow strip at the top, a dark green header,
charcoal section headings in a slab-serif font, square white cards and yellow action buttons.
Colours were sampled from the DOC website (see the palette at the top of `MainActivity.java`).
Headings use **Zilla Slab** by Mozilla, an open-source font (SIL Open Font License,
`licenses/ZillaSlab-OFL.txt`). Hut Watch isn't affiliated with DOC and doesn't use DOC's logo.

## Under the hood

The app reads the same availability data the DOC booking page loads
(`prod-nz-rdr.recreation-management.tylerapp.com/.../search/greatwalkplacefacility`).
It makes one request per watch per 13 nights, with a short pause between requests.
DOC doesn't document this service, so if they change their booking system the
app may need updating. If checks keep failing for about 30 minutes, you'll get one
"Hut Watch can't reach DOC" alert.

| File | What it does |
|---|---|
| `Api.java` | talks to the DOC availability service |
| `CheckCore.java` | the check: which nights are open, and what's new since last time |
| `Checker.java` | runs a check, saves the result, sends alerts |
| `Scheduler.java` | the alarm chain and the 15-minute watchdog |
| `CheckReceiver.java` | woken by the alarm: sets the next alarm, then checks |
| `BootReceiver.java` | sets the alarm up again after a restart or update |
| `Notifier.java` | alerts and the "last checked" notification |
| `MainActivity.java` | the app screen |
| `Store.java`, `Watch.java` | saved settings and watches |
