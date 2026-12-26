package vip.mystery0.pixel.geo.domain.usecase

import kotlin.test.*
import vip.mystery0.pixel.geo.domain.model.*
import vip.mystery0.pixel.geo.domain.model.CoordinateFormat.*

class BuildShareTextUseCaseTest {
    private val share = BuildShareTextUseCase(FormatLocationUseCase())
    private val labels = ShareTextStrings("位置", "纬度：", "经度：", "海拔：", "原点罗盘")
    private val location = LocationModel(37.379273, -121.903733, 18.6, 4.8)

    @Test fun allFormatsKeepLabelsAndHemisphere() {
        for ((format, coords) in mapOf(
            DD to "37.379273°N\n经度：121.903733°W",
            DDM to "37°22.756′N\n经度：121°54.224′W",
            DMS to "37°22′45.4″N\n经度：121°54′13.4″W"
        )) {
            assertEquals("位置\n纬度：$coords\n海拔：18.6 m\n原点罗盘", share.execute(location, format, labels))
        }
    }

    @Test fun locationNamePrecedesCoordinatesOnlyWhenAvailable() {
        val named = labels.copy(placeLabel = "位置：", placeText = "美国 · 库比蒂诺")
        assertEquals(
            "位置\n位置：美国 · 库比蒂诺\n纬度：37.379273°N\n经度：121.903733°W\n海拔：18.6 m\n原点罗盘",
            share.execute(location, DD, named)
        )
        assertEquals(share.execute(location, DD, labels), share.execute(location, DD, named.copy(placeText = null)))
    }

    @Test fun missingAltitudeIsOmitted() {
        assertEquals(
            "位置\n纬度：37.379273°N\n经度：121.903733°W\n原点罗盘",
            share.execute(location.copy(altitude = null), DD, labels)
        )
    }
}
