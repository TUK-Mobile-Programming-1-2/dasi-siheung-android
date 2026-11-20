package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.Envelope
import com.dasisiheung.android.core.data.PageQuery
import com.dasisiheung.android.core.data.PageResponse
import com.dasisiheung.android.core.data.RawNumberSerializer
import com.dasisiheung.android.core.data.SpacePhotoResponse
import com.dasisiheung.android.core.data.apiCall
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames
import retrofit2.Response
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.time.LocalDate

/*
 * Mobile contracts from the frozen /v3/api-docs of 2026-11-05 (sha256 6cfbae5a...). Conventions in this package:
 * - Responses: enum-like values stay strings, so a code the server adds later never breaks decoding. The spec marks no
 *   response field as required, so everything but the id is nullable: a missing value stays missing, it is never invented.
 * - Requests and queries use enums, so an unknown code cannot be sent. Limits (lengths, ranges) stay the server's: it answers INVALID_INPUT.
 * - Dates and times are the server's text, kept verbatim. Authorization is passed in by the caller on every call:
 *   wrap reads in AuthorizedCalls.read and mutations in AuthorizedCalls.mutateOnce.
 * - toString never prints personal text, locations or signed links.
 */

enum class Region { JEONGWANG, GEOBUKSEOM, BAEGOT }
@Serializable enum class ActivityType { POPUP_STORE, EXHIBITION, EXPERIENCE, CLASS, MEETING }
enum class UsePurpose { SALES, PROMOTION, MARKET_TEST, PORTFOLIO, COMMUNITY }
enum class Facility { WIFI, ELECTRICITY, WATER, RESTROOM, AIR_CONDITIONER, HEATING, PARKING, TABLE_CHAIR, DISPLAY_SHELF, SINK, SIGNBOARD }
enum class SpaceSort { LATEST, PRICE_ASC, PRICE_DESC, AREA_DESC, POPULAR, RATING }

