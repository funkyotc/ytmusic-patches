package app.funkyotc.patches.music.cast

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.literal
import app.morphe.patcher.patch.bytecodePatch
import app.funkyotc.patches.music.shuffle.RequestServerShuffleFingerprint
import app.template.patches.shared.Constants.COMPATIBILITY_YOUTUBE_MUSIC
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

/**
 * MusicPlaybackQueue.u(int) decides when to ask the server for more Up Next songs.
 * Stock only asks when fewer than 10 songs remain, which can run out after 1-2 hours
 * of casting from a large playlist.
 */
internal object QueueContinuationFingerprint : Fingerprint(
    classFingerprint = RequestServerShuffleFingerprint,
    returnType = "V",
    parameters = listOf("I"),
    filters = listOf(literal(10))
)

@Suppress("unused")
val longCastPlaybackPatch = bytecodePatch(
    name = "Long cast playback",
    description = "Requests more songs for the Up Next queue much earlier, so long cast sessions do not stop when the initially loaded queue runs out."
) {
    compatibleWith(COMPATIBILITY_YOUTUBE_MUSIC)

    execute {
        QueueContinuationFingerprint.let { fingerprint ->
            val match = fingerprint.instructionMatches.first()
            val register = match.getInstruction<OneRegisterInstruction>().registerA
            fingerprint.method.replaceInstruction(match.index, "const/16 v$register, 60")
        }
    }
}
