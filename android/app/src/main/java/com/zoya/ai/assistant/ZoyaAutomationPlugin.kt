package com.zoya.ai.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.annotation.Permission
import com.getcapacitor.annotation.PermissionCallback

@CapacitorPlugin(
    name = "ZoyaAutomation",
    permissions = [
        Permission(strings = [Manifest.permission.CALL_PHONE], alias = "call"),
        Permission(strings = [Manifest.permission.SEND_SMS], alias = "sms"),
        Permission(strings = [Manifest.permission.READ_CONTACTS], alias = "contacts")
    ]
)
class ZoyaAutomationPlugin : Plugin() {

    // Common app name -> package name map. Add more as needed, or pass a raw package name.
    private val appPackages = mapOf(
        "whatsapp" to "com.whatsapp",
        "instagram" to "com.instagram.android",
        "youtube" to "com.google.android.youtube",
        "chrome" to "com.android.chrome",
        "spotify" to "com.spotify.music",
        "gmail" to "com.google.android.gm",
        "maps" to "com.google.android.apps.maps",
        "settings" to "com.android.settings",
        "camera" to "com.android.camera",
        "phone" to "com.android.dialer",
        "dialer" to "com.android.dialer",
        "messages" to "com.google.android.apps.messaging",
        "facebook" to "com.facebook.katana",
        "telegram" to "org.telegram.messenger",
        "tiktok" to "com.zhiliaoapp.musically"
    )

    @PluginMethod
    fun isAccessibilityServiceEnabled(call: PluginCall) {
        val expected = "${context.packageName}/${ZoyaAccessibilityService::class.java.canonicalName}"
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: ""
        call.resolve(JSObject().put("enabled", enabled.contains(expected)))
    }

