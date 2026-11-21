package com.dasisiheung.android.feature.explore

/** Installed-app link for the creator's space detail. Keep the prefix in sync with the app manifest. */
object SpaceShareLink {
    private const val PREFIX = "dasi-siheung://space/"
    private val idFormat = Regex("[1-9][0-9]{0,18}")

    /**
     * 메신저가 붙이는 `?utm_source=…`·`#…`·끝의 `/`는 떼고 첫 경로 조각만 공간 번호로 읽는다.
     * 매니페스트 필터(pathPrefix="/")가 이런 링크도 앱으로 보내므로, 여기서 버리면 앱만 열리고 아무 일도 없다.
     */
    fun spaceId(uri: String?): String? {
        if (uri == null || !uri.startsWith(PREFIX)) return null
        val path = uri.removePrefix(PREFIX).substringBefore('#').substringBefore('?').removeSuffix("/")
        return path.takeIf(::isValidId)
    }

    /** 검증된 공간 번호의 표준 링크. */
    fun uri(spaceId: String): String = PREFIX + spaceId

    internal fun shareText(spaceId: String, name: String, address: String): String {
        val description = "$name · 다시, 시흥\n$address"
        if (!isValidId(spaceId)) return description
        return "$description\n\n$PREFIX$spaceId\nAndroid 다시, 시흥 앱에서 이용자 계정으로 열 수 있어요."
    }

    // The remote space API takes a positive Long. Encoded or noncanonical IDs are rejected.
    private fun isValidId(id: String): Boolean = idFormat.matches(id) && id.toLongOrNull() != null
}
