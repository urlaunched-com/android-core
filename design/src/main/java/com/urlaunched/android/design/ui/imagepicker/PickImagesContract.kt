package com.urlaunched.android.design.ui.imagepicker

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia

/** Picks up to [maxImages] images. The contract for several images refuses a maximum of one, so two are inside. */
internal class PickImagesContract(private val maxImages: Int) : ActivityResultContract<Unit, List<Uri>>() {
    private val pickOne = PickVisualMedia()
    private val pickSeveral = if (maxImages > 1) PickMultipleVisualMedia(maxImages) else null

    override fun createIntent(context: Context, input: Unit): Intent {
        val request = PickVisualMediaRequest(PickVisualMedia.ImageOnly)
        return pickSeveral?.createIntent(context, request) ?: pickOne.createIntent(context, request)
    }

    // Without a photo picker on the device a file manager is opened, which knows no maximum
    override fun parseResult(resultCode: Int, intent: Intent?): List<Uri> =
        pickSeveral?.parseResult(resultCode, intent)?.take(maxImages)
            ?: listOfNotNull(pickOne.parseResult(resultCode, intent))
}