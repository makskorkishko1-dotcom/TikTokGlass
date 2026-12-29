// SPDX-License-Identifier: GPL-3.0-only
// Target anchors based on GPL HushFeed commit 49ddc4d07216738af8d2cd9c5ec9ad24bba26d59.
// Independent implementation restricted to exact ordinary feed and cosmetic post-create hooks.
package app.tiktokglass.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.*
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import java.security.MessageDigest

private val mainActivity = "Lcom/ss/android/ugc/aweme/main/MainActivity;"
private val detailActivity = "Lcom/ss/android/ugc/aweme/detail/ui/DetailActivity;"
private val feedService = "Lcom/ss/android/ugc/aweme/feed/FeedApiService;"
private val settings = "Lapp/tiktokglass/extension/GlassSettings;"
private val rail = "Lapp/tiktokglass/extension/VisualRail;"
private val feed = "Lapp/tiktokglass/extension/FeedFilter;"
private fun invoke(owner: String, method: String, type: String, reg: Int) =
    BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, reg, 1,
        ImmutableMethodReference(owner, method, listOf(type), "V"))

@Suppress("unused")
val tikTokGlassPatch = patch(
    name = "TikTokGlass",
    description = "Unofficial neutral gray glass action rail with optional local caption/creator filtering. Source and GPL notices at github.com/makskorkishko1-dotcom/TikTokGlass. Patch-time options; exact original 48.4.2 only.",
    default = false
) {
    compatibleWith(Compatibility(
        name = "TikTok",
        packageName = PatchContract.PACKAGE,
        signatures = setOf(PatchContract.SIGNER),
        targets = listOf(AppTarget(version = PatchContract.VERSION, versionCode = PatchContract.VERSION_CODE.toInt()))
    ))
    extendWith("extensions/tiktokglass.mpe")

    val glass by booleanOption(key="glassEnabled", default=true, title="Gray glass controls", required=true)
    val opacity by intOption(key="opacityPercent", default=72, title="Opacity (20–100%)", required=true,
        validator={ it != null && it in 20..100 })
    val likeSize by intOption(key="likeSizePercent", default=100, title="Like size (75–125%)", required=true,
        validator={ it != null && it in 75..125 })
    val otherSize by intOption(key="otherSizePercent", default=100, title="Other control size (75–125%)", required=true,
        validator={ it != null && it in 75..125 })
    val filterEnabled by booleanOption(key="filterEnabled", default=false, title="Enable local feed filter", required=true)
    val preset by booleanOption(key="promoPresetEnabled", default=false, title="GGSEL/MUSORDROP caption preset", required=true)
    val words by stringOption(key="blockedWords", default="", title="Blocked caption terms", description="One term per line",
        required=false, validator={ it == null || it.length <= 2048 })
    val creators by stringOption(key="blockedCreators", default="", title="Blocked creator handles", description="One handle per line",
        required=false, validator={ it == null || it.length <= 2048 })

    execute {
        // Compatibility UI alone is not a sufficient runtime gate.
        val digest = MessageDigest.getInstance("SHA-256")
        val signers = packageMetadata.signingCertificates.values.flatten().map { cert ->
            digest.digest(cert.encoded).joinToString("") { "%02x".format(it.toInt() and 255) }
        }.toSet()
        if (!PatchContract.exactTarget(packageMetadata.packageName, packageMetadata.versionName,
                packageMetadata.versionCode, signers)) throw PatchException("Exact original TikTok 48.4.2 not confirmed")

        val bytes = PatchContract.settings(glass ?: true, opacity ?: 72, likeSize ?: 100,
            otherSize ?: 100, filterEnabled ?: false, preset ?: false, words ?: "", creators ?: "")
        val prefix = PatchContract.PREFIX
        if (listApkEntries(prefix).isNotEmpty()) throw PatchException("TikTokGlass asset collision")

        // Resolve every anchor and plan every insertion before mutating any method.
        val activities = listOf(mainActivity, detailActivity).map { descriptor ->
            val matches = mutableClassDefBy(descriptor).methods.filter {
                it.name == "onCreate" && it.returnType == "V" &&
                    it.parameterTypes.map(CharSequence::toString) == listOf("Landroid/os/Bundle;") &&
                    it.accessFlags and AccessFlags.STATIC.value == 0 && it.implementation != null
            }
            val method = matches.singleOrNull() ?: throw PatchException("Activity anchor not unique")
            val implementation = method.implementation!!
            val reg = PatchContract.activityRegister(implementation.registerCount)
            // DEX permits reuse of inbound registers. Across every path, prove that p0's
            // incoming Activity reference was not overwritten (including a wide pair).
            // No type-dataflow guessing or falling back to an ambiguous return receiver.
            if (implementation.instructions.any { instruction ->
                    val opcode = instruction.opcode
                    if (!opcode.setsRegister() && !opcode.setsWideRegister()) false
                    else {
                        val destination = (instruction as? OneRegisterInstruction)?.registerA
                        destination == null || !PatchContract.preservesReceiver(
                            implementation.registerCount, reg, destination, opcode.setsWideRegister())
                    }
                }) throw PatchException("Activity receiver may be reused")
            val returns = implementation.instructions.withIndex().filter { it.value.opcode == Opcode.RETURN_VOID }.map { it.index }
            if (returns.isEmpty()) throw PatchException("No normal Activity return")
            Triple(method, reg, returns.reversed())
        }
        val candidates = mutableClassDefBy(feedService).methods.filter {
            it.name == "fetchFeedList" && it.returnType == "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;" &&
                it.parameterTypes.size == 1 && it.accessFlags == AccessFlags.PUBLIC.value && it.implementation != null
        }
        val feedMethod = candidates.singleOrNull() ?: throw PatchException("Main feed anchor not unique")
        val implementation = feedMethod.implementation!!
        val feedReturns = implementation.instructions.withIndex().filter { it.value.opcode == Opcode.RETURN_OBJECT }.map {
            it.index to PatchContract.returnRegister(implementation.registerCount,
                (it.value as OneRegisterInstruction).registerA)
        }.reversed()
        if (feedReturns.isEmpty()) throw PatchException("No main feed return")

        // Ensure merged extension contains exactly the required public static entrypoints.
        listOf(Triple(settings, "initialize", "Landroid/content/Context;"),
            Triple(rail, "install", "Landroid/app/Activity;"),
            Triple(feed, "filter", "Ljava/lang/Object;")).forEach { (owner, name, type) ->
            val count = mutableClassDefBy(owner).methods.count {
                it.name == name && it.returnType == "V" && it.parameterTypes.map(CharSequence::toString) == listOf(type) &&
                    it.accessFlags and AccessFlags.STATIC.value != 0 && it.accessFlags and AccessFlags.PUBLIC.value != 0
            }
            if (count != 1) throw PatchException("TikTokGlass extension entry missing")
        }

        val files = linkedMapOf("settings.properties" to bytes)
        listOf("LICENSE", "NOTICE").forEach { name ->
            val notice = PatchContract::class.java.getResourceAsStream("/tiktokglass/$name")
                ?.use { it.readBytes() } ?: throw PatchException("Required license notice missing")
            if (notice.isEmpty() || notice.size > 65536) throw PatchException("Invalid license notice")
            files["$name.txt"] = notice
        }
        val destinations = files.mapValues { (name, _) -> resourceFile(prefix + name, false) }
        if (destinations.values.any { it.exists() }) throw PatchException("Existing TikTokGlass output asset")

        // Replacing the original return preserves its MethodLocation/branch labels. Insert the
        // original opcode immediately after the calls. No new operand registers or host field writes.
        activities.forEach { (method, reg, returns) ->
            returns.forEach { index ->
                method.addInstruction(index + 1, BuilderInstruction10x(Opcode.RETURN_VOID))
                method.addInstruction(index + 1, invoke(rail, "install", "Landroid/app/Activity;", reg))
                method.replaceInstruction(index, invoke(settings, "initialize", "Landroid/content/Context;", reg))
            }
        }
        feedReturns.forEach { (index, reg) ->
            feedMethod.addInstruction(index + 1, BuilderInstruction11x(Opcode.RETURN_OBJECT, reg))
            feedMethod.replaceInstruction(index, invoke(feed, "filter", "Ljava/lang/Object;", reg))
        }
        files.forEach { (name, content) ->
            destinations.getValue(name).apply {
                parentFile.mkdirs()
                writeBytes(content)
            }
        }
    }
}
