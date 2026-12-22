package com.armsx2

import com.teknogods.input.GamepadBindings
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class TeknoParrotMappedInputTest {
    @Test
    fun onlyGunMovementReclaimsTheLastTouchPosition() {
        val page = File.createTempFile("tpui", ".page")
        try {
            TeknoParrotInputPage.prepare(page)
            var moves = 0
            val input = TeknoParrotMappedInput(page, true, false, false, onGunAim = { moves++ })
            val pad = GamepadBindings(null, arrayOf("Analog0"), arrayOf("AnalogJoystick"),
                arrayOf("Analog0|0|axis|0|1|0|0", "P1Button2|0|key|96|0|0|0"))
            pad.key(0, 96, true)
            input.publish(pad.snapshot())
            assertEquals(0, moves)
            pad.axis(0, 0, .75f)
            pad.update()
            input.publish(pad.snapshot())
            assertEquals(1, moves)
            pad.key(0, 96, false)
            input.publish(pad.snapshot())
            assertEquals(1, moves)
            pad.release(-1)
            input.publish(pad.snapshot())
            assertEquals(1, moves)
        } finally {
            page.deleteOnExit()
        }
    }

    @Test
    fun mappedInputKeepsBothCabinetsAndAllSensorChannelsSeparate() {
        val page = File.createTempFile("tpui", ".page")
        try {
            TeknoParrotInputPage.prepare(page)
            val state = TeknoParrotMappedInput(page, false, false, false)
            val pad = GamepadBindings(null,
                arrayOf("Analog0", "Analog2", "Analog4"), arrayOf("Wheel", "Gas", "Brake"),
                arrayOf("Test|0|key|99|0|0|0", "P1ButtonStart|0|key|108|0|0|0",
                    "P2Button2|1|key|97|0|0|0", "ExtensionOne2|0|key|102|0|0|0",
                    "Coin2|1|key|109|0|0|0", "Analog0|0|axis|0|1|0|0",
                    "Analog2|0|axis|18|1|0|0", "Analog4|0|axis|17|1|0|0"))
            pad.key(0, 108, true)
            pad.key(0, 99, true)
            pad.key(0, 102, true)
            pad.key(1, 97, true)
            pad.key(1, 109, true)
            pad.axis(0, 0, -1f)
            pad.axis(0, 18, .5f)
            pad.axis(0, 17, 1f)
            pad.update()
            fun bytes() = page.readBytes().map { it.toInt() and 255 }
            state.publish(pad.snapshot())
            assertEquals(listOf(128, 128, 2, 1, 0, 0, 128, 255), bytes().subList(8, 16))
            assertEquals(1, bytes()[32])
            pad.release(0)
            state.publish(pad.snapshot())
            assertEquals(listOf(0, 0, 0, 1, 0, 128, 0, 0), bytes().subList(8, 16))
            pad.release(-1)
            state.publish(pad.snapshot())
            assertEquals(0, bytes()[32])

            val drums = TeknoParrotMappedInput(page, false, false, true)
            val sensors = GamepadBindings(null, null, null, Array(8) { "Analog" + (it * 2) + "|0|key|" + (188 + it) + "|0|0|0" })
            for (index in 0 until 8) {
                sensors.release(-1)
                sensors.key(0, 188 + index, true)
                drums.publish(sensors.snapshot())
                assertEquals(List(8) { if (it == index) 255 else 0 }, bytes().subList(13, 21))
            }

            val gun = GamepadBindings(null, arrayOf("Analog0", "Analog2"),
                arrayOf("AnalogJoystick", "AnalogJoystickReverse"),
                arrayOf("Analog0|0|axis|0|1|0|0", "Analog2|0|axis|1|1|0|0"))
            gun.axis(0, 0, 1f)
            gun.axis(0, 1, -1f)
            gun.update()
            TeknoParrotMappedInput(page, true, true, false).publish(gun.snapshot())
            assertEquals(listOf(255, 0), bytes().subList(13, 15))
            TeknoParrotMappedInput(page, true, false, false).publish(gun.snapshot())
            assertEquals(listOf(255, 255), bytes().subList(13, 15))

            val relative = TeknoParrotMappedInput(page, true, false, false, intArrayOf(8, 12))
            val buttons = GamepadBindings(null, null, null,
                arrayOf("P1RelativeRight|0|key|22|0|0|0", "P2RelativeDown|1|key|20|0|0|0"))
            buttons.key(0, 22, true)
            buttons.key(1, 20, true)
            relative.publish(buttons.snapshot())
            repeat(2) { assertEquals(true, relative.moveRelative()) }
            assertEquals(listOf(144, 128, 128, 104), bytes().subList(13, 17))
            buttons.release(-1)
            relative.publish(buttons.snapshot())
            assertEquals(false, relative.moveRelative())
            assertEquals(listOf(144, 128, 128, 104), bytes().subList(13, 17))
        } finally {
            page.deleteOnExit()
        }
    }
}
