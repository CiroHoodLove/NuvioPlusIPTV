# Test build notes

<!--
What's changed on dev since the last test build. When Build Test App's "What changed" box is left
empty, the test build uses this list (headings with nothing under them are left out), and then
removes the lines it used, so the next test build only shows what's new since. Add lines under the
headings as changes land on dev. Typing in the box uses the box instead and leaves this file alone.
-->

## Live TV
- Xtream logins on a server with a folder in its address (like TiviMate allows, e.g. http://provider.com/iptv) now work: the folder is kept instead of being cut off
- The guide no longer goes blank after an update when the provider's guide file was only half filled in: if a new guide download suddenly covers less than half the channels, the guide you had is kept (a guide that really got smaller is used after three downloads in a row)
- Guide: Left in an empty group (empty Favorites, a search with no results) now opens the group list, as the screen says
- Older Android 8.0 boxes (some Sony TVs): pictures no longer come up blank, and the guide does less background work so it scrolls more smoothly
- Smoother motion on European 50 Hz channels (1080i sports and the like) on Amlogic boxes that judder because the stream doesn't state its frame rate (by Siffredi84)

## Rewind Anytime

## Recordings
- Where you got to in a recording (resume spot, watched tick) now follows it to your other TVs and phones on the same account; single recordings show "min left" once started
- Recordings of channels that send sound separately can be watched while they record even when the sound starts late (before: "That recording can't be played" for the whole recording). Watch on a recording that only just started now says it's still starting
- Long or back-to-back recordings on Android 14+ TVs no longer get cut off (or close the app) after 6 hours of recording in a day
- Recordings played on this TV can no longer be read by other apps on the same TV

## Sports
- Low-memory TVs: Sports does less in the background while a channel plays, so it no longer runs the app out of memory
- Followed leagues with no game on, and every league's week ahead, now come from the smaller ready-made score files
- Finding channels for games is much faster on big playlists: the networks step reads only what's on each channel at the time, and later rounds only read the guide around new or changed games
- A game's page reads only what's on now and next for its channels, not a week of listings every minute
- Sports no longer redoes its pages and channel search every minute when nothing changed (team colours on season games were being copied again each minute)
- Score bar, game card, Game button and goal pop-ups now work on streams from sports add-ons (HighFly, Pengu…) and on channels with no guide when they're opened from a game; a guide-less channel opened from the guide also shows its game when Sports lists it under only one live game
- Leagues no longer vanish from Sports when the league list briefly fails to load

## Other
- Remote button helper: when Android keeps flipping its switch off (Google TV and other boxes with no "Allow restricted settings" option), the setup page now shows the one ADB command that unlocks it
- Dolby Vision: choosing "Convert to DV8.1" yourself now plays in Dolby Vision on boxes where only Auto did before (instead of HDR10)
