package com.framemate.app.camera

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 참고 사진을 앱 전용 폴더에 복사해서 보관한다.
 *
 * Photo Picker로 받은 Uri는 **앱이 실행 중일 때만** 읽을 수 있어서,
 * 앱을 껐다 켜거나 화면이 다시 만들어지면 사진이 안 보일 수 있다.
 * 그래서 고르는 즉시 앱 폴더(files/references)에 복사하고, 복사본의 Uri를 쓴다.
 *
 * - 지금은 "현재 참고 사진" 한 장만 보관 (새로 고르면 이전 것은 삭제)
 * - 앱을 다시 켜도 [current]로 마지막 참고 사진을 이어서 쓸 수 있음
 * - 다른 앱이나 갤러리에서는 보이지 않음 (앱 삭제 시 함께 삭제)
 */
object ReferenceStore {

    private const val DIR_NAME = "references"

    private fun dir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    /** 마지막으로 고른 참고 사진. 없으면 null. */
    fun current(context: Context): Uri? =
        dir(context).listFiles()
            ?.filter { it.isFile }
            ?.maxByOrNull { it.lastModified() }
            ?.let(Uri::fromFile)

    /**
     * [source] 사진을 앱 폴더로 복사하고 복사본 Uri를 돌려준다. 실패하면 null.
     * 포토스팟 이미지 등 다른 곳에서 받은 사진도 이걸로 넣으면 된다.
     */
    suspend fun import(context: Context, source: Uri): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val folder = dir(context)
            val target = File(folder, "ref_${System.currentTimeMillis()}.img")
            context.contentResolver.openInputStream(source).use { input ->
                requireNotNull(input) { "사진을 열 수 없어요" }
                target.outputStream().use { output -> input.copyTo(output) }
            }
            // 이전 참고 사진 정리
            folder.listFiles()?.filter { it != target }?.forEach { it.delete() }
            Uri.fromFile(target)
        }.getOrNull()
    }

    /** 참고 사진 해제 (보관 중인 파일 삭제). */
    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        dir(context).listFiles()?.forEach { it.delete() }
    }
}
