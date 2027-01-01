package com.velvet.app.updater

/** One shipped version's highlights, shown after updating and in Settings. */
data class ReleaseNote(
    val version: String,
    val title: String,
    val items: List<String>,
)

/**
 * Bundled, offline release notes - one entry per shipped version, newest first.
 * Keep it in sync with the versionName in app/build.gradle.kts: after an update
 * the app shows the entry matching its own version once (see VelvetApp).
 */
object ReleaseNotes {

    val entries: List<ReleaseNote> = listOf(
        ReleaseNote(
            version = "1.10.20",
            title = "Clear message when you are offline",
            items = listOf(
                "If you try to play a video without internet, the app now says: Can't play the " +
                    "video without internet. Connect and try again.",
                "If you try to play a song that is not downloaded without internet, the app now " +
                    "says: Can't play this song without internet. Connect and try again.",
                "Long technical error text no longer shows on the screen.",
            ),
        ),
        ReleaseNote(
            version = "1.10.19",
            title = "Hear a song before you add it",
            items = listOf(
                "In Add to this playlist, tap the artwork of a song to hear a short preview " +
                    "before you add it.",
                "The preview plays for 20 seconds and starts near the chorus. Tap the artwork " +
                    "again to stop it.",
                "Music that is playing pauses while the preview plays.",
            ),
        ),
        ReleaseNote(
            version = "1.10.18",
            title = "Search puts the most popular song first",
            items = listOf(
                "When you search a song title, the most popular song with that exact title now " +
                    "comes first in the list. For example, \"pahina\" puts Pahina by Cup of Joe " +
                    "at the top.",
                "Songs whose title matches your words exactly now come before songs that only " +
                    "partly match.",
            ),
        ),
        ReleaseNote(
            version = "1.10.17",
            title = "No more duplicate songs in a playlist",
            items = listOf(
                "A playlist now keeps one copy of each song. The same song with another " +
                    "video link can no longer be added twice.",
                "If a song is already in the playlist, the plus button in Add songs is not " +
                    "shown for it.",
                "Removing a song from a playlist now removes every copy of that song.",
            ),
        ),
        ReleaseNote(
            version = "1.10.16",
            title = "Real videos, full frame, music-only sound",
            items = listOf(
                "Video mode now picks the real official music video for every song, not a still " +
                    "cover, lyric video or fan upload.",
                "The whole video frame now shows in the player. The picture is no longer zoomed " +
                    "or cropped.",
                "Video mode plays the song's own sound over the video. Talking and other " +
                    "sounds from the video are not heard.",
                "The playlist page has a new Download button beside Play and Add songs.",
            ),
        ),
        ReleaseNote(
            version = "1.10.15",
            title = "Official videos and playlist suggestions",
            items = listOf(
                "Add songs now suggests songs for the playlist from its own songs. The " +
                    "suggestions match the genre and artists already in the playlist.",
                "Music videos now come from the artist. A fan upload or a still-cover song is " +
                    "replaced by the artist's official video when one exists.",
                "Velvet looks for a new official video again after one day. A music video " +
                    "posted later is picked up without an app update.",
                "Fixed the first letter and digit cut on the playlist cards in Library.",
                "The update check now still works when GitHub's API is busy, and says so " +
                    "when the check fails.",
            ),
        ),
        ReleaseNote(
            version = "1.10.14",
            title = "Add songs from the playlist page",
            items = listOf(
                "Every music video now fills the same wide box. A smaller video is scaled up to " +
                    "match the others.",
                "The playlist page has a new Add songs button beside Play.",
                "Add songs opens a picker with the search box on top. You can search songs or " +
                    "pick from Liked Songs, Recently played and Downloads.",
                "Tap the plus on a song to add it. Tap the check to remove it.",
            ),
        ),
        ReleaseNote(
            version = "1.10.13",
            title = "Saved in shows playlist pictures",
            items = listOf(
                "The Saved in sheet now shows a picture for every playlist. Your own cover shows " +
                    "first. Other playlists show a cover made from their songs.",
                "Tap the picture of a playlist to set or change its cover.",
                "The sheet has a Find playlist search box and a New playlist row, like YouTube " +
                    "Music.",
                "Liked Songs shows in the sheet with a heart cover. Tap it to like or unlike the " +
                    "song.",
                "A new playlist shows in the sheet at once with its picture and a check mark.",
            ),
        ),
        ReleaseNote(
            version = "1.10.12",
            title = "System and Dark look different now",
            items = listOf(
                "The System theme uses a lighter purple background when your phone is in dark " +
                    "mode. The Dark theme stays very dark, so you can see the change when you " +
                    "switch between them.",
                "The System card in Settings shows the lighter purple preview.",
            ),
        ),
        ReleaseNote(
            version = "1.10.11",
            title = "Clearer Home, playlists and theme",
            items = listOf(
                "Music keeps playing after you close the app by default. You can still change " +
                    "this in Settings.",
                "Home greeting has more space, so it no longer looks crowded.",
                "Add to playlist now shows a check mark on playlists that already contain the " +
                    "song. Tap a playlist to add or remove the song.",
                "The theme picker in Settings now shows System, Light and Dark cards you can " +
                    "see and tap. Light mode works again.",
                "Tapping a downloaded song now opens the full player.",
            ),
        ),
        ReleaseNote(
            version = "1.10.10",
            title = "Search works again like 1.10.8",
            items = listOf(
                "The search changes from 1.10.9 are removed. Search results show the same way " +
                    "as in 1.10.8 again, and the artist row shows on top for artist searches.",
                "All fixes from 1.10.8 stay: Home shows songs again, and updates install over " +
                    "the old Velvet without uninstalling.",
            ),
        ),
        ReleaseNote(
            version = "1.10.9",
            title = "The most popular song comes first in search",
            items = listOf(
                "When you search a song title, songs with that exact title now come first, " +
                    "sorted by views or plays. The most watched song is on top.",
                "An official music video with views now shows as a playable song. For example, " +
                    "searching \"ako ang bagyo\" shows SHEAN's song first, not only the artist.",
                "The artist row is no longer pinned on top when your words match a song title. " +
                    "It still shows when you search an artist name.",
            ),
        ),
        ReleaseNote(
            version = "1.10.8",
            title = "Home shows songs again",
            items = listOf(
                "Fixed the almost empty Home screen. YouTube Music now gives Velvet only playlists " +
                    "instead of songs. When that happens, Velvet opens the first playlists and " +
                    "shows their songs on Home.",
                "For you and Discover fill again with these songs.",
                "Every release now uses one signing key, so a new update installs over the old " +
                    "Velvet without uninstalling first.",
            ),
        ),
        ReleaseNote(
            version = "1.10.7",
            title = "Smoother Audio / Video switching",
            items = listOf(
                "Switching from Video to Audio no longer stops the song and loads it again. " +
                    "The video turns off and the song keeps playing.",
                "Switching back to Video on the same song turns the video on in place, without " +
                    "searching for the video again or loading the song again.",
                "The first switch from Audio to Video now waits less before the video starts.",
            ),
        ),
        ReleaseNote(
            version = "1.10.6",
            title = "Next, previous, seek and likes fixed",
            items = listOf(
                "Next and previous now change the song, in audio and video mode.",
                "Tap or drag the seek bar to jump forward or backward, also while watching the video.",
                "Fixed the heart liking a song twice: one tap likes it, the next tap removes the like.",
                "The in-app update check now looks at this app's own GitHub releases.",
            ),
        ),
        ReleaseNote(
            version = "1.10.5",
            title = "Music videos in Now Playing",
            items = listOf(
                "Now Playing has an Audio / Video switch under the top bar, like YouTube Music. " +
                    "Tap Video to watch the song's music video; tap Audio to return to the artwork.",
                "Most songs only have a still cover as their own video. Video mode now finds and " +
                    "plays the song's official music video instead, and keeps the still cover when " +
                    "there is no official video to find.",
                "The video stays in video mode when the next song starts if it has a music video. " +
                    "Songs without a video show a short message and keep playing as audio.",
                "Closing the player or showing Lyrics stops the video and keeps the song playing " +
                    "in the background.",
            ),
        ),
        ReleaseNote(
            version = "1.10.4",
            title = "Search now finds the song, not only the artist",
            items = listOf(
                "Fixed search missing a song when its title is typed without spaces (for " +
                    "example \"naparabang\"). Velvet now finds the exact song \"Na Para Bang\" " +
                    "and shows it at the top of the results.",
                "When YouTube Music only shows the artist card, Velvet checks the artist's " +
                    "songs and brings the matching track into the search results.",
            ),
        ),
        ReleaseNote(
            version = "1.10.3",
            title = "Your photo and playlist pictures",
            items = listOf(
                "Profile: tap your avatar or Upload photo to choose a profile photo from " +
                    "your phone. It shows on Profile and on the top bar. Remove photo brings " +
                    "back the letter avatar.",
                "Playlists: tap Add picture on a playlist page (or in the playlist menu) to " +
                    "choose a cover. The cover shows on the playlist page, in the playlist menu " +
                    "and on the Playlist cards in Library.",
            ),
        ),
        ReleaseNote(
            version = "1.10.2",
            title = "A new Library, same-genre picks, and the names behind Velvet",
            items = listOf(
                "Now Playing has a Suggested for you shelf: scroll down to see songs in the " +
                    "same genre as the song you are playing. Tap one to play it.",
                "New Library design: Your Library header, filter pills, Liked Songs and " +
                    "Downloads cards, playlists, saved albums and artists - clean and premium.",
                "Settings now shows the creators of Velvet: Shiki & Shiya.",
                "Cleaner loading screen: the text under the progress bar is gone.",
            ),
        ),
        ReleaseNote(
            version = "1.10.1",
            title = "Clear text and the true Velvet icon colours",
            items = listOf(
                "Fixed dark, hard-to-read text on the welcome screen, the music picker " +
                    "and the identify-song overlay. Headings and artist names now show in clear white.",
                "Artist search results in the picker now show each singer's name clearly.",
                "The app icon now keeps the Velvet pink-to-purple colours on every phone, " +
                    "instead of a single tinted colour, and matches the Velvet mark inside the app.",
            ),
        ),
        ReleaseNote(
            version = "1.10.0",
            title = "Made for you from day one",
            items = listOf(
                "New welcome flow: tell Velvet your favorite genres and artists, and Home " +
                    "fills with songs from your picks.",
                "New search bar in the middle of the top bar - tap it to search, or tap the " +
                    "mic to identify a song.",
                "New profile page (avatar on the top left): your name, listening stats, top " +
                    "artists, music picks, liked songs, playlists and downloads.",
                "Edit your genres and artists any time in Profile > Your music picks > Edit.",
                "Genres & moods on Home, and a new animated loading screen.",
            ),
        ),
        ReleaseNote(
            version = "1.9.4",
            title = "Updates install in the app, playlists share by link",
            items = listOf(
                "Playlists now have Share playlist link: copy the link and paste it in Import " +
                    "playlist on another phone. Every song and artist comes across.",
                "App updates now install inside Velvet with the system installer. Your downloaded " +
                    "music and favourite tracks stay after an update.",
                "Fixed songs on an artist page sometimes not playing until the app was restarted.",
                "Fixed lock screen controls losing the music when you change song.",
            ),
        ),
        ReleaseNote(
            version = "1.9.3",
            title = "Your song stays your song",
            items = listOf(
                "Autoplay no longer plays the same song by another singer. After a song, " +
                    "you hear more from the same artist first, then related artists.",
                "Covers, karaoke, sped-up and slowed versions no longer enter autoplay or your " +
                    "For you mix.",
                "Security: other apps can no longer control playback, and the updater " +
                    "downloads only from the Velvet GitHub release page over HTTPS.",
            ),
        ),
        ReleaseNote(
            version = "1.9.2",
            title = "Music plays again, no video, Home is now Velvet",
            items = listOf(
                "Fixed songs failing to play and jumping to the next song: the app now checks " +
                    "a stream works before playing it, and falls back to another stream or source when it does not.",
                "Removed the Video button from Now Playing.",
                "The Home tab is now called Velvet.",
            ),
        ),
        ReleaseNote(
            version = "1.9.0",
            title = "Meet the artist, hear the real studio track",
            items = listOf(
                "New About the artist card: scroll down on Now Playing to see the artist photo, " +
                    "monthly listeners, bio and a View artist button.",
                "Playlist import now picks the studio recording instead of live or other versions " +
                    "(for example Iris by Goo Goo Dolls).",
                "Audio quality always uses the best stream available; switching from Low back to " +
                    "Automatic no longer keeps the lower quality.",
            ),
        ),
        ReleaseNote(
            version = "1.8.1",
            title = "Songs play to the end, imports keep every track",
            items = listOf(
                "Fixed songs stopping at the buffered grey line part-way through. " +
                    "Songs now stream and seek to the end.",
                "Playlist import no longer returns a song with the same title by the wrong artist.",
                "Playlist import keeps every track, even when two songs share the same title, " +
                    "and reads all credited artists from Spotify.",
            ),
        ),
        ReleaseNote(
            version = "1.8.0",
            title = "Smoother updates and playlist import",
            items = listOf(
                "In-app updater: download size and percent, resumes stopped downloads, " +
                    "and reuses an APK already downloaded.",
                "Settings shows when an update check is running.",
                "Playlist import matches the real studio track and artist instead of " +
                    "slowed, sped-up or cover versions.",
                "Autoplay keeps going at the end of a queue and stays in the same genre " +
                    "when you play from a genre or mood page.",
                "The queue number on Now Playing is gone.",
                "The Light theme option is removed from Settings; System default and Dark remain.",
            ),
        ),
        ReleaseNote(
            version = "1.7.0",
            title = "A fresh look",
            items = listOf(
                "New Home layout: Your mix hero card, round shortcuts, ranked For you list, " +
                    "resume cards and playlist cards.",
                "New Now Playing layout: title and actions on one row, left-aligned text, " +
                    "purple play button and lyrics pill.",
                "Purple accents across the app, with light and dark surfaces.",
                "Theme setting in Settings > Appearance: System default, Light or Dark.",
            ),
        ),
        ReleaseNote(
            version = "1.6.0",
            title = "Keep your library",
            items = listOf(
                "Backup and restore: choose a folder once and your likes, playlists, " +
                    "history and settings come back after reinstalling.",
                "Downloaded music is kept in the same folder and plays offline.",
                "Backup and restore now live together in one place in Settings.",
                "Small polish across the downloads list and restore flow.",
            ),
        ),
        ReleaseNote(
            version = "1.5.0",
            title = "Denser Home, mix pages, saved albums",
            items = listOf(
                "Home redesigned: shortcut pager, For you grid, compact shelves, mood chips.",
                "Your mix and Discover open as full pages.",
                "Saved albums in Library and a grouped Settings screen.",
                "Recommendations now learn from listening sessions, not just play counts.",
            ),
        ),
    )

    fun forVersion(version: String): ReleaseNote? =
        entries.firstOrNull { it.version == version }
}
