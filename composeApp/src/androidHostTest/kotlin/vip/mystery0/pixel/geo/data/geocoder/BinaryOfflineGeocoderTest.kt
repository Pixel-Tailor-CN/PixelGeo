package vip.mystery0.pixel.geo.data.geocoder

import java.io.File
import kotlin.test.*
import kotlinx.coroutines.test.runTest

// 直接读取生产资源，避免在测试目录再维护一份可能过时的地图库。
class BinaryOfflineGeocoderTest {
    private val files = File("src/commonMain/composeResources/files")
    private val geocoder = BinaryOfflineGeocoder(
        { files.resolve("cn_counties.bin").readBytes() },
        { files.resolve("global_cities.bin").readBytes() }
    )

    @Test fun realCountyBoundariesAndNames() = runTest {
        suspend fun check(lat: Double, lon: Double, zh: String, en: String) {
            val place = assertNotNull(geocoder.resolve(lat, lon), zh)
            assertEquals("CN", place.countryCode)
            assertEquals(zh.split('/'), place.partsZh)
            assertEquals(en.split('/'), place.partsEn)
            assertNull(place.distanceKm)
        }
        check(39.9087, 116.3975, "北京市/东城区", "Dongcheng/Beijing/China")
        check(39.9074, 116.3683, "北京市/西城区", "Xicheng/Beijing/China")
        check(31.2397, 121.4998, "上海市/浦东新区", "Pudongxinqu/Shanghai/China")
        // 外滩附近两份简化边界有重叠，西侧重叠区选较小的黄浦，东侧只命中浦东。
        check(31.2401, 121.4898, "上海市/黄浦区", "Huangpu/Shanghai/China")
        check(31.2401, 121.4903, "上海市/浦东新区", "Pudongxinqu/Shanghai/China")
        check(22.5333, 113.9304, "广东省/深圳市/南山区", "Nanshan/Shenzhen/Guangdong/China")
        check(30.245, 120.14, "浙江省/杭州市/西湖区", "Xihu/Hangzhou/Zhejiang/China")
        check(29.6579, 91.1172, "西藏自治区/拉萨市/城关区", "Chengguan/Lasa/Xizang/China")
        check(22.3193, 114.1694, "香港特别行政区", "Hong Kong/China")
        check(22.1987, 113.5439, "澳门特别行政区", "Macau/China")
    }

    @Test fun realCitiesAndOpenOcean() = runTest {
        suspend fun check(lat: Double, lon: Double, code: String, zh: String, city: String) {
            val place = assertNotNull(geocoder.resolve(lat, lon), city)
            assertEquals(code, place.countryCode)
            assertEquals(zh, place.partsZh.last())
            assertEquals(city, place.partsEn.first())
            assertNull(place.distanceKm)
        }
        check(25.0339, 121.5645, "TW", "台北", "Taipei")
        check(37.3349, -122.009, "US", "库比蒂诺", "Cupertino")
        val cupertino = assertNotNull(geocoder.resolve(37.3349, -122.009))
        assertEquals(listOf("美国", "库比蒂诺"), cupertino.partsZh)
        assertEquals(listOf("Cupertino", "California", "US"), cupertino.partsEn)
        check(35.6586, 139.7454, "JP", "港区", "Minato City")
        check(51.5074, -0.1278, "GB", "伦敦", "London")
        check(48.8534, 2.3488, "FR", "巴黎", "Paris")
        check(40.7128, -74.006, "US", "纽约", "New York City")
        val offshore = assertNotNull(geocoder.resolve(37.3, -123.0))
        assertTrue(assertNotNull(offshore.distanceKm) in 35.0..200.0)
        assertNull(geocoder.resolve(0.0, -150.0))
    }
}
