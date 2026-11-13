package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.Envelope
import com.dasisiheung.android.core.data.apiCall
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

@Serializable
enum class FaqCategory { ACCOUNT, APPLICATION, SPACE, COMMUNITY, ETC }

@Serializable
data class FaqResponse(
    val id: Long = 0,
    val category: String? = null,
    val question: String? = null,
    val answer: String? = null,
) {
    override fun toString() = "FaqResponse(id=$id, category=$category)"
}

/** Public: no login. The server returns every item at once, in the order the admin chose. */
interface RemoteFaqsApi {
    @GET("api/v1/faqs")
    suspend fun list(@Query("category") category: String? = null): Response<Envelope<List<FaqResponse>>>
}

class RemoteFaqs(private val api: RemoteFaqsApi) {
    suspend fun list(category: String? = null) = apiCall { api.list(category) }
}
