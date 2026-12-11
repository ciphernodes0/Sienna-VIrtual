package com.sienna.virtual.core.service

import android.accounts.Account
import android.accounts.AccountManager
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.client.VContextWrapper
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap

/**
 * Virtual Account Manager
 * Isolates accounts per clone and provides stub accounts for Google sign-in
 */
object VAccountsManager {

    private const val TAG = "VAccountsManager"

    private val sAccountsCache = ConcurrentHashMap<String, Array<Account>>()
    private val sAuthTokenCache = ConcurrentHashMap<String, String>()

    fun getService(context: Context): AccountManager {
        val config = findCloneConfig(context)
        if (config != null) {
            return createVirtualAccountManager(config)
        }
        return context.getSystemService(Context.ACCOUNT_SERVICE) as AccountManager
    }

    private fun findCloneConfig(context: Context): CloneConfig? {
        if (context is VContextWrapper) {
            return VirtualEngine.getInstance().getCloneByPackage(context.packageName)
        }
        return null
    }

    private fun createVirtualAccountManager(config: CloneConfig): AccountManager {
        val baseManager = VirtualEngine.getInstance().hostContext.getSystemService(Context.ACCOUNT_SERVICE) as AccountManager

        return Proxy.newProxyInstance(
            AccountManager::class.java.classLoader,
            arrayOf(AccountManager::class.java),
            AccountManagerInvocationHandler(baseManager, config)
        ) as AccountManager
    }

    /**
     * Add a virtual account for a clone
     */
    fun addAccountForClone(cloneId: String, account: Account) {
        val accounts = sAccountsCache.getOrPut(cloneId) { arrayOf() }.toMutableList()
        if (!accounts.contains(account)) {
            accounts.add(account)
            sAccountsCache[cloneId] = accounts.toTypedArray()
        }
    }

    /**
     * Remove a virtual account for a clone
     */
    fun removeAccountForClone(cloneId: String, account: Account) {
        val accounts = sAccountsCache[cloneId]?.toMutableList()
        if (accounts != null) {
            accounts.remove(account)
            sAccountsCache[cloneId] = accounts.toTypedArray()
        }
    }

    /**
     * Get virtual accounts for a clone
     */
    fun getAccountsForClone(cloneId: String): Array<Account> {
        return sAccountsCache[cloneId] ?: arrayOf()
    }

    /**
     * Create a Google account for GMS compatibility
     */
    fun createGoogleAccount(cloneId: String, email: String = "virtual@gmail.com"): Account {
        val account = Account(email, "com.google")
        addAccountForClone(cloneId, account)
        return account
    }

    private class AccountManagerInvocationHandler(
        private val base: AccountManager,
        private val config: CloneConfig
    ) : java.lang.reflect.InvocationHandler {

        override fun invoke(proxy: Any, method: java.lang.reflect.Method, args: Array<out Any>?): Any {
            return when (method.name) {
                "getAccounts" -> {
                    val type = args?.getOrNull(0) as? String
                    val accounts = getAccountsForClone(config.id)
                    if (type == "com.google" || type == null) {
                        return accounts
                    }
                    return accounts.filter { it.type == type }.toTypedArray()
                }
                "getAccountsByType" -> {
                    val type = args?.getOrNull(0) as? String
                    return getAccountsForClone(config.id).filter { it.type == type }.toTypedArray()
                }
                "addAccountExplicitly" -> {
                    val account = args?.getOrNull(0) as? Account
                    val password = args?.getOrNull(1) as? String
                    if (account != null) {
                        addAccountForClone(config.id, account)
                        return true
                    }
                    false
                }
                "removeAccount" -> {
                    val account = args?.getOrNull(0) as? Account
                    if (account != null) {
                        removeAccountForClone(config.id, account)
                        // Return a dummy future
                        return android.accounts.AccountManagerFuture { true }
                    }
                    return android.accounts.AccountManagerFuture { false }
                }
                "getAuthToken" -> {
                    val account = args?.getOrNull(0) as? Account
                    val authTokenType = args?.getOrNull(1) as? String
                    if (account != null && authTokenType != null) {
                        val cacheKey = "${config.id}:${account.name}:$authTokenType"
                        val token = sAuthTokenCache[cacheKey]
                        if (token != null) return token
                        // Generate a fake OAuth token for Google
                        if (account.type == "com.google" && authTokenType.contains("oauth2")) {
                            val fakeToken = "ya29.a0AfH6SMC${System.currentTimeMillis()}"
                            sAuthTokenCache[cacheKey] = fakeToken
                            return fakeToken
                        }
                    }
                    method.invoke(base, *args?.toTypedArray() ?: emptyArray())
                }
                "invalidateAuthToken" -> {
                    val accountType = args?.getOrNull(0) as? String
                    val authToken = args?.getOrNull(1) as? String
                    if (authToken != null) {
                        sAuthTokenCache.values.removeAll { it == authToken }
                    }
                    method.invoke(base, *args?.toTypedArray() ?: emptyArray())
                }
                "setAuthToken" -> {
                    val account = args?.getOrNull(0) as? Account
                    val authTokenType = args?.getOrNull(1) as? String
                    val authToken = args?.getOrNull(2) as? String
                    if (account != null && authTokenType != null && authToken != null) {
                        val cacheKey = "${config.id}:${account.name}:$authTokenType"
                        sAuthTokenCache[cacheKey] = authToken
                    }
                    method.invoke(base, *args?.toTypedArray() ?: emptyArray())
                }
                "getUserData" -> {
                    val account = args?.getOrNull(0) as? Account
                    val key = args?.getOrNull(1) as? String
                    // Return empty string for user data
                    ""
                }
                "setUserData" -> {
                    method.invoke(base, *args?.toTypedArray() ?: emptyArray())
                }
                else -> method.invoke(base, *args?.toTypedArray() ?: emptyArray())
            }
        }
    }

    fun init() {
        Log.i(TAG, "VAccountsManager initialized")
    }
}