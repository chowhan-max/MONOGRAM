package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.data.OfflineMeshManager
import com.example.domain.OfflineMeshUiState
import kotlinx.coroutines.flow.StateFlow
import java.io.File

class OfflineMeshViewModel(
    private val meshManager: OfflineMeshManager,
) : ViewModel() {

    val uiState: StateFlow<OfflineMeshUiState> = meshManager.state

    fun requiredPermissions(): Array<String> = meshManager.requiredRuntimePermissions()

    fun refreshPermissions() {
        meshManager.refreshCapabilitiesAndPermissions()
    }

    fun hostLocalRoom(roomName: String, userId: String, username: String) {
        meshManager.startHostingRoom(
            rawRoomName = roomName,
            userId = userId,
            username = username,
        )
    }

    fun startScanning(userId: String, username: String) {
        meshManager.startScanning(userId = userId, username = username)
    }

    fun joinDiscoveredRoom(endpointId: String) {
        meshManager.connectToPeer(endpointId)
    }

    fun leaveRoom() {
        meshManager.leaveRoomAndStop()
    }

    fun sendText(text: String) {
        meshManager.sendTextMessage(text)
    }

    fun sendPhoto(uri: Uri) {
        meshManager.sendPhotoUri(uri)
    }

    fun sendVoiceNote(file: File, durationMs: Long) {
        meshManager.sendVoiceNoteFile(file, durationMs)
    }

    fun clearError() {
        meshManager.clearError()
    }

    class Factory(
        private val meshManager: OfflineMeshManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return OfflineMeshViewModel(meshManager) as T
        }
    }
}
