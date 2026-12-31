package com.jehutyx.apps.xpidermetal.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.profile.UserProfileRepository
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val profiles: UserProfileRepository,
    private val settingsRepository: AppSettingsRepository
) : ViewModel() {
    val birthday: StateFlow<LocalDate?> = settingsRepository.birthday.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val unreadable = Channel<Unit>(Channel.CONFLATED)

    /** The picture that was chosen could not be read. */
    val failures = unreadable.receiveAsFlow()

    /** One after the other, so that the last letter is the one that stays. */
    private val names = Channel<String>(Channel.CONFLATED)

    init {
        viewModelScope.launch { for (name in names) profiles.setName(name) }
    }

    suspend fun savedName(): String = profiles.profile.first().name

    fun setName(name: String) {
        names.trySend(name)
    }

    fun setPhoto(uri: Uri) {
        viewModelScope.launch { if (!profiles.setPhoto(uri)) unreadable.trySend(Unit) }
    }

    fun removePhoto() {
        viewModelScope.launch { profiles.removePhoto() }
    }

    fun setBirthday(day: LocalDate?) {
        viewModelScope.launch { settingsRepository.setBirthday(day) }
    }
}

/** The photo, the name and the birthday of the user, all of them optional. */
@Composable
internal fun ProfileEditor(modifier: Modifier = Modifier) {
    val viewModel: ProfileViewModel = hiltViewModel()
    val birthday by viewModel.birthday.collectAsStateWithLifecycle()
    val hasPhoto = LocalUserProfile.current.photo != null
    val context = LocalContext.current
    // Null until it is read
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(viewModel) { if (name == null) name = viewModel.savedName() }
    LaunchedEffect(viewModel) {
        viewModel.failures.collect { Toast.makeText(context, context.getString(R.string.profile_photo_failed), Toast.LENGTH_LONG).show() }
    }
    // It needs no permission: only the photo that is chosen can be read
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(viewModel::setPhoto) }
    val choose = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val label = stringResource(if (hasPhoto) R.string.profile_photo_change else R.string.profile_photo_choose)
            ProfilePicture(96.dp, Modifier.clip(CircleShape).clickable(onClickLabel = label, role = Role.Button, onClick = choose))
            Column {
                OutlinedButton(onClick = choose) { Text(label) }
                if (hasPhoto) TextButton(onClick = viewModel::removePhoto) { Text(stringResource(R.string.profile_photo_remove)) }
            }
        }
        OutlinedTextField(
            value = name.orEmpty(),
            onValueChange = {
                name = it.take(UserProfileRepository.MAX_NAME)
                viewModel.setName(name.orEmpty())
            },
            enabled = name != null,
            label = { Text(stringResource(R.string.profile_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = stringResource(R.string.profile_private),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        BirthdayField(birthday, viewModel::setBirthday)
    }
}
