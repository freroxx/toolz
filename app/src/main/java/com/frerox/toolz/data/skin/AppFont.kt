/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.skin

import androidx.annotation.FontRes
import com.frerox.toolz.R
import kotlinx.serialization.Serializable

/**
 * Curated font catalog for Toolz.
 *
 * Every non-system font ships under an F-Droid-safe open-source license
 * (SIL OFL-1.1). Six compact variable fonts are bundled in res/font/ for
 * instant offline availability; the rest download on demand from immutable,
 * commit-pinned google/fonts URLs and are SHA-256 verified before caching.
 */
enum class FontCategory(val wire: String) {
    SYSTEM("System"),
    EXPRESSIVE("Expressive"),
    MODERN("Modern"),
    ROUNDED("Rounded"),
    READABLE("Readable"),
    SERIF("Serif"),
    MONO("Mono"),
}

@Serializable
data class FontSpec(
    val id: String,
    val name: String,
    val category: FontCategory,
    val cssStack: String,
    val description: String,
    val license: String = "OFL-1.1",
    val variable: Boolean = false,
    val minWeight: Int = 400,
    val maxWeight: Int = 700,
    val bundled: Boolean = false,
    @FontRes val resId: Int = 0,
    val downloadUrl: String? = null,
    val sha256: String? = null,
    val approxSizeKb: Int = 0,
)

@Serializable
data class CustomFontMeta(
    val id: String,
    val displayName: String,
    val fileName: String,
    val isVariable: Boolean = false,
    val sizeBytes: Long = 0L,
    val importedAt: Long = 0L,
)

object FontCatalog {
    const val DEFAULT_ID = "system"
    const val CUSTOM_PREFIX = "custom:"
    const val GOOGLE_FONTS_COMMIT = "ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9"
    private const val BASE = "https://raw.githubusercontent.com/google/fonts/$GOOGLE_FONTS_COMMIT/"

