package com.walkapp.steps

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import java.time.Instant
import java.time.ZoneId

class HealthConnectStepsSink(
    private val client: HealthConnectClient,
    private val zone: ZoneId,
) : StepsSink {
    override suspend fun write(segments: List<StepSegment>) {
        if (segments.isEmpty()) return
        val granted = client.permissionController.getGrantedPermissions()
        if (!granted.containsAll(HealthConnectSupport.PERMISSIONS)) {
            throw SecurityException("Step write permission required")
        }
        val records = segments.map { seg ->
            val startTime = Instant.ofEpochMilli(seg.startMillis)
            val endTime = Instant.ofEpochMilli(seg.endMillis)
            StepsRecord(
                startTime = startTime,
                startZoneOffset = zone.rules.getOffset(startTime),
                endTime = endTime,
                endZoneOffset = zone.rules.getOffset(endTime),
                count = seg.steps,
                metadata = Metadata.autoRecorded(
                    device = Device(type = Device.TYPE_PHONE),
                    clientRecordId = "walkapp-steps-${seg.startMillis}",
                ),
            )
        }
        client.insertRecords(records)
    }
}

object HealthConnectSupport {
    val PERMISSIONS: Set<String> = setOf(
        HealthPermission.getWritePermission(StepsRecord::class),
    )

    fun isAvailable(context: Context): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    fun clientOrNull(context: Context): HealthConnectClient? =
        if (isAvailable(context)) HealthConnectClient.getOrCreate(context) else null
}
