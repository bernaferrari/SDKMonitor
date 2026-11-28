package com.bernaferrari.sdkmonitor.data

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "versions",
    indices = [Index(value = ["packageName", "lastUpdateTime", "versionId"])],
    foreignKeys = [
        ForeignKey(
            entity = App::class,
            parentColumns = ["packageName"],
            childColumns = ["packageName"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class Version(
    @PrimaryKey(autoGenerate = true)
    val versionId: Long = 0,
    val version: Long,
    val packageName: String,
    val versionName: String,
    val lastUpdateTime: Long,
    val targetSdk: Int,
)
