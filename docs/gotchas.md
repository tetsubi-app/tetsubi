# Gotchas

This file collects the technical lessons learned while building Tetsubi, a Jellyfin music player for iOS, Mac, Android and Linux. Each item is something a developer (or an AI coding session) would probably get wrong, or lose hours on, without being told.

Items marked "unverified" were built and unit-tested but had not been checked on a real device or server when this was written.

## Apple signing, IDs and distribution

**The Xcode project is generated, so every setting must live in `project.yml`.** `Tetsubi.xcodeproj` is produced by `xcodegen generate` and is not committed. Anything set by hand in Xcode (signing team, signing style, version numbers) is wiped by the next generate; the Mac build once failed for want of a profile for exactly this reason.

**`bundleIdPrefix`, `developmentLanguage` and `deploymentTarget` belong under `options:` in `project.yml`.** Placed under `settings:` they are silently ignored, and the app then required the newest OS instead of iOS 17 and macOS 14.

**New source and test files are not in the Xcode targets until you run `xcodegen generate` again.** `swift test` in `JellyfinMusicCore/` picks up new test files straight away, but Xcode builds do not see them until the project is regenerated.

**Bundle IDs and App Group IDs are unique across all Apple teams.** An ID that any other team has registered, including your own free personal team, is refused for a paid team with "not available" or "cannot be registered to your development team". Choose final IDs before requesting entitlements or creating the App Store Connect record, because both are tied to the bundle ID.

**A new bundle ID is a new app, and a new App Group is a new container.** Nothing is migrated: the old install stays on the device beside the new one until deleted by hand, and the login and downloads kept in the old group are not carried over. The simulator's sign-in has to be redone as well.

**App Group IDs must start with `group.`.** The group is `group.gg.dekiru.musicplayer.shared` and appears in both iOS entitlements files, the widget's entitlements, `DownloadPaths`, `KeychainManager` and `WidgetShared.appGroup`; change them together.

**iOS entitlements files must not hold Info.plist keys or macOS-only keys.** Usage-description keys such as `NS*UsageDescription` in an entitlements file break signing; they belong in the Info.plist properties in `project.yml`.

**The Mac app must not have the App Group entitlement.** With it, SwiftData's default store went to the group container, macOS denied access (Cocoa error 513) and the signed Mac app crashed at launch. The Mac has nothing to share, so `DownloadPaths.rootDir` uses the group container on iOS only and `KeychainManager` uses no access group on macOS.

**Command-line signing normally uses Xcode's own Apple account; the App Store Connect API key is the fallback for when that login is refused.** Builds, archives and exports run with `-allowProvisioningUpdates` use the account signed in under Xcode ▸ Settings ▸ Accounts, and that has worked throughout. If the saved login stops working (the Apple Account is locked, or its password changed), `-exportArchive` fails with "App Store Connect access for <team> is required. Ensure that your Apple Account usernames and passwords are correct in Accounts settings", which means the account is there but being refused, not missing. Unlock the account or sign in again in Xcode, or keep the key at `~/.appstoreconnect/private_keys/AuthKey_<key ID>.p8` (never committed) and add `-authenticationKeyPath … -authenticationKeyID <key ID> -authenticationKeyIssuerID <issuer ID>` to the `build`, `archive` and `-exportArchive` commands. The key and issuer IDs are not written down in the repo.

**Automatic signing registers App IDs and the App Group for you.** Signing a new target for the first time (for example the widget) registers its ID. Builds that do not need signing can use `CODE_SIGNING_ALLOWED=NO`; simulator builds and unsigned Mac builds are unaffected by team changes. From the command line with only an API key this did not work for new IDs that use an App Group: `xcodebuild` reported "Authentication failed" until the group existed. The App IDs can be registered through the App Store Connect API, but the App Group has to be created and assigned in the developer portal, or by opening the project once in Xcode with an account signed in.

**The Mac target may need its profile created in Xcode once.** Command-line signing failed with no profile for the Mac bundle ID until the project was opened in Xcode and the target's Signing & Capabilities pane was visited. Signing the Mac app with the paid team had not been tried when this was written.

**Uploading to TestFlight is `archive` followed by `-exportArchive` with an options plist.** The plist uses `method` `app-store-connect`, `destination` `upload`, `teamID` and `signingStyle` `automatic`.

**iPad builds must allow all four orientations.** The first upload was rejected until `UISupportedInterfaceOrientations~ipad` in `project.yml` included upside-down portrait; the iPhone list is unchanged.

**The build number must rise before every upload, and the widget must carry the same version and build as the app.** `MARKETING_VERSION` and `CURRENT_PROJECT_VERSION` are set once at the top of `project.yml` and both the iOS app and `Tetsubi-Widget` read them; the Kotlin side's `tetsubi.versionName` and `tetsubi.versionCode` in `Kotlin/gradle.properties` are kept in step by hand.

**An over-the-air install of a development build fails on an iPhone.** Development builds carry `get-task-allow`, so the phone reports "Unable to install" even with a valid profile that lists the device. Over-the-air installs need an Ad Hoc build signed with an Apple Distribution certificate; otherwise run from Xcode over USB, install with `devicectl`, or use TestFlight.

**The CarPlay entitlement is granted to the developer account, then switched on for each App ID.** Apple's request form (developer.apple.com/contact/carplay) does not ask for a bundle ID. Once approved, tick "CarPlay Audio App" on the identifier, under the Capability Requests tab (it is not in the main Capabilities list, and the App Store Connect API cannot set it); a new bundle ID needs the tick again. Before that, signing fails with "Entitlement com.apple.developer.carplay-audio not found and could not be included in profile". Check the result with `codesign -d --entitlements` on the signed app.

**Simulator builds use a separate entitlements file.** `Tetsubi-iOS-CarPlay.entitlements` is applied only for `sdk=iphonesimulator*` and also holds `com.apple.developer.networking.multicast`, which Apple has not granted; putting that key in the device entitlements would stop device builds signing. Server discovery does not need it (see the discovery sweep below).

**Plain HTTP is allowed on purpose and App Review needs the reason.** `NSAllowsArbitraryLoads` is true on iOS and macOS because Jellyfin home servers are often `http://`; the review note is "users connect to their own Jellyfin media servers, which often don't use HTTPS". `NSLocalNetworkUsageDescription` is set on both platforms.

**`ITSAppUsesNonExemptEncryption` is NO because only OS encryption is used.** That covers URLSession HTTPS, the Keychain and a CryptoKit SHA-256 that only names cache files. Revisit it if a crypto library or custom encryption is ever added.

**Privacy manifest reasons depend on which APIs are used.** `PrivacyInfo.xcprivacy` declares UserDefaults reason `CA92.1` (the standard store only; switch to `1C8F.1` if a `suiteName` store is added) and file-timestamp reason `C617.1`. Re-check the reasons when adding disk-space, boot-time or keyboard APIs.

**Jellyfin's LLM policy applies to this project.** Community projects built mainly with an LLM are asked to say so and to respect licences, which is why Settings, About says how the app was made. Posts in Jellyfin's own community (issues, pull requests, forum) must be in the developer's own words.

## iOS and Mac behaviour

### Audio and playback

