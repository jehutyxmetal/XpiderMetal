package com.xpidermetal.app.data.upload

import com.xpidermetal.app.R
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.data.sftp.SftpFailure
import com.xpidermetal.app.data.sftp.SftpUploadException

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
