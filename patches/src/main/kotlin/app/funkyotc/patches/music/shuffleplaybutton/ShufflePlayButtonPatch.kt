package app.funkyotc.patches.music.shuffleplaybutton

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import app.morphe.patcher.util.registersUsed
import app.template.patches.shared.Constants.COMPATIBILITY_YOUTUBE_MUSIC

private const val EXTENSION_CLASS = "Lapp/funkyotc/extension/music/ShufflePlayButton;"
private const val PREFERENCE_KEY = "funky_shuffle_play_button"

@Suppress("unused")
val shufflePlayButtonPatch = patch(
    name = "Shuffle play button",
    description = "Adds a Shuffle play button next to the Play button on playlist pages. Toggle it in Settings -> Playback."
) {
    compatibleWith(COMPATIBILITY_YOUTUBE_MUSIC)

    extendWith("extensions/extension.mpe")

    execute {
        // Preference toggle.
        resourceXml("res/values/strings.xml").use { strings ->
            strings.root.appendChild("string") {
                setAttribute("name", "funky_shuffle_play_button_title")
                text = "Shuffle play button"
            }
            strings.root.appendChild("string") {
                setAttribute("name", "funky_shuffle_play_button_summary")
                text = "Show a Shuffle play button next to Play on playlist pages"
            }
        }
        resourceXml("res/xml/playback_settings.xml").use { settings ->
            settings.root.appendChild("SwitchPreference") {
                setAttribute("android:key", PREFERENCE_KEY)
                setAttribute("android:title", "@string/funky_shuffle_play_button_title")
                setAttribute("android:summary", "@string/funky_shuffle_play_button_summary")
                setAttribute("android:defaultValue", "true")
            }
        }

        // Capture the playlist browse id from all navigation paths.
        listOf(BrowseIdFingerprint, PlaylistPresenterBrowseIdFingerprint).forEach { fingerprint ->
            val match = fingerprint.instructionMatches.last()
            val browseIdRegister = match.instruction.registersUsed.first()
            fingerprint.method.addInstructions(
                match.index,
                "invoke-static { v$browseIdRegister }, $EXTENSION_CLASS->setBrowseId(Ljava/lang/String;)V"
            )
        }
        PlaylistIdHelperFingerprint.let { fingerprint ->
            val match = fingerprint.instructionMatches.last()
            val register = match.getInstruction<com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction>().registerA
            fingerprint.method.addInstructions(
                match.index + 1,
                "invoke-static { v$register }, $EXTENSION_CLASS->setBrowseIdWithoutPrefix(Ljava/lang/String;)V"
            )
        }

        // Add the button when a detail-page header is created.
        HeaderConstructorFingerprint.method.apply {
            addInstructions(
                implementation!!.instructions.size - 1,
                "invoke-static { p3 }, $EXTENSION_CLASS->setRootView(Landroid/view/View;)V"
            )
        }

        // Capture the Litho elements container and header proto bytes when a playlist/album header binds.
        ElementHeaderBindFingerprint.let { fingerprint ->
            val viewGroupMatch = fingerprint.instructionMatches[0]
            val bytesMatch = fingerprint.instructionMatches[1]
            val viewGroupReg = viewGroupMatch.getInstruction<com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction>().registerA
            val bytesReg = bytesMatch.getInstruction<com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction>().registerA

            // Inject at higher index first so the lower index does not shift.
            fingerprint.method.addInstructions(
                bytesMatch.index + 1,
                "invoke-static/range { v$bytesReg .. v$bytesReg }, $EXTENSION_CLASS->setElementHeaderBytes([B)V"
            )
            fingerprint.method.addInstructions(
                viewGroupMatch.index + 1,
                "invoke-static/range { v$viewGroupReg .. v$viewGroupReg }, $EXTENSION_CLASS->setElementHeaderContainer(Landroid/view/ViewGroup;)V"
            )
        }
    }
}
