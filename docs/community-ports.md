# Community patch coverage

All switches default to off. Enable the package in LSPosed, select its switches in ForkAlloy and restart the target process. A catalog entry can include several independent features. Each row describes only the behavior available here.

| App | Runtime behavior | Limit |
| --- | --- | --- |
| AliExpress | Skip launch promotions, suppress promotional popups, skip UT tracker submissions | Other ad placements and SDKs can still run |
| Grok | Suppress internal event tracking and Hightouch queue submissions | No Firebase logEvent hook in the inspected build |
| DeepSeek | Skip analytics initialization, batch uploads and automatic update checks | Manual updates remain available |
| Discord | Open Android Custom Tabs web links in a full browser window | Embedded web views and Hermes UI are unchanged |
| Chrome, News, Google Home | Hide sign-in promotions, ad creatives and Nest Aware promotions respectively | Only matching Android views are hidden. News can leave empty space |
| Google Translate | Hide AI and sign-in suggestions; make Clearcut's log upload sampler return false | Manifest registrations, survey hosts and other telemetry paths are untouched |
| Apple Music | Return true when comparing a song object to itself | Intended to reduce search history icon flicker |
| Scientific Calculator 991+ | Disable AppLovin native crash reporter loading | Other reporting channels are unaffected |
| Claude | Allow screenshots and clear the Sentry ingest DSN before configuration | The embedded SDK is made inert; other telemetry paths are unchanged |
| Bitwarden | Replace Inter with the system UI font | Monospace text retains its own font |
| Xiaomi Calendar, Notes | Skip OneTrack initialization | Targets the inspected initialization paths |
| Xiaomi Camera, Contacts, Recorder, Scanner | Disable Xiaomi OneTrack and skip its event methods | Shared SDK control. These switches do not add cross-ROM support |
| Xiaomi Gallery Editor | Skip the CN push registration callback | Global Firebase-based builds use a different implementation |
| Xiaomi Screen Recorder | Append 120, 144, 165 and 185 fps options when the stock 15–90 fps lists match | Settings only. The encoder and EGL timestamps have not been changed or tested |
| Twitch | Suppress manual Crashlytics reports and disable Comscore audience/streaming methods | The hooks stop the public SDK entry points only; native code cannot be verified from the APK alone |

## Remaining catalog gaps

- HyperOS Launcher, Gallery and Weather ship without DEX entries in the inspected APKs. The upstream Java fingerprints cannot resolve in these files.
- Offline Games needs a version-specific native implementation. QQ language resources, Play Store theme resources, Clock extensions and Shizuku discovery remain unported.
- CapCut retains the existing AppsFlyer and Firebase event controls. No further verified runtime controls were added for CapCut, Facebook Aura, Gemini or Bilibili.
- MT Manager, Excel, Word, Scene and Termux have no new runtime controls. Their catalog entries involve licensing, identity, signing or installation changes.
- The Weibo comment ad signature did not match the inspected build. Its switch was removed. Other Weibo controls remain available.

## Verification

Place local base APKs under `app/binaries/.port48/<package>.apk` and run `./gradlew :app:testDebugUnitTest --tests "*Community*Test"`. The APK checks only run for available files. They check selected DEX targets and registration. Confirm UI changes, media output and SDK behavior separately on a device.
