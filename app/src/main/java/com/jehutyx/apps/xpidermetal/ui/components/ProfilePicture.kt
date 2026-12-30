package com.jehutyx.apps.xpidermetal.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.profile.UserProfile

val LocalUserProfile = staticCompositionLocalOf { UserProfile() }

/** The photo of the user, or the logo of the app if there is none. */
@Composable
internal fun ProfilePicture(size: Dp, modifier: Modifier = Modifier) {
    val photo = LocalUserProfile.current.photo
    if (photo == null) {
        AppLogoCircle(size, modifier)
    } else {
        AsyncImage(
            model = photo,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(CircleShape)
        )
    }
}

/** The launcher art leaves an empty margin around the circle, so it is scaled to fill it. */
@Composable
internal fun AppLogoCircle(size: Dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.mipmap.ic_launcher_foreground),
        contentDescription = null,
        modifier = modifier.size(size).clip(CircleShape).scale(1.64f)
    )
}
