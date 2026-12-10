package com.niki914.store

import android.content.Context
import com.niki914.logging.Logger
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

object XIpcStoreRepository {

    private val storeMutexes = ConcurrentHashMap<String, Mutex>()

    suspend fun readJson(context: Context, storeId: String): String {
        val descriptor = StoreDescriptorRegistry.resolveDynamic(storeId) ?: return EMPTY_JSON
        return mutexFor(storeId).withLock {
            try {
                readPersistedJson(context, descriptor) ?: descriptor.defaultJson
            } catch (error: IOException) {
                logReadFailure(descriptor, error)
                descriptor.defaultJson
            } catch (error: SecurityException) {
                logReadFailure(descriptor, error)
                descriptor.defaultJson
            }
        }
    }

    suspend fun writeJson(
        context: Context,
        storeId: String,
        json: String
    ): String {
        val descriptor = StoreDescriptorRegistry.require(storeId)
        return mutexFor(storeId).withLock {
            requireJsonObject(json)
            readPersistedJson(context, descriptor)
            writePersistedJson(context, descriptor, json)
            json
        }
    }

    suspend fun mutateJson(
        context: Context,
        storeId: String,
        path: String,
        valueJson: String
    ): String {
        val descriptor = StoreDescriptorRegistry.require(storeId)
        return mutexFor(storeId).withLock {
            val updatedJson = IpcJsonMutator.mutate(
                json = readPersistedJson(context, descriptor) ?: descriptor.defaultJson,
                path = path,
                valueJson = valueJson
            )
            writePersistedJson(context, descriptor, updatedJson)
            updatedJson
        }
    }

    private fun mutexFor(storeId: String): Mutex {
        return storeMutexes.computeIfAbsent(storeId) { Mutex() }
    }

    private fun readPersistedJson(
        context: Context,
        descriptor: StoreDescriptor
    ): String? {
        val json = ConfigPersistence.readJson(context, descriptor) ?: return null
        if (!isJsonObject(json)) throw IOException("Invalid JSON in ${descriptor.id}")
        return json
    }

    private fun writePersistedJson(
        context: Context,
        descriptor: StoreDescriptor,
        json: String
    ) {
        ConfigPersistence.writeJson(context, descriptor, json)
    }

    private fun logReadFailure(descriptor: StoreDescriptor, error: Exception) {
        Logger.w("niki914_zafiro_XIpcStoreRepository", "Config read failed for ${descriptor.id}: ${error.javaClass.simpleName}")
    }

    private fun requireJsonObject(json: String) {
        JSONObject(json)
    }

    private fun isJsonObject(json: String): Boolean {
        return try {
            JSONObject(json)
            true
        } catch (_: JSONException) {
            false
        }
    }

    private const val EMPTY_JSON = "{}"
}
