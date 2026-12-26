package vip.mystery0.pixel.geo.data.geocoder

// 与 tools/build_offline_geo.py 一致，小端整数，字符串长度为无符号变长整数。
internal class GeoBinaryReader(private val bytes: ByteArray, signature: String) {
    private var offset = 0

    init {
        require(text(4) == signature && short() == 1) { "Unsupported offline geodata" }
    }

    private fun byte() = bytes[offset++].toInt() and 255
    fun short() = byte() or (byte() shl 8)
    fun int() = short() or (short() shl 16)

    fun text(length: Int): String {
        val end = offset + length
        return bytes.decodeToString(offset, end, throwOnInvalidSequence = true).also { offset = end }
    }

    private fun variable(): Int {
        var result = 0
        for (shift in 0..28 step 7) {
            val b = byte()
            result = result or ((b and 127) shl shift)
            if (b < 128) return result
        }
        error("Invalid geodata varint")
    }

    fun strings() = Array(int().also { require(it in 0..65535) }) { text(variable()) }

    private fun delta(): Int {
        val n = variable()
        return (n ushr 1) xor -(n and 1)
    }

    // 经度、纬度交错存放，保留万分之一度的整数精度，不为每个顶点分配对象。
    fun ring(): IntArray {
        val points = IntArray(short().also { require(it >= 3) } * 2)
        points[0] = int()
        points[1] = int()
        for (i in 2 until points.size) points[i] = points[i - 2] + delta()
        return points
    }

    fun checkEnd() = require(offset == bytes.size) { "Unexpected geodata length" }
}
