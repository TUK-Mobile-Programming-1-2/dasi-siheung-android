package com.dasisiheung.android.core.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/*
 * 목록·상세 불러오기 상태. 여러 기능 모듈(02 공통, 03 탐색·신청 …)이 같이 쓴다.
 * 정의서 로딩 정책: 300ms 안에 오면 스켈레톤 없이 바로 그린다(깜빡임 방지).
 */

sealed interface LoadState<out T> {
    data object Pending : LoadState<Nothing>
    data object Skeleton : LoadState<Nothing>
    data class Loaded<T>(val data: T) : LoadState<T>
    data object Failed : LoadState<Nothing>
}

/** Loaded일 때의 데이터, 아니면 null. */
val <T> LoadState<T>.dataOrNull: T? get() = (this as? LoadState.Loaded)?.data

/** 지금 값이 Loaded일 때만 데이터를 [transform]으로 바꾼다(원자적 update). 아니면 그대로 둔다. */
inline fun <T> MutableStateFlow<LoadState<T>>.updateLoaded(transform: (T) -> T) {
    update { if (it is LoadState.Loaded) LoadState.Loaded(transform(it.data)) else it }
}

const val SKELETON_DELAY_MS = 300L

/**
 * 실패하면 null. 취소는 그대로 전달한다.
 * 서버 연결이 끊겨도 앱이 멈추면 안 되는 보조 데이터(홈 목록·지도·후기 요약 등)를 불러올 때 쓴다.
 */
suspend inline fun <T> tryOrNull(block: () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}

/**
 * [SKELETON_DELAY_MS] 뒤에 [onElapsed]를 부르는 타이머. 불러오기가 끝나면 돌려받은 Job을 cancel 한다.
 * Pending인지 확인할지 말지는 [onElapsed]가 정한다(화면마다 조건이 다르다).
 */
fun CoroutineScope.launchSkeletonTimer(onElapsed: () -> Unit): Job = launch {
    delay(SKELETON_DELAY_MS)
    onElapsed()
}

/** [block]을 불러오며 300ms가 지나도 끝나지 않으면 Skeleton으로 바꾼다. */
fun <T> CoroutineScope.loadInto(target: MutableStateFlow<LoadState<T>>, block: suspend () -> T) =
    loadInto({ target.value }, { target.value = it }, block)

/** 상태를 [get]·[set]으로 읽고 쓰는 [loadInto]. 상태가 StateFlow 하나가 아닌 UI 상태 안에 들어 있을 때 쓴다. */
fun <T> CoroutineScope.loadInto(get: () -> LoadState<T>, set: (LoadState<T>) -> Unit, block: suspend () -> T) {
    set(LoadState.Pending)
    val skeleton = launchSkeletonTimer {
        if (get() == LoadState.Pending) set(LoadState.Skeleton)
    }
    launch {
        set(
            try {
                LoadState.Loaded(block())
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                LoadState.Failed
            }
        )
        skeleton.cancel()
    }
}