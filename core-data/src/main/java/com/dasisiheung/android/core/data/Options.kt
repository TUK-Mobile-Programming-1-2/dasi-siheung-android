package com.dasisiheung.android.core.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.GET

@Serializable
data class OptionChoice(val code: String, val label: String)
@Serializable
data class Options(val signupRoles: List<OptionChoice>, val regions: List<OptionChoice>, val activityTypes: List<OptionChoice>, val facilities: List<OptionChoice>, val buildingUses: List<OptionChoice>, val commercialThemes: List<OptionChoice>, val usePurposes: List<OptionChoice>,
    val proofTypes: List<OptionChoice> = emptyList(), val spaceStatuses: List<OptionChoice> = emptyList(), val reviewDecisions: List<OptionChoice> = emptyList(), val spaceSorts: List<OptionChoice> = emptyList(),
    val applicationStatuses: List<OptionChoice> = emptyList(), val negotiationStatuses: List<OptionChoice> = emptyList(), val offerSides: List<OptionChoice> = emptyList(), val photoPhases: List<OptionChoice> = emptyList(),
    val postCategories: List<OptionChoice> = emptyList(), val reportTargetTypes: List<OptionChoice> = emptyList(), val reportReasons: List<OptionChoice> = emptyList(), val reportStatuses: List<OptionChoice> = emptyList(), val reportActions: List<OptionChoice> = emptyList())

interface OptionsApi {
    @GET("api/v1/options") suspend fun options(): Response<Envelope<Options>>
}

/** Stable read-only handoff: callers render labels and submit codes, without a network dependency. */
interface OptionsReader { suspend fun get(forceRefresh: Boolean = false): ApiResult<Options> }

class OptionsRepository(private val api: OptionsApi, private val nowMillis: () -> Long = System::currentTimeMillis) : OptionsReader {
    private val mutex = Mutex()
    private var cached: Options? = null
    private var cachedAt = 0L
    override suspend fun get(forceRefresh: Boolean): ApiResult<Options> = mutex.withLock {
        val now = nowMillis()
        val value = cached
        if (!forceRefresh && value != null && now >= cachedAt && now - cachedAt < 3_600_000L) {
            return@withLock ApiResult.Success(value, 200)
        }
        when (val result = apiCall { api.options() }) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                val data = result.data ?: return@withLock ApiResult.Failure(ApiResult.Kind.PROTOCOL, result.status)
                cached = data
                cachedAt = nowMillis()
                ApiResult.Success(data, result.status)
            }
        }
    }
}
