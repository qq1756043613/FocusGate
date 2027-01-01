package com.focusgate.app.service

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

class FocusGateDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        Toast.makeText(context, "已开启防冲动卸载保护", Toast.LENGTH_SHORT).show()
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "停用后「念止 FocusGate」将失去防一键卸载保护，确定要停用吗？"
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Toast.makeText(context, "已停用防卸载保护", Toast.LENGTH_SHORT).show()
    }
}
