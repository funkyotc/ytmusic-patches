package app.funkyotc.patches.music.shuffleplaybutton

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterImmediately
import app.morphe.patcher.InstructionLocation.MatchAfterWithin
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.methodCall
import app.morphe.patcher.opcode
import app.morphe.patcher.resource.ResourceType
import app.morphe.patcher.resourceLiteral
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.Opcode

/**
 * Base detail-page header constructor. Holds the root View as parameter 3 (p3).
 */
internal object HeaderConstructorFingerprint : Fingerprint(
    name = "<init>",
    parameters = listOf("Landroid/content/Context;", "L", "Landroid/view/View;", "L", "L", "L"),
    filters = listOf(
        resourceLiteral(ResourceType.ID, "top_level_menu_buttons_anchor"),
        methodCall(name = "findViewById", location = MatchAfterWithin(5))
    )
)

/**
 * EntitiesFragmentPresenter.e(): captures the browse id string used in the VL checks.
 */
internal object BrowseIdFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("L", "Ljava/util/Map;", "L"),
    filters = listOf(
        string("FEmusic_liked"),
        string("FEmusic_immersive_preview"),
        string("VL"),
        methodCall(definingClass = "Ljava/lang/String;", name = "startsWith", location = MatchAfterWithin(5))
    )
)

/**
 * Playlist presenter gF(ktz) used by in-app navigation. Captures the same browse id
 * when the user opens a playlist from Library.
 */
internal object PlaylistPresenterBrowseIdFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("L"),
    filters = listOf(
        string("VL"),
        methodCall(definingClass = "Ljava/lang/String;", name = "startsWith", location = MatchAfterWithin(8)),
        string(" should refer to a playlist")
    )
)

/**
 * Static helper that extracts the playlist id (without the VL prefix) from a watch endpoint.
 * Called when opening a playlist from within the app.
 */
internal object PlaylistIdHelperFingerprint : Fingerprint(
    isStatic = true,
    returnType = "Ljava/lang/String;",
    parameters = listOf("L"),
    filters = listOf(
        string("PPSV"),
        string("VL"),
        methodCall(definingClass = "Ljava/lang/String;", name = "substring", location = MatchAfterWithin(8)),
        opcode(Opcode.MOVE_RESULT_OBJECT, MatchAfterImmediately())
    )
)

/**
 * MusicElementHeaderPresenter.gU(bfbo, bxvm): binds the Litho/Elements playlist header
 * into elements_container (ViewGroup) using the header Element proto bytes (byte[]).
 */
internal object ElementHeaderBindFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("L", "L"),
    filters = listOf(
        fieldAccess(opcode = Opcode.IGET_OBJECT, type = "Landroid/view/ViewGroup;"),
        fieldAccess(opcode = Opcode.IGET_OBJECT, type = "[B"),
        string("Error parsing Element ProtoBytes.")
    )
)