**Stream the original file whenever AVPlayer plays it.** `StreamURLBuilder.plan(codec:container:)` decides from the track's codec and container (a restored queue keeps both in `QueueTrack`): MP3, AAC and ALAC in the MP4 family (m4a, mp4, m4b; also ffprobe's "mov,mp4,m4a,…" list), ADTS AAC, FLAC, WAV and AIFF (PCM) play as `stream.<the file's own extension>?static=true`. Everything else (Opus, Vorbis, WMA, APE, WavPack, DSD, a playable codec in a container AVFoundation doesn't read such as FLAC in Ogg, unknown) is converted. Until 2026-11 the app asked for ALAC and direct-played only when the file's container equalled ALAC's, so every MP3, FLAC and AAC track went through a plain HTTP transcode that AVPlayer refused: an all-MP3 library (the App Review demo server) played nothing. Android does the same through `StreamUrls` and `PlayerEngine.directPlayFormats` (ALAC included: the app decodes it itself, see Android > Playback).

**A converted stream for AVPlayer must be HLS.** A plain HTTP transcode from `/Audio/{id}/universal` (`TranscodingProtocol=http`) comes back chunked, with no length and no byte ranges, and AVPlayer refuses it (AVFoundation -11850, CoreMedia -12939). Conversions therefore ask for `TranscodingProtocol=hls` with `TranscodingContainer=mp4` (fMP4 segments): a lossy source as AAC at 320 kbps, a lossless or unknown one as ALAC (Apple's own lossless HLS codec; FLAC in fMP4 HLS played too). AAC, ALAC and FLAC HLS were checked playing in AVPlayer against Jellyfin 12.4 in the iOS simulator in 2026-11, over the internet.

**Give the server exactly one reason to convert.** `/universal` passes its reasons on in the variant playlist's URL (`TranscodeReasons=`). One reason plays; several, written with a comma and a space ("ContainerNotSupported, VideoCodecNotSupported, AudioCodecNotSupported", what asking "m4a" of an MP3 gives), make AVPlayer's request for the variant playlist get HTTP 400 (CoreMedia -16845, shown as NSURLError -1008), though URLSession fetches the same URL fine. So `Container=` is the source's own container restricted to the target codec (`mp3|aac`, `ogg|alac`, `mov|aac,mp4|aac,…`), leaving only `AudioCodecNotSupported`. The mobile-data cap works the same way (AAC at the cap via `AudioBitRate`, no `MaxStreamingBitrate`), except for an AAC source, which asks for its plain container with `MaxStreamingBitrate` so the only reason is the bitrate (under the cap the server sends the file). The old mobile URL (`Container=m4a` for everything) only ever worked for m4a sources: it failed for MP3 and FLAC. A server-side bitrate limit for remote clients could still add a second reason; not seen yet.

**The equaliser and visualiser do not run on HLS streams.** The audio tap in `AudioEffects` needs the asset's audio track, and an HLS asset has none, so on the converted mobile-data stream the effects are silently skipped (converted streams of formats AVPlayer can't play, and everything on mobile data with the cap). They work for original streams and downloads.

**The playback error message ends with the player's own reason.** `PlayerManager.failureDetail` adds the error codes, any HTTP status, the kind of stream (original, converted, HLS, file) and the kind of network, for example "(AVFoundation -11850 / -12939, converted, mobile data)". Ask for that text when someone reports a track that will not play.

**Any `MTAudioProcessingTap` on an `AVQueuePlayer` item breaks gapless playback.** Measured on a direct-play ALAC album: no tap gave 0 ms between tracks, the app's tap 262 ms, and even a do-nothing tap 262 ms; setting the mix before queueing does not help, while an audio mix without a tap is fine. `AudioEffects.attach(to:)` therefore only registers items and adds the tap while the equaliser is on or a visualiser is showing.

**Equaliser and gapless together would need a different player.** The real fix is an `AVAudioEngine` player with sample-accurate scheduling and `AVAudioUnitEQ`, which is a large rewrite. Android does not have this limit (see the Android section).

**The tap's `process` callback must never allocate or block.** Settings reach it through `OSAllocatedUnfairLock.withLockIfAvailable` (skipped when busy) and filters are updated in place. `TapContext` handles float32 non-interleaved audio only and passes anything else through.

**AirPlay bypasses audio taps.** The equaliser and visualiser do nothing while audio goes over AirPlay.

**`AVURLAsset` cannot carry an `Authorization` header.** Stream URLs therefore put the token in the query string, and it must be spelled `ApiKey` (see the Jellyfin section). Images do use the header, through `AuthenticatedImage` and `JellyfinAPI.imageURLRequest`, because `AsyncImage(url:)` cannot add one either.

**`AVURLAsset.preload()` is iOS-only.** The next track is warmed up with `loadTracks(withMediaType: .audio)`, which exists on both iOS and macOS.

**Set up the audio session once.** `AudioSession.configureForPlayback()` used to run again on every route change and interruption end, re-activating the session mid-playback and installing another set of observers each time; the lock-screen player kept disappearing. Now route changes only act on `.oldDeviceUnavailable` (pause), an interruption's start pauses and remembers, and its end resumes only if the app was playing and iOS says `.shouldResume`. The fix was unverified on a device.

**Handle `togglePlayPauseCommand`, not just play and pause.** The keyboard play/pause key and headphone clicks send the toggle command; with no handler they do nothing.

**Use the real `MPNowPlayingInfo` keys.** Made-up keys such as "IsPlaying" are ignored by the system. Set `MPNowPlayingInfoPropertyElapsedPlaybackTime` and `MPNowPlayingInfoPropertyPlaybackRate` (1 or 0) on every state change and on each new track.

**macOS routes media keys only to the app whose `playbackState` is `.playing`.** `NowPlayingController` must set `MPNowPlayingInfoCenter.playbackState` to `.playing`, `.paused` or `.stopped` on the Mac; `PlayerManager.isPlaying` pushes every change.

**`AVQueuePlayer` moves on by itself when an item fails.** Each queued item needs `AVPlayerItemFailedToPlayToEndTime` and `status == .failed` observers, and only the playing item's failure should count; `PlayerManager.trackFailed()` then pauses, ends the server report and sets an error the UI shows. Without this, Now Playing claimed to be playing nothing.

**Keep NotificationCenter tokens for per-item observers and remove them.** Discarding the token left an observer behind for every queued track. Tokens live in `itemEndObservers` and `itemFailureObservers` and are removed when items leave the queue.

**Local files have no server runtime.** Durations of downloaded tracks are read with `AVURLAsset.load(.duration)`; the seek bar divides by the duration, so a zero freezes it. Format and bitrate of a download are likewise read from the file (`CMFormatDescriptionGetMediaSubType`, `estimatedDataRate`), not taken from whatever default started playback.

**A converted stream that gets no answer is asked for again after 8 s.** AVPlayer has no timeout of its own to set: an HLS request that goes nowhere waits for the system's request timeout (about a minute) and then fails the item. `PlayerManager.watchStart` therefore makes the playing converted item (`/universal`) again, from the same point, when 8 s after Play it is neither ready nor has logged any access (`accessLog()` empty: no response at all); up to three times, then AVPlayer is left to it (a slow server, not a dead request). Direct streams and files are left to AVPlayer. Unverified on a device.

**Guard late lock-screen artwork by track.** `NowPlayingController.update(track:artworkRequest:)` swaps in the real cover when it arrives and checks the title so a late image cannot land on the wrong track. Offline, it reads the album's saved cover (`DownloadPaths.savedCover`) before trying the cache or the network.

**Skip controls must be disabled in the remote command centre too.** In Maniac Mode `NowPlayingController.setSkipControlsEnabled(false)` disables next, previous, skip and scrub for the lock screen, headphones and CarPlay, as well as hiding the in-app buttons.

**Volume normalisation uses the server's `NormalizationGain`.** The player volume is `10^(gain/20)` capped at 1, and the field must be requested in the track list's `Fields`. Downloaded files carry no gain on iOS and play at full volume.

**The system Now Playing controls replaced a custom Live Activity.** A custom Dynamic Island activity looked poor beside iOS's own player and was removed; the lock screen, Control Centre and Dynamic Island are all fed by `NowPlayingController`.

**Give play/pause buttons a fixed frame.** The pause and play symbols differ in size, so a button sized by its symbol shifts everything beside and below it when the symbol swaps.

### Downloads

**Downloads cards must ask for card-sized art, not a thumbnail.** `DownloadManager.artRequest(for:size:)` returns the 600 px cover saved with the download (it works offline) and falls back to a 600 px server request; only requests of `thumbnailSize` (200) or less, such as the 40 pt "downloading" rows, come from the server at that size. After the redesign the cards are about 170 pt wide (roughly 500 px on a phone), and the old fixed 100 px request looked blurry. Kotlin sizes the request from the card width (`artPixels`) and prefers `coverPath`.

**URLSession deletes the temporary file when `didFinishDownloadingTo` returns.** Move the file synchronously inside the delegate callback before hopping to the main actor; otherwise the album is marked complete with no files on disk.

**Use one background `URLSession` per process.** `DownloadSessionDelegate.shared` owns it with the identifier `<bundle id>.downloads` and falls back to a default session when there is no bundle ID, as under `swift test`. The iOS `AppDelegate` must forward `handleEventsForBackgroundURLSession` to `DownloadManager.handleBackgroundEvents`.

**Each task must carry everything needed to finish without the app's state.** `taskDescription` holds a JSON `DownloadTaskInfo`, so the delegate can move a file to its final path after a background relaunch when no `DownloadManager` exists yet. On init the manager re-adopts running tasks (`restoreInFlightDownloads`). Non-2xx responses are not saved.

**A force-quit cancels background tasks and delivers resume data on the next launch.** iOS marks these with `NSURLErrorBackgroundTaskCancelledReasonKey`; a cancel with no reason key is the user's own Cancel and must not be retried. Interrupted tracks retry up to `maxRetries`, continuing from resume data when there is some. This was unverified on a device.

**Resuming needs Range support.** Direct-play URLs (`stream.<ext>?static=true`) should support it; transcoded `/universal` streams restart from zero.

**Downloads are always a file AVPlayer plays.** `AudioFormat.downloadFormat` keeps "Original (as served)" for MP3, AAC, ALAC, FLAC and WAV, and `StreamURLBuilder.downloadURL` fetches the original file when it already is the chosen format in a container the saved extension describes (MP4-family files are saved as .m4a). Opus is saved in Ogg, which AVFoundation doesn't read, so an Opus original (or the old Opus preference, no longer offered on iOS and Mac) downloads as FLAC, as Android does for formats its player can't decode; AIFF and FLAC-in-Ogg are converted to WAV and FLAC. Downloads convert over plain HTTP, which URLSession takes. Opus files downloaded before this are not found and replaced (Android does that).

**Keep paused-download state outside `DownloadPaths.rootDir`.** Any folder with files under the root counts as a downloaded album, so resume points live in `Application Support/PausedDownloads/`. `restorePausedDownloads` and `restoreFailedDownloads` must both run before `refreshDownloaded`.

**Ignore late cancel notices.** The delegate's `onCancel` passes the task ID and is ignored unless it matches the current task; otherwise a late notice after Pause then Resume untracks the new task. Similarly, `cancelledAlbums` makes a track that finishes just after Cancel get deleted on arrival.

**Downloaded state comes from the disk, with exceptions for work in progress.** `DownloadManager.refreshDownloaded()` rebuilds the set of completed albums from folders, but an album still downloading, paused or failed must not count as downloaded even though its folder has files. Cancel deletes the album's files for the same reason.

**A track with no stream URL must fail the album.** Otherwise the album waits forever. Failed albums stay listed with Retry, which downloads only the tracks missing on disk; `DownloadPaths.trackExists` ignores the extension in case the default format changed.

**Track numbers are not unique within an album.** Albums tagged with disc numbers repeat track numbers per disc, so files use `JellyfinTrack.fileNumber` (disc two, track one is 201). Untagged albums can have every track numbered zero, so `JellyfinTrack.fileNumbers(for:)` renumbers in play order when the numbers are not all different. Saved titles keyed by number collided in both cases before these fixes.

**Per-request settings control mobile data.** "Download over mobile data" (default off; a saved choice is kept) is applied with `allowsExpensiveNetworkAccess` on each request; the background session then holds the task until Wi‑Fi, and the Downloads tab and the album and playlist pages show "Waiting for Wi‑Fi" (`DownloadNetworkRule`). A request can't be changed in place and resume data keeps the old request, so switching the setting makes tasks with the other choice again from the start of the song (`mobileDataSettingChanged`). A task that ends with `networkUnavailableReason` expensive or constrained is made again without counting as a retry. Android does the same through `DownloadManager.mayDownload` and a WorkManager unmetered constraint; the desktop never reports a metered network and hides the switch, and the Mac hides the two mobile-data rows and the Playback footer's mobile-data sentence the same way (`SettingsText.showsMobileData`). Pausing downloads in Low Power Mode is not implemented.

**Tests must never touch the real downloads folder.** Set `DownloadPaths.rootDirOverride` to a temporary directory; the real root is the App Group container and tests delete their root on teardown.

**Avoid `@Relationship` cycles in SwiftData.** `DownloadTask` has no relationship to `DownloadedAlbum`; query by an `albumID` predicate instead.

### Widget, Siri and App Intents

**The widget must not link the player.** It depends only on the small `TetsubiWidgetData` library; the app's `WidgetSnapshotWriter` writes `Widget/nowplaying.json` and an art JPEG into the App Group (throttled to once a second) and then reloads the timeline.

**Widget buttons are `AudioPlaybackIntent`s that run in the app.** `Tetsubi-Widget/PlaybackIntents.swift` is therefore compiled into both the widget and the app target (see `project.yml`). With the app killed, Play replays the album the widget shows.

**A widget cannot tick by itself.** While paused, the "Ends" time keeps up through minute-by-minute timeline entries for an hour; if the app is killed while playing, the widget shows Play and only the duration once `playingUntil` has passed.

**On an iPhone the medium widget's times take two lines.** On one line ("Duration: …   Ends: …") the finish time was cut off; `WidgetDisplay.MediumStyle.phone` also steps the type down so five lines and the buttons fit the iPhone SE's 321 × 148 pt widget. The iPad keeps one line.

**The widget bundles its own copies of the fonts.** The extension lists the four DEKIRU Sans files as resources and under `UIAppFonts`, because it does not load the package's font registration.

**Use App Intents for Siri, not SiriKit.** `INPlayMediaIntent` needs the Siri entitlement and an Intents extension; `AudioPlaybackIntent`s in `Tetsubi-iOS/Siri/PlayAlbumIntents.swift` start music without opening the app.

**Siri only knows the names of suggested entities.** `updateAppShortcutParameters()` runs at launch with recently played and favourite albums; any other album goes through the "Which album?" search. Album and playlist phrases have the same shape and Siri may confuse them (unverified).

**Siri phrases need `CFBundleDisplayName`.** Without it the home-screen label and the spoken app name were the build's target name. `INAlternativeAppNames` adds "Jellyfin" as a second name.

**Intents and CarPlay can launch the app with no phone UI.** `AppSession.shared` owns the API client, player and download manager for this reason; they must not be `@State` in a view.

### CarPlay

**CarPlay audio apps cannot use `CPSearchTemplate`.** There is no search tab. Lists are capped at `CPListTemplate.maximumItemCount`.

**The CarPlay scene must be declared and multiple scenes enabled.** `CPTemplateApplicationSceneSessionRoleApplication` is in the scene manifest in `project.yml` and `UIApplicationSupportsMultipleScenes` is true. Scene delegate class names use `$(PRODUCT_MODULE_NAME)`, so renaming the target needs no change there.

**Test CarPlay in the simulator, where it is offered.** In the older Simulator app it is under I/O, External Displays, CarPlay. Xcode 27 replaces that app with Device Hub, whose Device menu has a CarPlay Simulator item; on the development Mac it was disabled for iOS 26 and iOS 27 simulators and for a real iPhone, for a reason not yet found. CarPlay has since been used in a real car.

**CarPlay's light or dark appearance is the car's choice, not the phone's.** The templates are drawn by the system and follow CarPlay's own Appearance setting (Automatic or Always Dark), whatever the iPhone is set to. `UIUserInterfaceStyle: Dark` is set for the whole iOS app in `project.yml`; whether CarPlay's templates follow it is unverified.

**CarPlay's Now Playing screen cannot show extra text.** `CPNowPlayingTemplate` shows only the title, artist, album and artwork from `MPNowPlayingInfoCenter`. Anything else, such as the album's duration or finish time, would have to be folded into one of those fields, which also changes the lock screen.

**The queue is Now Playing's "Up Next" button, titled "Queue".** `CarPlayQueueScreen` sets `upNextTitle`, enables the button only while something follows the playing track, and pushes a `CPListTemplate` built by `CarPlayQueueList` (pure, tested): the same entries as the phone's queue screen (after the playing track, play order, no Repeat All wrap), a section per album or playlist with "Album · Artist" as the header and the group's time as the header subtitle (the iOS 15 section initialiser), rows with "artist · 3:45" as detail (artist only when not the album's); shuffled, one "Shuffled" section with "artist · album". `maximumItemCount` counts items across all sections, and `maximumSectionCount` sections; past either, the last shown row is "…and N more". It follows the queue through `withObservationTracking` while CarPlay is connected and stops redrawing once the list is popped. A tap skips to the entry and pops back to Now Playing; in Maniac Mode the rows have no handler and a first section holds the read-only note. CarPlay list items have no secondary action (no long press, swipe or context menu), so CarPlay has no Play Next / Add to Queue: Play there replaces the queue.

### SwiftUI layout and navigation

**Tab/TabSection selection must stay in the `ShellItem` binding (iPad).** The iPad's sidebar `TabView` (the Mac has its own shell, `MacShell`) selects a `ShellItem` (`.tab` or `.playlist`), and `shellSelection` turns a playlist pick into "open it on Library's stack and keep Library selected". Giving a `Tab` or `TabSection` item a different selection type, or a second `@State` for the selected tab, made the sidebar and the content disagree (a playlist row stayed highlighted, or the tab did not change). Keep every `Tab(value:)` a `ShellItem` and all navigation in `AppRootView`'s `selectedTab` and `paths`.

