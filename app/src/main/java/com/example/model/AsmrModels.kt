package com.example.model

import androidx.annotation.DrawableRes
import com.example.R

enum class VideoResolution(val label: String, val width: Int, val height: Int) {
    HD_720("720p", 1280, 720),
    FHD_1080("1080p", 1920, 1080);

    fun dimensionsFor(aspect: AspectRatio): Pair<Int, Int> {
        val longSide = width
        val shortSide = height
        return when (aspect) {
            AspectRatio.LANDSCAPE_16_9 -> longSide to shortSide
            AspectRatio.PORTRAIT_9_16 -> shortSide to longSide
            AspectRatio.SQUARE_1_1 -> shortSide to shortSide
        }
    }
}

enum class AspectRatio(
    val shortLabel: String,
    val burmeseLabel: String,
    val ratioValue: Float
) {
    LANDSCAPE_16_9("16:9", "16:9 ဘေးလှဲ", 16f / 9f),
    PORTRAIT_9_16("9:16", "9:16 ထောင်လိုက်", 9f / 16f),
    SQUARE_1_1("1:1", "1:1 စတုရန်း", 1f)
}

enum class VideoFps(val value: Int, val label: String) {
    FPS_30(30, "30"),
    FPS_60(60, "60")
}

enum class AmbientProfile(
    val displayName: String,
    val subtitle: String
) {
    SIMMERING("Simmering Soup", "နူးညံ့သော ဟင်းရည်ဆူသံ"),
    SOFT_RAIN("Soft Rain", "ပြတင်းပေါက် မိုးစက်သံ"),
    WARM_HEARTH("Warm Hearth", "မီးဖိုပျော့ အပူသံ"),
    MORNING_BREEZE("Morning Breeze", "မနက်ခင်း လေပြေသံ")
}

data class ScenePreset(
    val id: String,
    val chipLabel: String,
    val title: String,
    val keywords: String,
    val ambientProfile: AmbientProfile
)

data class ScenePrompt(
    val number: Int,
    val shotTitle: String,
    val fullPrompt: String,
    @DrawableRes val fallbackDrawableRes: Int,
    val customPhotoUri: String? = null,
    val motionType: KenBurnsMotion = KenBurnsMotion.ZOOM_IN
)

enum class KenBurnsMotion {
    ZOOM_IN,
    ZOOM_OUT,
    PAN_LEFT_TO_RIGHT,
    PAN_RIGHT_TO_LEFT,
    GENTLE_RISE
}

data class ExportedVideoRecord(
    val id: String,
    val title: String,
    val filePath: String,
    val resolutionLabel: String,
    val aspectLabel: String,
    val fps: Int,
    val sceneCount: Int,
    val totalDurationSeconds: Int,
    val hasAmbientAudio: Boolean,
    val ambientName: String,
    val fileSizeBytes: Long,
    val createdAtMillis: Long,
    val thumbnailUri: String? = null
)

data class VideoGenerationProgress(
    val isGenerating: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "",
    val currentScene: Int = 0,
    val totalScenes: Int = 0
)

object BuiltInScenes {
    val defaultDrawables = listOf(
        R.drawable.img_scene_kitchen_wide,
        R.drawable.img_scene_steaming_pot,
        R.drawable.img_scene_window_plants,
        R.drawable.img_scene_stirring_soup,
        R.drawable.img_scene_tasting_soup
    )

    val presets = listOf(
        ScenePreset(
            id = "cozy_kitchen",
            chipLabel = "Cozy Kitchen",
            title = "Cozy Kitchen ASMR",
            keywords = "anime girl, brown ponytail, dusty pink sweater, cream floral apron, wooden kitchen, golden sunlight, green plants, steaming pot, hand-painted",
            ambientProfile = AmbientProfile.SIMMERING
        ),
        ScenePreset(
            id = "rainy_cafe",
            chipLabel = "Rainy Café",
            title = "Rainy Café ASMR",
            keywords = "warm wooden café, soft rain on glass window, steaming latte cup, glowing amber lamp, vintage bookshelf, cozy sweater, hand-painted watercolor",
            ambientProfile = AmbientProfile.SOFT_RAIN
        ),
        ScenePreset(
            id = "hearth_evening",
            chipLabel = "Warm Hearth",
            title = "Evening Hearth ASMR",
            keywords = "wooden cottage kitchen, soft glowing hearth fire, ceramic teapot, folded linen towel, warm shadows, herbal aroma, peaceful night, hand-painted",
            ambientProfile = AmbientProfile.WARM_HEARTH
        ),
        ScenePreset(
            id = "sakura_tea",
            chipLabel = "Sakura Morning",
            title = "Sakura Tea Morning ASMR",
            keywords = "sunlit veranda, soft pink blossom petals, matcha tea bowl, bamboo whisk, wooden tray, morning breeze, green garden view, hand-painted",
            ambientProfile = AmbientProfile.MORNING_BREEZE
        )
    )
}
