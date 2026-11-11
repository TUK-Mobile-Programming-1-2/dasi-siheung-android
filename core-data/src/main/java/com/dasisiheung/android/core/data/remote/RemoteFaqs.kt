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
    val id: Long,
    val category: String? = null,
    val question: String,
    val answer: String,
) {
    override fun toString() = "FaqResponse(id=$id, category=$category)"
}

interface RemoteFaqApi {
    @GET("api/v1/faqs")
    suspend fun faqs(@Query("category") category: FaqCategory? = null): Response<Envelope<List<FaqResponse>>>
}

class RemoteFaqs(private val api: RemoteFaqApi) {
    suspend fun faqs(category: FaqCategory? = null) = apiCall { api.faqs(category) }
}
