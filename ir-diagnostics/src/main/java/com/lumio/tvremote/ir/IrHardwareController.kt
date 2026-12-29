package com.lumio.tvremote.ir

import android.content.Context
import android.hardware.ConsumerIrManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Wraps Android's ConsumerIrManager with safe hardware inspection and off-main-thread transmission.
 */
class IrHardwareController(context: Context) {

    private val appContext = context.applicationContext
    private val irManager: ConsumerIrManager? =
        appContext.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager

    fun inspectHardware(): IrHardwareReport {
        val manager = irManager
        val hasEmitter = try {
            manager?.hasIrEmitter() == true
        } catch (_: Throwable) {
            false
        }

        var rangeError: String? = null
        val ranges: List<FrequencyRange> = if (manager != null && hasEmitter) {
            try {
                val rawRanges = manager.carrierFrequencies
                rawRanges?.map { FrequencyRange(it.minFrequency, it.maxFrequency) } ?: emptyList()
            } catch (e: Exception) {
                rangeError = "${e::class.java.simpleName}: ${e.message ?: "Unable to read carrier frequencies"}"
                emptyList()
            }
        } else {
            emptyList()
        }

        return IrHardwareReport(
            manufacturer = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            managerAvailable = manager != null,
            hasIrEmitter = hasEmitter,
            carrierRanges = ranges,
            carrierRangeError = rangeError,
        )
    }

    /**
     * Transmits a validated IR signal on Dispatchers.IO.
     *
     * Returning [IrTransmitResult.Transmitted] only proves the phone's IR emitter API completed
     * without throwing — it does NOT verify that the TV received or responded to the signal.
     */
    suspend fun transmit(signal: IrSignal, hardwareReport: IrHardwareReport): IrTransmitResult =
        withContext(Dispatchers.IO) {
            val manager = irManager
                ?: return@withContext IrTransmitResult.Failed(
                    code = IrFailureCode.MANAGER_UNAVAILABLE,
                    message = "ConsumerIrManager service is unavailable on this device.",
                )

            if (!hardwareReport.hasIrEmitter) {
                return@withContext IrTransmitResult.Failed(
                    code = IrFailureCode.NO_EMITTER,
                    message = "Device reports hasIrEmitter() == false.",
                )
            }

            if (hardwareReport.supportsAnyFrequency && !hardwareReport.supportsFrequency(signal.frequencyHz)) {
                return@withContext IrTransmitResult.Failed(
                    code = IrFailureCode.FREQUENCY_OUT_OF_RANGE,
                    message = "Carrier frequency ${signal.frequencyHz} Hz is outside supported hardware ranges.",
                )
            }

            if (signal.patternMicros.size < 2 || signal.patternMicros.size % 2 != 0 ||
                signal.patternMicros.any { it <= 0 }
            ) {
                return@withContext IrTransmitResult.Failed(
                    code = IrFailureCode.INVALID_PATTERN,
                    message = "IR pulse pattern must have an even number of positive microsecond values.",
                )
            }

            try {
                manager.transmit(signal.frequencyHz, signal.patternMicros)
                IrTransmitResult.Transmitted(
                    frequencyHz = signal.frequencyHz,
                    pulseCount = signal.patternMicros.size,
                    totalDurationMicros = signal.patternMicros.sumOf { it.toLong() },
                    timestampEpochMs = System.currentTimeMillis(),
                )
            } catch (e: SecurityException) {
                IrTransmitResult.Failed(
                    code = IrFailureCode.SECURITY_EXCEPTION,
                    message = "Missing TRANSMIT_IR permission: ${e.message ?: "SecurityException"}",
                )
            } catch (e: Exception) {
                IrTransmitResult.Failed(
                    code = IrFailureCode.HARDWARE_EXCEPTION,
                    message = "${e::class.java.simpleName}: ${e.message ?: "IR transmit failed"}",
                )
            }
        }
}
