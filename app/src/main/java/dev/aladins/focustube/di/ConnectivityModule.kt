package dev.aladins.focustube.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.aladins.focustube.core.common.network.ConnectivityNetworkMonitor
import dev.aladins.focustube.core.common.network.NetworkMonitor

/** The phone's connectivity ([NetworkMonitor]). Separate from NetworkModule, which UI tests replace. */
@Module
@InstallIn(SingletonComponent::class)
interface ConnectivityModule {
    @Binds
    fun bindNetworkMonitor(monitor: ConnectivityNetworkMonitor): NetworkMonitor
}
