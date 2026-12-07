package com.jetpackduba.gitnuro.domain.models

data class TrackingBranch(
    val remote: String,
    val branch: String,
    val aheadCount: Int = 0,
    val behindCount: Int = 0,
)
