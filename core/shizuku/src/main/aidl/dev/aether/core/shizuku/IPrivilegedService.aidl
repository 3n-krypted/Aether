package dev.aether.core.shizuku;

import dev.aether.core.shizuku.ITaskVisibilityCallback;
import dev.aether.core.shizuku.ShellResult;

interface IPrivilegedService {
    void destroy() = 16777114;
    int getUid() = 1;
    ShellResult exec(in String[] command) = 2;
    String[] listFiles(String path) = 3;
    ShellResult copyFile(String sourcePath, String destinationPath) = 4;
    boolean mkdirs(String path) = 5;
    boolean deletePath(String path) = 6;
    int setTaskVisibilityCallback(in ITaskVisibilityCallback callback) = 7;
    void clearTaskVisibilityCallback() = 8;
    String queryHomeVisibilityState() = 9;
}
