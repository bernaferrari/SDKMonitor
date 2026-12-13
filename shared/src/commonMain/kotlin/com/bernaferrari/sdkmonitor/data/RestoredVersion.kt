package com.bernaferrari.sdkmonitor.data

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "restored_versions",
    indices = [Index(value = ["packageName", "lastUpdateTime", "version", "versionName", "targetSdk"], unique = true)],
)
data class RestoredVersion(
    @PrimaryKey(autoGenerate = true)
    val versionId: Long = 0,
    val version: Long,
    val packageName: String,
    val versionName: String,
    val lastUpdateTime: Long,
    val targetSdk: Int,
)
