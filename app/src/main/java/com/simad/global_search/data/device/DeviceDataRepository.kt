package com.simad.global_search.data.device

import com.simad.global_search.data.device.DeviceData
import kotlinx.coroutines.flow.StateFlow

interface DeviceDataRepository {
    val state: StateFlow<DeviceData>

    suspend fun refreshAccess()

    suspend fun refreshFiles()
}
