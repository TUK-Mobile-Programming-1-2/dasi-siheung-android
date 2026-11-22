package com.dasisiheung.android.feature.provider

import com.dasisiheung.android.feature.provider.ProviderViewModel.Companion.MAX_DIGITS

internal fun SpaceDraft.inputLimitError(prev: SpaceDraft): String? {
    fun grew(value: String, old: String, max: Int) = value != old && value.length > max
    val tooLong = grew(name, prev.name, MAX_SPACE_TITLE) || grew(address, prev.address, MAX_SPACE_ADDRESS) ||
        grew(description, prev.description, MAX_SPACE_DESCRIPTION) || grew(rules, prev.rules, MAX_SPACE_RULES) ||
        grew(buildingName, prev.buildingName, MAX_BUILDING_NAME) || grew(unitNumber, prev.unitNumber, MAX_UNIT_NUMBER) ||
        grew(latitude, prev.latitude, 25) || grew(longitude, prev.longitude, 25) ||
        equipment.any { row -> grew(row.name, prev.equipment.firstOrNull { it.id == row.id }?.name.orEmpty(), MAX_EQUIPMENT_NAME) }
    // A count typed past its range or with a non-digit is refused as typed, never cut: "1520" must not become "152".
    fun badCount(value: String, old: String, max: Int) = value != old && (value.length > max.toString().length || !value.all(Char::isDigit))
    return when {
        equipment.size > MAX_EQUIPMENT && equipment.size > prev.equipment.size -> "비품은 ${MAX_EQUIPMENT}줄까지 적을 수 있어요"
        equipment.any { row -> grew(row.quantity, prev.equipment.firstOrNull { it.id == row.id }?.quantity.orEmpty(), MAX_DIGITS) } -> "숫자는 ${MAX_DIGITS}자리까지 입력할 수 있어요"
        listOf(area to prev.area, capacity to prev.capacity, pricePerDay to prev.pricePerDay).any { (n,o) -> grew(n,o,MAX_DIGITS) } -> "숫자는 ${MAX_DIGITS}자리까지 입력할 수 있어요"
        badCount(capacity, prev.capacity, MAX_CAPACITY) -> "최대 수용 인원은 1~${MAX_CAPACITY}명, 숫자로 입력해 주세요"
        equipment.any { row -> badCount(row.quantity, prev.equipment.firstOrNull { it.id == row.id }?.quantity.orEmpty(), MAX_EQUIPMENT_QUANTITY) } ->
            "비품 수량은 1~${MAX_EQUIPMENT_QUANTITY}개, 숫자로 입력해 주세요"
        grew(buildingUseEtc, prev.buildingUseEtc, MAX_BUILDING_USE_ETC) -> "기타 건축물 용도는 ${MAX_BUILDING_USE_ETC}자까지 쓸 수 있어요"
        tooLong -> "입력할 수 있는 길이를 넘었어요"
        availableDates.size > MAX_AVAILABLE_DATES -> "이용 가능 날짜는 ${MAX_AVAILABLE_DATES}일까지 고를 수 있어요"
        else -> null
    }
}

internal fun SpaceDraft.bounded(): SpaceDraft = copy(
    name = name.take(MAX_SPACE_TITLE), address = address.take(MAX_SPACE_ADDRESS), description = description.take(MAX_SPACE_DESCRIPTION),
    rules = rules.take(MAX_SPACE_RULES), buildingName = buildingName.take(MAX_BUILDING_NAME), unitNumber = unitNumber.take(MAX_UNIT_NUMBER),
    buildingUseEtc = buildingUseEtc.take(MAX_BUILDING_USE_ETC),
    latitude = latitude.take(25), longitude = longitude.take(25),
    equipment = equipment.take(MAX_EQUIPMENT).map { it.copy(name = it.name.take(MAX_EQUIPMENT_NAME), quantity = it.quantity.take(MAX_DIGITS)) }, area = area.take(MAX_DIGITS), capacity = capacity.take(MAX_DIGITS),
    pricePerDay = if (pricePerDay.length > MAX_DIGITS && pricePerDay.take(MAX_DIGITS).toIntOrNull() == null) "" else pricePerDay.take(MAX_DIGITS), availableDates = availableDates.take(MAX_AVAILABLE_DATES),
)