    @PluginMethod
    fun openAccessibilitySettings(call: PluginCall) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        call.resolve()
    }

    @PluginMethod
    fun launchApp(call: PluginCall) {
        val name = call.getString("appName")?.lowercase() ?: return call.reject("appName required")
        val packageName = appPackages[name] ?: name
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            call.resolve(JSObject().put("success", true))
        } else {
            call.reject("App not installed or unknown: $name")
        }
    }

    @PluginMethod
    fun tapByText(call: PluginCall) {
        val text = call.getString("text") ?: return call.reject("text required")
        val service = ZoyaAccessibilityService.instance
            ?: return call.reject("Accessibility service not enabled. Ask the user to enable it in Settings.")
        call.resolve(JSObject().put("success", service.tapByText(text)))
    }

    @PluginMethod
    fun tapAtCoordinates(call: PluginCall) {
        val x = call.getFloat("x") ?: return call.reject("x required")
        val y = call.getFloat("y") ?: return call.reject("y required")
        val service = ZoyaAccessibilityService.instance
            ?: return call.reject("Accessibility service not enabled.")
        call.resolve(JSObject().put("success", service.tapAtCoordinates(x, y)))
    }

    @PluginMethod
    fun typeText(call: PluginCall) {
        val text = call.getString("text") ?: return call.reject("text required")
        val service = ZoyaAccessibilityService.instance
            ?: return call.reject("Accessibility service not enabled.")
        call.resolve(JSObject().put("success", service.typeText(text)))
    }

    @PluginMethod
    fun scroll(call: PluginCall) {
        val direction = call.getString("direction") ?: "down"
        val service = ZoyaAccessibilityService.instance
            ?: return call.reject("Accessibility service not enabled.")
        call.resolve(JSObject().put("success", service.scroll(direction)))
    }

    @PluginMethod
    fun goBack(call: PluginCall) {
        ZoyaAccessibilityService.instance?.goBack()
        call.resolve()
    }

    @PluginMethod
    fun goHome(call: PluginCall) {
        ZoyaAccessibilityService.instance?.goHome()
        call.resolve()
    }

    @PluginMethod
    fun getScreenContent(call: PluginCall) {
        val service = ZoyaAccessibilityService.instance
            ?: return call.reject("Accessibility service not enabled.")
        call.resolve(JSObject().put("content", service.dumpScreenText()))
    }

    @PluginMethod
    fun makeCall(call: PluginCall) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED) {
            requestPermissionForAlias("call", call, "callPermsCallback")
            return
        }
        performCall(call)
    }

    @PermissionCallback
    private fun callPermsCallback(call: PluginCall) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE)
            == PackageManager.PERMISSION_GRANTED) {
            performCall(call)
        } else {
            call.reject("CALL_PHONE permission denied by user")
        }
    }

    private fun performCall(call: PluginCall) {
        val number = call.getString("number") ?: return call.reject("number required")
        val intent = Intent(Intent.ACTION_CALL)
        intent.data = Uri.parse("tel:$number")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        call.resolve(JSObject().put("success", true))
    }

    @PluginMethod
    fun sendSms(call: PluginCall) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
            != PackageManager.PERMISSION_GRANTED) {
            requestPermissionForAlias("sms", call, "smsPermsCallback")
            return
        }
        performSms(call)
    }

    @PermissionCallback
    private fun smsPermsCallback(call: PluginCall) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
            == PackageManager.PERMISSION_GRANTED) {
            performSms(call)
        } else {
            call.reject("SEND_SMS permission denied by user")
        }
    }

    private fun performSms(call: PluginCall) {
        val number = call.getString("number") ?: return call.reject("number required")
        val message = call.getString("message") ?: return call.reject("message required")
        SmsManager.getDefault().sendTextMessage(number, null, message, null, null)
        call.resolve(JSObject().put("success", true))
    }

    // ---------------- WhatsApp automation ----------------

    @PluginMethod
    fun sendWhatsAppMessage(call: PluginCall) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
            && call.getString("number") == null) {
            // Only need contacts permission if resolving by name
            requestPermissionForAlias("contacts", call, "whatsappContactsCallback")
            return
        }
        doSendWhatsAppMessage(call)
    }

    @PermissionCallback
    private fun whatsappContactsCallback(call: PluginCall) {
        doSendWhatsAppMessage(call)
    }

    private fun doSendWhatsAppMessage(call: PluginCall) {
        val message = call.getString("message") ?: return call.reject("message required")
        var number = call.getString("number")
        val contactName = call.getString("contactName")

        if (number.isNullOrBlank() && !contactName.isNullOrBlank()) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED) {
                number = resolveContactNumber(contactName)
            }
            if (number.isNullOrBlank()) {
                return call.reject("Could not find a saved contact matching \"$contactName\". Ask the user for the phone number instead.")
            }
        }
        if (number.isNullOrBlank()) {
            return call.reject("number or contactName required")
        }

        val cleanNumber = number.replace(Regex("[^0-9]"), "")
        val encodedMessage = Uri.encode(message)
        val uri = Uri.parse("https://wa.me/$cleanNumber?text=$encodedMessage")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        intent.setPackage("com.whatsapp")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            return call.reject("Could not open WhatsApp. Is it installed?")
        }

        // Give WhatsApp time to open the chat and pre-fill the message, then tap Send.
        android.os.Handler(context.mainLooper).postDelayed({
            val service = ZoyaAccessibilityService.instance
            if (service == null) {
                call.resolve(JSObject()
                    .put("success", false)
                    .put("message", "Opened WhatsApp with the message pre-filled, but Accessibility Service isn't active so I couldn't tap Send automatically. Ask the user to tap Send themselves."))
                return@postDelayed
            }
            val sent = service.tapWhatsAppSendButton()
            call.resolve(JSObject()
                .put("success", sent)
                .put("message", if (sent) "WhatsApp message sent." else "Message is pre-filled in WhatsApp but the Send button could not be found automatically. Ask the user to tap Send."))
        }, 2200)
    }

    private fun resolveContactNumber(name: String): String? {
        val resolver = context.contentResolver
        val uri = android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER,
            android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
        )
        val selection = "${android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$name%")
        resolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
            val numberIndex = cursor.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
            if (cursor.moveToFirst() && numberIndex >= 0) {
                return cursor.getString(numberIndex)
            }
        }
        return null
    }
}
