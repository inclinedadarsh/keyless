package dev.keyless.app

import android.Manifest
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
import android.provider.Settings.Secure
import dev.keyless.app.bubble.KeylessService
import dev.keyless.app.data.Bus
import dev.keyless.app.data.History
import dev.keyless.app.data.Settings
import dev.keyless.app.speech.Packs
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/** Hosts the app's screens and answers their questions. */
class MainActivity : FlutterActivity() {
    private var micAnswer: MethodChannel.Result? = null
    private var events: EventChannel.EventSink? = null
    private val forward: (String, Any?) -> Unit = { what, value -> events?.success(mapOf("what" to what, "value" to value)) }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val messenger = flutterEngine.dartExecutor.binaryMessenger
        MethodChannel(messenger, "keyless").setMethodCallHandler { call, result ->
            try {
                answer(call, result)
            } catch (e: Exception) {
                result.error("failed", e.message, null)
            }
        }
        EventChannel(messenger, "keyless/events").setStreamHandler(object : EventChannel.StreamHandler {
            override fun onListen(arguments: Any?, sink: EventChannel.EventSink) {
                events = sink
                Bus.add(forward)
            }

            override fun onCancel(arguments: Any?) {
                Bus.remove(forward)
                events = null
            }
        })
    }

    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        Bus.remove(forward)
        events = null
        super.cleanUpFlutterEngine(flutterEngine)
    }

    private fun answer(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "status" -> result.success(status())
            "settings" -> result.success(Settings.all() + ("version" to packageManager.getPackageInfo(packageName, 0).versionName))
            "set" -> {
                Settings.set(call.argument<String>("key")!!, call.argument<Any>("value"))
                result.success(null)
            }
            "history" -> result.success(History.all())
            "removeHistory" -> { History.remove((call.arguments as Number).toLong()); result.success(null) }
            "clearHistory" -> { History.clear(); result.success(null) }
            "packs" -> result.success(Packs.state())
            "download" -> { Packs.download(call.arguments as String); result.success(null) }
            "stopDownload" -> { Packs.stop(call.arguments as String); result.success(null) }
            "removePack" -> { Packs.remove(call.arguments as String); result.success(null) }
            "askMicrophone" -> askMicrophone(result)
            "openAccessibility" -> { openAccessibility(); result.success(null) }
            "openAppInfo" -> { startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, me())); result.success(null) }
            "askBattery" -> { askBattery(); result.success(null) }
            else -> result.notImplemented()
        }
    }

    private fun me() = Uri.fromParts("package", packageName, null)

    private fun status() = mapOf(
        "microphone" to (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED),
        "accessibility" to accessibilityOn(),
        "running" to (KeylessService.running != null),
        "battery" to getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName),
    )

    private fun service() = ComponentName(this, KeylessService::class.java)

    private fun accessibilityOn() = Secure.getString(contentResolver, Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        .split(':').any { ComponentName.unflattenFromString(it) == service() }

    private fun openAccessibility() {
        // Opens at Keyless's own page where the phone supports that, else at the list with Keyless highlighted.
        val name = service().flattenToString()
        try {
            startActivity(Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").putExtra(Intent.EXTRA_COMPONENT_NAME, name))
        } catch (_: Exception) {
            startActivity(Intent(ACTION_ACCESSIBILITY_SETTINGS).putExtra(":settings:fragment_args_key", name)
                .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", name) }))
        }
    }

    private fun askBattery() {
        try {
            startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, me()))
        } catch (_: Exception) {
            startActivity(Intent(ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun askMicrophone(result: MethodChannel.Result) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return result.success(true)
        micAnswer?.success(false)
        micAnswer = result
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), MIC)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != MIC) return
        val ok = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        micAnswer?.success(ok)
        micAnswer = null
        // Refused twice, Android no longer asks; only the settings page is left.
        if (!ok && grantResults.isNotEmpty() && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            AlertDialog.Builder(this)
                .setMessage("Android has stopped asking about the microphone. To allow it, open Permissions on the next screen.")
                .setPositiveButton("Open settings") { _, _ -> startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, me())) }
                .setNegativeButton("Not now", null)
                .show()
        }
    }

    private companion object {
        const val MIC = 1
    }
}
