package com.hazemafaneh.babymonitorpro.capture

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorSpaceCreateDeviceGray
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake

/**
 * Decodes only as much picture as the detector needs, then lets CoreGraphics do the
 * greyscale conversion on the way into a one-byte-per-pixel context.
 *
 * Previously went through `UIImage.imageWithData`, which decodes the full 720p frame —
 * on the camera device, on every frame, immediately after that frame was encoded. The
 * thumbnail path asks libjpeg for the next power of two above the target instead.
 */
@OptIn(ExperimentalForeignApi::class)
actual fun downscaleToGray(jpeg: ByteArray, width: Int, height: Int): ByteArray? {
    if (jpeg.isEmpty() || width <= 0 || height <= 0) return null

    // Twice the target: ImageIO rounds the scale to a power of two and may land just
    // under a bare maximum, and a detector fed an upscaled 40 x 30 sees blur as stillness.
    val image = decodeJpegThumbnail(jpeg, maxOf(width, height) * 2) ?: return null

    try {
        val output = ByteArray(width * height)
        val drawn = output.usePinned { pinned ->
            // One byte per pixel, no alpha: CoreGraphics does the greyscale conversion.
            //
            // Both Core Graphics objects are released by hand. Kotlin/Native does not manage
            // them, and this runs on every captured frame — a night at 12 fps is half a
            // million contexts, on the phone that has to survive until morning.
            val colorSpace = CGColorSpaceCreateDeviceGray()
            val context = CGBitmapContextCreate(
                data = pinned.addressOf(0),
                width = width.convert(),
                height = height.convert(),
                bitsPerComponent = 8.convert(),
                bytesPerRow = width.convert(),
                space = colorSpace,
                bitmapInfo = CGImageAlphaInfo.kCGImageAlphaNone.value,
            )
            CGColorSpaceRelease(colorSpace)
            if (context == null) return@usePinned false

            CGContextDrawImage(
                context,
                CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()),
                image,
            )
            CGContextRelease(context)
            true
        }
        return if (drawn) output else null
    } finally {
        CGImageRelease(image)
    }
}