    val BUILT_IN: List<FontSpec> = listOf(
        FontSpec(
            id = "system",
            name = "System Default",
            category = FontCategory.SYSTEM,
            cssStack = "'Roboto Flex Variable', 'Roboto Flex', system-ui, sans-serif",
            description = "Your device's default interface typeface.",
            license = "System",
            variable = false,
            bundled = true,
        ),
        // --- Bundled Expressive & Flagship (available offline immediately) ---
        FontSpec(
            id = "bricolage-grotesque",
            name = "Bricolage Grotesque",
            category = FontCategory.EXPRESSIVE,
            cssStack = "'Bricolage Grotesque', system-ui, sans-serif",
            description = "Warm geometric grotesk with playful ink traps.",
            variable = true,
            minWeight = 200,
            maxWeight = 800,
            bundled = true,
            resId = R.font.bricolage_grotesque,
            approxSizeKb = 399,
        ),
        FontSpec(
            id = "plus-jakarta-sans",
            name = "Plus Jakarta Sans",
            category = FontCategory.EXPRESSIVE,
            cssStack = "'Plus Jakarta Sans', system-ui, sans-serif",
            description = "Crisp rounded geometric curves built for UI.",
            variable = true,
            minWeight = 200,
            maxWeight = 800,
            bundled = true,
            resId = R.font.plus_jakarta_sans,
            approxSizeKb = 172,
        ),
        FontSpec(
            id = "dm-sans",
            name = "DM Sans",
            category = FontCategory.EXPRESSIVE,
            cssStack = "'DM Sans', system-ui, sans-serif",
            description = "Low-contrast geometric sans for clean screens.",
            variable = true,
            minWeight = 100,
            maxWeight = 1000,
            bundled = true,
            resId = R.font.dm_sans,
            approxSizeKb = 235,
        ),
        FontSpec(
            id = "outfit",
            name = "Outfit",
            category = FontCategory.EXPRESSIVE,
            cssStack = "'Outfit', system-ui, sans-serif",
            description = "Friendly modern geometric shapes with calm rhythm.",
            variable = true,
            minWeight = 100,
            maxWeight = 900,
            bundled = true,
            resId = R.font.outfit,
            approxSizeKb = 108,
        ),
        FontSpec(
            id = "atkinson-hyperlegible",
            name = "Atkinson Hyperlegible",
            category = FontCategory.READABLE,
            cssStack = "'Atkinson Hyperlegible Next', system-ui, sans-serif",
            description = "High-clarity letterforms designed for easy reading.",
            variable = true,
            minWeight = 200,
            maxWeight = 800,
            bundled = true,
            resId = R.font.atkinson_hyperlegible_next,
            approxSizeKb = 112,
        ),
        FontSpec(
            id = "fraunces",
            name = "Fraunces",
            category = FontCategory.SERIF,
            cssStack = "'Fraunces', Georgia, serif",
            description = "Soft expressive optical serif with warm personality.",
            variable = true,
            minWeight = 100,
            maxWeight = 900,
            bundled = true,
            resId = R.font.fraunces,
            approxSizeKb = 352,
        ),
        // --- Downloadable Expressive & Modern Sans ---
        FontSpec(
            id = "roboto-flex",
            name = "Roboto Flex",
            category = FontCategory.EXPRESSIVE,
            cssStack = "'Roboto Flex Variable', 'Roboto Flex', system-ui, sans-serif",
            description = "Material 3 variable flagship with full weight range.",
            variable = true,
            minWeight = 100,
            maxWeight = 1000,
            downloadUrl = "${BASE}ofl/robotoflex/RobotoFlex%5BGRAD%2Copsz%2Cslnt%2Cwdth%2Cwght%5D.ttf",
            sha256 = "9b523f7d82593df0107173849ebb8c817471a1df4b4fb2c3cbf40cfd810c8281",
            approxSizeKb = 1745,
        ),
        FontSpec(
            id = "figtree",
            name = "Figtree",
            category = FontCategory.MODERN,
            cssStack = "'Figtree', system-ui, sans-serif",
            description = "Clean, friendly sans that balances warmth and precision.",
            variable = true,
            minWeight = 300,
            maxWeight = 900,
            downloadUrl = "${BASE}ofl/figtree/Figtree%5Bwght%5D.ttf",
            sha256 = "26ad3db9b31ff7dde67a91ff515d022d2f495cd506590699cf264f0bfe6fb714",
            approxSizeKb = 61,
        ),
        FontSpec(
            id = "urbanist",
            name = "Urbanist",
            category = FontCategory.MODERN,
            cssStack = "'Urbanist', system-ui, sans-serif",
            description = "Minimal low-contrast geometric sans for sleek UI.",
            variable = true,
            minWeight = 100,
            maxWeight = 900,
            downloadUrl = "${BASE}ofl/urbanist/Urbanist%5Bwght%5D.ttf",
            sha256 = "748362d51eb276840e9f0023cd2d98299bf709a95fb3a5ae4ffcb624c638ebb9",
            approxSizeKb = 83,
        ),
        FontSpec(
            id = "sora",
            name = "Sora",
            category = FontCategory.MODERN,
            cssStack = "'Sora', system-ui, sans-serif",
            description = "Wide modern proportions suited to bold titles.",
            variable = true,
            minWeight = 100,
            maxWeight = 800,
            downloadUrl = "${BASE}ofl/sora/Sora%5Bwght%5D.ttf",
            sha256 = "84ff7096ae3ec6c8be47d906d1a0ba4de7f2ce78c615275c77301964a316e16c",
            approxSizeKb = 109,
        ),
        FontSpec(
            id = "manrope",
            name = "Manrope",
            category = FontCategory.MODERN,
            cssStack = "'Manrope', system-ui, sans-serif",
            description = "Balanced semi-geometric face with open counters.",
            variable = true,
            minWeight = 200,
            maxWeight = 800,
            downloadUrl = "${BASE}ofl/manrope/Manrope%5Bwght%5D.ttf",
            sha256 = "3ae11c49db0455a3cc33e37d380f20fdb8c7f8b41dc07625c177e3d87a9d6ae6",
            approxSizeKb = 161,
        ),
        FontSpec(
            id = "space-grotesk",
            name = "Space Grotesk",
            category = FontCategory.MODERN,
            cssStack = "'Space Grotesk', system-ui, sans-serif",
            description = "Distinctive technical grotesk with sharp terminals.",
            variable = true,
            minWeight = 300,
            maxWeight = 700,
            downloadUrl = "${BASE}ofl/spacegrotesk/SpaceGrotesk%5Bwght%5D.ttf",
            sha256 = "acad6de1fc93436f5c0f1f4137751ef04f1aea3063e7036535970ffcfbd79f72",
            approxSizeKb = 133,
        ),
        FontSpec(
            id = "inter",
            name = "Inter",
            category = FontCategory.MODERN,
            cssStack = "'Inter', system-ui, sans-serif",
            description = "Neutral high-x-height workhorse crafted for screens.",
            variable = true,
            minWeight = 100,
            maxWeight = 900,
            downloadUrl = "${BASE}ofl/inter/Inter%5Bopsz%2Cwght%5D.ttf",
            sha256 = "29160a80ff49ddcab2c97711247e08b1fab27a484a329ce8b813d820dc559031",
            approxSizeKb = 856,
        ),
        // --- Rounded & Friendly ---
        FontSpec(
            id = "nunito",
            name = "Nunito",
            category = FontCategory.ROUNDED,
            cssStack = "'Nunito', system-ui, sans-serif",
            description = "Soft balanced rounded sans for relaxed reading.",
            variable = true,
            minWeight = 200,
            maxWeight = 1000,
            downloadUrl = "${BASE}ofl/nunito/Nunito%5Bwght%5D.ttf",
            sha256 = "bb55a5ca5c2042335b3991af27c4d0705d0ef41cac6164ac737fd8f2a1e85207",
            approxSizeKb = 270,
        ),
        FontSpec(
            id = "quicksand",
            name = "Quicksand",
            category = FontCategory.ROUNDED,
            cssStack = "'Quicksand', system-ui, sans-serif",
            description = "Light circular rounded geometry with friendly curves.",
            variable = true,
            minWeight = 300,
            maxWeight = 700,
            downloadUrl = "${BASE}ofl/quicksand/Quicksand%5Bwght%5D.ttf",
            sha256 = "39c9b64223561f56aaff6062a6f04063c4fc86809ad6768722c06614d977e1cc",
            approxSizeKb = 122,
        ),
        FontSpec(
            id = "comfortaa",
            name = "Comfortaa",
            category = FontCategory.ROUNDED,
            cssStack = "'Comfortaa', system-ui, sans-serif",
            description = "Bold circular display sans with unmistakable rhythm.",
            variable = true,
            minWeight = 300,
            maxWeight = 700,
            downloadUrl = "${BASE}ofl/comfortaa/Comfortaa%5Bwght%5D.ttf",
            sha256 = "0fc3f45dc48b614db9c39181502544b37217ecbf8bee2fb35886992bc96c5bd3",
            approxSizeKb = 197,
        ),
        FontSpec(
            id = "rubik",
            name = "Rubik",
            category = FontCategory.ROUNDED,
            cssStack = "'Rubik', system-ui, sans-serif",
            description = "Slightly rounded sans with punchy compact headlines.",
            variable = true,
            minWeight = 300,
            maxWeight = 900,
            downloadUrl = "${BASE}ofl/rubik/Rubik%5Bwght%5D.ttf",
            sha256 = "1b3a7437ba2af80e465e773ed60c5036d1ba6ace492d89046dbcf18fb31e4e88",
            approxSizeKb = 351,
        ),
        FontSpec(
            id = "fredoka",
            name = "Fredoka",
            category = FontCategory.ROUNDED,
            cssStack = "'Fredoka', system-ui, sans-serif",
            description = "Playful rounded sans full of expressive warmth.",
            variable = true,
            minWeight = 300,
            maxWeight = 700,
            downloadUrl = "${BASE}ofl/fredoka/Fredoka%5Bwdth%2Cwght%5D.ttf",
            sha256 = "2ba02e68b152868aef9ba28e24b3648c7d457fe6f25c761f2c2c53fb61a73fc8",
            approxSizeKb = 155,
        ),
        // --- Readable & Humanist ---
        FontSpec(
            id = "lexend",
            name = "Lexend",
            category = FontCategory.READABLE,
            cssStack = "'Lexend', system-ui, sans-serif",
            description = "Generous spacing tuned for calm, steady reading.",
            variable = true,
            minWeight = 100,
            maxWeight = 900,
            downloadUrl = "${BASE}ofl/lexend/Lexend%5Bwght%5D.ttf",
            sha256 = "3add53e641fbc81da64da4bb254285e2831b52b029527bc0714e2b9610832ee6",
            approxSizeKb = 172,
        ),
        FontSpec(
            id = "work-sans",
            name = "Work Sans",
            category = FontCategory.READABLE,
            cssStack = "'Work Sans', system-ui, sans-serif",
            description = "Classic early-grotesk proportions adapted for UI.",
            variable = true,
            minWeight = 100,
            maxWeight = 900,
            downloadUrl = "${BASE}ofl/worksans/WorkSans%5Bwght%5D.ttf",
            sha256 = "f50f61f2ba738e239442d40bf1069adb195c224b6a5a73a581fc2f3ed62a9f63",
            approxSizeKb = 353,
        ),
        FontSpec(
            id = "noto-sans",
            name = "Noto Sans",
            category = FontCategory.READABLE,
            cssStack = "'Noto Sans', system-ui, sans-serif",
            description = "Broad multilingual coverage with harmonious weight.",
            variable = true,
            minWeight = 100,
            maxWeight = 900,
            downloadUrl = "${BASE}ofl/notosans/NotoSans%5Bwdth%2Cwght%5D.ttf",
            sha256 = "bfb7bb691513f12e734dc346c03a03f784912432d7e3fa8e56efcf906fe86b3d",
            approxSizeKb = 2001,
        ),
        // --- Serif & Editorial ---
        FontSpec(
            id = "newsreader",
            name = "Newsreader",
            category = FontCategory.SERIF,
            cssStack = "'Newsreader', Georgia, serif",
            description = "Crisp editorial serif built for long-form screens.",
            variable = true,
            minWeight = 200,
            maxWeight = 800,
            downloadUrl = "${BASE}ofl/newsreader/Newsreader%5Bopsz%2Cwght%5D.ttf",
            sha256 = "8a08d13f8a6c0d51be379a60af84f945f65369a67e509ee3c3bdcc421254d7c1",
            approxSizeKb = 441,
        ),
        FontSpec(
            id = "lora",
            name = "Lora",
            category = FontCategory.SERIF,
            cssStack = "'Lora', Georgia, serif",
            description = "Warm calligraphic curves for calm, literary text.",
            variable = true,
            minWeight = 400,
            maxWeight = 700,
            downloadUrl = "${BASE}ofl/lora/Lora%5Bwght%5D.ttf",
            sha256 = "822a6621ccbe8d97d20ac88c1c41f5615c9c2c202eaa75f272cd452aac6475a7",
            approxSizeKb = 207,
        ),
        // --- Monospace ---
        FontSpec(
            id = "jetbrains-mono",
            name = "JetBrains Mono",
            category = FontCategory.MONO,
            cssStack = "'JetBrains Mono', ui-monospace, monospace",
            description = "Tall monospace built for aligned numbers and labels.",
            variable = true,
            minWeight = 100,
            maxWeight = 800,
            downloadUrl = "${BASE}ofl/jetbrainsmono/JetBrainsMono%5Bwght%5D.ttf",
            sha256 = "48715a42ec242c21e9f02692891e147d022299a52e48d5e413e1a942193ffeda",
            approxSizeKb = 183,
        ),
        FontSpec(
            id = "ibm-plex-mono",
            name = "IBM Plex Mono",
            category = FontCategory.MONO,
            cssStack = "'IBM Plex Mono', ui-monospace, monospace",
            description = "Technical mono with clean editorial proportions.",
            variable = false,
            minWeight = 400,
            maxWeight = 400,
            downloadUrl = "${BASE}ofl/ibmplexmono/IBMPlexMono-Regular.ttf",
            sha256 = "6a3412f058c7d8dfd9170c41e85ade48e5156ecb89356110ca57a0a27734af46",
            approxSizeKb = 132,
        ),
    )

    val filterTags: List<String> = listOf(
        "All",
        "Expressive",
        "Modern",
        "Rounded",
        "Readable",
        "Serif",
        "Mono",
    )

    fun isCustomId(id: String?): Boolean = id?.trim()?.startsWith(CUSTOM_PREFIX) == true

    /** Normalizes any font id for skin sharing/fingerprinting. Custom device-local fonts map to "system". */
    fun normalizeForSkin(id: String?): String {
        val clean = id?.trim()?.lowercase().orEmpty()
        if (clean.isEmpty() || isCustomId(clean)) return DEFAULT_ID
        return if (BUILT_IN.any { it.id == clean }) clean else DEFAULT_ID
    }

    fun find(id: String?): FontSpec {
        val clean = id?.trim()?.lowercase().orEmpty()
        return BUILT_IN.firstOrNull { it.id == clean } ?: BUILT_IN.first()
    }
}
