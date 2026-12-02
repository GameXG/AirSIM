#!/usr/bin/env python3
import sys
import xml.etree.ElementTree as ET


ANDROID = "{http://schemas.android.com/apk/res/android}"
root = ET.fromstring(sys.stdin.read())

def component_name(item):
    name = item.get(ANDROID + "name", "")
    if name.startswith("."):
        return root.get("package", "") + name
    if "." not in name:
        return root.get("package", "") + "." + name
    return name

permissions = {
    item.get(ANDROID + "name") for item in root.findall("uses-permission")
}
if "android.permission.USE_FULL_SCREEN_INTENT" not in permissions:
    print("FAIL: built Standalone APK cannot request a full-screen incoming-call UI", file=sys.stderr)
    sys.exit(1)
for permission in (
        "android.permission.FOREGROUND_SERVICE_REMOTE_MESSAGING",
        "android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE",
):
    if permission not in permissions:
        print(f"FAIL: built Standalone APK lacks {permission}", file=sys.stderr)
        sys.exit(1)

sms_receiver = next((item for item in root.findall("./application/receiver")
    if component_name(item) == "com.airsim.phonecontrol.IncomingSMSReceiver"), None)
if sms_receiver is None or sms_receiver.get(ANDROID + "permission") != "android.permission.BROADCAST_SMS":
    print("FAIL: built Standalone APK must protect SMS_RECEIVED with BROADCAST_SMS", file=sys.stderr)
    sys.exit(1)

uses_sdk = root.find("uses-sdk")
if uses_sdk is None or int(uses_sdk.get(ANDROID + "targetSdkVersion", "0")) < 34:
    print("FAIL: built Standalone APK does not target Android 14+", file=sys.stderr)
    sys.exit(1)

def has_foreground_service_type(service, name, bit):
    raw = service.get(ANDROID + "foregroundServiceType") if service is not None else None
    if not raw:
        return False
    if name in raw.split("|"):
        return True
    try:
        return bool(int(raw, 0) & bit)
    except ValueError:
        return False


services = {
    component_name(item): item for item in root.findall("./application/service")
}
for name, expected_type, bit in (
        ("com.airsim.phonecontrol.StandaloneAgentService", "remoteMessaging", 0x200),
        ("com.airsim.phonecontrol.VoWLANGatewayService", "remoteMessaging", 0x200),
        ("com.airsim.phonecontrol.voble.VoBLEGatewayService", "connectedDevice", 0x10),
):
    if not has_foreground_service_type(services.get(name), expected_type, bit):
        print(f"FAIL: {name} must declare foregroundServiceType={expected_type}", file=sys.stderr)
        sys.exit(1)

call_activity = next((item for item in root.findall("./application/activity")
    if component_name(item) == "com.airsim.phonecontrol.CallScreenActivity"), None)
if (call_activity is None
        or call_activity.get(ANDROID + "exported") != "false"
        or call_activity.get(ANDROID + "showWhenLocked") != "true"
        or call_activity.get(ANDROID + "turnScreenOn") != "true"):
    print("FAIL: built Standalone APK lacks a private lock-screen call UI", file=sys.stderr)
    sys.exit(1)

action_receiver = next((item for item in root.findall("./application/receiver")
    if component_name(item) == "com.airsim.phonecontrol.CallNotificationActionReceiver"), None)
if action_receiver is None or action_receiver.get(ANDROID + "exported") != "false":
    print("FAIL: built Standalone APK lacks a private call-action receiver", file=sys.stderr)
    sys.exit(1)

for activity in root.findall("./application/activity"):
    if component_name(activity) != "com.airsim.phonecontrol.MainActivity":
        continue
    for intent_filter in activity.findall("intent-filter"):
        actions = {item.get(ANDROID + "name") for item in intent_filter.findall("action")}
        categories = {item.get(ANDROID + "name") for item in intent_filter.findall("category")}
        if ("android.intent.action.DIAL" in actions
                and "android.intent.category.DEFAULT" in categories
                and not intent_filter.findall("data")):
            sys.exit(0)

print("FAIL: built Standalone APK lacks the generic ACTION_DIAL filter required for ROLE_DIALER", file=sys.stderr)
sys.exit(1)
