package com.jehutyx.apps.xpidermetal.ui.broadcast

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.broadcast.BroadcastRepository
import com.jehutyx.apps.xpidermetal.ui.skin.DropdownMenu
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

private const val FILE_NAME = "xpidermetal-radio-podcasts.opml"

@HiltViewModel
class BroadcastFileViewModel @Inject constructor(private val repository: BroadcastRepository, private val strings: AppStrings) : ViewModel() {
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun export(uri: Uri) = work(R.string.broadcast_export_failed) {
        val (stations, podcasts) = repository.exportTo(uri)
        strings.get(R.string.broadcast_exported, counted(stations, podcasts))
    }

    fun import(uri: Uri) = work(R.string.broadcast_import_failed) {
        val (stations, podcasts) = repository.importFrom(uri)
        if (stations + podcasts == 0) strings.get(R.string.broadcast_import_nothing)
        else strings.get(R.string.broadcast_imported, counted(stations, podcasts))
    }

    private fun counted(stations: Int, podcasts: Int): String =
        strings.plural(R.plurals.broadcast_stations, stations) + ", " + strings.plural(R.plurals.broadcast_podcast_count, podcasts)

    private fun work(failure: Int, action: suspend () -> String) {
        viewModelScope.launch {
            val message = try {
                action()
            } catch (_: IOException) {
                strings.get(failure)
            } catch (_: SecurityException) {
                strings.get(failure)
            }
            _messages.send(message)
        }
    }
}

/** To take the stations and podcasts to a file, or bring them from one. */
@Composable
internal fun BroadcastFileMenu(viewModel: BroadcastFileViewModel) {
    val context = LocalContext.current
    var isOpen by remember { mutableStateOf(false) }
    val creator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-opml")) { uri -> uri?.let(viewModel::export) }
    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::import) }
    LaunchedEffect(viewModel) { viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() } }
    Box {
        IconButton(onClick = { isOpen = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.broadcast_options)) }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.broadcast_import)) },
                onClick = {
                    isOpen = false
                    // Few apps know the type of an OPML
                    opener.launch(arrayOf("*/*"))
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.broadcast_export)) },
                onClick = {
                    isOpen = false
                    creator.launch(FILE_NAME)
                }
            )
        }
    }
}
