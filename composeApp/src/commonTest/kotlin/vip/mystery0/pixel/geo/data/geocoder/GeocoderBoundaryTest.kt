package vip.mystery0.pixel.geo.data.geocoder

import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest

class GeocoderBoundaryTest {
    // 小端测试夹具，直接按生成脚本的字段顺序构造数据。
    private class Bytes {
        private val bytes = mutableListOf<Byte>()
        fun raw(s: String) { bytes.addAll(s.encodeToByteArray().toList()) }
        fun short(n: Int) { bytes.add(n.toByte()); bytes.add((n ushr 8).toByte()) }
        fun int(n: Int) { short(n); short(n ushr 16) }
        fun variable(n: Int) {
            var v = n
            while (v >= 128) {
                bytes.add((v or 128).toByte())
                v = v ushr 7
            }
            bytes.add(v.toByte())
        }
        fun strings(vararg names: String) {
            int(names.size)
            for (s in names) { variable(s.encodeToByteArray().size); raw(s) }
        }
        fun result() = bytes.toByteArray()
    }

    private fun cities(vararg points: Pair<Int, Int>) = Bytes().apply {
        raw("PGCT"); short(1); short(1); int(points.size)
        strings("United States", "美国", "Cupertino", "库比蒂诺", "East", "California")
        raw("US"); short(0); short(1)
        points.forEachIndexed { i, (lat, lon) ->
            int(lat); int(lon); short(0); short(5)
            short(if (i == 0) 2 else 4); short(if (i == 0) 3 else 65535)
        }
    }.result()

    private fun counties() = Bytes().apply {
        raw("PGCN"); short(1); short(2)
        strings("省", "市", "大区", "小区", "Province", "City", "Big", "Small")
        fun record(id: Int, end: Int, vararg rings: IntRange) {
            for (i in listOf(0, 1, id, 4, 5, id + 4)) short(i)
            int(1000000); int(1000000 + end); int(300000); int(300000 + end); short(rings.size)
            for (r in rings) {
                short(4); int(1000000 + r.first); int(300000 + r.first)
                val width = r.last - r.first
                for (d in listOf(width, 0, 0, width, -width, 0)) variable((d shl 1) xor (d shr 31))
            }
        }
        record(2, 30000, 0..20000, 5000..10000, 25000..30000)
        record(3, 4000, 0..4000)
    }.result()

    @Test fun holesIslandsAndSmallestBox() = runTest {
        val geo = BinaryOfflineGeocoder({ counties() }, { cities() })
        assertEquals("小区", geo.resolve(30.2, 100.2)?.partsZh?.last())
        assertNull(geo.resolve(30.7, 100.7))
        assertEquals("大区", geo.resolve(31.5, 101.5)?.partsZh?.last())
        assertNull(geo.resolve(32.3, 102.3))
        assertEquals("大区", geo.resolve(32.6, 102.6)?.partsZh?.last())
    }

    @Test fun wrapsBothWaysAndSearchesPolarLongitudes() = runTest {
        val geo = BinaryOfflineGeocoder({ counties() }, { cities(0 to -1799900, 0 to 1798000, 899000 to 1600000) })
        assertEquals("Cupertino", geo.resolve(0.0, 179.999)?.partsEn?.first())
        assertEquals("Cupertino", geo.resolve(0.0, -180.0)?.partsEn?.first())
        assertEquals("East", geo.resolve(89.9, 0.0)?.partsZh?.last())
        val reverse = BinaryOfflineGeocoder({ counties() }, { cities(0 to 1799900) })
        assertEquals("Cupertino", reverse.resolve(0.0, -179.999)?.partsEn?.first())
    }

    @Test fun cutoffsAndLocalizedLabels() = runTest {
        val geo = BinaryOfflineGeocoder({ counties() }, { cities(0 to 0) })
        val city = assertNotNull(geo.resolve(0.0, .3147))
        assertNull(city.distanceKm)
        assertEquals("美国 · 库比蒂诺", city.format("zh", ""))
        assertEquals("Cupertino, California, US", city.format("en", ""))
        assertNotNull(geo.resolve(0.0, .3148)?.distanceKm)
        val near = assertNotNull(geo.resolve(0.0, .432))
        assertEquals(48.04, assertNotNull(near.distanceKm), .01)
        assertEquals("库比蒂诺附近 · 约 48 km", near.format("zh", "%1\$s附近 · 约 %2\$s km"))
        assertEquals("Near Cupertino · 48 km", near.format("en", "Near %1\$s · %2\$s km"))
        assertNotNull(geo.resolve(0.0, 1.7986))
        assertNull(geo.resolve(0.0, 1.7987))
        assertNull(geo.resolve(Double.NaN, 0.0))
        assertNull(geo.resolve(0.0, 360.0))
    }

    @Test fun concurrentQueriesLoadEachDatasetOnce() = runTest {
        var china = 0
        var world = 0
        val geo = BinaryOfflineGeocoder({ china++; counties() }, { world++; cities(0 to 0) })
        assertEquals(0, china + world)
        List(12) { async { assertNotNull(geo.resolve(30.2, 100.2)); assertNotNull(geo.resolve(0.0, 0.0)) } }.awaitAll()
        assertEquals(1, china)
        assertEquals(1, world)
    }
}
