package com.simad.global_search.data.calendar

data class DeviceCalendar(
    val id: Long,
    val name: String,
    val account: String,
    val color: Int,
    val accountType: String = "",
    val ownerAccount: String = "",
)
