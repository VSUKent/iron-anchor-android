package com.ironanchor.landsome.ui.components

import android.content.Context
import android.view.MotionEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ironanchor.landsome.R
import com.ironanchor.landsome.data.BaybayBarangays
import com.ironanchor.landsome.data.GeoPointData
import com.ironanchor.landsome.data.Listing
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.io.File
import java.util.Locale

enum class MapLayerStyle {
    STREET,
    SATELLITE,
}

private object OsmMapBootstrap {
    @Volatile
    private var configured = false

    val esriSatelliteTileSource: OnlineTileSourceBase = object : OnlineTileSourceBase(
        "EsriWorldImagery",
        0,
        18,
        256,
        ".jpg",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"),
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return "$baseUrl$z/$y/$x"
        }
    }

    fun ensureConfigured(context: Context) {
        if (configured) return
        synchronized(this) {
            if (configured) return
            val appCtx = context.applicationContext
            val config = Configuration.getInstance()
            config.userAgentValue = appCtx.packageName
            val basePath = File(appCtx.cacheDir, "osmdroid").apply { mkdirs() }
            val tileCache = File(basePath, "tiles").apply { mkdirs() }
            config.osmdroidBasePath = basePath
            config.osmdroidTileCache = tileCache
            config.tileFileSystemCacheMaxBytes = 40L * 1024L * 1024L
            config.tileFileSystemCacheTrimBytes = 25L * 1024L * 1024L
            configured = true
        }
    }
}

