package app.dynamiccloud.util

import android.bluetooth.BluetoothDevice
import android.os.IBinder
import android.os.ParcelFileDescriptor
import app.dynamiccloud.core.BudsBattery

/**
 * Reads Left / Right / Case battery levels of TWS earbuds (Google Fast Pair / Pixel Buds / Galaxy
 * Buds / AirPods with Fast Pair) via Android's BluetoothDevice metadata API, with a fallback to
 * `dumpsys bluetooth_manager` (covered by the already-granted DUMP permission) when
 * BLUETOOTH_PRIVILEGED is not yet active.
 */
object BluetoothBattery {
    private const val METADATA_UNTETHERED_LEFT_BATTERY = 10
    private const val METADATA_UNTETHERED_RIGHT_BATTERY = 11
    private const val METADATA_UNTETHERED_CASE_BATTERY = 12
    private const val METADATA_UNTETHERED_LEFT_CHARGING = 13
    private const val METADATA_UNTETHERED_RIGHT_CHARGING = 14
    private const val METADATA_UNTETHERED_CASE_CHARGING = 15
    private const val METADATA_MAIN_BATTERY = 18

    private val getMetadataMethod by lazy {
        runCatching { BluetoothDevice::class.java.getMethod("getMetadata", Int::class.javaPrimitiveType) }.getOrNull()
    }
    private val getBatteryLevelMethod by lazy {
        runCatching { BluetoothDevice::class.java.getMethod("getBatteryLevel") }.getOrNull()
    }

    /** Single overall battery percentage (0..100), or null if unavailable. */
    fun mainLevel(device: BluetoothDevice): Int? {
        metaInt(device, METADATA_MAIN_BATTERY)?.let { return it }
        return runCatching {
            (getBatteryLevelMethod?.invoke(device) as? Int)?.takeIf { it in 0..100 }
        }.getOrNull()
    }

    /** Individual Left / Right / Case battery levels when the headset reports TWS metadata. */
    fun readBuds(device: BluetoothDevice): BudsBattery? {
        val left = metaInt(device, METADATA_UNTETHERED_LEFT_BATTERY)
        val right = metaInt(device, METADATA_UNTETHERED_RIGHT_BATTERY)
        val case = metaInt(device, METADATA_UNTETHERED_CASE_BATTERY)
        if (left != null || right != null || case != null) {
            return BudsBattery(
                left = left,
                right = right,
                case = case,
                leftCharging = metaBool(device, METADATA_UNTETHERED_LEFT_CHARGING),
                rightCharging = metaBool(device, METADATA_UNTETHERED_RIGHT_CHARGING),
                caseCharging = metaBool(device, METADATA_UNTETHERED_CASE_CHARGING),
            )
        }
        return readFromDump(device.address)
    }

    private fun metaString(device: BluetoothDevice, key: Int): String? = runCatching {
        val bytes = getMetadataMethod?.invoke(device, key) as? ByteArray ?: return null
        String(bytes, Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
    }.getOrNull()

    private fun metaInt(device: BluetoothDevice, key: Int): Int? =
        metaString(device, key)?.toIntOrNull()?.takeIf { it in 0..100 }

    private fun metaBool(device: BluetoothDevice, key: Int): Boolean =
        metaString(device, key).equals("true", ignoreCase = true)

    /** Fallback parser for `dumpsys bluetooth_manager` custom metadata lines (uses DUMP permission). */
    private fun readFromDump(address: String?): BudsBattery? {
        val suffix = address?.takeLast(5)?.uppercase() ?: return null
        val text = dumpBluetooth() ?: return null
        val line = text.lineSequence().firstOrNull { suffix in it.uppercase() && "untethered_left_battery=" in it }
            ?: return null
        fun intVal(name: String) = Regex("""$name=(\d{1,3})""").find(line)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 0..100 }
        fun boolVal(name: String) = Regex("""$name=(true|false)""", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1).equals("true", true)
        val left = intVal("untethered_left_battery")
        val right = intVal("untethered_right_battery")
        val case = intVal("untethered_case_battery")
        if (left == null && right == null && case == null) return null
        return BudsBattery(
            left = left,
            right = right,
            case = case,
            leftCharging = boolVal("untethered_left_charging"),
            rightCharging = boolVal("untethered_right_charging"),
            caseCharging = boolVal("untethered_case_charging"),
        )
    }

    private fun dumpBluetooth(): String? = runCatching {
        val sm = Class.forName("android.os.ServiceManager")
        val binder = sm.getMethod("checkService", String::class.java).invoke(null, "bluetooth_manager") as? IBinder ?: return null
        val (read, write) = ParcelFileDescriptor.createPipe()
        Thread {
            try {
                runCatching { binder.dump(write.fileDescriptor, emptyArray()) }
            } finally {
                runCatching { write.close() }
            }
        }.start()
        try {
            ParcelFileDescriptor.AutoCloseInputStream(read).bufferedReader().use { it.readText() }
        } finally {
            runCatching { read.close() }
        }
    }.getOrNull()
}
