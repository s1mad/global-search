package com.simad.global_search.data.di

import com.simad.global_search.data.device.AndroidDeviceDataRepository
import com.simad.global_search.data.device.DeviceDataRepository
import com.simad.global_search.data.files.AndroidFolderPermissions
import com.simad.global_search.data.files.FolderPermissions
import com.simad.global_search.data.preferences.FolderSelectionStore
import com.simad.global_search.data.preferences.PreferencesRepository
import com.simad.global_search.data.preferences.PreferencesStore
import com.simad.global_search.data.web.WebsiteArtwork
import com.simad.global_search.data.web.WebsiteIconRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds internal abstract fun preferences(store: PreferencesStore): PreferencesRepository

    @Binds internal abstract fun folderSelectionStore(store: PreferencesStore): FolderSelectionStore

    @Binds abstract fun deviceData(repository: AndroidDeviceDataRepository): DeviceDataRepository

    @Binds internal abstract fun websiteArtwork(repository: WebsiteIconRepository): WebsiteArtwork

    @Binds internal abstract fun folderPermissions(permissions: AndroidFolderPermissions): FolderPermissions
}
