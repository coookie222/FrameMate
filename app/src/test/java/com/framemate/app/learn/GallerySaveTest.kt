package com.framemate.app.learn

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.io.IOException
import java.io.OutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class GallerySaveTest {
    @get:Rule val files = TemporaryFolder()
    private lateinit var context: Context
    private lateinit var provider: GalleryProvider
    private lateinit var source: File

    @Before fun setUp() {
        context = RuntimeEnvironment.getApplication()
        source = files.newFile("photo.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        provider = GalleryProvider(files.newFile("output.jpg"))
        ShadowContentResolver.registerProviderInternal("media", provider)
        shadowOf(context.contentResolver).registerOutputStreamSupplier(
            Uri.parse("content://media/external/images/media/1"),
        ) {
            if (provider.failWrite) object : OutputStream() {
                override fun write(value: Int) { throw IOException("Simulated storage failure") }
            } else provider.output.outputStream()
        }
    }

    @Test fun publishesOnlyAfterCopyCompletes() {
        assertTrue(copyToGallery(context, source))
        assertEquals(1, provider.inserted!!.getAsInteger(MediaStore.Images.Media.IS_PENDING).toInt())
        assertEquals("photo.jpg", provider.inserted!!.getAsString(MediaStore.MediaColumns.DISPLAY_NAME))
        assertArrayEquals(source.readBytes(), provider.bytesAtPublish)
        assertEquals(0, provider.published!!.getAsInteger(MediaStore.Images.Media.IS_PENDING).toInt())
        assertFalse(provider.deleted)
    }

    @Test fun missingSourceDoesNotCreateGalleryEntry() {
        assertFalse(copyToGallery(context, File(files.root, "missing.jpg")))
        assertNull(provider.inserted)
    }

    @Test fun outputFailureDeletesPendingEntry() {
        provider.failWrite = true
        assertFalse(copyToGallery(context, source))
        assertTrue(provider.deleted)
        assertNull(provider.published)
    }

    @Test fun publishFailureDeletesPendingEntry() {
        provider.failPublish = true
        assertFalse(copyToGallery(context, source))
        assertTrue(provider.deleted)
    }

    @Test fun insertFailureReturnsFalseWithoutDeletingAnotherEntry() {
        provider.failInsert = true
        assertFalse(copyToGallery(context, source))
        assertFalse(provider.deleted)
        assertNull(provider.published)
    }

    private class GalleryProvider(val output: File) : ContentProvider() {
        var inserted: ContentValues? = null
        var published: ContentValues? = null
        var bytesAtPublish: ByteArray? = null
        var deleted = false
        var failWrite = false
        var failPublish = false
        var failInsert = false
        override fun onCreate() = true
        override fun insert(uri: Uri, values: ContentValues?): Uri? {
            if (failInsert) return null
            inserted = ContentValues(values)
            return Uri.parse("content://media/external/images/media/1")
        }
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int {
            bytesAtPublish = output.readBytes()
            if (failPublish) return 0
            published = ContentValues(values)
            return 1
        }
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int {
            deleted = true
            return 1
        }
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? = null
        override fun getType(uri: Uri) = "image/jpeg"
    }
}