**A page with its own `PageHeader` hides the native bar, and a hidden bar takes the swipe-back gesture with it.** `ownsItsHeader()` hides the iOS navigation bar (`.toolbar(.hidden, for: .navigationBar)`), and for pushed pages (`isDetail`) adds `PopGestureEnabler`, which gives `interactivePopGestureRecognizer` a delegate of our own (the system's refuses to begin while the bar is hidden). That delegate is one `PopGestureDelegate` per navigation controller, kept by the controller as an associated object and installed by the first pushed page to appear; it allows the swipe only with more than one page on the stack. It must not be a page's own object: the recognizer holds its delegate weakly, so once that page was popped the recognizer had no delegate at all and, still enabled, could begin a pop on a tab's root page, which leaves a navigation controller that ignores pushes until the app is restarted. Don't put the system's delegate back either. On the Mac a pushed page uses `.navigationBarBackButtonHidden(true)`: hiding `.windowToolbar` instead removed the traffic lights and the sidebar button too. Every page now draws its own header (Album, Playlist, Artist, Settings and the Equaliser included), so none keeps the native bar.

**One `LazyVGrid` cannot span columns, so a page that mixes cards and rows uses sections.** Search puts `CardGridContent` (cards) and `ListGridContent` (rows, two columns from 700 pt) in one `ScrollView` with `SectionHeader`s between them. `CardGrid` and `ListGrid` scroll on their own and take `header` / `footer` for what sits above and below.

**Page controls go inline from 720 pt of window width, not pane width.** `windowWidth` is set at the root beside `windowWidthClass`; narrower windows get one "Sort & view" button and sheet. A Mac window of 800 pt with the rail therefore still shows the inline controls.

**Detail pages and Settings share one two-pane rule.** `DetailLayout.isTwoPane(windowClass:paneWidth:)`: expanded windows always, medium ones once the pane beside the rail or sidebar is 900 pt wide, compact never (Kotlin's `DetailPage` rule). Album, Playlist and Artist use `DetailPage` (info pane 320 on the left, list right; stacked art up to 260, 320 on medium); Settings uses the same rule for its split view (categories 240 left, `SettingsCategory`, the chosen one remembered under `settings.category`; Equaliser a section of Playback on wide, a pushed page on compact). Updates is Android and Linux only, so Swift Settings has six categories. A tap target and a ⋯ menu in one `ListRow` must be siblings (`ListRow` puts only the content in the `Button`), or the Menu inside a Button label swallows or double-fires taps.

**A temporary launch hook must not discover or sign in anywhere but the demo server.** A "show the sign-in screen" hook also ran `ServerDiscovery` and, with one server found, picked it and started a Quick Connect request on it. Skip discovery for such checks, and sign in only with the demo account.

**Xcode 27 has no Simulator app, so `xcrun simctl` cannot tap.** For checks on simulators a temporary launch hook (environment variables passed with `SIMCTL_CHILD_`) signs in and picks the tab; remove it before committing. Screenshots with `xcrun simctl io <udid> screenshot`. A shell call keeps no environment from the last one, so export the variables in the same command that launches.

**Rotating an iPad simulator, and opening its sidebar, goes through Device Hub.** `requestGeometryUpdate` fails there ("windowing mode does not allow programmatic changes"). Select the iPad in Device Hub's list, then use the rotate button under the device (or Device > Enter Resize Mode); the sidebar toggle is tappable in the same window. Landscape iPad shows the sidebar by default; its toggle gives the top tab bar.

**Never wrap the root view in a `NavigationStack`.** An extra stack around `AppRootView` made every tab's own stack lose its bar, including titles, toolbars and the search field.

**Declare the album `navigationDestination` on every tab's stack.** A stack without `AlbumDestination` broke album links elsewhere after that tab had been visited.

**`NavigationStack` paints an opaque background over an outer theme.** Apply `.appTheme()` to the content inside each stack and to pushed destinations. The sign-in screen dropped its stack entirely so the background picture shows.

**Use `.searchable` for search fields.** A `TextField` in `ToolbarItem(.principal)` could not be tapped to focus on iOS.

**List rows need `.listRowBackground(Color.clear)`.** `.scrollContentBackground(.hidden)` alone still leaves black rows; one list (Artists) had to become a `ScrollView` with a `LazyVStack` because the `List` kept its black background.

**Do not replace a scrolling list with a spinner on reload.** It resets the scroll position. Show the spinner on the first load only, and replace data only when it has changed.

**Do not put the A to Z strip beside a `LazyVGrid` in an `HStack`.** It squeezed the grid to one column. Overlay the strip and reserve `AlphaIndexBar.width` of trailing padding.

**Present Now Playing from one sheet at the app root.** `PlayerManager.isNowPlayingPresented` drives a single `.sheet` in `AppRootView`. There is one mini-player bar per tab on iOS before 26.1, so a sheet on the bar would mean several sheets competing. On iPad it is a full-screen cover instead (`NowPlayingPresentation`): an iPad sheet is a form about 580 pt wide, under the 600 pt the two columns need, so they never showed there. It is closed with its chevron button (no swipe down). iPhone, even a Max on its side (regular width), and the Mac keep the sheet.

**`tabViewBottomAccessory(isEnabled:)` needs iOS 26.1.** Guard it with `#available(iOS 26.1, *)`; older systems and macOS use a `safeAreaInset` capsule on each tab.

**Draw full-bleed backgrounds as a clipped overlay.** An aspect-filled image placed directly in the layout widens it; `AppBackgroundView` draws on `Color.clear.overlay { … }.clipped()`.

**`TimelineView(.animation)` runs at full refresh rate forever.** One loading outline left on screen kept an idle Mac at about 40% CPU. `LoadingOutline` is limited to 30 frames a second and stops after `animationLimit`.

**Static stored properties are not allowed in generic types.** When `AuthenticatedImage` became generic, its decoder had to move to a file-level function.

**Decode and downsample images off the main thread and cap the cache by cost.** `AuthenticatedImage` downsamples with ImageIO and `ImageDataCache` has a `totalCostLimit`; a count limit alone could let 200 large covers reach about 1 GB.

**A bare Space keyboard shortcut blocks typing spaces.** The Mac's Play/Pause menu item uses Command-P because a Space shortcut would stop spaces being typed in Search.

**Some modifiers are iOS-only in shared views.** `navigationBarTitleDisplayMode` and `toolbarBackground` for the navigation bar need `#if os(iOS)` so `JellyfinMusicCore` compiles for macOS.

**`UILaunchScreen` allows only a colour and one centred image.** The launch screen is a storyboard (`Tetsubi-iOS/LaunchScreen.storyboard`) so the background picture can fill the screen.

**A very large launch image shows black.** The full-size background was too big for iOS to draw at launch, so the storyboard uses a smaller `LaunchPicture`. iOS caches the launch render even across uninstalls; restart the simulator or phone to see a change.

### Mac specifics

**macOS ignores `dynamicTypeSize` for custom fonts and `@ScaledMetric`.** `Font.custom(relativeTo:)` does not scale on the Mac, so `Views/UIScale.swift` provides an app-wide factor measured from the window size (1.0 to 1.6) that `Font.plex` and the main fixed sizes multiply by. iOS always uses 1.0.

**Use the login keychain on the Mac, not the data protection keychain.** The data protection keychain needs a provisioning profile on macOS; without one every save failed with -34018, so the login and device ID were never kept, each request used a new device ID and Quick Connect polling failed. `KeychainManager` sets `useDataProtectionKeychain` to false on macOS.

**Mac keychain items need `kSecAttrService`.** Items are labelled with the bundle ID; unlabelled items collided with the test runner's (-25299) and with any other program using the same account names.

**On iOS, fall back to the app's own keychain when the shared access group fails.** `KeychainManager` tries the shared group first and falls back when unentitled (-34018), logging if both fail.

**The sandboxed Mac app needs `com.apple.security.network.server` to receive UDP replies.** Without it server discovery's replies were denied (`deny network-inbound` in the log).

**Use a single `Window`, not a `WindowGroup`.** A second window would mean a second player. The app quits when its window closes, because playback belongs to the window.

**The ad-hoc-signed Mac dev build asks for the login keychain password.** Saving the login to the login keychain from an ad-hoc-signed build (the `codesign -s -` dev build) raises a system password prompt. Click Deny; never type the user's password. Without the saved login the app still signs in for the session, and the simulators (no keychain prompt) are the place for real-data checks.

**Mac `List`s ignore `contentMargins`.** The grid and list pages fill the pane under `CardGrid` / `ListGrid`; Settings and the Equaliser are no longer a `Form` but `SettingsGroup` rows in a `ScrollView`, so the Mac Form quirks (loose columns, `.formStyle(.grouped)`) are gone. `ReadableWidth` was deleted. A `Toggle` in a custom row needs `.toggleStyle(.switch)` on the Mac (the default there is a checkbox).

**The Mac route picker needs the player.** `AVRoutePickerView` on macOS must be given `PlayerManager.outputPlayer` to route this app's audio.

**The first network lookup from a new Mac binary can fail.** The macOS local network privacy check can make the very first address lookup fail.

**A sheet on the Mac keeps a narrow default width unless it is told to fit its content.** The Now Playing sheet stayed about 470 pt wide whatever `.frame(idealWidth:)` said. Adding `.presentationSizing(.fitted)` (macOS 15 and later) makes the sheet take the ideal size; `NowPlayingView.nowPlayingSheetFrame()` does this, opening wide only when the main window has room (`NowPlayingLayout.macSheetIdealWidth` / `macSheetIdealHeight`, fed by `UIScale.windowWidth` and `windowHeight`; wide only when the window leaves at least 700 pt). The sheet is held at exactly that size (`NowPlayingLayout.macSheetSize`, an exact `frame(width:height:)`), recomputed as the window is resized. With a minimum, ideal and maximum instead, an open sheet only shrank with the window: it stayed two columns down to 600 pt with the queue squeezed to a sliver, and never grew back when the window was widened. It showed once the sheet stopped being rebuilt at 600 pt (see "The Mac has one navigation shell"). Checked in the running Mac app: the open sheet follows the window both ways.

**Now Playing picks its columns from the width it is shown at, with no scaling.** `NowPlayingLayout.usesTwoColumns(width:isPhone:)` is `WindowWidthClass.resolve(...).isWide`: two columns from 600 pt, never on an iPhone (a Max on its side stays one column). The old 640 x 520 rule and `NowPlayingView`'s own scale (`s`, 1.0 to 1.6) are gone; sizes are plain points (cover up to 300 on one column, 420 on two, left column 46% of the width between 360 and 560). The width is measured from the Now Playing view itself (the sheet or cover), not the window, so a Mac sheet that opens narrow (460) is one column. One column puts close and ⋯ on top, then a `List` (player row, then the queue) so rows can be dragged and swiped; two columns put the player (with the top bar) on the left and the queue in a surface panel on the right with its heading pinned. The playing track stays pinned first in the queue, on the pink band.

**Space plays and pauses on the Mac through a key monitor, not a menu shortcut.** A bare Space menu shortcut would also take the spaces typed in Search and the playlist name field. `SpaceKeyMonitor` watches `keyDown` and acts only when no text field or focused button has the keyboard (`SpaceKeyRule`, which is tested). ⌘P in the Playback menu still works.

**Interactive glass makes a Mac button bar appear to move.** `.glassEffect(.regular.interactive())` squashes the whole capsule under the pointer on every click. The Mac's playback bar uses plain `.regular`. Its progress line also keeps its space when the track length is unknown, so the bar never changes height while skipping.

**The Mac window goes down to 360 × 480 and the layout follows its width, not the platform.** `WindowWidthClass` (compact under 600 pt, medium 600 to 1023, expanded 1024 and up) is tracked live from the window by `followsWindowWidth` in `AppRootView`; it sets the `windowWidthClass` and `windowWidth` environment values (margins, gutters, card density) and chooses between the sidebar, the rail and the compact bar. The Kotlin apps use the same 600 rule (`isWide(windowWidth)`).

**The Mac has one navigation shell at every window width (`MacShell`), not a `TabView`.** The system's tab view cannot serve a narrow Mac window: `ToolbarPlacement.tabBar` is not available on macOS, a narrow `TabView` puts its tabs on top and, at about 360 pt, inside a `>>` overflow menu, and the sidebar of a `.sidebarAdaptable` one cannot be hidden (no visibility API before `defaultTabBarPlacement` in the 27 systems, no `NSSplitViewController` behind it, and `.toolbar(removing: .sidebarToggle)` leaves the toggle). Switching between a `TabView` and something else at 600 pt gave the tabs two identities, so crossing 600 pt rebuilt every page (scroll position, Search's text and loaded detail pages were lost; only the selection and the navigation paths, which live in `AppRootView`, survived). So `MacShell` is an `HStack` of our own rail (medium, 80) or sidebar (expanded, 240; `MacSidebar.swift`) and then the tabs, with `CompactTabBar` docked under it by `safeAreaInset(.bottom)` in compact (`compactTabBarOnMac`). The rail or sidebar is a `switch` in front of the tabs, so the tabs keep their place in the view tree whatever the width; that inset is likewise always applied with only its content depending on the width, because wrapping what hangs off the shell (the Now Playing sheet, the playlist and queue prompts) in an `if compact { … } else { … }` dismissed and rebuilt it. Checked running: scroll position, typed search text and a pushed page survive 1100 → 800 → 500 → 1100 with no request to the server, and a window remembered narrow loads Home once at launch (the window is first laid out at its default 1100 pt and only then given its remembered size, which used to build the wide shell first). A grid that changes its column count keeps its place only roughly: about a row is lost per round trip.

**The Mac's tabs stay built in a `ZStack`; a page that reloads on appearing needs `onTabSelected`.** Each tab is built the first time it is selected (launch loads Home only) and then kept; the others sit at opacity 0, not hit-testable, hidden from accessibility, disabled (so a hidden Search field gives up the keyboard) and under the selected one. Since pages draw their own headers (`ownsItsHeader`) nothing of a hidden tab shows in the window's bar; an older attempt leaked Search's toolbar field into other tabs. The cost is that `onAppear` and `.task` run once per tab on the Mac, where the system's `TabView` runs them on every switch, and pages relied on that to reload. `MacShell` sets the `isSelectedTab` environment value and such a page adds `.onTabSelected { … }` beside its `.task` / `onAppear` (Home, Library and its tabs, Downloads, Settings, Recently played, Album and Playlist pages do); it never fires on iPhone and iPad. A page pushed by a value that can be swapped in place needs its own identity too: the sidebar replaces Library's one playlist page with another, and without `.id(playlist.id)` on the destination the page kept the first playlist's view model.

**The Mac docks one mini player under the tabs, not one per navigation stack.** `MacShell` puts `DockedMiniPlayer` in a `VStack` below the tabs' `ZStack`, so it is a sibling of the navigation stacks and nothing pushed inside one can cover it (`nowPlayingInset` does nothing on the Mac; iPad still insets one per stack). Before, each stack had its own as a `safeAreaInset`, and in the system sidebar layout it had been seen to vanish once an Album page was pushed; that was not reproduced or explained before the structure changed. With no window toolbar from a `TabView` the Mac has a plain title bar (no sidebar toggle); the shell starts below it, so nothing slides under the traffic lights.

**The Mac remembers its window size and position through AppKit's autosave** (`NSWindow Frame main` in the app's defaults, written by SwiftUI for the single `Window`), so no code of our own is involved. It flushes a moment after a resize. A dev build shares the installed app's bundle ID, defaults and login, so back up `defaults export gg.dekiru.musicplayer.macos` before testing a window change, and ad-hoc sign it (`codesign -s -`) or launchd will refuse to start it. To look at the shell while the installed app is in use, build with a throwaway `PRODUCT_BUNDLE_IDENTIFIER` on the `xcodebuild` command line and sign ad hoc with the app's entitlements (`--entitlements Tetsubi-macOS/Tetsubi-macOS.entitlements`): the sandbox then gives that build its own container and defaults, and with a temporary hook that starts it on a stand-in local server instead of restoring the login it never touches the Keychain (Settings reads it, so stay off that tab). Delete its folder in `~/Library/Containers` afterwards.

**Mac builds can be installed by copying the app to Applications, but a running copy may refuse to quit** (an open sheet can cancel the quit request). Quit it by hand or end the process first, then relaunch; the signed-in session lives in the Keychain and is kept.

## Listening queue

Both platforms, same rules; iOS is the spec. The pure parts are `PlayQueue`, `PlayQueueStore`, `PlayQueueController` and `QueueEditor` (Swift `JellyfinMusicCore/Audio/`, Kotlin `playback/`), all unit-tested.

**The model.** A queue is a list of entries in queue order plus a play order (the same while shuffle is off). Each entry has its own entry id (the same track can be queued twice), its track's metadata, and the group it was queued from (album, playlist, or single songs: id, kind, title, artist, art). Entries added by one replace, Play Next or Add to Queue share a batch id; a run of consecutive entries from one batch is a "display group" (an album header in the queue screen). Play Next goes after the current group, not after the current track (straight after the current track while shuffled). Shuffle covers the whole queue and turning it off restores the queue order, current track kept. Repeat All loops the whole queue.

**The saved file.** `PlayQueue/queue.json` in the app's own storage (Application Support on Apple), versioned JSON with the server and user it belongs to and each track's codec. Saved on every change (debounced), every 10 s while playing, on pause and on going to the background; restored paused at sign-in only for the same server and user; removed on sign-out. A restored queue opens no stream until Play (see "Starting a track" below). A bad file is repaired or ignored. No stream URLs or file paths are saved (they change between launches): streams and downloads are found again by track id. Entries that can't play on restore (offline and not downloaded) are skipped.

