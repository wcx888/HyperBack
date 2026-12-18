package com.kyant.backdrop.catalog.utils

// The Catalog's Android implementation, compiled here without expect/actual.
internal suspend fun awaitFrame() {
    kotlinx.coroutines.android.awaitFrame()
}
