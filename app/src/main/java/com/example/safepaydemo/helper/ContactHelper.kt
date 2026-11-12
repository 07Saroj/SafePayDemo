package com.example.safepaydemo.helper

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

data class CallerInfo(
    val number: String?,
    val isSavedContact: Boolean,
    val contactName: String?,
)

object ContactHelper {

    /**
     * Checks if the given phone number belongs to a saved contact in the user's phonebook.
     * Safely checks for READ_CONTACTS permission before querying ContactsContract.
     */
    fun getCallerInfo(context: Context, phoneNumber: String?): CallerInfo {
        if (phoneNumber.isNullOrBlank()) {
            return CallerInfo(number = null, isSavedContact = false, contactName = null)
        }

        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            return CallerInfo(number = phoneNumber, isSavedContact = false, contactName = null)
        }

        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber),
            )
            val projection = arrayOf(
                ContactsContract.PhoneLookup.DISPLAY_NAME,
            )

            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                    val contactName = if (nameIndex >= 0) cursor.getString(nameIndex) else null
                    CallerInfo(
                        number = phoneNumber,
                        isSavedContact = true,
                        contactName = contactName,
                    )
                } else {
                    CallerInfo(
                        number = phoneNumber,
                        isSavedContact = false,
                        contactName = null,
                    )
                }
            } ?: CallerInfo(number = phoneNumber, isSavedContact = false, contactName = null)
        } catch (e: Exception) {
            e.printStackTrace()
            CallerInfo(number = phoneNumber, isSavedContact = false, contactName = null)
        }
    }
}