**Engines sync by entry id, never by index.** Indexes shift after every edit. The players (AVQueuePlayer; Media3 and mpv) are told only what changed: a new current entry loads (`load`), anything else replaces what follows the playing item (`replaceAfterCurrent`), so the preloaded next track survives and albums join gaplessly. Converted-stream offsets, reconnects, Cast and the lock-screen/Auto queue all key on entry ids.

**Cast gets a window.** A queue of up to 26 entries goes to the receiver whole; a longer one as 5 behind, the playing one and 20 ahead, moved along as it plays (`CastWindow`). The receiver's own Repeat All would only go round the window, so the app drives the wrap.

**Maniac Mode.** The queue still plays on into the next album; only Add to Queue (at the end) and Play replacing the queue are allowed. Play Next is hidden everywhere (every album, playlist, song, card and artist menu, and the Play prompt) and refused by the controller too (`PlayQueue.canEdit(.playNext)`, silently, no notice); the menus read the flag from the player's observable state, so they follow it live, and turning Maniac Mode off brings it back. Moving, removing, clearing, skipping, shuffle and repeat are refused by the controller, not just hidden (`PlayQueue.canEdit`). Turning it on switches shuffle and repeat off. The queue screen is read-only with the note "Maniac Mode: the queue plays in order."

**The Play prompt.** Pressing Play or Shuffle on an album or playlist, or tapping a song in one, asks Replace queue / Play Next / Add to Queue / Cancel (no Play Next in Maniac Mode) only when an upcoming entry belongs to another batch (`PlayQueue.needsPlayPrompt`); otherwise Play replaces as it always did. From a tapped song, Play Next and Add to Queue queue just that song; from Shuffle they leave the shuffle setting alone. "Now playing" on the album or playlist that's already playing just opens Now Playing. CarPlay, Android Auto, Siri/Assistant and the widgets never ask: they call the player directly and replace.

