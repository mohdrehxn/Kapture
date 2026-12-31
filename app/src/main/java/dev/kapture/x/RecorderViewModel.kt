package dev.kapture.x

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import javax.inject.Inject

private val Context.preferences by preferencesDataStore("capture")
private val config = stringPreferencesKey("profile_v1")

private fun RecordingSettings.encode() = JSONObject()
    .put("profile", profile).put("height", height).put("fps", fps).put("mbps", mbps)
    .put("audio", audio.name).put("mic", micGain.toDouble()).put("internal", internalGain.toDouble())
    .put("rate", sampleRate).put("channels", channels).put("aac", audioKbps)
    .put("ns", noiseSuppression).put("countdown", countdown).put("prefix", prefix).put("theme", theme)
    .toString()

private fun JSONObject.decode() = RecordingSettings(
    getString("profile"), getInt("height"), getInt("fps"), getInt("mbps"),
    AudioMode.valueOf(getString("audio")), getDouble("mic").toFloat(), getDouble("internal").toFloat(),
    getInt("rate"), getInt("channels"), getInt("aac"), getBoolean("ns"), getInt("countdown"),
    getString("prefix"), getString("theme")
)

@HiltViewModel
class RecorderViewModel @Inject constructor(
    @ApplicationContext private val context: Context, val session: Session
) : ViewModel() {
    val settings = MutableStateFlow(RecordingSettings())
    val options = MutableStateFlow(emptyList<VideoOption>())
    val free = MutableStateFlow(0L)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = runCatching { context.preferences.data.first()[config]?.let { JSONObject(it).decode() } }
                .getOrNull() ?: RecordingSettings()
            settings.value = saved
            refresh()
            while (isActive) {
                free.value = availableBytes()
                delay(5000)
            }
        }
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            val available = runCatching { videoOptions(context) }.getOrDefault(emptyList())
            options.value = available
            settings.value = settings.value.supportedBy(available)
            if (available.isEmpty()) session.message("No supported AVC screen encoder found on this display.")
        }
    }

    fun save(value: RecordingSettings) {
        if (session.phase.busy) return
        val adjusted = value.supportedBy(options.value)
        settings.value = adjusted
        viewModelScope.launch {
            try {
                context.preferences.edit { it[config] = adjusted.encode() }
            } catch (_: java.io.IOException) {
                session.message("Settings work for this session but could not be saved. Check storage.")
            }
        }
    }
}
