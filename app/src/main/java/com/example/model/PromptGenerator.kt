package com.example.model

object PromptGenerator {

    // Exact 10 shot descriptions matching the user's Cozy Kitchen ASMR storyboard
    private val defaultShots = listOf(
        "wide shot of the sunlit kitchen",
        "close-up of the steaming pot",
        "girl smiling softly at the window",
        "hands stirring the soup slowly",
        "green plants swaying in sunlight",
        "wooden utensils on the shelf",
        "golden light rays through the window",
        "apron and sweater texture close-up",
        "gentle steam rising from the pot",
        "girl tasting the soup happily",
        "warm ceramic mugs resting by the window",
        "freshly chopped herbs on the wooden board",
        "soft shadow patterns dancing on the floor",
        "sleeping tabby cat curled on a wooden chair",
        "kettle humming gently beside the stove",
        "linen curtain drifting in the morning breeze",
        "spoons and ladles catching amber reflections",
        "sunlit dust motes floating above the counter",
        "glass spice jars glowing on the wooden shelf",
        "pouring warm broth into a ceramic bowl",
        "close-up of bubbling golden soup surface",
        "soft rain droplets catching warm indoor light",
        "placing a bowl gently onto a woven mat",
        "calm hands wiping the rustic wooden table",
        "slow pullback showing the whole peaceful kitchen"
    )

    private val cafeShots = listOf(
        "wide shot of the warm rainy café corner",
        "raindrops gliding slowly down the window pane",
        "close-up of hot latte steam curling upward",
        "hands cradling a ceramic mug in warm light",
        "soft amber pendant lamp glowing overhead",
        "pages of an open notebook resting on wood",
        "pouring velvety steamed milk into espresso",
        "vintage wooden shelves filled with teacups",
        "potted fern leaves glistening by the glass",
        "gentle ripples across the warm coffee surface"
    )

    private val sakuraShots = listOf(
        "wide shot of the sunlit wooden tea veranda",
        "pink blossom petals drifting past the window",
        "close-up of hot water pouring into a teapot",
        "gentle steam curling over a matcha ceramic bowl",
        "hands whisking green tea with soft rhythm",
        "wooden tray arranged with sweets and linen",
        "dappled sunlight swaying across tatami floor",
        "porcelain teacup glowing in morning light",
        "garden leaves rustling softly in the breeze",
        "peaceful final shot overlooking blooming trees"
    )

    private val sceneDrawableMap = listOf(
        0, // Scene 1: wide shot
        1, // Scene 2: steaming pot close-up
        2, // Scene 3: smiling at window
        3, // Scene 4: hands stirring soup
        2, // Scene 5: green plants by window
        0, // Scene 6: wooden utensils / wide kitchen
        2, // Scene 7: golden light rays through window
        3, // Scene 8: apron & sweater texture
        1, // Scene 9: gentle steam rising from pot
        4  // Scene 10: girl tasting soup happily
    )

    fun buildScenes(
        title: String,
        keywords: String,
        sceneCount: Int,
        customPhotoUris: List<String>,
        customOverrides: Map<Int, String> = emptyMap()
    ): List<ScenePrompt> {
        val cleanTitle = title.trim().ifEmpty { "Cozy Kitchen ASMR" }
        val cleanKeywords = keywords.trim()
        val count = sceneCount.coerceIn(1, 25)
        val shotLibrary = selectShotLibrary(cleanTitle)

        return (1..count).map { index ->
            val shotText = shotLibrary[(index - 1) % shotLibrary.size]
            val generatedPrompt = if (cleanKeywords.isNotEmpty()) {
                "Scene $index: $cleanTitle — $shotText, $cleanKeywords"
            } else {
                "Scene $index: $cleanTitle — $shotText"
            }

            val drawableIndex = if (index <= sceneDrawableMap.size) {
                sceneDrawableMap[index - 1]
            } else {
                (index - 1) % BuiltInScenes.defaultDrawables.size
            }

            val photoUri = if (customPhotoUris.isNotEmpty()) {
                customPhotoUris[(index - 1) % customPhotoUris.size]
            } else {
                null
            }

            val motion = KenBurnsMotion.entries[(index - 1) % KenBurnsMotion.entries.size]

            ScenePrompt(
                number = index,
                shotTitle = shotText.replaceFirstChar { it.uppercase() },
                fullPrompt = customOverrides[index] ?: generatedPrompt,
                fallbackDrawableRes = BuiltInScenes.defaultDrawables[drawableIndex],
                customPhotoUri = photoUri,
                motionType = motion
            )
        }
    }

    fun formatAllPrompts(scenes: List<ScenePrompt>): String =
        scenes.joinToString(separator = "\n\n") { it.fullPrompt }

    private fun selectShotLibrary(title: String): List<String> {
        val lower = title.lowercase()
        return when {
            lower.contains("café") || lower.contains("cafe") || lower.contains("coffee") ->
                cafeShots + defaultShots.drop(cafeShots.size)
            lower.contains("sakura") || lower.contains("tea") || lower.contains("blossom") ->
                sakuraShots + defaultShots.drop(sakuraShots.size)
            else -> defaultShots
        }
    }
}
