package vip.mystery0.pixel.geo.data.geocoder

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vip.mystery0.pixel.geo.domain.model.*
import kotlin.math.*

class BinaryOfflineGeocoder(
    loadCounties: suspend () -> ByteArray,
    loadCities: suspend () -> ByteArray
) : OfflineGeocoder {
    private val counties = LazyIndex { CountyIndex(loadCounties()) }
    private val cities = LazyIndex { CityIndex(loadCities()) }

    override suspend fun resolve(latitude: Double, longitude: Double): OfflinePlace? =
        withContext(Dispatchers.Default) {
            if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return@withContext null
            if (latitude in 18.0..54.5 && longitude in 73.0..136.0) {
                counties.get().find(latitude, longitude)?.let { return@withContext it }
            }
            ensureActive()
            cities.get().find(latitude, longitude)
        }

    // 分库惰性初始化，锁仅保护索引构建及发布，查询之间互不阻塞。
    private class LazyIndex<T : Any>(val load: suspend () -> T) {
        private val mutex = Mutex()
        private var index: T? = null
        suspend fun get(): T = mutex.withLock { index ?: load().also { index = it } }
    }
}

private const val SCALE = 10_000
private fun List<String>.names() = filter { it.isNotBlank() }.distinct()

private class CountyIndex(data: ByteArray) {
    private val grid = mutableMapOf<Int, MutableList<County>>()

    init {
        val reader = GeoBinaryReader(data, "PGCN")
        val count = reader.short()
        val strings = reader.strings()
        repeat(count) {
            val zh = List(3) { strings[reader.short()] }.names()
            val en = (List(3) { strings[reader.short()] }.reversed() + "China").names()
            val county = County(
                OfflinePlace("CN", zh, en),
                reader.int(), reader.int(), reader.int(), reader.int(),
                Array(reader.short()) { reader.ring() }
            )
            for (x in county.west / SCALE..county.east / SCALE) {
                for (y in county.south / SCALE..county.north / SCALE) {
                    grid.getOrPut(y * 360 + x) { mutableListOf() }.add(county)
                }
            }
        }
        reader.checkEnd()
    }

    fun find(lat: Double, lon: Double): OfflinePlace? {
        val candidates = grid[lat.toInt() * 360 + lon.toInt()] ?: return null
        val x = lon * SCALE
        val y = lat * SCALE
        return candidates.asSequence().filter { it.contains(x, y) }.minByOrNull { it.area }?.place
    }

    private class County(
        val place: OfflinePlace,
        val west: Int, val east: Int, val south: Int, val north: Int,
        val rings: Array<IntArray>
    ) {
        val area = (east - west).toLong() * (north - south)

        fun contains(x: Double, y: Double): Boolean {
            if (x < west || x > east || y < south || y > north) return false
            // 所有环共享奇偶标记。半开纵向区间避免经过顶点时重复计数。
            var inside = false
            for (ring in rings) {
                var j = ring.size - 2
                for (i in ring.indices step 2) {
                    val x1 = ring[j]
                    val y1 = ring[j + 1]
                    val x2 = ring[i]
                    val y2 = ring[i + 1]
                    if ((y1 > y) != (y2 > y)) {
                        val crossing = x1 + (y - y1) * (x2 - x1) / (y2 - y1)
                        if (x < crossing) inside = !inside
                    }
                    j = i
                }
            }
            return inside
        }
    }
}

private class CityIndex(data: ByteArray) {
    private class Country(val code: String, val en: String, val zh: String)
    private class City(
        val lat: Double, val lon: Double, val country: Country,
        val region: String, val en: String, val zh: String
    ) {
        fun place(distance: Double) = OfflinePlace(
            country.code,
            listOf(country.zh, zh.ifBlank { en }).names(),
            listOf(en, region, if (country.code == "US") country.code else country.en).names(),
            distance.takeIf { it > 35.0 }
        )
    }

    private val grid = mutableMapOf<Int, MutableList<City>>()
    private fun key(row: Int, col: Int) = row * 180 + col.mod(180)
    private fun cell(degrees: Double) = floor(degrees / 2).toInt()

    init {
        val reader = GeoBinaryReader(data, "PGCT")
        val countryCount = reader.short()
        val cityCount = reader.int()
        val strings = reader.strings()
        fun optional(): String = when (val i = reader.short()) {
            65535 -> ""
            else -> strings[i]
        }
        val countries = Array(countryCount) {
            Country(reader.text(2), strings[reader.short()], strings[reader.short()])
        }
        repeat(cityCount) {
            val city = City(
                reader.int().toDouble() / SCALE, reader.int().toDouble() / SCALE,
                countries[reader.short()], optional(), strings[reader.short()], optional()
            )
            grid.getOrPut(key(cell(city.lat), cell(city.lon))) { mutableListOf() }.add(city)
        }
        reader.checkEnd()
    }

    fun find(lat: Double, lon: Double): OfflinePlace? {
        val radius = 200.0 / EARTH_RADIUS_KM
        val latitudeSpan = radius / RAD_PER_DEGREE
        // 球面搜索圆触及极点时需覆盖全部经度，其他位置按球面切线求最大经差。
        val span = if (abs(lat) + latitudeSpan >= 90.0) 180.0
            else asin((sin(radius) / cos(lat * RAD_PER_DEGREE)).coerceAtMost(1.0)) / RAD_PER_DEGREE
        val first = cell(lon - span)
        val last = minOf(first + 179, cell(lon + span))
        var best: City? = null
        var nearest = Double.POSITIVE_INFINITY
        for (row in cell(lat - latitudeSpan)..cell(lat + latitudeSpan)) {
            for (col in first..last) {
                val cities = grid[key(row, col)] ?: continue
                for (city in cities) {
                    val d = distanceKm(lat, lon, city.lat, city.lon)
                    if (d <= 200.0 && d < nearest) {
                        nearest = d
                        best = city
                    }
                }
            }
        }
        return best?.place(nearest)
    }
}