**The queue screen** (Now Playing's list) shows the playing entry pinned at the top, then what follows it in play order without the Repeat All wrap; played entries aren't shown. `QueueEditor` turns list drags into `move(entryIds:toIndex:)`: positions count from after the current entry, and a dragged album header moves its whole group and snaps to a group boundary. On Apple, Now Playing's single column is one `List` (not a `ScrollView`), so rows can be dragged (long press on iOS) and swiped; any button added to its top row needs an explicit button style, or a tap anywhere in the row triggers it.

**Starting a track: nothing opens before Play, a spinner until sound, no accidental pause.** Just after launch the route to the server (a VPN such as Tailscale, Wi‑Fi coming up) may not carry the very first request: a restored converted stream was opened at launch, its request never reached the server and the phone waited out the 30 s read timeout, while Play presses toggled play/pause with nothing to show for it. Now a queue loaded paused (a restored one, or one that ends or loses its playing entry while paused) is held without opening anything: Media3 has the items unprepared (`PlayerEngine.cue`; the session is set to show its notification for an idle player, so the lock screen still shows the track), mpv has them appended but no file started, and `PlayerManager` makes no `AVPlayerItem` (`deferredLoad`). Now Playing, the bar, the widget and the lock screen show the track and point from the queue. The first Play (a skip, or Play from the notification, car or widget too) opens it there: a converted stream as the stream started at that point (`StartTimeTicks`), a direct stream or file with a seek; a seek before Play just moves the held point. Nothing is reported to the server until Play. While the track is loading after Play, a skip, a seek or a reconnect (Media3 buffering with play-when-ready or a reconnect waiting; mpv's `core-idle` while unpaused; AVPlayer `.waitingToPlayAtSpecifiedRate`, or a restored item waiting to reach its point) the controller's `isStarting` is true and the Play/Pause button in Now Playing, the bar and the Android widget shows a small spinner in the same space. Presses (`togglePlayPause`: the app's buttons, the widget, the Mac's space bar, headphone toggles on Apple) are ignored only in the first 10 s since Play, a skip or a seek (`ignoresPlayPause`), so an impatient press can't pause what's about to play. After 10 s of starting, or while a stream that had already played reconnects (Android's reconnect wait) or a start has been retried (the iOS watchdog), a press pauses and ends the tries; Play then carries on from the held point. A stall long after Play isn't a start, so presses pause then too. An explicit Pause (the system notification, which Media3 shows as Pause while buffering, or the lock screen's Pause on Apple) always pauses.

**Queue additions apply in tap order.** Queueing a streamed album fetches its tracks first, so two quick Play Next / Add to Queue taps used to land in the order their fetches finished. Each add now takes a turn when tapped (`QueueAddOrder` in `PlayerManager`); when its tracks arrive it waits until every earlier turn has been placed or dropped. A failed fetch drops its turn and shows its notice at once, without holding up later adds. Adds that need no fetch (downloads, playlists, songs) take a turn too, so they don't jump ahead of a pending album. Play (replacing the queue) is a clean start: it drops every outstanding add without a notice (their tracks are ignored when they arrive, a failure shows nothing) and takes a turn itself, so adds tapped after it wait for the replace and land in the new queue. A later Play also supersedes an earlier one whose tracks haven't arrived.

## Jellyfin server and API

Checked against Jellyfin 12.4.0. Verify any new endpoint against a live server rather than from memory: Jellyfin answers plausible-looking but wrong paths with a quiet 404 or 401.

### Authentication

**Every request needs the `Authorization: MediaBrowser` header.** The value is `MediaBrowser Client="...", Device="...", DeviceId="...", Version="..."`, without `Token=` for the first sign-in calls and with it afterwards. `X-Emby-Token` alone is legacy and gave HTTP 400 on sign-in.

**The header must be plain ASCII.** A device name with a curly apostrophe produced HTTP 400 "Error processing request" on every call. `JellyfinAPI.headerSafe` (and the Kotlin `headerSafe`) straightens quotes, drops accents and removes emoji, double quotes and backslashes.

**The user ID is in `SessionInfo.UserId`, not at the top level.** Use `AuthenticationResponse.resolvedUserId`. An empty user ID makes every browse call hit `Users//Items` and return 404.

**Clear the saved login after changing auth or decoding code.** Old credentials persist in the simulator's keychain, and a stale empty user ID looks like a server fault.

**Restore the saved session at launch without a network call.** A failed re-authentication used to bounce the user to the sign-in screen; `Authenticator.makeAPI()` now rebuilds the client from saved values only.

**Quick Connect is three calls.** `POST /QuickConnect/Initiate` (no body, header without a token) returns `Code` and `Secret`; poll `GET /QuickConnect/Connect?secret=…` until `Authenticated` is true (404 means the secret expired); then `POST /Users/AuthenticateWithQuickConnect` with `{"Secret": …}` returns the token and user. Only a 401 means Quick Connect is switched off on the server.

**Quick Connect starts only when the user asks.** Each `Initiate` leaves a pending approval request on the server, so discovery (even with one server found), picking a server and Return in the address field only fill in the address. The "Use Quick Connect" button (or "Use Quick Connect instead" on the password form) starts it; editing or picking another address, switching to the password form and leaving the screen cancel it and drop the code (Kotlin `SignInModel`, `QuickConnectController.reset`; Swift `ServerConfigView` and `QuickConnectController.reset`, which also ignores a code that arrives after the cancel). The sign-in hint reads "Tap Use Quick Connect to get a code." (`SignInRules`).

**Give Quick Connect five minutes.** Polling runs every two seconds for 150 attempts on both apps; two minutes kept running out while switching devices to approve.

**Invalidate throwaway URLSessions.** Sign-in builds a temporary API client per request, every two seconds while Quick Connect polls; `JellyfinAPI.deinit` calls `finishTasksAndInvalidate()` so sessions do not pile up.

**Query-string auth must be spelled `ApiKey`.** On `/Audio/{id}/universal`, both `api_key` and `X-Emby-Token` return 401. On image requests, `api_key` is treated as a server-level API key rather than a user token and fails silently.

### Browsing

**Most item lists use an envelope with capitalised keys.** `/Items` responses are `{ "Items": […], "TotalRecordCount": n }`.

**`Items/Latest` returns a bare JSON array.** Decoding it as the envelope throws, and the Recently Added row stays silently empty.

**`Items/Latest` is recently added, not the whole library.** Use a full album query for anything that needs every album.

**`Items/Resume` only returns partly played items.** Recently Played queries audio items with `SortBy=DatePlayed` and groups them into albums.

**Test "has been played" with `UserData.PlayCount`.** A track played to completion has a play count of 1 while `DatePlayed` and `IsPlayed` can be nil. `Fields` must include `UserData`.

**De-duplicate Recently Played by album ID as well as by name and artist.** A split album whose tracks carry different artists appeared twice with the same ID, which crashed Android's Home row (duplicate list key).

**Items of type `Audio` used as albums carry a track ID.** `JellyfinAlbum.init(from:)` resolves them to `AlbumId` and the `Album` name.

**`ParentId` of a non-folder item is ignored.** `/Items?ParentId=<trackId>` returns the entire library, so always make sure an album ID really is a `MusicAlbum` ID. The track list also drops any track whose `AlbumId` is not the requested album.

**The track list is `GET /Items?ParentId={albumId}&UserId=…&IncludeItemTypes=Audio`.** Sort by `ParentIndexNumber,IndexNumber,SortName`. The path `/Users/{id}/Items/{albumId}/Items` does not exist.

**Tracks send `MediaSources` (an array), and there is no top-level codec list.** Keep the first entry and derive the codec, sample rate and bit depth from its audio entry in `MediaStreams`. Bitrate is `Bitrate` on the source, else `BitRate` on the audio stream.

**`PremiereDate` is a fractional-second ISO string.** A value such as `1994-10-31T00:00:00.0000000Z` defeats `ISO8601DateFormatter` with `.withInternetDateTime`. Slice the leading `yyyy-MM-dd` and parse that, and filter out year-one junk dates.

**The server cannot match "this month and day in any year".** On This Day fetches every album's ID, name and release date only (`EnableImages=false`, `EnableUserData=false`, `EnableTotalRecordCount=false`), matches on the device, then fetches just the matches in full. A release date is a calendar day: Swift holds it as midnight UTC, so its month and day are read with a UTC calendar (`DateFilterHelper.releaseCalendar`) while "today" uses the phone's time zone; reading both in the phone's zone showed the previous day's albums on a phone west of UTC. An album with only a year is 1 January at midnight UTC as well (`JellyfinAlbum.releaseDate`); built at local midnight it showed on 31 December, a year too old, east of UTC. Kotlin's `LocalDate` has no time zone and is unaffected.

**Album `SearchTerm` matches titles only.** Searching an artist's name finds no albums, so `AlbumSearch` also calls `/Artists/AlbumArtists?searchTerm=` and adds those artists' albums.

**Jellyfin has no "date favourited".** `FavoritesStore` records favourite times locally to order newest first; favourites made elsewhere follow in server order. Favourites are set with `POST` or `DELETE /UserFavoriteItems/{id}?userId=` and listed with `Filters=IsFavorite`.

**Untagged files come back with filename-style titles.** A title such as `01 - Artist - Song` is cleaned for display by `TrackTitle`.

**Multi-disc albums come in two forms.** Some libraries store each disc as a separate album named "… (Disc 1)" or "- CD 2", which `DiscGrouping.merge` shows as one entry; others are one album whose tracks carry `ParentIndexNumber`, which `DiscGrouping.byDiscNumber` splits under disc headings. Search results are not merged.

**Every track has its own `ImageTags.Primary`, even when it only shows the album cover.** To tell whether a track really has its own picture, compare blur hashes (`Fields=ImageBlurHashes` and `AlbumPrimaryImageTag`); `JellyfinTrack.hasOwnArt` is true only when they differ.

**The client and device names sent in the header appear on the server.** They show under Dashboard, Devices, and a fresh sign-in registers under the new name.

### Images and streams

**The image endpoint has no user prefix.** It is `/Items/{id}/Images/Primary`; the `/Users/{userId}/…` variant returns 404.

**Direct play is `/Audio/{id}/stream.<ext>?static=true`.** Use the file's own extension (its container), not the one of a format you would like. The older `/Users/{id}/Items/{id}/Stream` path returns 404.

**Transcoding is `/Audio/{id}/universal` and needs a full set of parameters.** `UserId`, `DeviceId`, `Container`, `TranscodingContainer` and `TranscodingProtocol` (plus `AudioCodec`) are required; without them it returns 401. The mobile-data cap adds `AudioBitRate` (and `MaxStreamingBitrate` for an AAC source); see "Give the server exactly one reason to convert".

**Report playback or play counts never change.** `POST /Sessions/Playing` and `/Sessions/Playing/Stopped` with `ItemId` and `PositionTicks`; without them Recently Played goes stale.

**Append to the server's base path.** A server behind a proxy at a sub-path such as `https://example.com/jellyfin` must keep that path on every API call, image and stream. The Swift client once replaced it; the fix was not checked against a real proxied server.

### Playlists

**`PlaylistItemId` is the track's ID.** A song listed twice in a playlist cannot be told apart by the Move and Remove calls. Edits therefore send the whole new order with `POST Playlists/{id}` and `{Ids}`, one call at a time, and reload on failure; rows are keyed by position.

**New playlists are created private.** Playlist downloads are stored by track ID with a manifest and reuse files from downloaded albums, fetching them again if that album is deleted.

### Server discovery and addresses

**Discovery is a UDP message to port 7359.** Send "Who is JellyfinServer?"; the reply is JSON with `Address`, `Id` and `Name`.

**Broadcast alone misses servers in Docker.** Docker bridge networking forwards a published UDP port only for packets addressed to the host, never broadcasts. `ServerDiscovery` therefore also sweeps: it sends the message directly to every address on each private network (cut to a /22 around the device). The sweep needs no Apple multicast entitlement.

**macOS refuses to send to 255.255.255.255 with several interfaces up.** Send to each interface's own broadcast address as well.

**A Docker server replies with its container address.** When the reply's address is a bare IP that is not the sender's, `preferredAddress` swaps in the sender's IP; hostnames are kept. With IPv6 switched on, Jellyfin can report `http://[::1]:8096`: Swift's `URLComponents.host` keeps the brackets (`[::1]`), so the IP check must strip them (it did not, and phones were offered the loopback address). Kotlin treats any host containing `:` as an IP.

**Stop the receive loop on a real socket error.** A failed `recvfrom` that was not a timeout once spun about four million times in 2.5 seconds.

**Be forgiving about typed addresses.** `ServerAddress.candidates(for:)` adds `http://` and tries Jellyfin's ports (8096, or 8920 for https); `resolve` accepts the first candidate whose `/System/Info/Public` looks like Jellyfin.

### Artist information

**MusicBrainz has rules and no biographies.** Requests need an identifying User-Agent, at least a second between them, and one retry on 503. The summary text comes from Wikipedia through the artist's Wikidata link, and the Wikipedia attribution (CC BY-SA) is required.

**Do not remember "not found" after a failed request.** `ArtistInfoClient` caches results for 30 days but remembers a miss only for the current run, and never when the request itself failed.

## Android

### Build and release

**AGP 9 changes the plugin set-up.** `:shared` uses the `com.android.kotlin.multiplatform.library` plugin with `kotlin { android { … } }`; it needs `androidResources { enable = true }` for Compose resources and `withHostTest {}` so `commonTest` also runs as Android host tests. `:androidApp` has no `kotlin-android` plugin because AGP 9 compiles Kotlin itself.

**List Compose libraries by coordinates.** The Compose plugin's `compose.runtime`-style shortcuts are deprecated.

**Code shared by Android and desktop goes in `jvmSharedMain`.** This source set (a `jvmShared` group in the default hierarchy template) holds the OkHttp engine, `java.text.Normalizer`, UUIDs and UDP sockets.

**`URLEncoder.encode(String, Charset)` needs API 33.** It crashed album pages on Android 8 to 12; use the form that takes the charset's name. It was found on an old emulator, not by the unit tests.

**minSdk is 27 because Android 8.0 has no FLAC decoder.** On an Android 8.0 emulator FLAC and ALAC played silently, so the minimum was raised to Android 8.1.

**R8 needs keep rules for classes it cannot see being used.** `Kotlin/androidApp/proguard-rules.pro` keeps `CastOptionsProvider` (named only in the manifest), Glance `ActionCallback` classes (created from their class names) and the app's kotlinx.serialization serializers. Libraries ship their own rules.

**Cast and MediaRouter bring in an old Fragment.** Release lint flags it because permission requests need Fragment 1.3 or later; a newer Fragment is pinned in the version catalog.

**The release signing key lives outside the repo.** `Kotlin/androidApp/build.gradle.kts` looks for `~/.android-keys/tetsubi-release.jks` (alias `tetsubi`) and reads the password from the macOS Keychain item "Tetsubi Android release key" (account `tetsubi-release`) or from `TETSUBI_KEYSTORE_PASSWORD`. Without them a release build is left unsigned. A lost key means no more updates, so back up both the file and the password.

**The Kotlin version lives in one place: `Kotlin/gradle.properties`.** `tetsubi.versionName` and `tetsubi.versionCode` feed the Android `versionName`/`versionCode`, the desktop `packageVersion` (`<name>.<code>`, e.g. 1.0.5, because jpackage wants three numbers) and the shared code: `:shared:generateAppVersion` writes `AppVersion.NAME`/`BUILD` into `shared/build/generated`, which `AppInfo.VERSION` (the server header, user agents) and `AppInfo.BUILD` read. Before this, `AppInfo.VERSION` said 0.1.0 while the APK said 1.0. `AppVersionTest` checks the generated values against the file.

### Update check and GitHub releases

**Android and Linux look for a newer release on GitHub; iOS and the Mac do not, on purpose.** The Apple builds are updated through the App Store. When the signed-in app opens (once per run, at most once in 24 hours; any HTTP answer counts as a look, no answer does not) it asks `https://api.github.com/repos/tetsubi-app/tetsubi/releases/latest`, sending only `Accept: application/vnd.github+json` and `User-Agent: Tetsubi/<name>.<code>`. If `tag_name` is newer than the running `<name>.<code>`, Home shows a banner with Download (opens `html_url` in the browser, only if it is an http(s) address, else the releases page), What's new (the release notes) and Skip this version. Nothing is downloaded and failures are silent (logged). Settings ▸ Updates has the switch, Check now (ignores the switch and the 24 hours, and clears a skip) and its result. Code: `shared/.../data/update/UpdateCheck.kt`; settings keys `checkForUpdates`, `skippedUpdateVersion`, `lastUpdateCheck`.

**Release tags are `v<versionName>.<versionCode>`, e.g. `v1.0.6`.** Tags are compared number by number after dropping the `v` and anything after the first character that is not a digit or a dot (`v1.1-beta` is 1.1); a missing part counts as 0. Raise `tetsubi.versionCode` before tagging, or people on the previous build are not told.

**A Google Play build must switch the check off.** Play updates its own installs, and its policies restrict apps that update outside it. Set `UpdateCheck.ENABLED_IN_THIS_BUILD` to false for such a build: no request is made, no banner shows and the Settings rows are hidden.

**Android can't seek in a FLAC written on the fly, so downloaded FLACs are repaired.** A track the server converts (`/universal`: ALAC downloaded as FLAC after a direct-ALAC failure on this build, a FLAC source with "ALAC" chosen, Opus or another unplayable source; ALAC used to be converted always) is written by ffmpeg to a pipe: STREAMINFO's total samples is 0 and there is no seek table. Media3's FlacExtractor then treats the file as unseekable and a seek restarts it at 0:00. `downloads/FlacRepair.kt` counts the samples (frame headers checked by CRC-8, CRC-16 and frame numbers) and writes the 36-bit total before the `.part` is renamed; a one-time background pass (`downloads.flacTotalsRepaired`) repairs older downloads. Only `.flac` files are repaired: an original ALAC `.m4a` (see "Downloads need the same rule") is the server's own file with a real seek map and is never touched. Streams the server converts are seeked by restarting them (`StartTimeTicks`), which needs the track's duration.

**A GitHub release needs the files attached.** Attach the signed release APK (`./gradlew :androidApp:assembleRelease`, see the signing item below) to the release; the banner only links to the release page. Linux packages (AppImage, deb, rpm) must be built on Linux, as jpackage only builds for the system it runs on: the `Linux release` GitHub workflow (`.github/workflows/linux-release.yml`) does it on Ubuntu 22.04 when a `v*` tag is pushed (create the release first, or the upload fails; it can be rerun by hand with the tag), starts the app once under a virtual display, and attaches the `.deb`, `.rpm`, `.AppImage` and `SHA256SUMS-linux.txt`. Built on a newer, rolling distro the packages would carry that system's newer libraries and might not start on Ubuntu or Debian.

**The desktop release build (ProGuard) needs a JDK from 17 to 25 that includes `jmods`.** ProGuard reads the Java library from the JDK's `jmods` folder, which JDK 24 and later builds may leave out (Temurin 25 and Android Studio's bundled JDK have none: every class, even `java.lang.Object`, comes out "can't find"), and ProGuard 7.8 can't read Java 26+ classes ("Unsupported version number [71.0]"). CI uses Temurin 21. ProGuard is currently switched off for the desktop (`desktopApp/build.gradle.kts`): the shrunk 1.0.6 Linux packages couldn't reach the server, so turn it back on only after testing on Linux. The desktop code is compiled for Java 17 whatever JDK builds it (`jvmTarget` in `shared` and `desktopApp`), so the JDK only changes what runs the build. `desktopApp/proguard-rules.pro` lists OkHttp's optional TLS and native-image classes, whose absence otherwise stops ProGuard.

**The Android build only asks the macOS Keychain on a Mac that has the release key.** `androidApp/build.gradle.kts` runs while the project is configured, so a `security` call on Linux or CI would stop every build, the desktop ones included.

**A debug install must be removed before installing a release build.** The signatures differ, and uninstalling wipes the app's downloads.

**Set `allowBackup="false"`.** The login is encrypted with a key in the Android Keystore, which cannot move to another device. `AndroidSecretStore` uses an AES-256-GCM Keystore key with a private SharedPreferences file because EncryptedSharedPreferences is deprecated.

**Declare `configChanges` on the activity.** Without it, rotating the device restarts the activity and drops the Quick Connect code.

**`usesCleartextTraffic="true"` is deliberate.** Home servers are often plain HTTP, as on iOS.

### Playback

**ALAC is decoded by the app itself (audioDEK), on every device.** Android's own ALAC support is unreliable: the Xiaomi test tablet (MediaTek) has no ALAC decoder and Media3 then plays an ALAC file silently, and the Qualcomm phone lists `c2.qti.alac.*` that fail on the first input buffer (findings in `docs/ideas.md`, "Qualcomm ALAC decoder on Android"). So `:audiodek` (`Kotlin/audiodek`, a pure Kotlin JVM module, Kotlin stdlib only) decodes ALAC, and `:shared` androidMain wraps it for Media3: `AudioDekAudioRenderer` (a `DecoderAudioRenderer`) with `AudioDekSimpleDecoder` (a `SimpleDecoder`). `DirectPlayCapabilities.android` is the baseline plus ALAC (downloads use it too, see "Downloads need the same rule"), so `StreamUrls` streams the original file: ALAC in m4a plays as `stream.m4a?static=true` (Media3 1.11's Mp4 extractor yields `audio/alac` with the 24-byte cookie as `initializationData[0]`; an ffprobe container list such as "mov,mp4,m4a,3gp,3g2,mj2" is turned into `m4a` by `StreamUrls.fileExtension`), with a length and a seek map (the extractor seeks; no live conversion). A mobile-data cap still forces a conversion to AAC and Cast still gets FLAC for ALAC (`castFormats` has no ALAC). Bundling FFmpeg's ALAC decoder was rejected (GPL-3.0 or a custom native build). The old `AlacDecoderProbe` (MediaCodecList) is gone. **24-bit audio reaches the audio track as float.** ExoPlayer's `DefaultAudioSink` cuts 24- and 32-bit PCM to 16 bits unless float output is on (the first 24-bit/48 kHz test showed the track opened as `format=0x1`, 16-bit PCM, although audioDEK had decoded it exactly), so `effectsRenderersFactory` calls `setEnableAudioFloatOutput(true)`: a float32 holds every 24-bit sample exactly. Checked on a Xiaomi Pad Mini and a POCO X8 with a 24-bit/48 kHz ALAC album: `alac decode: … bits=24 channels=2 rate=48000 mode=audioDEK`, audio track `sample_rate=48000 format=0x5` (float), no resampling on a 48 kHz output. 16-bit audio is unchanged (16-bit track). **Float output has a catch: the sink then leaves the app's audio processors out.** With it on, `DefaultAudioSink` (Media3 1.11.1) builds its pipeline for 24-bit, 32-bit and float PCM with only trimming, channel mapping and its own float conversion, so `TetsubiAudioProcessor` never sees that audio (builds 21 and 22: no equaliser or visualiser on 20/24/32-bit ALAC, nor on any MediaCodec decoder that honours the float request the renderer then makes, such as FLAC). `EffectsAudioSink`, the wrapper around the sink, therefore does the work first: for raw PCM in 24-bit, 32-bit or float it configures the sink with the same format as float, converts each buffer to float itself (24-bit / 2^23, 32-bit / 2^31, as Media3's own conversion), runs the equaliser and visualiser feed, and hands the sink float. When the sink does not take a whole buffer it is offered the same converted buffer again, and the audio is filtered once only. 16-bit audio is untouched and still goes through `TetsubiAudioProcessor` inside the sink. Host-tested (`EffectsAudioSinkTest`) and confirmed on a Xiaomi Pad Mini with 24-bit audio (build 22 plus this fix); 32-bit has not been heard on a device. This still stops short of a bit-perfect claim: Android's mixer can resample (44.1 kHz material on a 48 kHz output) and applies volume, and the app's equaliser and visualiser are on the path (with the equaliser off or flat the samples pass unchanged).

**How the renderer gets ALAC and MediaCodec does not.** `effectsRenderersFactory` (`TetsubiAudioProcessor.kt`) adds `AudioDekAudioRenderer` before the default audio renderers (`buildAudioRenderers`), and gives the factory a `MediaCodecSelector` (`withoutAlac`) that returns no decoders for `audio/alac`, so `MediaCodecAudioRenderer` reports ALAC unsupported whatever the device lists; ExoPlayer picks the first renderer with the best support, and ours returns `FORMAT_HANDLED` for every clear ALAC stream, whatever its cookie (`AudioDekFormats.support`). It must not turn one down: with MediaCodec given no ALAC decoders, a stream this renderer refuses has no renderer at all, and ExoPlayer then plays the track as silence with no error (until build 22 a cookie audioDEK rejected, or PCM the sink would not take, did exactly that, and the converted fallback never ran). What cannot be played fails in `createDecoder` instead (`AudioDekDecoderException`, reported as `ERROR_CODE_DECODER_INIT_FAILED`, 4001, one of `DirectPlayFallback.DECODE_ERROR_CODES`), so the converted stream plays or the error shows. The cookie is read before `AudioDekSimpleDecoder` is constructed, because `SimpleDecoder` starts its thread in its constructor. Output: 16-bit as `ENCODING_PCM_16BIT`, 24-bit as `PCM_24BIT`, 32-bit as `PCM_32BIT`, 20-bit as `PCM_24BIT` with each value shifted left 4 (values kept, low bits zero); multichannel is reordered from ALAC's order (C L R Ls Rs LFE for 5.1; C Lc Rc L R Ls Rs LFE for 7.1) to WAVE order inside the decoder (`AudioDekChannels`). **Channel layout (checked against FFmpeg, 1 to 8 channels):** the order audioDEK writes is WAVE order, i.e. what FFmpeg's decoder gives; the speaker mask is set explicitly on the output `Format` (`Format.channelMask`, which `DefaultAudioSink` passes to the `AudioTrack` as `CHANNEL_OUT_*` unchanged; `AudioDekChannels.layout`), because ExoPlayer's count-based default (`Util.getAudioTrackChannelConfig(count)`) is wrong for 4 channels (QUAD = FL FR BL BR would play the centre and rear centre in the back speakers). Table: 1 C and 2 L R (no mask set, ExoPlayer's MONO/STEREO); 3 C L R = FL FR FC; 4 C L R Cs = `CHANNEL_OUT_SURROUND` (FL FR FC BC, not QUAD); 5 C L R Ls Rs = FL FR FC BL BR; 6 (5.1) = `5POINT1`; 7 (6.1, C L R Ls Rs Cs LFE) = `5POINT1`+BC; 8 (C Lc Rc L R Ls Rs LFE) = `7POINT1_SURROUND` (FL FR FC LFE BL BR SL SR). No sample is mixed, scaled or dropped; ALAC's Ls/Rs are played on the back-left/right speakers as Android's own 5.1 does (the side-speaker variants exist too), and 7.1's wide-front Lc/Rc have no Android slot in the 8-channel layout and land on the side speakers (the exact wide mask `CHANNEL_OUT_7POINT1` is deprecated and many devices refuse it). **Verified:** fixtures for every count 1..8 (a different constant plus tone per channel, encoded by `ffmpeg -c:a alac` and by `afconvert`, 6.1 and 7.1 with afconvert's `-m` to ALAC order) decode in audioDEK to exactly FFmpeg's decode, sample for sample, and each output channel is the encoded channel at that position (`AudioDekChannelOrderTest`); the mask/speaker table is checked to match the output order and bit counts. **Only reasoned, not heard:** which physical speaker plays each channel (needs a multichannel output; on a stereo device Android downmixes), and whether a given device's `AudioTrack` accepts the explicit 4-, 5- and 7-channel masks (if the sink says it does not take the format, `createDecoder` fails and the converted stream plays). Each ALAC track logs `audioDEK output: channels=<n> mask=<name(0xhex)|default(name)> layout=<ALAC order>` next to `alac decode:`. The equaliser and visualiser reach 20/24/32-bit ALAC through `EffectsAudioSink`, not the processor (see "Float output has a catch"). A decoder is reused for another item only with an identical cookie (`canReuseDecoder`); `flush()` (seek) resets it, and ALAC frames are independent so nothing else carries over. A frame audioDEK cannot decode raises `AudioDekDecoderException`, which ExoPlayer reports as `ERROR_CODE_DECODING_FAILED` (4003), one of `DirectPlayFallback.DECODE_ERROR_CODES`. At each ALAC track's start (`onAudioInputFormatChanged`, once per item, also for the item loaded ahead) the log has `alac decode: item=<id> bits=<n> channels=<n> rate=<n> mode=audioDEK`.

