package com.kotlin_compose_minimal

/**
 * Feature flags cho 3 giai đoạn của Pocket Sense (v1.1).
 * PROXY_BASE_URL tự động tách giữa debug (localhost) và release (HTTPS).
 */
object FeatureFlags {
    const val ENABLE_LENS = true      // GĐ 1: CoinLens
    const val ENABLE_SPLIT = true     // GĐ 2: BillSnap
    const val ENABLE_PULSE = true     // GĐ 3: RugPulse

    val PROXY_BASE_URL: String
        get() = BuildConfig.PROXY_BASE_URL

    val IS_DEBUG_PROXY: Boolean
        get() = BuildConfig.DEBUG
}
