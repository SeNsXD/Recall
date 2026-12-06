package com.recall.app.ui.screens

import android.app.Application
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.runtime.*
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.recall.app.data.TemporaryCaptureStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Restores only private draft paths/URI metadata; a camera result never automatically saves a row. */
class TemporaryCaptureViewModel(app: Application, private val state: SavedStateHandle): AndroidViewModel(app) {
    private val store=TemporaryCaptureStore(app)
    var chosenImage by mutableStateOf(state.get<String>("chosen")?.let(Uri::parse))
        private set
    var cameraInFlight by mutableStateOf(state.get<Boolean>("camera") ?: false)
        private set
    /** True while the staged capture is a video rather than a photo (survives process death). */
    var captureIsVideo by mutableStateOf(state.get<Boolean>("video") ?: false)
        private set
    var validating by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var heldForImport=false
    private fun selected(uri: Uri?) { chosenImage=uri;state["chosen"]=uri?.toString() }
    fun clear() {
        if(cameraInFlight || heldForImport || validating) return
        store.delete(state["owned"]);state.remove<String>("owned");selected(null);error=null
    }
    fun choose(uri: Uri?) { if(uri != null) {clear();selected(uri)} }
    fun prepareCamera(video: Boolean=false): Uri? {
        if(cameraInFlight || validating || heldForImport) return null
        clear()
        return try {
            val file=store.create(video);state["owned"]=file.path;state["camera"]=true;state["video"]=video;captureIsVideo=video;cameraInFlight=true
            FileProvider.getUriForFile(getApplication(),"${getApplication<Application>().packageName}.fileprovider",file)
        } catch(_:Exception) { cameraInFlight=false;state["camera"]=false;clear();error="Couldn't prepare the camera. Choose an image instead.";null }
    }
    fun finishCamera(ok: Boolean) {
        if(!cameraInFlight) return
        cameraInFlight=false;state["camera"]=false
        val file=store.owned(state["owned"])
        val video=captureIsVideo
        if(!ok || file == null || !file.isFile || file.length()==0L) {
            clear();if(ok) error=if(video) "The camera didn't produce a video. Try again." else "The camera didn't produce a photo. Try again or choose an image.";return
        }
        validating=true
        viewModelScope.launch {
            try {
                val valid=withContext(Dispatchers.IO) {
                    if(video) {
                        val retriever=MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(file.path)
                            (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) > 0L
                        } finally { runCatching { retriever.release() } }
                    } else {
                        val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                        BitmapFactory.decodeFile(file.path,bounds);bounds.outWidth>0 && bounds.outHeight>0
                    }
                }
                if(valid) selected(FileProvider.getUriForFile(getApplication(),"${getApplication<Application>().packageName}.fileprovider",file))
                else { store.delete(file.path);state.remove<String>("owned");selected(null);error=if(video) "Couldn't read the recorded video. Try again." else "Couldn't read the captured photo. Try again." }
            } catch(_:Exception) { store.delete(file.path);state.remove<String>("owned");selected(null);error=if(video) "Couldn't read the recorded video. Try again." else "Couldn't read the captured photo. Try again." }
            finally { validating=false }
        }
    }
    fun cameraUnavailable() { finishCamera(false);error="No camera app is available. Choose an image instead." }
    fun reconcileOnResume() { if(cameraInFlight) finishCamera(store.owned(state["owned"])?.length()?.let { it>0 } == true) }
    fun holdForImport() { heldForImport=true }
    fun imported() { heldForImport=false;clear() }
    fun releaseImport() { heldForImport=false }
    override fun onCleared() { if(!cameraInFlight && !heldForImport) { validating=false;clear() };super.onCleared() }
}
