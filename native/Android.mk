LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE := retrohost
LOCAL_SRC_FILES := host.c jni.c
LOCAL_CFLAGS := -O2 -Wall
LOCAL_LDLIBS := -ldl -llog -ljnigraphics
include $(BUILD_SHARED_LIBRARY)
