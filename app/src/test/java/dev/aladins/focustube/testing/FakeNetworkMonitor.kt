package dev.aladins.focustube.testing

import dev.aladins.focustube.core.common.network.NetworkMonitor
import kotlinx.coroutines.flow.MutableStateFlow

/** A [NetworkMonitor] tests switch by hand. */
class FakeNetworkMonitor(online: Boolean = true) : NetworkMonitor {
    override val isOnline = MutableStateFlow(online)
}