@Composable
private fun rememberConfiguredMapView(
    initialCenter: GeoPointData,
    initialZoom: Double,
): MapView {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mapView = remember {
        OsmMapBootstrap.ensureConfigured(context)
        MapView(context).apply {
            setMultiTouchControls(true)
            controller.setZoom(initialZoom)
            controller.setCenter(GeoPoint(initialCenter.latitude, initialCenter.longitude))
            setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                }
                false
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    return mapView
}

@Composable
fun LiveBaybayListingsMap(
    listings: List<Listing>,
    barangays: Map<String, String>,
    landTypes: Map<String, String>,
    onOpenListing: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var layerStyle by remember { mutableStateOf(MapLayerStyle.STREET) }
    var selectedListingId by remember(listings) { mutableStateOf(listings.firstOrNull()?.id) }
    var isMaximized by remember { mutableStateOf(false) }
    val selectedListing = listings.firstOrNull { it.id == selectedListingId } ?: listings.firstOrNull()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("baybay-map-view"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!isMaximized) {
            ListingsMapCanvas(
                listings = listings,
                barangays = barangays,
                layerStyle = layerStyle,
                onLayerStyleChange = { layerStyle = it },
                onSelectListing = { selectedListingId = it },
                isMaximized = false,
                onToggleMaximize = { isMaximized = true },
                mapHeightModifier = Modifier.height(270.dp),
            )
        }

        if (selectedListing != null) {
            ListingMapPreviewCard(
                listing = selectedListing,
                barangayName = barangays[selectedListing.barangayId],
                landTypeName = landTypes[selectedListing.landTypeId],
                onOpenListing = { onOpenListing(selectedListing.id) },
            )
        }
    }

    if (isMaximized) {
        Dialog(
            onDismissRequest = { isMaximized = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("maximized-listings-map"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ListingsMapCanvas(
                        listings = listings,
                        barangays = barangays,
                        layerStyle = layerStyle,
                        onLayerStyleChange = { layerStyle = it },
                        onSelectListing = { selectedListingId = it },
                        isMaximized = true,
                        onToggleMaximize = { isMaximized = false },
                        mapHeightModifier = Modifier.weight(1f),
                    )
                    if (selectedListing != null) {
                        ListingMapPreviewCard(
                            listing = selectedListing,
                            barangayName = barangays[selectedListing.barangayId],
                            landTypeName = landTypes[selectedListing.landTypeId],
                            onOpenListing = {
                                isMaximized = false
                                onOpenListing(selectedListing.id)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ListingsMapCanvas(
    listings: List<Listing>,
    barangays: Map<String, String>,
    layerStyle: MapLayerStyle,
    onLayerStyleChange: (MapLayerStyle) -> Unit,
    onSelectListing: (String) -> Unit,
    isMaximized: Boolean,
    onToggleMaximize: () -> Unit,
    mapHeightModifier: Modifier,
) {
    val context = LocalContext.current
    val mapView = rememberConfiguredMapView(BaybayBarangays.CITY_CENTER, 12.5)

    LaunchedEffect(layerStyle) {
        mapView.setTileSource(
            if (layerStyle == MapLayerStyle.SATELLITE) {
                OsmMapBootstrap.esriSatelliteTileSource
            } else {
                TileSourceFactory.MAPNIK
            },
        )
        mapView.invalidate()
    }

    LaunchedEffect(listings, barangays) {
        mapView.overlays.clear()
        val pinDrawable = ContextCompat.getDrawable(context, R.drawable.ic_map_pin_landsome)
        listings.forEach { listing ->
            val lat = listing.publicLatitude ?: BaybayBarangays.approxCenterFor(barangays[listing.barangayId]).latitude
            val lon = listing.publicLongitude ?: BaybayBarangays.approxCenterFor(barangays[listing.barangayId]).longitude
            val marker = Marker(mapView).apply {
                position = GeoPoint(lat, lon)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                title = listing.title
                snippet = "${listing.transactionLabel()} · ${listing.priceLabel()}"
                if (pinDrawable != null) icon = pinDrawable
                setOnMarkerClickListener { _, _ ->
                    onSelectListing(listing.id)
                    true
                }
            }
            mapView.overlays.add(marker)
        }
        mapView.invalidate()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = layerStyle == MapLayerStyle.STREET,
                    onClick = { onLayerStyleChange(MapLayerStyle.STREET) },
                    label = { Text("Street") },
                )
                FilterChip(
                    selected = layerStyle == MapLayerStyle.SATELLITE,
                    onClick = { onLayerStyleChange(MapLayerStyle.SATELLITE) },
                    label = { Text("Satellite") },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        mapView.controller.animateTo(
                            GeoPoint(
                                BaybayBarangays.CITY_CENTER.latitude,
                                BaybayBarangays.CITY_CENTER.longitude,
                            ),
                            12.5,
                            450L,
                        )
                    },
                ) {
                    Text("Recenter")
                }
                if (isMaximized) {
                    Button(
                        onClick = onToggleMaximize,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.testTag("minimize-map-button"),
                    ) {
                        Text("Minimize")
                    }
                }
            }
        }

        Box(
            modifier = mapHeightModifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp)),
        ) {
            AndroidView(
                factory = { mapView },
                modifier = Modifier.fillMaxSize(),
            )
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            ) {
                Text(
                    text = "Baybay City · Approximate public area pins",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = CircleShape,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
            ) {
                IconButton(
                    onClick = onToggleMaximize,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag(if (isMaximized) "minimize-map-icon" else "maximize-map-button"),
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (isMaximized) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen,
                        ),
                        contentDescription = if (isMaximized) "Minimize map" else "Maximize map",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ListingMapPreviewCard(
    listing: Listing,
    barangayName: String?,
    landTypeName: String?,
    onOpenListing: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = listing.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                VerificationBadge(status = listing.verificationStatus)
            }
            Text(
                text = "${listing.transactionLabel()} · ${listing.priceLabel()} · ${listing.areaLabel()}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = listOfNotNull(barangayName, landTypeName).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onOpenListing,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Open listing details")
            }
        }
    }
}

@Composable
fun MapLocationPicker(
    selectedPoint: GeoPointData?,
    cameraFocusHint: GeoPointData,
    onPointPicked: (GeoPointData) -> Unit,
    modifier: Modifier = Modifier,
) {
    var layerStyle by remember { mutableStateOf(MapLayerStyle.SATELLITE) }
    var isMaximized by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("editor-map-picker"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!isMaximized) {
            PickerMapCanvas(
                selectedPoint = selectedPoint,
                cameraFocusHint = cameraFocusHint,
                layerStyle = layerStyle,
                onLayerStyleChange = { layerStyle = it },
                onPointPicked = onPointPicked,
                isMaximized = false,
                onToggleMaximize = { isMaximized = true },
                mapHeightModifier = Modifier.height(220.dp),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = "Public search rounds coordinates to approximate barangay area; your exact pin stays private.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (isMaximized) {
        Dialog(
            onDismissRequest = { isMaximized = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("maximized-picker-map"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PickerMapCanvas(
                        selectedPoint = selectedPoint,
                        cameraFocusHint = cameraFocusHint,
                        layerStyle = layerStyle,
                        onLayerStyleChange = { layerStyle = it },
                        onPointPicked = onPointPicked,
                        isMaximized = true,
                        onToggleMaximize = { isMaximized = false },
                        mapHeightModifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { isMaximized = false },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("picker-done-button"),
                    ) {
                        Text(if (selectedPoint != null) "Confirm Pin Location" else "Done")
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerMapCanvas(
    selectedPoint: GeoPointData?,
    cameraFocusHint: GeoPointData,
    layerStyle: MapLayerStyle,
    onLayerStyleChange: (MapLayerStyle) -> Unit,
    onPointPicked: (GeoPointData) -> Unit,
    isMaximized: Boolean,
    onToggleMaximize: () -> Unit,
    mapHeightModifier: Modifier,
) {
    val context = LocalContext.current
    val mapView = rememberConfiguredMapView(selectedPoint ?: cameraFocusHint, 14.5)

    LaunchedEffect(layerStyle) {
        mapView.setTileSource(
            if (layerStyle == MapLayerStyle.SATELLITE) {
                OsmMapBootstrap.esriSatelliteTileSource
            } else {
                TileSourceFactory.MAPNIK
            },
        )
        mapView.invalidate()
    }

    LaunchedEffect(cameraFocusHint) {
        if (selectedPoint == null) {
            mapView.controller.animateTo(
                GeoPoint(cameraFocusHint.latitude, cameraFocusHint.longitude),
                14.5,
                400L,
            )
        }
    }

    LaunchedEffect(selectedPoint) {
        mapView.overlays.clear()
        val tapOverlay = MapEventsOverlay(
            object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                    onPointPicked(GeoPointData(p.latitude, p.longitude))
                    return true
                }

                override fun longPressHelper(p: GeoPoint): Boolean {
                    onPointPicked(GeoPointData(p.latitude, p.longitude))
                    return true
                }
            },
        )
        mapView.overlays.add(tapOverlay)
        if (selectedPoint != null) {
            val pinDrawable = ContextCompat.getDrawable(context, R.drawable.ic_map_pin_landsome)
            val marker = Marker(mapView).apply {
                position = GeoPoint(selectedPoint.latitude, selectedPoint.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                title = "Land Location"
                if (pinDrawable != null) icon = pinDrawable
            }
            mapView.overlays.add(marker)
        }
        mapView.invalidate()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = layerStyle == MapLayerStyle.SATELLITE,
                    onClick = { onLayerStyleChange(MapLayerStyle.SATELLITE) },
                    label = { Text("Satellite") },
                )
                FilterChip(
                    selected = layerStyle == MapLayerStyle.STREET,
                    onClick = { onLayerStyleChange(MapLayerStyle.STREET) },
                    label = { Text("Street") },
                )
            }
            TextButton(
                onClick = {
                    mapView.controller.animateTo(
                        GeoPoint(cameraFocusHint.latitude, cameraFocusHint.longitude),
                        14.5,
                        400L,
                    )
                },
            ) {
                Text("Jump to barangay")
            }
        }

        Box(
            modifier = mapHeightModifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp)),
        ) {
            AndroidView(
                factory = { mapView },
                modifier = Modifier.fillMaxSize(),
            )
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
            ) {
                Text(
                    text = if (selectedPoint == null) {
                        "Tap map to drop land pin"
                    } else {
                        String.format(
                            Locale.US,
                            "Pinned: %.4f, %.4f",
                            selectedPoint.latitude,
                            selectedPoint.longitude,
                        )
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = CircleShape,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
            ) {
                IconButton(
                    onClick = onToggleMaximize,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag(if (isMaximized) "minimize-picker-map" else "maximize-picker-map"),
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (isMaximized) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen,
                        ),
                        contentDescription = if (isMaximized) "Minimize map" else "Maximize map",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}
