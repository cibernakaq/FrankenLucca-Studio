// SPDX-License-Identifier: MPL-2.0 OR GPL-3.0-only
// FL-Provenance: ORIGINAL_SOLO_AUTHORED
package com.quixotic7.remotefm1.util

import kotlinx.coroutines.CancellationException

/**
 * Like [kotlin.runCatching], but rethrows [CancellationException] and JVM [Error]
 * so structured coroutine cancellation and fatal runtime errors are never swallowed.
 */
@Suppress("TooGenericExceptionCaught")
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (ce: CancellationException) {
    throw ce
} catch (err: Error) {
    throw err
} catch (ex: Exception) {
    Result.failure(ex)
}
