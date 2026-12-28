package com.jehutyx.apps.xpidermetal.ui.settings

import android.content.ActivityNotFoundException
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.glyph.GlyphScreen

/** What each toy does. They are turned on in the settings of the phone, and an app can only open them. */
@Composable
internal fun GlyphSettings() {
    val context = LocalContext.current
    var isMissing by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.glyph_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Toy(R.drawable.glyph_surprise, R.string.surprise_me, R.string.glyph_surprise_desc)
    Toy(R.drawable.glyph_cover, R.string.glyph_cover, R.string.glyph_cover_desc)
    Toy(R.drawable.glyph_vis, R.string.glyph_vis, R.string.glyph_vis_desc)
    OutlinedButton(
        onClick = {
            isMissing = try {
                context.startActivity(GlyphScreen.toysSettings())
                false
            } catch (_: ActivityNotFoundException) {
                true
            } catch (_: SecurityException) {
                true
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) { Text(stringResource(R.string.glyph_open)) }
    if (isMissing) {
        Text(stringResource(R.string.glyph_missing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun Toy(picture: Int, name: Int, description: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(picture), contentDescription = null, modifier = Modifier.size(88.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(name), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(description), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
