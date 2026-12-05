package com.rdx.lock.customer

import android.app.Activity
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import com.rdx.lock.core.Vault

private fun saveToken(context: Context, intent: Intent) {
    @Suppress("DEPRECATION")
    val extras = intent.getParcelableExtra<PersistableBundle>(DevicePolicyManager.EXTRA_PROVISIONING_ADMIN_EXTRAS_BUNDLE)
    val token = extras?.getString("token") ?: return
    if (token.matches(Regex("[A-Za-z0-9_-]{43}"))) Vault(context).set("enrollment", token)
}

class AdminReceiver : DeviceAdminReceiver() {
    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        val manager = context.getSystemService(DevicePolicyManager::class.java)
        if (manager.isDeviceOwnerApp(context.packageName)) saveToken(context, intent)
    }
}

class ProvisionMode : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 31 &&
            intent.getIntegerArrayListExtra(DevicePolicyManager.EXTRA_PROVISIONING_ALLOWED_PROVISIONING_MODES)
                ?.contains(DevicePolicyManager.PROVISIONING_MODE_FULLY_MANAGED_DEVICE) == true) {
            // The system may supply the enrollment extras here before the app becomes Device Owner.
            saveToken(this, intent)
            setResult(RESULT_OK, Intent().putExtra(DevicePolicyManager.EXTRA_PROVISIONING_MODE,
                DevicePolicyManager.PROVISIONING_MODE_FULLY_MANAGED_DEVICE))
        } else setResult(RESULT_CANCELED)
        finish()
    }
}

class PolicyCompliance : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        saveToken(this, intent)
        // Pairing is a separate step after setup. Missing extras must not force a factory reset.
        setResult(RESULT_OK)
        finish()
    }
}

class ProvisioningSuccess : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = getSystemService(DevicePolicyManager::class.java)
        if (intent.action == DevicePolicyManager.ACTION_PROVISIONING_SUCCESSFUL &&
            manager.isDeviceOwnerApp(packageName)) {
            saveToken(this, intent)
        }
        finish()
    }
}
