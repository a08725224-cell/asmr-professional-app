package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ProjectStore
import com.example.model.AmbientProfile
import com.example.model.AspectRatio
import com.example.model.BuiltInScenes
import com.example.model.ExportedVideoRecord
import com.example.model.PromptGenerator
import com.example.model.ScenePreset
import com.example.model.ScenePrompt
import com.example.model.VideoFps
import com.example.model.VideoGenerationProgress
import com.example.model.VideoResolution
import com.example.video.AmbientPreviewPlayer
import com.example.video.AsmrVideoEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class AppTab {
    STUDIO,
    PROMPTS,
    VIDEOS
}

data class AsmrUiState(
    val activeTab: AppTab = AppTab.STUDIO,
    val selectedPresetId: String = BuiltInScenes.presets.first().id,
    val title: String = BuiltInScenes.presets.first().title,
    val keywords: String = BuiltInScenes.presets.first().keywords,
    val sceneCount: Int = 10,
    val sceneDurationSeconds: Int = 5,
    val resolution: VideoResolution = VideoResolution.HD_720,
    val fps: VideoFps = VideoFps.FPS_30,
    val aspectRatio: AspectRatio = AspectRatio.LANDSCAPE_16_9,
    val includeAmbientAudio: Boolean = true,
    val ambientProfile: AmbientProfile = AmbientProfile.SIMMERING,
    val auditioningProfile: AmbientProfile? = null,
    val customPhotoUris: List<String> = emptyList(),
    val promptOverrides: Map<Int, String> = emptyMap(),
    val scenes: List<ScenePrompt> = PromptGenerator.buildScenes(
        title = BuiltInScenes.presets.first().title,
        keywords = BuiltInScenes.presets.first().keywords,
        sceneCount = 10,
        customPhotoUris = emptyList()
    ),
    val generationProgress: VideoGenerationProgress = VideoGenerationProgress(),
    val exports: List<ExportedVideoRecord> = emptyList(),
    val activePlaybackId: String? = null,
    val editingScene: ScenePrompt? = null
) {
    val totalDurationSeconds: Int get() = sceneCount * sceneDurationSeconds
    val activePlaybackRecord: ExportedVideoRecord?
        get() = exports.firstOrNull { it.id == activePlaybackId } ?: exports.firstOrNull()
}

sealed interface StudioEvent {
    data class Toast(val message: String) : StudioEvent
}

class AsmrStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val store = ProjectStore(application)
    private val previewPlayer = AmbientPreviewPlayer()
    private var encodeJob: Job? = null

    private val _uiState = MutableStateFlow(
        AsmrUiState(
            exports = store.loadExports(),
            activePlaybackId = store.loadExports().firstOrNull()?.id
        )
    )
    val uiState: StateFlow<AsmrUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<StudioEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<StudioEvent> = _events.asSharedFlow()

    fun selectTab(tab: AppTab) {
        if (tab != AppTab.STUDIO) {
            stopAudioAudition()
        }
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun applyPreset(preset: ScenePreset) {
        _uiState.update { state ->
            val updated = state.copy(
                selectedPresetId = preset.id,
                title = preset.title,
                keywords = preset.keywords,
                ambientProfile = preset.ambientProfile,
                promptOverrides = emptyMap()
            )
            updated.rebuildScenes()
        }
        _events.tryEmit(StudioEvent.Toast("Loaded ${preset.chipLabel} preset"))
    }

    fun updateTitle(value: String) {
        _uiState.update { it.copy(title = value, selectedPresetId = "").rebuildScenes() }
    }

    fun updateKeywords(value: String) {
        _uiState.update { it.copy(keywords = value, selectedPresetId = "").rebuildScenes() }
    }

    fun updateSceneCount(value: Int) {
        val clamped = value.coerceIn(1, 25)
        _uiState.update { it.copy(sceneCount = clamped).rebuildScenes() }
    }

    fun updateSceneDuration(value: Int) {
        val clamped = value.coerceIn(1, 10)
        _uiState.update { it.copy(sceneDurationSeconds = clamped) }
    }

    fun updateResolution(resolution: VideoResolution) {
        _uiState.update { it.copy(resolution = resolution) }
    }

    fun updateFps(fps: VideoFps) {
        _uiState.update { it.copy(fps = fps) }
    }

    fun updateAspectRatio(aspectRatio: AspectRatio) {
        _uiState.update { it.copy(aspectRatio = aspectRatio) }
    }

    fun toggleAmbientAudio(enabled: Boolean) {
        if (!enabled) stopAudioAudition()
        _uiState.update { it.copy(includeAmbientAudio = enabled) }
    }

    fun selectAmbientProfile(profile: AmbientProfile) {
        _uiState.update { it.copy(ambientProfile = profile, includeAmbientAudio = true) }
    }

    fun toggleAudition(profile: AmbientProfile) {
        previewPlayer.toggle(profile) { active ->
            _uiState.update { it.copy(auditioningProfile = active) }
        }
    }

    fun stopAudioAudition() {
        previewPlayer.stop()
        _uiState.update { it.copy(auditioningProfile = null) }
    }

    fun addCustomPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val newStrings = uris.map { it.toString() }
        _uiState.update { state ->
            val combined = (state.customPhotoUris + newStrings).distinct().take(25)
            state.copy(customPhotoUris = combined).rebuildScenes()
        }
        _events.tryEmit(StudioEvent.Toast("${uris.size} photo(s) added"))
    }

    fun removeCustomPhoto(uriString: String) {
        _uiState.update { state ->
            state.copy(customPhotoUris = state.customPhotoUris.filterNot { it == uriString })
                .rebuildScenes()
        }
    }

    fun clearCustomPhotos() {
        _uiState.update { it.copy(customPhotoUris = emptyList()).rebuildScenes() }
    }

    fun openSceneEditor(scene: ScenePrompt) {
        _uiState.update { it.copy(editingScene = scene) }
    }

    fun dismissSceneEditor() {
        _uiState.update { it.copy(editingScene = null) }
    }

    fun saveScenePrompt(sceneNumber: Int, editedText: String) {
        _uiState.update { state ->
            val trimmed = editedText.trim()
            val newOverrides = if (trimmed.isEmpty()) {
                state.promptOverrides - sceneNumber
            } else {
                state.promptOverrides + (sceneNumber to trimmed)
            }
            state.copy(promptOverrides = newOverrides, editingScene = null).rebuildScenes()
        }
        _events.tryEmit(StudioEvent.Toast("Scene $sceneNumber updated"))
    }

    fun resetSceneOverrides() {
        _uiState.update { it.copy(promptOverrides = emptyMap()).rebuildScenes() }
        _events.tryEmit(StudioEvent.Toast("Prompts reset to template"))
    }

    fun copyAllPrompts() {
        val text = PromptGenerator.formatAllPrompts(_uiState.value.scenes)
        copyToClipboard("ASMR Scene Prompts", text)
        _events.tryEmit(StudioEvent.Toast("Prompts အားလုံး Copy ကူးပြီးပါပြီ ✓"))
    }

    fun copySinglePrompt(scene: ScenePrompt) {
        copyToClipboard("Scene ${scene.number}", scene.fullPrompt)
        _events.tryEmit(StudioEvent.Toast("Scene ${scene.number} copied"))
    }

    fun shareAllPrompts(context: Context) {
        val state = _uiState.value
        val text = buildString {
            appendLine(state.title.ifBlank { "Cozy Kitchen ASMR" })
            appendLine("${state.sceneCount} Scenes • ${state.sceneDurationSeconds}s each • ${state.resolution.label} ${state.aspectRatio.shortLabel}")
            appendLine()
            append(PromptGenerator.formatAllPrompts(state.scenes))
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, state.title)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share Prompts").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun generateVideo() {
        val state = _uiState.value
        if (state.generationProgress.isGenerating) return
        stopAudioAudition()

        val request = AsmrVideoEncoder.ExportRequest(
            title = state.title,
            scenes = state.scenes,
            sceneDurationSeconds = state.sceneDurationSeconds,
            resolution = state.resolution,
            aspectRatio = state.aspectRatio,
            fps = state.fps,
            includeAmbientAudio = state.includeAmbientAudio,
            ambientProfile = state.ambientProfile
        )

        encodeJob = viewModelScope.launch {
            val result = AsmrVideoEncoder.generateMp4(
                context = getApplication(),
                request = request,
                onProgress = { progress ->
                    _uiState.update { it.copy(generationProgress = progress) }
                }
            )

            result.onSuccess { record ->
                _uiState.update { current ->
                    val updatedExports = listOf(record) + current.exports
                    store.saveExports(updatedExports)
                    current.copy(
                        exports = updatedExports,
                        activePlaybackId = record.id,
                        activeTab = AppTab.VIDEOS,
                        generationProgress = VideoGenerationProgress()
                    )
                }
                _events.tryEmit(StudioEvent.Toast("Video ထုတ်ပြီးပါပြီ! (${record.totalDurationSeconds}s MP4)"))
            }.onFailure { err ->
                _uiState.update { it.copy(generationProgress = VideoGenerationProgress()) }
                if (err is CancellationException) {
                    _events.tryEmit(StudioEvent.Toast("Video export cancelled"))
                } else {
                    _events.tryEmit(StudioEvent.Toast("Export error: ${err.message ?: "Unable to encode video"}"))
                }
            }
        }
    }

    fun cancelGeneration() {
        encodeJob?.cancel()
        encodeJob = null
        _uiState.update { it.copy(generationProgress = VideoGenerationProgress()) }
    }

    fun selectVideoForPlayback(record: ExportedVideoRecord) {
        _uiState.update { it.copy(activePlaybackId = record.id) }
    }

    fun saveVideoToGallery(record: ExportedVideoRecord) {
        viewModelScope.launch {
            val res = AsmrVideoEncoder.saveToGallery(getApplication(), record)
            res.onSuccess {
                _events.tryEmit(StudioEvent.Toast("Saved to Movies/ASMR Professional"))
            }.onFailure { err ->
                _events.tryEmit(StudioEvent.Toast("Save failed: ${err.message ?: "Try sharing instead"}"))
            }
        }
    }

    fun shareVideo(context: Context, record: ExportedVideoRecord) {
        val file = File(record.filePath)
        if (!file.exists()) {
            _events.tryEmit(StudioEvent.Toast("Video file no longer exists"))
            return
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, record.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share ASMR Video").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun deleteExport(record: ExportedVideoRecord) {
        runCatching { File(record.filePath).delete() }
        _uiState.update { state ->
            val updated = state.exports.filterNot { it.id == record.id }
            store.saveExports(updated)
            state.copy(
                exports = updated,
                activePlaybackId = if (state.activePlaybackId == record.id) updated.firstOrNull()?.id else state.activePlaybackId
            )
        }
        _events.tryEmit(StudioEvent.Toast("Video deleted"))
    }

    private fun copyToClipboard(label: String, text: String) {
        val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun AsmrUiState.rebuildScenes(): AsmrUiState = copy(
        scenes = PromptGenerator.buildScenes(
            title = title,
            keywords = keywords,
            sceneCount = sceneCount,
            customPhotoUris = customPhotoUris,
            customOverrides = promptOverrides
        )
    )

    override fun onCleared() {
        super.onCleared()
        previewPlayer.stop()
        encodeJob?.cancel()
    }
}
