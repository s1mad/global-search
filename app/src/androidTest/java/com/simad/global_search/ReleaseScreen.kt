package com.simad.global_search

import android.app.Instrumentation
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import org.junit.Assert.assertTrue

internal fun Instrumentation.captureReleaseScreen(name: String) {
    require(name.matches(Regex("[a-z-]+")))
    val image = uiAutomation.takeScreenshot()
    val descriptors = uiAutomation.executeShellCommandRwe(
        "dd of=/sdcard/Download/global-search-release-$name.png",
    )
    try {
        ParcelFileDescriptor.AutoCloseOutputStream(descriptors[1]).use {
            assertTrue(
                image.compress(
                    Bitmap.CompressFormat.PNG,
                    100,
                    it,
                ),
            )
        }
        ParcelFileDescriptor.AutoCloseInputStream(descriptors[0]).use { it.readBytes() }
        ParcelFileDescriptor.AutoCloseInputStream(descriptors[2]).use { it.readBytes() }
    } finally {
        image.recycle()
    }
}
