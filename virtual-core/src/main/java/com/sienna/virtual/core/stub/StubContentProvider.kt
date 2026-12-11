package com.sienna.virtual.core.stub

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.UriMatcher
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.util.Log
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.client.VContextWrapper

/**
 * Stub Content Provider
 * Placeholder provider declared in manifest for each virtual process
 * Handles cross-process data access for virtualized apps
 */
abstract class StubContentProvider : ContentProvider() {

    companion object {
        private const val TAG = "StubContentProvider"
        private const val URI_MATCH_CODE = 1
    }

    private val uriMatcher = UriMatcher(UriMatcher.NO_MATCH).apply {
        addURI(authority, "*", URI_MATCH_CODE)
    }

    override fun onCreate(): Boolean {
        Log.d(TAG, "StubContentProvider created: $authority")

        val context = context ?: return false
        val intent = Intent().apply {
            putExtra(VirtualConstants.EXTRA_CLONE_CONFIG, getCloneConfigFromAuthority(authority))
        }
        val cloneConfig = getCloneConfigFromAuthority(authority)
        val userId = getUserIdFromAuthority(authority)

        if (cloneConfig != null && userId >= 0) {
            wrapContext(context, cloneConfig, userId)
        }

        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        // Forward to target provider
        return forwardToTarget(uri)?.query(uri, projection, selection, selectionArgs, sortOrder)
    }

    override fun getType(uri: Uri): String? {
        return forwardToTarget(uri)?.getType(uri)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        return forwardToTarget(uri)?.insert(uri, values)
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        return forwardToTarget(uri)?.delete(uri, selection, selectionArgs) ?: 0
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int {
        return forwardToTarget(uri)?.update(uri, values, selection, selectionArgs) ?: 0
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val uri = Uri.parse("content://$authority/$method")
        return forwardToTarget(uri)?.call(method, arg, extras)
    }

    private fun forwardToTarget(uri: Uri): ContentProvider? {
        // In a full implementation, this would look up the target provider
        // and delegate the call to it in the appropriate virtual process
        return null
    }

    private fun wrapContext(context: Context, config: com.sienna.virtual.common.model.CloneConfig, userId: Int) {
        try {
            val wrapper = VContextWrapper.get(context, config.packageName, userId, config.id)
            val field = ContentProvider::class.java.getDeclaredField("mContext")
            field.isAccessible = true
            field.set(this, wrapper)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to wrap context", e)
        }
    }

    private fun getCloneConfigFromAuthority(authority: String): com.sienna.virtual.common.model.CloneConfig? {
        // Parse authority: com.sienna.virtual.stub.provider.p0
        val parts = authority.split(".")
        val processPart = parts.lastOrNull()
        if (processPart != null && processPart.startsWith("p")) {
            val userId = processPart.substring(1).toIntOrNull() ?: -1
            // Look up clone config from engine
            return com.sienna.virtual.core.VirtualEngine.getInstance()
                .getAllClones()
                .firstOrNull { it.userId == userId }
        }
        return null
    }

    private fun getUserIdFromAuthority(authority: String): Int {
        val parts = authority.split(".")
        val processPart = parts.lastOrNull()
        return processPart?.substring(1)?.toIntOrNull() ?: -1
    }

    // Concrete stub classes for each process (C0-C19)
    // These are referenced in AndroidManifest.xml as StubContentProvider$C0, etc.
    class C0 : StubContentProvider()
    class C1 : StubContentProvider()
    class C2 : StubContentProvider()
    class C3 : StubContentProvider()
    class C4 : StubContentProvider()
    class C5 : StubContentProvider()
    class C6 : StubContentProvider()
    class C7 : StubContentProvider()
    class C8 : StubContentProvider()
    class C9 : StubContentProvider()
    class C10 : StubContentProvider()
    class C11 : StubContentProvider()
    class C12 : StubContentProvider()
    class C13 : StubContentProvider()
    class C14 : StubContentProvider()
    class C15 : StubContentProvider()
    class C16 : StubContentProvider()
    class C17 : StubContentProvider()
    class C18 : StubContentProvider()
    class C19 : StubContentProvider()
}