# Keep Android manifest components & ViewModel constructors intact under R8
-keep class com.focusgate.app.FocusGateApp { *; }
-keep class com.focusgate.app.MainActivity { *; }
-keep class com.focusgate.app.service.FocusGateAccessibilityService { *; }
-keep class com.focusgate.app.service.FocusTimerService { *; }
-keep class com.focusgate.app.service.BootReceiver { *; }
-keep class com.focusgate.app.service.FocusGateDeviceAdminReceiver { *; }
-keep class com.focusgate.app.widget.FocusGateWidgetProvider { *; }
-keep class com.focusgate.app.ui.FocusGateViewModel {
    public <init>(android.app.Application);
}
