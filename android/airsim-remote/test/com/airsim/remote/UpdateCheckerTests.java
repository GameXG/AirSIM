package com.airsim.remote;

import java.util.List;

/** Release selection is pure JVM logic; network fetch is exercised by the app. */
public final class UpdateCheckerTests {
    private static final String JSON = "["
            + "{\"tag_name\":\"airsim-remote-v0.2.1-test1\",\"draft\":false,"
            + "\"prerelease\":true,\"body\":\"notes-1\",\"assets\":["
            + "{\"name\":\"AirSIM.apk\",\"size\":100,"
            + "\"browser_download_url\":\"https://github.com/GameXG/AirSIM/releases/download/airsim-remote-v0.2.1-test1/AirSIM.apk\"}]},"
            + "{\"tag_name\":\"airsim-remote-v0.2.1-test2\",\"draft\":false,"
            + "\"prerelease\":true,\"body\":\"notes-2\",\"assets\":["
            + "{\"name\":\"AirSIM.apk\",\"size\":200,"
            + "\"browser_download_url\":\"https://github.com/GameXG/AirSIM/releases/download/airsim-remote-v0.2.1-test2/AirSIM.apk\"}]},"
            + "{\"tag_name\":\"airsim-remote-v0.2.2\",\"draft\":false,"
            + "\"prerelease\":true,\"body\":\"notes-3\",\"assets\":["
            + "{\"name\":\"AirSIM.apk\",\"size\":300,"
            + "\"browser_download_url\":\"https://github.com/GameXG/AirSIM/releases/download/airsim-remote-v0.2.2/AirSIM.apk\"}]},"
            + "{\"tag_name\":\"airsim-remote-v0.2.0-test9\",\"draft\":false,"
            + "\"prerelease\":true,\"body\":\"old\",\"assets\":["
            + "{\"name\":\"AirSIM.apk\",\"size\":400,"
            + "\"browser_download_url\":\"https://github.com/GameXG/AirSIM/releases/download/airsim-remote-v0.2.0-test9/AirSIM.apk\"}]},"
            + "{\"tag_name\":\"airsim-remote-v9.9.9-test1\",\"draft\":true,"
            + "\"prerelease\":true,\"body\":\"draft\",\"assets\":["
            + "{\"name\":\"AirSIM.apk\",\"size\":500,"
            + "\"browser_download_url\":\"https://github.com/GameXG/AirSIM/releases/download/airsim-remote-v9.9.9-test1/AirSIM.apk\"}]},"
            + "{\"tag_name\":\"airsim-remote-v9.9.9-test2\",\"draft\":false,"
            + "\"prerelease\":true,\"body\":\"evil\",\"assets\":["
            + "{\"name\":\"AirSIM.apk\",\"size\":600,"
            + "\"browser_download_url\":\"https://evil.invalid/AirSIM.apk\"}]},"
            + "{\"tag_name\":\"v0.9.10\",\"draft\":false,\"prerelease\":false,"
            + "\"body\":\"host app\",\"assets\":[{\"name\":\"AirSIM-Android-Standalone-0.9.10.apk\","
            + "\"browser_download_url\":\"https://github.com/GameXG/AirSIM/releases/download/v0.9.10/AirSIM-Android-Standalone-0.9.10.apk\"}]}"
            + "]";

    public static void main(String[] args) throws Exception {
        List<UpdateChecker.Release> releases = UpdateChecker.parse(JSON);
        check(releases.size() == 4, "only trusted remote-client assets are accepted");
        UpdateChecker.Release newest = UpdateChecker.select(releases, "0.2.0", 1);
        check(newest != null && "airsim-remote-v0.2.2".equals(newest.tag),
                "semantic version wins over beta serial");
        check(newest.size == 300 && newest.notes.equals("notes-3"), "asset metadata");
        UpdateChecker.Release beta = UpdateChecker.select(
                releases.subList(0, 2), "0.2.0", 1);
        check(beta != null && "airsim-remote-v0.2.1-test2".equals(beta.tag),
                "highest beta serial wins for the same version");
        check(UpdateChecker.select(releases, "0.2.1", 2) != null
                && "airsim-remote-v0.2.2".equals(
                UpdateChecker.select(releases, "0.2.1", 2).tag),
                "installed beta still sees a newer version");
        check(UpdateChecker.select(releases.subList(0, 2), "0.2.1", 2) == null,
                "same beta serial is not an update");
        check(UpdateChecker.select(releases, "unknown", 0) == null,
                "unknown installed version fails closed");
        check(UpdateChecker.Version.parse("1.2.3").compareTo(
                UpdateChecker.Version.parse("1.2.4")) < 0, "semantic comparison");
        try {
            UpdateChecker.parse("{\"message\":\"rate limited\"}");
            throw new AssertionError("non-array response accepted");
        } catch (org.json.JSONException expected) {}
        System.out.println("AirSIM remote update checker tests passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
