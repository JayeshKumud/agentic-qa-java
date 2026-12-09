package com.agenticqa;

import io.cucumber.tagexpressions.TagExpressionParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The run's settings, all through static methods: {@code Config.getBaseUrl()}, {@code Config.get("any.key")}.
 * <p>
 * Values come from common.properties with NAME.properties on top (a key in the environment file wins), both in
 * src/test/resources, loaded once per JVM; ${NAME} / ${NAME:-fallback} placeholders are filled from system properties and
 * environment variables. A -D system property with the same key wins over both files, for example
 * -Dui.headless=false.
 */
public final class Config {

    private Config() {}

    // ------------------------------------------------------------------ loading

    /** Environments shipped with the framework, listed when an unknown name is used. */
    public static final String KNOWN = "dev, test, uat, ci";

    /** Classpath resource with the settings shared by every environment (src/test/resources). */
    public static final String COMMON = "/common.properties";

    /** Properties files in src/test/resources that are not environments, so -Denv cannot name them. */
    private static final Set<String> NOT_ENVIRONMENTS = Set.of("common", "allure", "extent", "simplelogger");

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([A-Za-z0-9_.]+)(?::-([^}]*))?}");

    private static volatile Properties properties;
    private static volatile String defaultEnv;

    /** The environment that runs: -Denv, else the ENV variable, else environment in common.properties, else dev. */
    public static String getEnvironment() {
        String env = unquote(System.getProperty("env"));
        if (env.isEmpty()) env = unquote(System.getenv("ENV"));
        if (env.isEmpty()) env = unquote(defaultEnv());
        return env.isEmpty() ? "dev" : env;
    }

    /** Trims a value and removes surrounding quotes, so -Denv="dev" and environment="dev" also mean dev. */
    static String unquote(String value) {
        if (value == null) return "";
        String v = value.trim();
        while (v.length() >= 2 && ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'")))) {
            v = v.substring(1, v.length() - 1).trim();
        }
        return v;
    }

    /** The merged properties of the active environment, loaded once per JVM. */
    public static Properties properties() {
        if (properties == null) {
            synchronized (Config.class) {
                if (properties == null) properties = load();
            }
        }
        return properties;
    }

    /** Replaces every ${NAME} and ${NAME:-fallback} in a text; fails if a placeholder without fallback has no value. */
    public static String fill(String text, UnaryOperator<String> lookup) {
        Matcher matcher = PLACEHOLDER.matcher(text);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String name = matcher.group(1);
            String value = lookup.apply(name);
            if (value == null) value = matcher.group(2);
            if (value == null) {
                throw new IllegalStateException("common.properties or " + getEnvironment()
                        + ".properties uses ${" + name + "}, but it is not set. Set the environment variable "
                        + name + ", pass -D" + name + "=..., or write ${" + name + ":-default} in the file.");
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String defaultEnv() {
        if (defaultEnv == null) {
            String value = read(COMMON, "Shared settings file not found on classpath: " + COMMON).getProperty("environment");
            defaultEnv = value == null ? "" : value.trim();
        }
        return defaultEnv;
    }

    private static Properties load() {
        String env = getEnvironment();
        if (NOT_ENVIRONMENTS.contains(env)) {
            throw new IllegalStateException("'" + env + "' is not an environment: " + env + ".properties holds other"
                    + " settings. Known environments: " + KNOWN + ".");
        }
        String resource = "/" + env + ".properties";
        Properties merged = read(COMMON, "Shared settings file not found on classpath: " + COMMON);
        merged.putAll(read(resource, "Environment file not found on classpath: " + resource
                + ". Known environments: " + KNOWN + " (src/test/resources)."));
        UnaryOperator<String> lookup = name -> System.getProperty(name, System.getenv(name));
        for (String key : merged.stringPropertyNames()) {
            merged.setProperty(key, fill(merged.getProperty(key), lookup).trim());
        }
        merged.setProperty("environment", getEnvironment()); // the environment that actually runs, also with -Denv
        return merged;
    }

    private static Properties read(String resource, String missing) {
        try (InputStream in = Config.class.getResourceAsStream(resource)) {
            if (in == null) throw new IllegalStateException(missing);
            Properties props = new Properties();
            props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return props;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + resource, e);
        }
    }

    // ------------------------------------------------------------------ generic

    /** Value of a key, or null if it is not set. */
    public static String get(String key) {
        String value = System.getProperty(key);
        return value != null ? value.trim() : properties().getProperty(key);
    }

    /** Value of a key, or the fallback if it is not set. */
    public static String get(String key, String fallback) {
        String value = get(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    /** Value of a key; fails if it is not set. */
    public static String require(String key) {
        String value = get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(key + " is not set in common.properties or "
                    + getEnvironment() + ".properties");
        }
        return value;
    }

    /** Integer value of a key, or the fallback if it is not set. */
    public static int getInt(String key, int fallback) {
        String value = get(key);
        return value == null || value.isBlank() ? fallback : Integer.parseInt(value);
    }

    /** Decimal value of a key, or the fallback if it is not set. */
    public static double getDouble(String key, double fallback) {
        String value = get(key);
        return value == null || value.isBlank() ? fallback : Double.parseDouble(value);
    }

    /** true/false value of a key, or the fallback if it is not set. */
    public static boolean getBoolean(String key, boolean fallback) {
        String value = get(key);
        return value == null || value.isBlank() ? fallback : Boolean.parseBoolean(value);
    }

    /** Comma separated value of a key as a list; empty if it is not set. */
    public static List<String> getList(String key) {
        String value = get(key);
        if (value == null || value.isBlank()) return List.of();
        return Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    // ------------------------------------------------------------------ environment and APIs

    /** URL of an API: https:// + apiName + - + environmentChunk + baseUrl, for example https://customers-kt-5.test */
    public static String getApiUrl(String apiName) {
        return "https://" + apiName + "-" + require("environmentChunk") + require("baseUrl");
    }

    // ------------------------------------------------------------------ browser

    public static String getBaseUrl()           { return get("ui.baseUrl"); }
    public static int getGuiOpenTimeoutMs()     { return getInt("gui.openTimeoutMs", 30000); }
    public static String getBrowser()           { return get("ui.browser", "chromium"); }
    public static boolean isHeadless()          { return getBoolean("ui.headless", true); }
    public static int getSlowMoMs()             { return getInt("ui.slowMoMs", 0); }
    public static int getViewportWidth()        { return getInt("ui.viewport.width", 1366); }
    public static int getViewportHeight()       { return getInt("ui.viewport.height", 768); }
    public static boolean isMaximize()          { return getBoolean("ui.maximize", false); }
    /** Browser permissions granted up front (ui.permissions), so the page never shows an Allow/Block prompt. */
    public static List<String> getPermissions() { return getList("ui.permissions"); }
    public static boolean isIgnoreHttpsErrors() { return getBoolean("ui.ignoreHttpsErrors", false); }
    public static String getVideo()             { return get("ui.video", "failed"); }
    public static int getActionMs()             { return getInt("ui.waits.actionMs", 15000); }
    public static int getNavigationMs()         { return getInt("ui.waits.navigationMs", 30000); }
    public static int getAssertionMs()          { return getInt("ui.waits.assertionMs", 15000); }

    /** True unless ui.video is off. */
    public static boolean recordsVideo() {
        return !"off".equalsIgnoreCase(getVideo());
    }

    /** True if ui.video is always, so the video of a passed scenario is kept too. */
    public static boolean keepsAllVideos() {
        return "always".equalsIgnoreCase(getVideo());
    }

    // ------------------------------------------------------------------ execution

    public static final String PARALLEL_TAG = "@Parallel";
    public static final String SEQUENTIAL_TAG = "@Sequential";

    /** How one scenario runs. */
    public enum Mode { PARALLEL, SEQUENTIAL }

    public static String getDefaultMode() { return get("execution.defaultMode", "parallel"); }

    /** Mode of a scenario: @Sequential wins, then @Parallel, then execution.defaultMode. */
    public static Mode modeOf(Collection<String> tags) {
        return modeOf(tags, getDefaultMode());
    }

    /** Mode of a scenario with the given default mode. */
    public static Mode modeOf(Collection<String> tags, String defaultMode) {
        if (tags.stream().anyMatch(SEQUENTIAL_TAG::equalsIgnoreCase)) return Mode.SEQUENTIAL;
        if (tags.stream().anyMatch(PARALLEL_TAG::equalsIgnoreCase)) return Mode.PARALLEL;
        return switch (defaultMode.trim().toLowerCase()) {
            case "parallel" -> Mode.PARALLEL;
            case "sequential" -> Mode.SEQUENTIAL;
            default -> throw new IllegalArgumentException(
                    "execution.defaultMode must be parallel or sequential, not '" + defaultMode + "'");
        };
    }

    // ------------------------------------------------------------------ cleanup

    public static boolean isCleanupBeforeRun()     { return getBoolean("cleanup.beforeRun", false); }
    public static List<String> getCleanupFolders() { return getList("cleanup.folders"); }
    public static String getLogFile()              { return get("cleanup.logFile"); }

    // ------------------------------------------------------------------ healing

    public static boolean isHealingEnabled()    { return getBoolean("healing.enabled", true); }
    public static int getProbeTimeoutMs()       { return getInt("healing.probeTimeoutMs", 2000); }
    public static double getMinScore()          { return getDouble("healing.minScore", 0.6); }
    public static String getHealingReportFile() { return get("healing.reportFile", "target/healing/heals.jsonl"); }

    /** The folder of the healing report, the heals file and the updated baseline copy: target/healing. */
    public static String getHealingReportDir()  { return get("healing.reportDir", "target/healing"); }

    /**
     * The environment's fingerprint baseline, healing/fingerprints.&lt;env&gt;.json (keep it in git); one per
     * environment, because each environment's app may differ. {@code healing.fingerprintsFile} overrides it.
     */
    public static String getFingerprintsFile() {
        String file = get("healing.fingerprintsFile");
        return file != null && !file.isBlank() ? file : "healing/fingerprints." + getEnvironment() + ".json";
    }

    /**
     * Whether this run writes the baseline: local runs do; a pipeline's (the CI environment variable is set, as
     * every pipeline sets it) does not, and writes target/healing/fingerprints.&lt;env&gt;.updated.json instead, to
     * be accepted on purpose ({@code AcceptFingerprints}). {@code healing.updateBaseline} overrides it.
     */
    public static boolean isUpdateBaseline() {
        return getBoolean("healing.updateBaseline", !inPipeline(System.getenv("CI")));
    }

    /** True if the CI variable is set and not "false" or "0". */
    static boolean inPipeline(String ci) {
        String value = ci == null ? "" : ci.trim().toLowerCase(java.util.Locale.ROOT);
        return !value.isEmpty() && !value.equals("false") && !value.equals("0");
    }

    // ------------------------------------------------------------------ retry

    public static int getRetryCount()   { return getInt("retry.count", 0); }
    public static String getRetryTags() { return get("retry.tags", ""); }

    /** True if a failed scenario with these tags may be retried. */
    public static boolean retryAppliesTo(Collection<String> scenarioTags) {
        return retryAppliesTo(scenarioTags, getRetryCount(), getRetryTags());
    }

    /** True if a scenario with these tags may be retried, for the given count and tag expression. */
    public static boolean retryAppliesTo(Collection<String> scenarioTags, int count, String tags) {
        if (count <= 0) return false;
        if (tags == null || tags.isBlank()) return true;
        return TagExpressionParser.parse(tags).evaluate(List.copyOf(scenarioTags));
    }

    // ------------------------------------------------------------------ test data

    /** testdata.dir, always ending with /, for example src/test/resources/testdata/ */
    public static String getTestDataDir() {
        String dir = get("testdata.dir", "src/test/resources/testdata/").replace('\\', '/');
        return dir.endsWith("/") ? dir : dir + "/";
    }

    // ------------------------------------------------------------------ credentials

    public static String getJksUsername() { return get("jks.username"); }
    public static String getJksPassword() { return get("jks.password"); }

    // ------------------------------------------------------------------ run switches (system properties, environment variables)

    /**
     * Tells whether only the scenarios enabled by feature flags run ({@code FeatureAwareManager} in TestRunner).
     *
     * @return true with {@code -DfeatureAware=true} or the environment variable FEATURE_AWARE=true
     */
    public static boolean isFeatureAware() {
        return Boolean.parseBoolean(System.getProperty("featureAware", System.getenv("FEATURE_AWARE")));
    }

    /**
     * Tells whether the run is in the pipeline: the CI environment variable is set (GitHub Actions, GitLab and the
     * Jenkins plugins set it), or the environment is ci ({@code -Denv=ci}).
     *
     * @return true in the pipeline
     */
    public static boolean isRunningInPipeline() {
        String ci = System.getenv("CI");
        return (ci != null && !ci.isBlank() && !ci.equalsIgnoreCase("false")) || "ci".equals(getEnvironment());
    }
}
