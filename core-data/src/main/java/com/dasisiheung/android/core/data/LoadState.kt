package com.dasisiheung.android.core.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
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

const val SKELETON_DELAY_MS = 300L

/** [block]을 불러오며 300ms가 지나도 끝나지 않으면 Skeleton으로 바꾼다. */
fun <T> CoroutineScope.loadInto(target: MutableStateFlow<LoadState<T>>, block: suspend () -> T) {
    target.value = LoadState.Pending
    val skeleton = launch {
        delay(SKELETON_DELAY_MS)
        if (target.value == LoadState.Pending) target.value = LoadState.Skeleton
    }
    launch {
        target.value = try {
            LoadState.Loaded(block())
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            LoadState.Failed
        }
        skeleton.cancel()
    }
}