/** GET /api/v1/spaces filters; every one is optional. The server wants [startDate] and [endDate] together. */
data class SpaceSearch(
    val region: Region? = null, val activityType: ActivityType? = null, val purpose: UsePurpose? = null,
    val startDate: LocalDate? = null, val endDate: LocalDate? = null, val minPrice: Int? = null, val maxPrice: Int? = null,
    val facilities: List<Facility>? = null, val keyword: String? = null, val sort: SpaceSort? = null,
    val headcount: Int? = null, val negotiableOnly: Boolean? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SpaceSummaryResponse(
    val id: Long, val title: String? = null, val region: String? = null, val address: String? = null, val thumbnailUrl: String? = null,
    val dailyPrice: Int? = null, @Serializable(with = RawNumberSerializer::class) val areaSqm: String? = null,
    @JsonNames("capacity", "maxHeadcount") val maxCapacity: Int? = null,
    @JsonNames("negotiable") val priceNegotiable: Boolean? = null,
    val commercialTheme: String? = null, val activityTypes: List<String> = emptyList(), val latitude: Double? = null, val longitude: Double? = null,
    val favoriteCount: Int? = null, val reviewCount: Int? = null, @Serializable(with = RawNumberSerializer::class) val ratingAverage: String? = null,
) {
    override fun toString() = "SpaceSummaryResponse(id=$id)"
}

@Serializable data class ProviderProfile(val id: Long, val name: String? = null) {
    override fun toString() = "ProviderProfile(id=$id)"
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SpaceDetailResponse(
    val id: Long, val region: String? = null, val title: String? = null, val description: String? = null, val rules: String? = null,
    val address: String? = null, val buildingName: String? = null, val unitNumber: String? = null, val latitude: Double? = null, val longitude: Double? = null,
    @Serializable(with = RawNumberSerializer::class) val areaSqm: String? = null,
    @JsonNames("capacity", "maxHeadcount") val maxCapacity: Int? = null,
    val buildingUse: String? = null, val buildingUseEtc: String? = null, val commercialTheme: String? = null,
    val dailyPrice: Int? = null, @JsonNames("negotiable") val priceNegotiable: Boolean? = null,
    /** Backend #48: lent items in the provider's order; absent on an older server. */
    val equipment: List<EquipmentItem> = emptyList(),
    val facilities: List<String> = emptyList(), val activityTypes: List<String> = emptyList(),
    val availableDates: List<String> = emptyList(), val photos: List<SpacePhotoResponse> = emptyList(), val provider: ProviderProfile? = null,
    val favoriteCount: Int? = null, val reviewCount: Int? = null, @Serializable(with = RawNumberSerializer::class) val ratingAverage: String? = null,
    val favorited: Boolean? = null,
) {
    override fun toString() = "SpaceDetailResponse(id=$id)"
}

/**
 * Schema EquipmentItem (backend #48): a lent item in the provider's order. The one type for both the public space detail
 * and the provider's space writes.
 */
@Serializable
data class EquipmentItem(val name: String, val quantity: Int) {
    override fun toString() = "EquipmentItem(quantity=$quantity)" // the name is the provider's text
}

@Serializable
data class MapMarker(val id: Long, val title: String? = null, val region: String? = null, val dailyPrice: Int? = null, val latitude: Double? = null, val longitude: Double? = null) {
    override fun toString() = "MapMarker(id=$id)"
}
/** [truncated]: the server cut the area at its 300 marker limit, so the map must not read as complete. */
@Serializable data class SpaceMapResponse(val markers: List<MapMarker> = emptyList(), val truncated: Boolean? = null)
@Serializable data class RecommendationResponse(val space: SpaceSummaryResponse? = null, @Serializable(with = RawNumberSerializer::class) val score: String? = null, val reasons: List<String> = emptyList())
@Serializable data class FavoriteResponse(val spaceId: Long, val favorited: Boolean? = null, val favoriteCount: Int? = null)

interface RemoteSpacesApi {
    @GET("api/v1/spaces")
    suspend fun search(
        @Query("region") region: Region?, @Query("activityType") activityType: ActivityType?, @Query("purpose") purpose: UsePurpose?,
        @Query("startDate") startDate: LocalDate?, @Query("endDate") endDate: LocalDate?, @Query("minPrice") minPrice: Int?, @Query("maxPrice") maxPrice: Int?,
        @Query("facilities") facilities: List<@JvmSuppressWildcards Facility>?, @Query("keyword") keyword: String?, @Query("sort") sort: SpaceSort?,
        @Query("headcount") headcount: Int?, @Query("negotiableOnly") negotiableOnly: Boolean?,
        @Query("page") page: Int, @Query("size") size: Int,
    ): Response<Envelope<PageResponse<SpaceSummaryResponse>>>

    /** The token is optional: without one, [SpaceDetailResponse.favorited] is false. */
    @GET("api/v1/spaces/{spaceId}")
    suspend fun detail(@Header("Authorization") authorization: String?, @Path("spaceId") spaceId: Long): Response<Envelope<SpaceDetailResponse>>

    @GET("api/v1/spaces/map")
    suspend fun markers(
        @Query("swLat") swLat: Double, @Query("swLng") swLng: Double, @Query("neLat") neLat: Double, @Query("neLng") neLng: Double,
        @Query("activityType") activityType: ActivityType?, @Query("maxPrice") maxPrice: Int?,
    ): Response<Envelope<SpaceMapResponse>>

    @GET("api/v1/spaces/recommendations")
    suspend fun recommendations(
        @Query("purpose") purpose: UsePurpose?, @Query("activityType") activityType: ActivityType?,
        @Query("startDate") startDate: LocalDate?, @Query("endDate") endDate: LocalDate?, @Query("limit") limit: Int?,
    ): Response<Envelope<List<RecommendationResponse>>>

    @PUT("api/v1/spaces/{spaceId}/favorite")
    suspend fun addFavorite(@Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long): Response<Envelope<FavoriteResponse>>

    @DELETE("api/v1/spaces/{spaceId}/favorite")
    suspend fun removeFavorite(@Header("Authorization") authorization: String, @Path("spaceId") spaceId: Long): Response<Envelope<FavoriteResponse>>

    @GET("api/v1/members/me/favorites")
    suspend fun myFavorites(@Header("Authorization") authorization: String, @Query("page") page: Int, @Query("size") size: Int): Response<Envelope<PageResponse<SpaceSummaryResponse>>>
}

class RemoteSpaces(private val api: RemoteSpacesApi) {
    suspend fun search(filter: SpaceSearch = SpaceSearch(), query: PageQuery = PageQuery()) = apiCall {
        api.search(
            filter.region, filter.activityType, filter.purpose, filter.startDate, filter.endDate,
            filter.minPrice, filter.maxPrice, filter.facilities, filter.keyword, filter.sort,
            filter.headcount, filter.negotiableOnly,
            query.page, query.size,
        )
    }
    suspend fun detail(spaceId: Long, authorization: String? = null) = apiCall { api.detail(authorization, spaceId) }
    suspend fun markers(swLat: Double, swLng: Double, neLat: Double, neLng: Double, activityType: ActivityType? = null, maxPrice: Int? = null) =
        apiCall { api.markers(swLat, swLng, neLat, neLng, activityType, maxPrice) }
    suspend fun recommendations(purpose: UsePurpose? = null, activityType: ActivityType? = null, startDate: LocalDate? = null, endDate: LocalDate? = null, limit: Int? = null): ApiResult<List<RecommendationResponse>> =
        apiCall { api.recommendations(purpose, activityType, startDate, endDate, limit) }
    suspend fun addFavorite(authorization: String, spaceId: Long) = apiCall { api.addFavorite(authorization, spaceId) }
    suspend fun removeFavorite(authorization: String, spaceId: Long) = apiCall { api.removeFavorite(authorization, spaceId) }
    suspend fun myFavorites(authorization: String, query: PageQuery = PageQuery()) = apiCall { api.myFavorites(authorization, query.page, query.size) }
}
