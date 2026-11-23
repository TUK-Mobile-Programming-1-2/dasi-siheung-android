package com.dasisiheung.android.core.data.explore

const val SUBMITTED_PLAN_MAX = 2_000

/** 서버 제한을 적용하기 전의 활동 계획. 가격 제안이 있으면 비품은 제안 메시지에 들어간다. */
fun submittedPlanText(draft: ApplicationDraft, negotiable: Boolean): String = buildString {
    val offer = draft.price.trim().replace(",", "").toIntOrNull()
    val hasOffer = negotiable && offer != null && offer > 0
    append(draft.plan.ifBlank { draft.purpose })
    if (draft.visitors.isNotBlank()) append("\n예상 방문객: ${draft.visitors.trim()}")
    if (!hasOffer && draft.equipment.isNotBlank()) append("\n필요 비품: ${draft.equipment.trim()}")
}
