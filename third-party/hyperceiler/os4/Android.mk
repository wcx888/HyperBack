LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE := HyperBackHome
LOCAL_SRC_FILES := nativehook/native_log.cpp nativehook/safe_mode.cpp targets/home/hyperceiler_home.cpp targets/home/home_layout_targets.cpp targets/home/home_layout_config.cpp targets/home/home_local_config_channel.cpp targets/home/home_layout_hooks.cpp targets/home/home_gestures_os4.cpp targets/home/home_recents_haptic_runtime.cpp targets/home/home_native_vibrator.cpp targets/home/home_recent_cards_runtime.cpp targets/home/home_native_context.cpp targets/home/home_native_provider.cpp targets/home/home_native_input_probe.cpp targets/home/home_native_input_receive.cpp targets/home/home_native_provider_endpoint.cpp targets/home/home_native_extra_snapshot.cpp targets/home/home_native_glass_probe.cpp targets/home/home_native_unlock_transition.cpp targets/home/home_native_window_observer.cpp targets/home/home_native_keyguard.cpp targets/home/home_native_glass_client.cpp targets/home/home_native_glass_runtime.cpp targets/home/home_native_glass_motion.cpp targets/home/home_layout_dart_arm64.S targets/home/home_back_gesture_arm64.S targets/home/dock_native_hooks.cpp targets/home/home_recent_statusbar.cpp targets/home/dock_native_motion.cpp targets/home/dock_native_motion_arm64.S $(patsubst $(LOCAL_PATH)/%,%,$(wildcard $(LOCAL_PATH)/targets/home/tweaks/*.cpp $(LOCAL_PATH)/targets/home/tweaks/xz/*.c))
LOCAL_C_INCLUDES := $(LOCAL_PATH)
LOCAL_CPP_FEATURES := exceptions
LOCAL_CPPFLAGS := -std=c++20 -DHYPERCEILER_DOCK_NATIVE_MOTION=1 -fvisibility=hidden -Werror=non-pod-varargs
LOCAL_LDFLAGS := -Wl,--gc-sections -Wl,-z,max-page-size=16384
LOCAL_LDLIBS := -landroid -lbinder_ndk -llog -ldl
include $(BUILD_SHARED_LIBRARY)
