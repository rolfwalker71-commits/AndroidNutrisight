package ch.rolfwalker.nutrisight.tiles

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import ch.rolfwalker.nutrisight.NutriSightApp
import ch.rolfwalker.nutrisight.R
import ch.rolfwalker.nutrisight.widget.QuickActions

/*
 * Quick settings tiles, port of the iOS Control Center controls (NutriSightControls.swift, FastingControl):
 * WaterControl (button «250 ml Wasser»), BarcodeControl (opens the barcode scanner), FastingControl (toggle «Fasten»).
 */

/** «Wasser +250 ml»: adds 250 ml water without opening the app. */
class WaterTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = "250 ml Wasser"
            icon = Icon.createWithResource(this@WaterTileService, R.drawable.ic_widget_drop)
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        QuickActions.addWater(this)
        // Short visual feedback: active while the tap is processed.
        qsTile?.apply { state = Tile.STATE_ACTIVE; updateTile(); state = Tile.STATE_INACTIVE; updateTile() }
    }
}

/** «Barcode scannen»: opens NutriSight directly in the barcode scanner. */
class BarcodeTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = "Barcode"
            icon = Icon.createWithResource(this@BarcodeTileService, R.drawable.ic_widget_barcode)
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { open() } else open()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open() {
        val intent = QuickActions.openIntent(this, "nutrisight://capture/barcode")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}

/** «Intervallfasten»: toggle that starts or finishes the fast («Fasten» / «Fastet»). */
class FastingTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        NutriSightApp.ensureInit(this)
        render()
    }

    override fun onClick() {
        super.onClick()
        NutriSightApp.ensureInit(this)
        QuickActions.toggleFast(this)
        render()
    }

    private fun render() {
        val on = QuickActions.isFasting
        qsTile?.apply {
            label = if (on) "Fastet" else "Fasten"
            icon = Icon.createWithResource(this@FastingTileService, R.drawable.ic_widget_timer)
            state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }
}

object Tiles {
    /** Asks the system to re-render the fasting tile (state changed in the app, a widget or a notification). */
    fun refresh(context: Context) {
        runCatching { TileService.requestListeningState(context, ComponentName(context, FastingTileService::class.java)) }
    }
}
