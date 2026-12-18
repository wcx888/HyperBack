package com.sevtinge.hyperceiler.libhook.rules.home.other;
public final class NativeHomeHooksOS4 {
    private native int nativeConfigure(boolean high,boolean prestart,boolean glass);
    private native int nativeSetDockEnabled(boolean enabled);
    public static void install(boolean dock,int style){
        System.loadLibrary("HyperBackHome");
        var home=new NativeHomeHooksOS4();
        home.nativeConfigure(false,false,dock && style==1);
        home.nativeSetDockEnabled(dock);
    }
}
