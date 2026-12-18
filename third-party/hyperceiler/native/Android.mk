LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE := hb_recents
LOCAL_SRC_FILES := $(patsubst $(LOCAL_PATH)/%,%,$(wildcard $(LOCAL_PATH)/targets/home/tweaks/*.cpp $(LOCAL_PATH)/targets/home/tweaks/xz/*.c)) nativehook/safe_mode.cpp
LOCAL_C_INCLUDES := $(LOCAL_PATH)
LOCAL_CPP_FEATURES := exceptions
LOCAL_CPPFLAGS := -std=c++20 -fvisibility=hidden -ffunction-sections
LOCAL_LDFLAGS := -Wl,--gc-sections -Wl,-z,max-page-size=16384
LOCAL_LDLIBS := -llog -ldl
include $(BUILD_SHARED_LIBRARY)
