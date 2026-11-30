package app.funkyotc.patches.music.shuffle

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import app.template.patches.shared.Constants.COMPATIBILITY_YOUTUBE_MUSIC

/**
 * Matches MusicPlaybackQueue.requestServerShuffle(boolean useClientShuffle).
 *
 * The two log strings are unique to this method in YouTube Music 9.30.53.
 */
internal object RequestServerShuffleFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("Z"),
    filters = listOf(
        string("Requested server shuffle but the queue was empty."),
        string("Requested server shuffle but was missing expected WatchEndpoint.")
    )
)

@Suppress("unused")
val fullPlaylistShufflePatch = bytecodePatch(
    name = "Full playlist shuffle",
    description = "Shuffles the entire playlist on YouTube's servers instead of only the songs already loaded into the Up Next queue. Fixes shuffle on large playlists."
) {
    compatibleWith(COMPATIBILITY_YOUTUBE_MUSIC)

    execute {
        RequestServerShuffleFingerprint.method.apply {
            // The parameter is `useClientShuffle`. Forcing it to false makes the app
            // always request WATCH_NEXT_TYPE_MUSIC_SHUFFLE for the whole playlist.
            addInstructions(0, "const/4 p1, 0x0")
        }
    }
}
