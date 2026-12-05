package com.example.service

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.R
import com.example.data.ServiceOperationalState
import com.example.data.SufiRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Quick Settings Tile (`TileService`) allowing the user to toggle Sufi Assist
 * between Active and Paused directly from the Android notification shade.
 */
class SufiTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        syncTileUi()
    }

    override fun onClick() {
        super.onClick()
        val repo = SufiRepository.getInstance(applicationContext)
        val currentlyActive = repo.preferencesFlow.value.isServiceActive
        val newActiveState = !currentlyActive

        tileScope.launch {
            repo.setServiceActive(active = newActiveState, sourceLabel = "Quick Settings Tile")
            syncTileUi()
        }
    }

    private fun syncTileUi() {
        val tile = qsTile ?: return
        val repo = SufiRepository.getInstance(applicationContext)
        val prefs = repo.preferencesFlow.value

        tile.icon = Icon.createWithResource(this, R.drawable.ic_sufi_tile)
        tile.label = getString(R.string.tile_label)

        when (prefs.operationalState) {
            ServiceOperationalState.ACTIVE -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.tile_subtitle_active)
                }
            }
            ServiceOperationalState.SLEEPING_FOR_UPI -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.tile_subtitle_sleeping)
                }
            }
            ServiceOperationalState.PAUSED -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.tile_subtitle_paused)
                }
            }
        }
        tile.updateTile()
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }
}
