package com.isla2d.betablocker.ml

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.android.gms.tasks.Task
import java.util.concurrent.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

class MLContentDetector(context: Context) {
    private val faceDetector: FaceDetector = FaceDetection.getClient()
    private var objectDetector = setupObjectDetector(context)

    companion object {
        const val FACE = "FACE"
        const val PERSON = "PERSON"
        const val HAND = "HAND"
        const val HEAD = "HEAD"
    }

    private fun setupObjectDetector(context: Context): com.google.mlkit.vision.objects.ObjectDetector {
        val options = ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build()
        return ObjectDetection.getClient(options)
    }

    suspend fun detectFaces(bitmap: Bitmap): List<DetectedObject> {
        val faces = faceDetector.process(InputImage.fromBitmap(bitmap, 0)).awaitResult()
        return faces.map { face ->
            DetectedObject(
                type = FACE,
                boundingBox = face.boundingBox,
                confidence = 0.95f,
                label = "Face"
            )
        }
    }

    suspend fun detectObjects(bitmap: Bitmap): List<DetectedObject> {
        val detectedObjects = objectDetector.process(InputImage.fromBitmap(bitmap, 0)).awaitResult()
        return detectedObjects.mapNotNull { obj ->
            val label = obj.labels.firstOrNull()?.text ?: return@mapNotNull null
            val type = when {
                label.contains("person", ignoreCase = true) -> PERSON
                label.contains("hand", ignoreCase = true) -> HAND
                label.contains("head", ignoreCase = true) -> HEAD
                else -> label
            }

            DetectedObject(
                type = type,
                boundingBox = obj.boundingBox,
                confidence = obj.labels.firstOrNull()?.confidence ?: 0.5f,
                label = label
            )
        }
    }

    suspend fun detectAllContent(bitmap: Bitmap): List<DetectedObject> {
        val faces = detectFaces(bitmap)
        val objects = try {
            detectObjects(bitmap)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e("MLContentDetector", "Object detection failed; retaining face detections", error)
            emptyList()
        }
        return (faces + objects).distinctBy { "${it.boundingBox}" }
    }

    fun close() {
        faceDetector.close()
        objectDetector.close()
    }

    private suspend fun <T> Task<T>.awaitResult(): T =
        suspendCancellableCoroutine { continuation ->
            addOnSuccessListener { result ->
                if (continuation.isActive) continuation.resume(result)
            }
            addOnFailureListener { error ->
                if (continuation.isActive) continuation.resumeWithException(error)
            }
            addOnCanceledListener {
                if (continuation.isActive) {
                    continuation.cancel(CancellationException("ML Kit detection was cancelled"))
                }
            }
        }
}

data class DetectedObject(
    val type: String,
    val boundingBox: android.graphics.Rect,
    val confidence: Float,
    val label: String
)
