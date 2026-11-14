package com.framemate.app.camera

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.LifecycleCameraController
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Locale

private const val SAVE_FOLDER = "Pictures/FrameMate"

/**
 * 사진을 찍어 갤러리(Pictures/FrameMate)에 JPEG로 저장한다.
 * 저장이 끝나면 [onSuccess]로 저장된 사진의 Uri를 넘긴다.
 */
fun takePhoto(
    context: Context,
    controller: LifecycleCameraController,
    onSuccess: (Uri) -> Unit,
    onFailure: (Exception) -> Unit,
) {
    val name = "FrameMate_" +
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.KOREA).format(System.currentTimeMillis())

    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, SAVE_FOLDER)
    }

    val outputOptions = ImageCapture.OutputFileOptions.Builder(
        context.contentResolver,
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        values,
    ).build()

    controller.takePicture(
        outputOptions,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                val uri = output.savedUri
                if (uri != null) onSuccess(uri)
                else onFailure(IllegalStateException("저장된 사진 위치를 찾을 수 없어요."))
            }

            override fun onError(exception: ImageCaptureException) {
                onFailure(exception)
            }
        },
    )
}
