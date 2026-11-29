/*
 * Purpose: closes one lottery's registration and draws it straight away,
 * through the draw_lottery_now Cloud Function (US 02.05.01). It's the model
 * layer's only link to that callable, so controllers and their tests don't
 * depend on Firebase.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 29, 2026, following
 * WaitingListContactRepository. It helped with the Kotlin code and KDoc.
 * Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.model.repository

import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.tasks.await

/**
 * Draws a lottery when its owner asks, instead of waiting for the scheduled
 * draw after registration closes (US 02.05.01).
 */
fun interface LotteryDrawRepository {
    /**
     * Closes the registration of the lottery with this [lotteryId] now and
     * picks its winners. The server checks that this device's profile is an
     * active owner of the lottery, that it's still open and that its
     * registration has opened.
     *
     * @throws Exception if the server refuses the draw or can't be reached.
     */
    suspend fun drawNow(lotteryId: String)
}

/**
 * Calls the `draw_lottery_now` Cloud Function.
 *
 * @param functions the app's Firebase Functions instance.
 */
class CallableLotteryDrawRepository(private val functions: FirebaseFunctions) : LotteryDrawRepository {
    override suspend fun drawNow(lotteryId: String) {
        functions.getHttpsCallable("draw_lottery_now").call(mapOf("lotteryId" to lotteryId)).await()
    }
}