**audioDEK bit-exact decode.** Claim: decoding gives exactly the samples that were encoded. Checked in `Kotlin/audiodek` (`./gradlew :audiodek:test`; `:shared:allTests` does not run it): 23 deterministic integer-only signals (silence, full-scale square, impulses, sine, seeded white noise, music-like mix, correlated and uncorrelated stereo, mono; 16, 20, 24, 32 bit; 44.1, 48, 96 kHz; 5.1 and 7.1; a 3-sample file; 4097 and 4300-frame files) encoded by Apple's `afconvert` and by FFmpeg's `alac`, decoded, every sample compared (see `Kotlin/audiodek/README.md`; fixtures regenerate with `Kotlin/audiodek/tools/make-fixtures.sh`; the tests need neither encoder). FFmpeg's encoder stores 20-bit audio in 24 bits and cannot write 32-bit (it keeps 24), so its 32-bit pair is only checked as the top 24 bits. Not claimed: end-to-end "bit-perfect" output. After decoding, Android's mixer/resampler, volume, our equaliser, visualiser and normalisation, Bluetooth and the DAC are outside it. What only a device shows: that ExoPlayer chooses our renderer, `FORMAT_HANDLED` from the sink for 24/32-bit, gapless joins and seeking on real files, and decode speed on slow CPUs (60 s of audio decodes in under a second on a laptop JVM).

**An ALAC file that won't decode is played again converted, once.** (Now a genuine audioDEK error, e.g. a corrupt file; it used to be a failing device decoder.) `PlayerController` gives each direct ALAC `EngineItem` a `directFallbackUrl` (the converted FLAC stream). If ExoPlayer fails with a container or decoder error (`DirectPlayFallback.DECODE_ERROR_CODES`: 3001, 3003, 4001-4005; network errors are not among them) and the item has a fallback, `Media3Engine.fallBackToConverted` swaps in the converted stream started where playback got to and prepares again; the item then has no fallback left, so a second failure is reported like any other. That one track is all it changes: direct ALAC is only given up for the build after the decoder has failed on three different tracks in a row (see "Direct ALAC switches itself off"). Never while casting. Downloaded files are not affected (see "Downloads need the same rule"): the failure only changes what NEW downloads are saved as.

