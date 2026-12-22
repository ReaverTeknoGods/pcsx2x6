package com.armsx2

import com.teknogods.input.GamepadBindings
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.roundToInt

/** Publish the legacy JVS prefix consumed by ACJV. Touch is merged by the native reader. */
internal class TeknoParrotMappedInput(
    page: File,
    private val lightgun: Boolean,
    private val rotatedGun: Boolean,
    private val drums: Boolean,
    relativeSensitivity: IntArray? = null,
    private val onGunAim: () -> Unit = {},
) {
    private val state = RandomAccessFile(page, "rw").use {
        it.channel.map(FileChannel.MapMode.READ_WRITE, 0, 64).order(ByteOrder.LITTLE_ENDIAN)
    }

    private val relative = relativeSensitivity?.takeIf { lightgun && !rotatedGun && it.size == 2 }
    private val positions = intArrayOf(128, 128, 128, 128)
    private val movement = IntArray(4)
    private var gunFrame: GamepadBindings.Frame? = null

    // The launcher's legacy relative-gun timer advances every 32 ms. Never
    // tie movement speed to the physical device's key-repeat or report rate.
    fun moveRelative(): Boolean {
        if (movement.all { it == 0 }) return false
        for (i in movement.indices) {
            positions[i] = (positions[i] + movement[i]).coerceIn(0, 255)
            state.put(13 + i, positions[i].toByte())
        }
        onGunAim()
        return true
    }

    fun publish(frame: GamepadBindings.Frame) {
        state.put(8, if (frame.pressed("Test")) 0x80.toByte() else 0)
        for (i in buttons.indices) {
            var value = 0
            for (mapping in buttons[i])
                value = (value shl 1) or if (frame.pressed(mapping)) 1 else 0
            state.put(9 + i, value.toByte())
        }
        state.putInt(32, if (frame.pressed("Coin1") || frame.pressed("Coin2")) 1 else 0)

        when {
            drums -> for (i in sensors.indices) state.put(13 + i, pedal(frame.pedal(sensors[i])))
            relative != null -> {
                for (i in movement.indices) {
                    val step = relative[i / 2].coerceIn(1, 50)
                    movement[i] = when {
                        frame.pressed(negative[i]) -> -step
                        frame.pressed(positive[i]) -> step
                        else -> 0
                    }
                    state.put(13 + i, positions[i].toByte())
                }
            }
            lightgun -> {
                gun(13, frame.axis("Analog0"), frame.axis("Analog2"))
                gun(15, frame.axis("Analog4"), frame.axis("Analog6"))
                // A mapped button alone must not clear the last touch aim.
                if (gunAxes.any { frame.active(it) && frame.axis(it) != gunFrame?.axis(it) })
                    onGunAim()
                gunFrame = frame
            }
            else -> {
                state.put(13, stick(frame.axis("Analog0")))
                state.put(14, pedal(frame.pedal("Analog2")))
                state.put(15, pedal(frame.pedal("Analog4")))
            }
        }
    }

    private fun gun(offset: Int, x: Float, y: Float) {
        // TC3, TC4 and Cobra read Y/X in reverse channel order. Vampire Night reads X/Y.
        state.put(offset, stick(if (rotatedGun) -y else x))
        state.put(offset + 1, stick(if (rotatedGun) -x else -y))
    }

    private fun stick(value: Float) = ((value + 1f) * 127.5f).roundToInt().toByte()
    private fun pedal(value: Float) = (value * 255f).roundToInt().toByte()

    private companion object {
        val sensors = Array(8) { "Analog" + (it * 2) }
        val gunAxes = arrayOf("Analog0", "Analog2", "Analog4", "Analog6")
        // Vampire Night consumes Y bottom-up.
        val negative = arrayOf("P1RelativeLeft", "P1RelativeDown", "P2RelativeLeft", "P2RelativeDown")
        val positive = arrayOf("P1RelativeRight", "P1RelativeUp", "P2RelativeRight", "P2RelativeUp")
        val buttons = arrayOf(
            arrayOf("P1ButtonStart", "Service1", "P1ButtonUp", "P1ButtonDown",
                "P1ButtonLeft", "P1ButtonRight", "P1Button1", "P1Button2"),
            arrayOf("P1Button3", "P1Button4", "P1Button5", "P1Button6",
                "ExtensionOne4", "ExtensionOne3", "ExtensionOne2", "ExtensionOne1"),
            arrayOf("P2ButtonStart", "Service2", "P2ButtonUp", "P2ButtonDown",
                "P2ButtonLeft", "P2ButtonRight", "P2Button1", "P2Button2"),
            arrayOf("P2Button3", "P2Button4", "P2Button5", "P2Button6",
                "ExtensionTwo4", "ExtensionTwo3", "ExtensionTwo2", "ExtensionTwo1"),
        )
    }
}
