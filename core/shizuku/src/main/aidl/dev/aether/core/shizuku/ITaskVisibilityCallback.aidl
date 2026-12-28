package dev.aether.core.shizuku;

oneway interface ITaskVisibilityCallback {
    void onTopPackageChanged(String packageName, boolean isHomeActivity);
    void onMonitoringStateChanged(int mode);
}