**Downloads need the same rule: an Android download is the original file whenever the player plays it, ALAC included.** Until build 21 `downloadPlayFormats` was the fixed baseline without ALAC, so every ALAC track was downloaded as a FLAC the server converted live and `FlacRepair` made seekable. audioDEK now plays ALAC on every device, so `DownloadManager.storedFormat(chosen, track)` uses the same capability set as playback (`PlayerEngine.directPlayFormats`, asked at each plan): an ALAC source is fetched as the original `Audio/<id>/stream.m4a?static=true` (the URL the direct stream uses, `StreamUrls.fileExtension` turning ffprobe's "mov,mp4,m4a,..." into `m4a`; `DownloadUrls.isOriginal` also treats mp4/m4b as the m4a family and tells ALAC from AAC by the source codec), saved as `NN - Title.m4a`, with the existing resume/`.part`/retry behaviour, no conversion and no FLAC repair. Exceptions, all still FLAC through `/universal`: "ALAC" chosen for a FLAC/WAV source (the server would have to write MP4 to a pipe, no seek map), and any ALAC track once `AlacDirectFailure` says direct ALAC failed on this build (`directPlayFormats` then has no ALAC). **Finished files are never invalidated:** the "files this device can't play are deleted on start and downloaded again" rule (`playable`, now `PlayerEngine.storedPlayFormats`, the full Android set whatever the failure flag says) no longer matches converted FLACs (FLAC is playable) or original `.m4a` ALAC, so neither is touched or downloaded again, and the failure flag never deletes an `.m4a`. A mixed album (old FLAC-from-ALAC tracks beside new original ALAC ones, e.g. after a lost file is downloaded again) plans per track: a file already on disk is matched by name without extension and labelled by its extension (`DownloadPaths.formatOfFile`: `.flac` FLAC, `.m4a` the planned ALAC/AAC), so the manifest says `FLAC` for the old and `ALAC` for the new, it plays (`PlaylistDownloads.resolver` finds either by `LocalFiles.existingFile`), shows Downloaded and is removed as one album. Playing a downloaded `.m4a` is the streamed path from a `file://` URI: `play plan: item=<id> plan=file reasons=downloaded format=m4a`, then `alac decode:` and `audioDEK output:` (Media3's Mp4Extractor, audioDEK, no network). Now Playing says `ALAC 900 kbps · downloaded` like `FLAC ... · downloaded`; sample rate and bit depth of a local `.m4a` come from its own `alac` cookie (`playback/AlacFileInfo`, read before the platform extractor, null on any damage). A downloaded `.m4a` that fails to decode has no converted fallback (it is a file): the error is shown. Not checked on a device yet. **A half-finished file under a name no longer planned is deleted.** The part is named after the planned file (`NN - Title.flac.part`), so when a track's format changes between tries (a build that now keeps the original `.m4a`, or the failure flag turning ALAC back into FLAC) the new try starts a new part and the old one was never resumed or removed, and counted in the album's size. `DownloadPaths.staleParts` lists them at each plan (albums) and in `PlaylistDownloads.prune` (a playlist's own folder, only for songs that have a planned file).

**ExoPlayer cannot seek in a stream the server converts on the fly.** Tapping the seek bar restarted the track, and because such a stream counts as live, Media3 hid the position and the seek and previous actions from the notification.

**Seek converted streams by restarting the conversion.** `Media3Engine.seekable` is a `ForwardingPlayer` that swaps in the same stream with `StartTimeTicks`, adds the starting point back to the reported position, reports the track's known duration, marks it seekable and not live, and adds the seek commands. Original-file streams are unchanged.

**A dropped connection sent a converted stream back to 0:00.** A converted stream (ALAC, or anything on mobile data with the cap) has no length and no seek map, so when the connection drops (moving between LTE and Wi‑Fi) ExoPlayer's `ProgressiveMediaPeriod` treats it as live and loads it again from its start once the buffer runs out, with no error. `Media3Engine`'s `ConvertedStreamErrorPolicy` gives `/universal` loads no retries, so the error surfaces (after the buffered audio has played); for a network error (`PlaybackException` 2000–2002) the engine swaps in the stream started where playback got to (`StartTimeTicks`, as a seek does) and prepares again, keeping play/pause, without telling the controller. Tries: at once, then 1, 2 and 4 s, then every 10 s, and at once when `NetworkMonitor` reports a network; after two minutes "Playback failed" is shown and Play resumes from the held point. The rules are `StreamReconnect` in `commonMain`. A converted stream's first response is limited to 8 s (`StreamTimeouts`, connect 8 s too): the HTTP source has one read timeout for the response and every later read, so `FirstResponseDataSource` opens converted streams on a helper thread and gives up after 8 s with a connection timeout (2002), which this reconnect then tries again at once from the same point; reads after the open keep the 30 s timeout, and the abandoned request is closed when it ends by itself. Direct streams and downloads keep Media3's own retries (they resume by byte range). On Linux, mpv sets FFmpeg's `reconnect=1` but not `reconnect_streamed`, so a converted stream that drops plays out its cache and ends early (the next track starts) rather than restarting; Linux only converts files whose format the app doesn't recognise, so that is left as it is.

**A converted stream can go quiet behind a reverse proxy; the stall watchdog restarts it.** Seen on the MediaTek tablet through a public hostname: a converted stream stopped delivering at about 140 s of audio (the buffer ahead fell from 52 s to 33 s), the buffer emptied, and about 30 s after the stall began ExoPlayer failed with `stream was reset: PROTOCOL_ERROR` (an HTTP/2 stream reset from the server or proxy); the reconnect brought sound back 0.5 s later, but the listener heard about 1.4 s of silence (underrun, error, reconnect). ExoPlayer only raises the error once the buffer is empty. `StreamStall` (commonMain) decides, `Media3Engine` polls every 2 s on the main thread, only while a converted stream that has already sounded is meant to be playing (not paused, not casting, not a track still starting; a gapless join counts as sounding, `StreamStall.soundingAfterTransition`, because the player never reports "playing" again there, and until that rule the watchdog stopped at the first track change): restart when the buffered position has not grown for 12 s (`STALL_AFTER_MILLIS`) and less than 40 s is buffered ahead (`BUFFER_LOW_MILLIS`; a healthy stream sits at 44-56 s ahead under ExoPlayer's 50 s target, so a full buffer that stopped loading is never a stall), the player is still loading, the buffer has not reached the track's end (`END_MARGIN_MILLIS` 3 s), and no reconnect is running. The restart is the reconnect's own (`reconnect.failed()`, `holdPosition(force)`, `StartTimeTicks` at the current position, same wake lock; if the new stream also fails, `reconnectAfter` and its two-minute give-up policy carry on), and at most 3 restarts per queue entry per 3 minutes (`MAX_RESTARTS`, `RESTART_WINDOW_MILLIS`) so it cannot loop; after that the old underrun-and-error path is all there is. One line is logged: `stream stalled: item=<id> kind=converted ahead=<s>s quiet=<s>s restart=at-position` (`adb logcat -s Tetsubi`). **It is not gapless.** ExoPlayer cannot splice a second stream onto the end of the audio already buffered: replacing the item flushes its buffer, and the stalled item never ends to make way for a next one, so a stream started at the buffered end would still have to wait for the buffer to play out. The watchdog therefore restarts at the playing point as soon as the stall is certain: about 0.5 s of silence instead of 1.4 s plus whatever the stall costs. The thresholds come from one log; the real behaviour was not measured on a device.

**Converted streams use HTTP/1.1; direct streams and the API keep HTTP/2.** Through a Cloudflare Tunnel a live-converted stream (chunked, `accept-ranges: none`, no length) was reset with `stream was reset: PROTOCOL_ERROR` (HTTP/2) at the same point of the same track every time, on two different phones (one track at 220.26 s, about 24 MiB into its 34,604 KiB FLAC; another at 140 s, about 16 MiB into its 25,738 KiB FLAC; so it is not one fixed byte count), while Jellyfin had already converted the whole file (ffmpeg exit 0 in under a second, no server or cloudflared error). It could not be reproduced with `curl` (full speed, throttled to 400 KB/s, or an ExoPlayer-style `Range`/`Accept-Encoding: identity` request all went past 225 MB), so the cause is in how the Android OkHttp client and Cloudflare's HTTP/2 handle such a stream; the LAN address (plain HTTP, so 1.1) was clean. `StreamHttpClients.converted()` therefore forces `Protocol.HTTP_1_1`; both known failing tracks then played through their old failure points with no error, reconnect or stall (checked on a real tablet over the public address). The trade-off: OkHttp pools connections by address and the address includes the protocol list, so a converted stream opens its own TLS connection instead of reusing the API client's (a slower first start over TLS; plain HTTP is already 1.1). Direct streams resume by byte range and stay on HTTP/2. Check `adb logcat -s Tetsubi` for `stream stalled` lines and any `PROTOCOL_ERROR` after a change.

**Android's player streams over the app's own OkHttp client.** `TetsubiOkHttp.client` (`jvmSharedMain`, `data/api/Jvm.kt`) is the one `OkHttpClient`: Ktor's engine is built on it (`preconfigured`), and `Media3Engine` streams through Media3's `OkHttpDataSource` over clients derived from it with `newBuilder()` (`StreamHttpClients`: direct 15 s connect / 30 s read, converted 8 s connect / 30 s read plus `FirstResponseDataSource`'s 8 s first-response limit), so streams share the API's connection pool, DNS and proxy settings. The reason: on a phone the API calls reached the server at once, but the first stream over Media3's `DefaultHttpDataSource` (its own `HttpURLConnection` stack, a fresh connection) reached the server about 8 s after it was sent, together with the 8 s-limit retry; the iPhone had no delay. The stream clients have their own `Dispatcher` (no per-host limit) so a stream never queues behind API calls, artwork or abandoned converted-stream requests. Errors still come out as Media3's `HttpDataSourceException` (2000–2002 for network failures), so the reconnect is unchanged. Never build a second `OkHttpClient`; derive from this one. Cast is unaffected (the receiver fetches its own URLs).

**Slow track starts are logged: `adb logcat -s Tetsubi`.** Every fresh load of a track's audio (a new queue, the queue moving on, a skip, a seek, a reconnect, Play after an error, the first Play of a restored queue) logs one line when sound starts, for example `stream start: item=<id> kind=converted reason=skip response=412 firstAudio=880 sound=1034`. The times are ms from when the app asked for the item: `response` is the stream's connection opening (Media3 `TransferListener.onTransferStart`, also for downloaded files), `firstAudio` the item's first audio reaching the decoder (`AnalyticsListener.onAudioInputFormatChanged`) and `sound` the audio output starting to move (`onAudioPositionAdvancing`, or `onIsPlayingChanged` if that doesn't follow within a second). `buffered` means it happened before the ask (the next track loaded ahead; gapless moves log `reason=next … sound=0`), `-` that it didn't happen (a seek inside audio already loaded), `sound=paused` that it was ready while paused. With no sound after 10 s a `stream waiting:` line says how far it got and the player's state, again every 10 s; `stream failed:` ends a run with the error. A large `response` is the server or network, a large gap from `response` to `firstAudio` the server converting, a large gap after `firstAudio` the player buffering. Only the track id and the kind of stream are logged. The bookkeeping is `StreamStartLog` in `commonMain`, fed by `Media3Engine`; iOS, Mac and Linux have no equivalent.

**`play plan:` and `directPlay` lines say why a track streamed, converted or played from a file: `adb logcat -s Tetsubi`.** At engine creation: `directPlay formats=[AAC, ALAC, FLAC, ...] alacDecoder=audioDEK`. At each track start (not a seek or reconnect): `play plan: item=<id> codec=alac container=m4a plan=direct|converted|capped reasons=original|notDirect:ALAC|noContainer|noSourceInfo|cap alacDecoder=audioDEK alacFailed=<bool>`, or `play plan: item=<id> plan=file reasons=downloaded format=flac`. Pure decision: `StreamUrls.plan` (the URL is built from it). `alacDecoder=audioDEK` is always so; `alacFailed=true` means an earlier ALAC decode error on this build made every ALAC converted. A converted ALAC is therefore one of: `alacFailed`, a cap (`plan=capped`), or a missing container/codec on the track. The `alac decode:` line (above) is logged once the decoder gets the track's format.

**A track on the device must play from its file whichever page started it.** The pages say Downloaded from `DownloadManager.downloaded` (complete albums, minus `active`) and the playlists' own folders; `PlaylistDownloads.resolver(id, anywhere = true)` is the one lookup the player uses for every queue it builds (`PlayerController.streamMedia`, `enqueue`, `playlistMedia`, `mediaFor` for a restored queue), per track: the playlist's own file, then a complete album's, then the finished files of an album still downloading, paused or failed (`DownloadManager.inProgressAlbums`, read from its manifest), then any other playlist's own file. Before 2026-11 `resolver("")` knew only complete albums, so a song kept in a downloaded playlist's folder, or in an album being downloaded again, streamed (converted, for ALAC) from the Album page, Search or a restored queue although the app showed it as downloaded. Track IDs are compared without dashes and capitals (`DownloadPaths.idKey`) and a file is found by its name without the extension (`LocalFiles.existingFile`: ALAC saved as FLAC where the manifest says m4a). `play(album)` still takes the all-discs fast path first. Now Playing says `FLAC · downloaded` for a file and `FLAC (from ALAC 1057 kbps)` for a server conversion (iOS has no suffix for files and plain `FLAC` for conversions: a known wording gap). Check with `play plan: ... plan=file reasons=downloaded`; `plan=direct` for a track the app shows as downloaded means the lookup missed it. A downloaded track's sample rate and bit depth are read from its file as the queue is built (`audioFileInfo`: a `MediaExtractor` and a `MediaMetadataRetriever` each). For one album that happens where the caller is; for an artist's queue (up to 500 tracks) the queue is built without them and they are read afterwards in one go off the main thread (`PlayerController.withFileInfo`, `fileInfoContext`, `Dispatchers.Default` in the app), or Play all on an artist with many downloads would freeze the app.

**Direct ALAC switches itself off per build only when the decoder looks broken, not for one bad file.** audioDEK is the same on every device, so a failed decode is nearly always the file. `AlacDirectFailure` counts the different tracks the decoder failed on (`decoderFailed`, decoder errors 4001-4005 only: a container error is also what a response that is no audio gives, such as a Wi-Fi sign-in page) and forgets them when a direct ALAC track makes a sound (`played`, from `Media3Engine.noteSounding`). At three in a row (`GIVE_UP_AFTER`) it saves `playback.alacDirectFailed=<build number>` (settings). Until build 22 the first failure did that, so one corrupt file turned every later ALAC track into a server conversion and every new ALAC download into a FLAC until the next build. Once saved, `Media3Engine` reads it at creation (`alacFailed=true` in the `play plan:` line) and `DirectPlayCapabilities.forDevice(failure)` then leaves ALAC out, so every later ALAC track is converted from the start until the build number changes. The in-session fallback to the converted stream is unchanged. History: before audioDEK this was the answer to the Qualcomm `c2.qti.alac.sw.decoder`, which was listed (and offered by ExoPlayer's selector) but failed with `ERROR_CODE_DECODING_FAILED` at position 0 on real files; see `docs/ideas.md`. The `direct stream failed to decode:` line names the decoder and the exception classes (`decoder=... causes=...`), names only; `decoder input format:` and `codec exception:` still log for any decoder.

**One ExoPlayer holds the whole queue.** That gives gapless playback and preloading of the next track. Streams carry the `Authorization` header; `ApiKey=` is added to the URL only for Cast.

**Build the equaliser and visualiser as an ExoPlayer `AudioProcessor`.** `TetsubiAudioProcessor` sits in the audio sink instead of using `android.media.audiofx`, so no microphone permission is needed and gapless stays on. It handles 16-bit audio; high-resolution audio is handled by `EffectsAudioSink` in front of the sink (see "24-bit audio reaches the audio track as float"). Both use `EffectsStage` for the equaliser and the visualiser feed, each with its own filter state. The maths is in `commonMain` under `playback/effects/`. In Media3 1.11.1 `ForwardingAudioSink.configure(Format, int, int[])` is final: override `configure(AudioSinkConfig)`.

**Media-control glyphs render as emoji on Android.** Characters such as the previous, pause and next symbols show as colour emoji, so the controls are drawn icons.

**An exception inside `async` can cancel the caller before the error is shown.** A failing track fetch inside `async` cancelled the load before its message appeared; this was found by a test.

**Album art for palette work must be a software bitmap.** `loadReadableArt` loads the picture through Coil as a readable bitmap so pixels can be sampled off the main thread.

**The art accent needs a vivid colour of at least 0.15 brightness (both platforms).** `ArtPalette` (Kotlin `ArtPalette.kt`, Swift `ArtPalette.swift`, same algorithm and thresholds) groups pixels (40x40, 8 levels per channel) into swatches, takes the commonest as the main colour, keeps the others with saturation >= 0.3 and brightness >= `MINIMUM_BRIGHTNESS`, groups them into twelve 30 degree hue families, drops families under 2% of the picture, scores the rest (contrast with the main colour by hue, saturation, brightness, square root of share) and lifts the winner to 0.8 brightness. With the old 0.3 floor a moody red/black cover (deep reds that never pass 0.3 brightness) had no candidates, so `artAccent` returned null and `resolveAccent` showed brand blue, on every track of such a playlist. Both apps now use 0.15 (the pick is lifted anyway), tested with synthetic dark-red, dark-blue and changing covers on each side. The Swift tests need two swatches in different 8-level bands (a near-black main colour plus the dark colour), because two close shades share one swatch. Hue families split at red (0 degrees), so red shades either side of the wrap count separately. `rememberArtAccentResult` returns a result only for the (item, file) it was worked out for, never the previous track's; `rememberHeldAccent` draws it: while the next picture's accent is still being worked out the previous colour is held (no flash through blue), then it fades (300 ms) to the new accent, or to brand blue when the picture has no suitable colour. Each resolution logs one line, `art accent: item=<id> source=file|server result=#RRGGBB|none reason=noBitmap|noSuitableColour|ok sampled=<pixels>`; read it with `adb logcat -s Tetsubi`. `noBitmap` means the art could not be loaded or read (a cached hardware bitmap is now copied to a software one); `noSuitableColour` means the palette rejected the art. The accent is worked out from the mini player's own picture (100 px wide: Kotlin `ACCENT_ART_WIDTH`, Swift `NowPlayingView.miniArtSize`), which is already cached whenever something is loaded and is sampled at 40x40 anyway; asking for a size of its own (600, while Now Playing shows 800) cost a second download per cover.

**Coil sends the `Authorization` header, so image URLs carry no token.** The image loader uses the app's Ktor client.

### Media session, Android Auto and Cast

**In `onConnect`, leave the system's notification controller alone.** `AutoCallback.onConnect` once rebuilt the connection result for that controller too; the platform session lost its actions, and media keys and notification buttons did nothing.

**In `onConnect`, give the app's own controllers every player command.** The widget's play/pause button did nothing until they were; the player's own rules (such as Maniac Mode) still apply.

**Hide skip and seek with a `ForwardingPlayer`.** In Maniac Mode the session is given a forwarding player without those commands, which removes them from the notification, lock screen and headset buttons.

**The car cannot send the login header.** Android Auto loads artwork through a small content provider (`ArtworkProvider`). Every play from Auto, voice or the widget goes through `PlayerController`.

**Drive Cast with `RemoteCastPlayer`, not the self-switching `CastPlayer`.** `CastPlayer` hides the track-change events that converted-stream seeking needs. Cast uses the Default Media Receiver and streams with `ApiKey=`.

**A Cast device must be able to reach the server's address itself.** It needs the server's LAN address; a VPN-only name will not work. Maniac Mode cannot block skips from a TV remote or Google Home. Casting, Android Auto and voice were unverified on real hardware.

**Media playback and downloads need their own foreground service types.** `PlaybackService` is declared `mediaPlayback` with the matching permissions; downloads run as WorkManager foreground work of type `dataSync`, and `POST_NOTIFICATIONS` is requested once on the first download (Android 13 and later).

### Widgets

**Use `SizeMode.Exact` in Glance.** `SizeMode.Responsive` gave the nearest preset size, so the art came out tiny; `WidgetLayout` sizes everything from the real size.

**On a phone the medium widget's times take two lines, with smaller text.** `WidgetLayout.isPhone` decides from the widget's width and the device's smallest width (both under 600 dp), because the Pad's 4×2 is only 512 dp wide.

**HyperOS draws widgets smaller than it reports.** The Xiaomi launcher reports the real widget size (225 dp for a 2 by 2 cell on the test tablet) but draws widgets about 22% smaller.

**Write the widget snapshot only on real changes.** `WidgetFeed` writes `filesDir/widget/nowplaying.json` and the art at most once a second. A stale snapshot (process gone) shows Play and only the duration; with no queue, Play replays the shown album through the Android Auto play path.

### Compose UI

**Leave `lineHeight` unspecified in the Material `Typography`.** Material's defaults (24 sp for body text at any size) add space between lines; unspecified, lines use the font's own height and match iOS.

**Lazy lists crash on duplicate keys.** The error is `Key "…" was already used`. `AlbumRow` skips repeated IDs so bad data cannot crash a row.

**Hide the tab bar and mini player while the keyboard is up.** In landscape they left only a thin strip for search results.

**One window class and one grid rule drive every layout** (`docs/redesign.md`). `WindowClass.fromWidth` (600 / 1024, from `LocalWindowClass`) picks bottom bar / rail / sidebar; `gridColumns` = max(2, floor((w + gutter) / (minCard + gutter))) with the global `Density` S/M/L (`ui.density`) gives every grid its columns, and cards fill the column. Do not add per-screen card sizes, zoom buttons or max-width islands; the old `GridZoom`, `AlbumRow` sizes and 720 dp columns are gone. Inside a `CardGrid` pass `horizontalPadding = 0.dp` to `SectionHeader`/`Banner`/`ListRow` (the grid already has the margin) and use `headerItem` to tighten the gap under a full-width header.

**The page controls need 720 dp.** Sort, Filter, Grid/List and S/M/L sit inline in the page header only from a 720 dp window (`showsInlineControls`); narrower windows get one "Sort & view" button opening the same options in a sheet. Detail pages (Album, Playlist, Artist) go two-pane on Expanded, and on Medium from 900 dp; Settings uses the same split rule.

**To see playback screens on a Mac without libmpv, use a temporary fake player engine in `desktopApp`'s `Main.kt` and revert it.** Compose desktop ignores System Events (AX) clicks; use real mouse events (CGEvent) for UI checks, and an isolated `XDG_*` set so the user's settings are untouched.

**The pinned page header: `PageScaffold`, and what breaks it.** Every page is `PageScaffold(header = { … }) { … }` (`ui/layout/PageScaffold.kt`). The header is measured first (a `SubcomposeLayout`), so the content knows its height in the same frame; measuring it with `onSizeChanged` instead draws one frame with the page under the header. The content box sits below the header; a scroller gets beneath it with `underPageHeader()`, which makes it taller by the header and places it that much higher (`CardGrid`, `ListGrid` and `DetailPage` do it themselves), and adds `pageHeaderInset()` to its top content padding. So: nothing between a scroller and the scaffold may clip (a `clip`, `clipToBounds` or a `graphicsLayer(clip = true)` there cuts the content off at the header's edge again); a scroller with `underPageHeader()` must fill its space; and code that works in the list's own coordinates has a list that starts at the top of the page (the playlist's drag-to-reorder scrolls from `beforeContentPadding`, not from y = 0). The header takes pointer input on purpose: without it a tap on the bar goes through to the card showing beneath it. It is first in TalkBack's order through `traversalIndex`, because it is drawn after the content.

**The header's blur needs everything behind it as a source, the background included.** The blur is the Haze library (`dev.chrisbanes.haze:haze-blur`, Apache-2.0), used only in `ui/layout/Backdrop.kt` (`backdropSource`, `backdropBlur`). With only the page content as the source, its blur is see-through wherever the page is (text on nothing blurs to a faint smear) and the sharp text still read through its own blur. So `AppBackground`'s picture and `AlbumBackdrop` are sources too (`BackdropLayer` orders them) in one `LocalBackdrop` state, and the bar's blur is opaque. `AppBackground` provides that state only where `HeaderBlur.isEnabled` says yes; elsewhere it is null, no layer is captured and the bar is the navy 85% tint. Android has no cheap backdrop blur before API 31 (`RenderEffect`); Haze would fall back to RenderScript there, which is why the rule decides and not the library. A new full-screen layer behind the pages must be made a source, or it shows unblurred in the bar. To look at it without a device, render a page with `ImageComposeScene` in a temporary desktop test (it needs `compose.desktop.currentOs` on the test classpath for Skia) and scroll with `sendPointerEvent(PointerEventType.Scroll, …)`.

**An adaptive grid can leave ragged last rows.** The shared grid accepts that (the last row is left aligned) rather than stretching cards.

**Use `SeekSlider`, not Material's `Slider`, for playback position.** Material 3's default thumb draws a tall bar at the left of a thin track. `SeekSlider` (Now Playing and the mini player) has a 4 dp track, a 12 dp white round thumb that grows to 16 dp on hover, drag or focus, on a fixed-size box so the track never shifts. It takes an `accent` for the progress fill: Now Playing and the mini player pass the art-derived accent (`rememberHeldAccent(rememberArtAccentResult(...))`: the previous colour is held while the next is worked out, brand blue when the art has none); other uses keep the default blue. `RoundIconButton` takes the same `accent` for its on state. Swift: `NowPlayingAccent.resolve(artAccent)`, the same fallback, passed to `RoundIconButton(accent:)`, the progress tints and the docked mini player.

**`SettingsRow` lets the label wrap and caps the value.** The label takes the remaining width (two lines, ellipsis) and the value is limited to 60% of the row with a 12 dp gap, so long labels like "Default format" never touch their value. Artists with no picture use the lighter `surface` placeholder, circle capped at 240 (two-pane) or 200 (stacked), as on Apple.

**Japanese text falls back to the system font.** DEKIRU Sans has no CJK glyphs; the fallback looks fine, and bundling a CJK face was rejected because of its size (about 5 MB a weight).

### Devices

**Xiaomi Pad (HyperOS) summary.** No ALAC decoder (audioDEK decodes ALAC there, see Playback); widgets drawn about 22% smaller than reported (see Widgets).

**The shake gesture is an accelerometer threshold.** `ShakeEffect` fires above 2.5 g at most once a second, only while the screen is composed, and returns false on desktop.

## Linux desktop

**The desktop app shares the Kotlin code but not every feature.** Playback is libmpv (`MpvEngine`, below); the equaliser, visualiser, shake, Cast and output switcher are hidden or do nothing, `NetworkMonitor` always reports online, and reading format details from a downloaded file returns nothing.

**Storage names carry the app ID, never the app's name.** Android's SharedPreferences files (`secrets`, `settings`, `app`), the Keystore alias (`secrets`), the WorkManager work name (`downloads`) and the desktop folders (`gg.dekiru.musicplayer` under each XDG directory) are name-free on purpose, like the bundle IDs. Changing any of them after a release would need code that moves the old data across.

**The login is a plain file for now.** `FileSecretStore` writes `$XDG_DATA_HOME/gg.dekiru.musicplayer/login.properties` with mode 600; Secret Service support is planned. Settings are in `$XDG_CONFIG_HOME/gg.dekiru.musicplayer/settings.properties` and caches under `$XDG_CACHE_HOME/gg.dekiru.musicplayer`.

**The desktop window goes down to 360 × 480 and remembers its size and position.** `Main.kt` saves the bounds 500 ms after a resize or move stops, and on close, as `window.bounds` (`x,y,width,height,maximised`) in `settings.properties`. `WindowPlacementRules.resolve` (pure, tested in `WindowBoundsTest`) never restores below the minimum, moves the window fully onto the screen it mostly sits on, and falls back to the centred 1100 × 760 default if less than 120 × 60 of it is visible on any screen. Layout is chosen by window width like Android: wide from 600 dp, so a narrow desktop window shows the phone layout (bottom tab bar), a medium one the rail and an expanded one (1024 dp and up) the sidebar, as `docs/redesign.md` section 2.

**`:desktopApp` needs `components-resources` as a direct dependency.** Without it the desktop app cannot load images from the shared module.

**A UDP sweep blocks on Linux kernels (Android included).** A packet to an address that has not answered ARP waits in the kernel and counts against the socket's send buffer, so after about 150 of them `send` blocked and the sweep took 9 seconds. The fix is a 4 MB send buffer and listening while the sweep goes out. macOS does not behave this way.

### Playback (libmpv)

**Linux plays through libmpv, because gapless albums come first.** `MpvEngine` (`shared/src/desktopMain/.../playback/`) drives mpv's library through its C API with JNA. mpv's own playlist holds the whole queue, so mpv joins the tracks itself: `gapless-audio=yes` keeps one audio output open across tracks (a track in a different format is resampled rather than the output reopened, which would leave a gap) and `prefetch-playlist=yes` opens the next track before the current one ends. Other settings: audio only (`vo=null`, `video=no`, `audio-display=no`), none of the user's mpv config, scripts, keys or terminal, `idle=yes` with `keep-open=no` (the playlist stays when the queue ends), a 30-second read-ahead cache, `replaygain=no` (normalisation is the app's own volume) and `audio-client-name=Tetsubi`.

**The queue is mpv's playlist, entry for entry.** `MpvPlayback` keeps the same list and mirrors `Media3Engine`: a new queue is `stop` plus `loadfile … append` per track and `playlist-play-index`; a skip is `playlist-play-index`; Up next changes (`replaceAfterCurrent`) remove the entries after `playlist-pos` from the end and append, so the playing track is never touched; Repeat One is `loop-file=inf`, Repeat All `loop-playlist=inf`. A start mpv makes by itself (the next track, Repeat All going round) is reported as automatic; a start the app asked for is waited for, and earlier, stale starts are ignored. Repeat One going round makes no new file, so the engine treats a seek it did not ask for near the end of the track as the repeat.

**mpv goes on to the next track when one fails; Media3 stops.** On an end-of-file with reason "error" the engine pauses and sends `stop keep-playlist`, reports the error, and Play loads the failed track again. The last track ending with Repeat off is `onEnded`; mpv is then idle with the playlist kept, and the controller's skip back to track 1 loads it paused.

**Commands run in order on their own thread, events on another, and the window never asks mpv anything.** libmpv can block while it opens a slow stream, so the main thread only queues commands; position and length are values mpv reported (`time-pos`, `duration`), and events reach `PlayerController` on the AWT event thread. The engine is closed (`mpv_terminate_destroy`) when the window closes, and by a shutdown hook otherwise.

**The `Authorization` header goes in `http-header-fields`, with `change-list … append`.** The option is a string list whose plain `set` splits on commas, and the Jellyfin header is full of them. Being a global option, it applies to every stream mpv opens, prefetched ones included.

**Originals, not conversions, for gapless.** `directPlayFormats` is every `AudioFormat` (FFmpeg decodes them all, ALAC included), so the server sends the original file. A stream the server converts on the fly (`/universal`) carries encoder padding at both ends, which is a gap between tracks. Files `AudioFormat.source` does not recognise (APE, WavPack, DSD and so on) are still converted to FLAC by the server and so are not gapless; they would need their own `AudioFormat` entries. Converted streams are seeked by restarting them at the point, as on Android.

**Without libmpv, Play stays off and Home says what to install.** The library is loaded as `mpv`, then `libmpv.so.2`, then `libmpv.so.1` (runtime packages ship only the versioned file; `libmpv.dylib` from Homebrew for development on a Mac), and client API 1 or 2 is accepted. If it is missing, `isSupported` is false, the reason is logged to stderr ("Tetsubi playback: …") and Home shows "Install mpv (libmpv) to play music on Linux." (`PlayerEngine.unavailableReason`). Packages: `libmpv2` (Debian 12, Ubuntu 24.04 and later) or `libmpv1` (Ubuntu 22.04), `mpv-libs` on Fedora.

**Compose cannot add package dependencies, so the release workflow edits the .deb.** Compose Multiplatform's `nativeDistributions.linux` has no setting for jpackage's `--linux-package-deps` (checked in 1.12.2), and jpackage only finds libraries the Java runtime links, not ones loaded at run time. The `Linux release` workflow unpacks the .deb, adds `libmpv2 | libmpv1` to `Depends` and packs it again. The .rpm has no such step yet, so on Fedora `mpv-libs` must be installed by hand (the app says so); the AppImage does not bundle libmpv either. The workflow installs `libmpv1` on the runner and fails the start-up check if the app logs that playback is off.

**Tests never make a sound.** `MpvPlaybackTest` drives the queue logic with made-up mpv events. `MpvEngineIntegrationTest` uses the real libmpv with `ao=null` and generated WAV files, and is skipped where libmpv is not installed.

**Packaging is configured but untested.** AppImage, deb and rpm targets are set up in `Kotlin/desktopApp/build.gradle.kts` and had not been built.

## Artwork and fonts

**ImageMagick drops SVG gradients.** Render icon artwork with `NSImage` (a small Swift script) or `qlmanage -t -s 1024`, both of which draw the gradient.

**The iOS icon must be 1024 px with no alpha.** The Mac icon set needs every size from 16 to 1024, each drawn from the SVG.

**macOS fits a full-square icon image into its 824 of 1024 rounded tile.** Artwork therefore appears smaller in the Dock than in the file; size the artwork with that in mind.

**The Android themed (monochrome) icon layer is alpha only.** It is made from the artwork's luminance times alpha, used as the alpha of a white square. The adaptive foreground is drawn on a 108 dp canvas at five densities.

**After adding an asset catalogue, run `xcodegen generate` again.** The catalogue is not part of the target until the project is regenerated.

**"Plex" is a Reserved Font Name.** The app's typeface is IBM Plex Sans (SIL OFL 1.1) with modified vertical metrics, so the files had to be renamed: they are DEKIRU Sans (`DekiruSans-*.ttf` in Swift, `dekirusans_*.ttf` in Compose resources). IBM's copyright and the licence text are kept beside them with a README saying what changed.

**The metrics were changed to match the system line height.** Plex is 1.300 em per line against the iOS system font's 1.193 em, which pushed layouts visibly lower. The bundled files have ascender 951, descender -242 and line gap 0. To change them again, edit hhea and the OS/2 typo ascender and descender in all four files and keep the renaming.

**Fonts are registered in code and UIKit bars need their own call.** `PlexFont` registers the package's fonts at first use, `Font.plex(…)` keeps each text style's size and Dynamic Type scaling, and `PlexFont.applyToUIKitBars()` (called from the iOS `AppDelegate`) sets navigation titles, tab labels, bar buttons and segmented controls.

## Tooling

### Xcode, simulators and profiling

**`leaks` cannot attach to simulator apps.** Profile memory on the Mac build instead: run a debug build with `MallocStackLogging=1` and use `footprint`, `leaks`, `sample` and `top`. Xcode's static analyser found nothing; it mostly checks C and Objective-C.

**Trigger a shake in the simulator from the command line.** Use `xcrun simctl spawn <id> notifyutil -p com.apple.UIKit.SimulatorShake`.

**The simulator has no AirPlay devices and its audio can fail.** Tapping the AirPlay button there shows nothing, and a simulator whose audio output fails (CoreAudio error 35) makes every track fail to play.

**The simulator runtime must be at least the app's deployment target.** While the deployment target was wrong (see the `options:` item above), the app could not be checked on the older simulators that were installed.

**Bare `swift test` runs without app entitlements.** Keychain tests failed with -34018 there until the Mac moved to the login keychain. Live network tests are skipped unless `TETSUBI_LIVE_ADDRESS` or `TETSUBI_LIVE_DISCOVERY=1` is set.

**Screenshots of a Mac window use `screencapture -l <window id>`.** It must run from a terminal that has screen-recording permission; a sandboxed shell cannot do it.

### Android emulators and adb

**Old-version bugs only show on an old emulator.** The API 33 call and the Android 8.0 decoder gap were both found on an Android 8 emulator; keep an AVD at the minimum SDK and test release builds on it.

**An AVD can demand more disk than you have.** Lower `disk.dataPartition.size` in the AVD's `config.ini` if the emulator refuses to start for lack of space.

**Emulator discovery finds nothing.** The emulator's NAT network has no server to answer the UDP search, so type the address there.

**Android Studio's bundled JDK is enough.** Set `JAVA_HOME` to `/Applications/Android Studio.app/Contents/jbr/Contents/Home` and build with the Gradle wrapper. AGP fetches the SDK pieces it needs; Google's command-line tools (`sdkmanager`, `avdmanager`) are only needed to create extra AVDs.

**Wireless debugging changes its port.** Pair with `adb pair <ip>:<pairing port> <code>`, then `adb connect <ip>:<port>`; the connect port changes whenever Wireless debugging restarts, including after changing a network's metered setting.

**Over a VPN, read the adb port from the device's screen.** mDNS discovery of adb does not cross a VPN, and port scanning cannot find the port.

**Turning Wi-Fi off drops wireless adb.** Offline behaviour has to be checked by hand, in aeroplane mode.

**Mark Wi-Fi as metered to test "Waiting for Wi-Fi".** Use `adb shell cmd netpolicy set metered-network <name> true`, and set it back afterwards.

### Tests

**Shared Kotlin tests run twice.** `commonTest` runs on the desktop JVM and again as Android host tests, so test counts double; `./gradlew :shared:allTests` runs both.

**`FakeServer` records requests in the order they were sent.** Its `MockEngine` handles each request in the caller's coroutine (`dispatcher = Dispatchers.Unconfined`) instead of on an IO thread. Before, two requests sent one straight after the other (a "stopped" report and the next "started") were recorded by whichever thread got the lock first, so tests that assert the order of `/Sessions/Playing` reports (`PlaylistPlaybackTest`, `QueuePlaybackTest`, `PlaybackTest`) failed on a busy machine: 8 of 10 runs with every CPU saturated before the change, 0 of 10 after (and 0 of 3 full `:shared:allTests` runs under the same load). To check for flakes after touching the fake server or the reporting code, run the playback tests repeatedly while `yes > /dev/null` runs on every core.

**Pull pure logic out of actors and requests so it can be tested.** Examples are `planQueue`, `upNextIndices`, `distinctPlayedAlbums` and `LibraryView.gridLayout(width:)`; several of the bugs above were found by such tests rather than on a device.

**Keep the two codebases in step.** Settings keys, wording and behaviour are meant to match between the Swift and Kotlin apps (for example `library.sort` and `downloads.defaultFormat`), and porting one side has exposed a bug in the other (the sub-path server address).
