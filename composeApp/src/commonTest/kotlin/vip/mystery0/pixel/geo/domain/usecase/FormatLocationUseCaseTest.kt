package vip.mystery0.pixel.geo.domain.usecase

import kotlin.test.*
import vip.mystery0.pixel.geo.domain.model.CoordinateFormat.*

class FormatLocationUseCaseTest {
    private val format = FormatLocationUseCase()

    @Test fun secondsCarryAcrossDegree() {
        assertEquals("13°00′00.0″S", format.formatLatitude(-12.9999999, DMS))
        assertEquals("121°55′00.0″W", format.formatLongitude(-121.9166666, DMS))
    }

    @Test fun minutesCarryAcrossDegree() {
        assertEquals("90°00.000′N", format.formatLatitude(89.9999999, DDM))
        assertEquals("180°00.000′W", format.formatLongitude(-179.9999999, DDM))
    }

    @Test fun hemisphereAndPrecision() {
        assertEquals("37.379273°N", format.formatLatitude(37.379273, DD))
        assertEquals("0.000001°W", format.formatLongitude(-.000001, DD))
        assertEquals("37°22.756′S", format.formatLatitude(-37.379273, DDM))
        assertEquals("37°22′45.4″N", format.formatLatitude(37.379273, DMS))
        assertEquals("0°00′03.6″E", format.formatLongitude(.001, DMS))
    }

    @Test fun missingAndSignedMeasurements() {
        assertEquals("--", format.formatAltitude(null))
        assertEquals("0.0 m", format.formatAltitude(0.0))
        assertEquals("-1.3 m", format.formatAltitude(-1.26))
        assertEquals("+4.2°", format.formatDeclination(4.2f))
        assertEquals("-5.8°", format.formatDeclination(-5.8f))
        assertEquals("0.0°", format.formatDeclination(0f))
    }

    @Test fun headingWrapsAfterRounding() {
        assertEquals("000°", format.formatHeadingDegrees(359.6f))
        assertEquals("033°", format.formatHeadingDegrees(32.9f))
        assertEquals("359°", format.formatHeadingDegrees(-1f))
    }
}
