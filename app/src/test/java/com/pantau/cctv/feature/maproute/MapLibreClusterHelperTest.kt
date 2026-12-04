package com.pantau.cctv.feature.maproute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MapLibreClusterHelperTest {

    @Test
    fun clusterConstantsAndLayerIdsAreDistinctAndExpected() {
        val ids = setOf(
            MapLibreStyleHelper.STREET_CAMERAS_LAYER_ID,
            MapLibreStyleHelper.STREET_CLUSTER_LAYER_ID,
            MapLibreStyleHelper.STREET_CLUSTER_COUNT_LAYER_ID,
            MapLibreStyleHelper.TOLL_CAMERAS_LAYER_ID,
            MapLibreStyleHelper.TOLL_CLUSTER_LAYER_ID,
            MapLibreStyleHelper.TOLL_CLUSTER_COUNT_LAYER_ID,
            MapLibreStyleHelper.CORRIDOR_LAYER_ID
        )
        assertEquals(7, ids.size)
        assertNotEquals(
            MapLibreStyleHelper.STREET_CAMERAS_SOURCE_ID,
            MapLibreStyleHelper.TOLL_CAMERAS_SOURCE_ID
        )
        assertEquals(13, MapLibreClusterHelper.CLUSTER_MAX_ZOOM)
        assertEquals(48, MapLibreClusterHelper.CLUSTER_RADIUS_PX)
    }

    @Test
    fun computeClusterTapTargetZoomStepsAndCapsAtFifteen() {
        assertEquals(8.0, MapLibreClusterHelper.computeClusterTapTargetZoom(6.0), 0.001)
        assertEquals(13.5, MapLibreClusterHelper.computeClusterTapTargetZoom(11.5), 0.001)
        assertEquals(15.0, MapLibreClusterHelper.computeClusterTapTargetZoom(14.0), 0.001)
        assertEquals(15.0, MapLibreClusterHelper.computeClusterTapTargetZoom(15.0), 0.001)
    }

    @Test
    fun formatClusterCountFormatsSmallAndThousandsCleanly() {
        assertEquals("2", MapLibreClusterHelper.formatClusterCount(2))
        assertEquals("12", MapLibreClusterHelper.formatClusterCount(12))
        assertEquals("150", MapLibreClusterHelper.formatClusterCount(150))
        assertEquals("1.2k", MapLibreClusterHelper.formatClusterCount(1200))
        assertEquals("1.8k", MapLibreClusterHelper.formatClusterCount(1771))
    }
}
