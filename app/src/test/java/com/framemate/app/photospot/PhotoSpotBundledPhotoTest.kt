package com.framemate.app.photospot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSpotBundledPhotoTest {

    @Test
    fun `앱 안 사진 주소에서 파일 이름을 꺼낸다`() {
        assertEquals("seokchon_lake.jpg", bundledPhotoName("${BUNDLED_PHOTO_PREFIX}seokchon_lake.jpg"))
    }

    @Test
    fun `다른 폴더로 빠져나가거나 이상한 이름은 받지 않는다`() {
        assertNull(bundledPhotoName("${BUNDLED_PHOTO_PREFIX}../secret.jpg"))
        assertNull(bundledPhotoName("${BUNDLED_PHOTO_PREFIX}sub/photo.jpg"))
        assertNull(bundledPhotoName("${BUNDLED_PHOTO_PREFIX}photo.txt"))
        assertNull(bundledPhotoName("${BUNDLED_PHOTO_PREFIX}"))
        assertNull(bundledPhotoName("file:///android_asset/other/photo.jpg"))
    }

    @Test
    fun `공유 사진 주소는 HTTPS와 앱 안 사진만 받는다`() {
        assertTrue(isSharedPhotoAddress("https://example.com/a.jpg"))
        assertTrue(isSharedPhotoAddress("${BUNDLED_PHOTO_PREFIX}seokchon_lake.jpg"))
        assertFalse(isSharedPhotoAddress("http://example.com/a.jpg"))
        assertFalse(isSharedPhotoAddress("file:///sdcard/a.jpg"))
        assertFalse(isSharedPhotoAddress(""))
    }
}
