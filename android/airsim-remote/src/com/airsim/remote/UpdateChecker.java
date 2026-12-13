package com.airsim.remote;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the repository's GitHub Releases API and selects the newest published
 * Android remote-client beta. Deliberately independent from the host app's
 * updater: this APK has its own package, tag prefix and asset.
 */
public final class UpdateChecker {
    public static final String REPOSITORY = "GameXG/AirSIM";
    public static final String API_URL =
            "https://api.github.com/repos/" + REPOSITORY + "/releases?per_page=30";
    public static final String ASSET_NAME = "AirSIM.apk";
    public static final String TAG_PREFIX = "airsim-remote-v";
    /** Serial of this build's -testN tag; bump with every same-version beta. */
    public static final int INSTALLED_SERIAL = 1;
    private static final int MAX_RESPONSE = 4 * 1024 * 1024;
    private static final Pattern TAG = Pattern.compile(
            "^airsim-remote-v([0-9]{1,9}(?:\\.[0-9]{1,9}){2})(?:-test([0-9]{1,6}))?$");

    private UpdateChecker() {}

    public static final class Release {
        public final String tag;
        public final Version version;
        public final int serial;
        public final String notes;
        public final String assetUrl;
        public final long size;
        public final String pageUrl;

        Release(String tag, Version version, int serial, String notes, String assetUrl,
                long size) {
            this.tag = tag;
            this.version = version;
            this.serial = serial;
            this.notes = notes;
            this.assetUrl = assetUrl;
            this.size = size;
            this.pageUrl = "https://github.com/" + REPOSITORY + "/releases/tag/" + tag;
        }
    }

    public static final class Version implements Comparable<Version> {
        public final int major;
        public final int minor;
        public final int patch;

        Version(int major, int minor, int patch) {
            this.major = major;
            this.minor = minor;
            this.patch = patch;
        }

        static Version parse(String value) {
            if (value == null) return null;
            Matcher match = Pattern.compile("^([0-9]{1,9})\\.([0-9]{1,9})\\.([0-9]{1,9})$")
                    .matcher(value.trim());
            if (!match.matches()) return null;
            try {
                return new Version(Integer.parseInt(match.group(1)),
                        Integer.parseInt(match.group(2)), Integer.parseInt(match.group(3)));
            } catch (NumberFormatException overflow) {
                return null;
            }
        }

        @Override public int compareTo(Version other) {
            if (major != other.major) return Integer.compare(major, other.major);
            if (minor != other.minor) return Integer.compare(minor, other.minor);
            return Integer.compare(patch, other.patch);
        }

        @Override public String toString() {
            return major + "." + minor + "." + patch;
        }
    }

    public static List<Release> fetch() throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(API_URL).openConnection();
        try {
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(10_000);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            connection.setRequestProperty("User-Agent", "AirSIM-Android-Remote");
            int status = connection.getResponseCode();
            InputStream input = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String body = read(input);
            if (status != 200) {
                throw new java.io.IOException("GitHub API HTTP " + status);
            }
            return parse(body);
        } finally {
            connection.disconnect();
        }
    }

    static List<Release> parse(String json) throws Exception {
        JSONArray array = new JSONArray(json);
        List<Release> releases = new ArrayList<>();
        for (int index = 0; index < array.length(); index++) {
            JSONObject value = array.optJSONObject(index);
            if (value == null || value.optBoolean("draft", false)) continue;
            String tag = value.optString("tag_name", "");
            Matcher match = TAG.matcher(tag);
            if (!match.matches()) continue;
            Version version = Version.parse(match.group(1));
            if (version == null) continue;
            int serial = match.group(2) == null ? 0 : Integer.parseInt(match.group(2));
            JSONArray assets = value.optJSONArray("assets");
            if (assets == null) continue;
            for (int assetIndex = 0; assetIndex < assets.length(); assetIndex++) {
                JSONObject asset = assets.optJSONObject(assetIndex);
                if (asset == null || !ASSET_NAME.equals(asset.optString("name", ""))) continue;
                String url = asset.optString("browser_download_url", "");
                if (!trustedAsset(url, tag)) continue;
                String notes = value.optString("body", "");
                if (notes.length() > 4_000) notes = notes.substring(0, 4_000);
                releases.add(new Release(tag, version, serial, notes, url,
                        Math.max(0, asset.optLong("size", 0))));
                break;
            }
        }
        return releases;
    }

    /** Newest version; equal versions use the beta serial as a tie-breaker. */
    public static Release select(List<Release> releases, String installedVersion,
                                 int installedSerial) {
        Version installed = Version.parse(installedVersion);
        if (installed == null) return null;
        Release best = null;
        for (Release release : releases) {
            int comparison = release.version.compareTo(installed);
            if (comparison < 0) continue;
            if (comparison == 0 && release.serial <= installedSerial) continue;
            if (best == null || release.version.compareTo(best.version) > 0
                    || (release.version.compareTo(best.version) == 0
                    && release.serial > best.serial)) {
                best = release;
            }
        }
        return best;
    }

    private static boolean trustedAsset(String value, String tag) {
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme())
                    && "github.com".equalsIgnoreCase(uri.getHost())
                    && uri.getPort() == -1
                    && uri.getUserInfo() == null
                    && uri.getRawQuery() == null
                    && uri.getRawFragment() == null
                    && ("/" + REPOSITORY + "/releases/download/" + tag + "/" + ASSET_NAME)
                    .equals(uri.getRawPath());
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    private static String read(InputStream input) throws Exception {
        if (input == null) return "";
        try (InputStream source = input;
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8_192];
            int total = 0;
            int count;
            while ((count = source.read(buffer)) >= 0) {
                total += count;
                if (total > MAX_RESPONSE) throw new java.io.IOException("GitHub 响应过大");
                output.write(buffer, 0, count);
            }
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }
}
