package com.jehutyx.apps.xpidermetal.data.upload

import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.sftp.SftpFailure
import com.jehutyx.apps.xpidermetal.data.sftp.SftpUploadException

object SftpMessages {
    fun describe(strings: AppStrings, e: SftpUploadException): String = when (e.failure) {
        SftpFailure.UNREACHABLE -> strings.get(R.string.sftp_error_unreachable)
        SftpFailure.UNKNOWN_SERVER, SftpFailure.CHANGED_SERVER -> strings.get(R.string.sftp_error_changed)
        SftpFailure.WRONG_CREDENTIALS -> strings.get(R.string.sftp_error_credentials)
        SftpFailure.INVALID_KEY -> strings.get(R.string.sftp_error_key)
        SftpFailure.NO_FOLDER -> strings.get(R.string.sftp_error_no_folder, e.path)
        SftpFailure.NO_PERMISSION -> strings.get(R.string.sftp_error_permission, e.path)
        SftpFailure.WRITE_ERROR -> strings.get(R.string.sftp_error_write, e.path)
    }
}
