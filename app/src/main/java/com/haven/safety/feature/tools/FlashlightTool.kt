package com.haven.safety.feature.tools

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FlashlightTool(private val context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private var strobeJob: Job? = null
    private var isStrobeActive = false

    private fun getFlashlightCameraId(): String? {
        try {
            cameraManager?.cameraIdList?.forEach { id ->
                val characteristics = cameraManager.getCameraCharacteristics(id)
                val hasFlash = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
                if (hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    return id
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    fun toggleStrobe(scope: CoroutineScope, onStateChanged: (Boolean) -> Unit) {
        if (isStrobeActive) {
            stopStrobe()
            onStateChanged(false)
        } else {
            startStrobe(scope)
            onStateChanged(true)
        }
    }

    fun startStrobe(scope: CoroutineScope) {
        val cameraId = getFlashlightCameraId() ?: return
        isStrobeActive = true

        strobeJob = scope.launch(Dispatchers.Default) {
            var isOn = false
            while (isActive && isStrobeActive) {
                try {
                    isOn = !isOn
                    cameraManager?.setTorchMode(cameraId, isOn)
                    delay(120) // Fast strobe effect
                } catch (e: CameraAccessException) {
                    e.printStackTrace()
                    break
                }
            }
            try {
                cameraManager?.setTorchMode(cameraId, false)
            } catch (ignored: Exception) {}
        }
    }

    fun stopStrobe() {
        isStrobeActive = false
        strobeJob?.cancel()
        strobeJob = null
        val cameraId = getFlashlightCameraId()
        if (cameraId != null) {
            try {
                cameraManager?.setTorchMode(cameraId, false)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
