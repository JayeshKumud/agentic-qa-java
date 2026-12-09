package com.agenticqa.ui.healing;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Accepts a run's new fingerprints: copies target/healing/fingerprints.&lt;env&gt;.updated.json (written when the run
 * did not update the baseline, as in a pipeline) to healing/fingerprints.&lt;env&gt;.json. Review the git diff of
 * healing/, then commit it.
 * <pre>
 * mvn -q compile exec:java -Dexec.mainClass=com.agenticqa.ui.healing.AcceptFingerprints
 *     every updated copy in target/healing
 * mvn -q compile exec:java -Dexec.mainClass=com.agenticqa.ui.healing.AcceptFingerprints -Dexec.args="path/fingerprints.ci.updated.json"
 *     one file, like a pipeline's artifact
 * </pre>
 */
public final class AcceptFingerprints {

    private static final Pattern UPDATED = Pattern.compile("^fingerprints\\.(.+)\\.updated\\.json$");

    private AcceptFingerprints() {}

    /**
     * Copies the updated baselines over the baselines.
     *
     * @param args the updated copies; none for every one in target/healing
     * @throws IOException if a file cannot be read or written
     */
    public static void main(String[] args) throws IOException {
        int code = accept(args, Paths.get("target/healing"), Paths.get("healing"));
        if (code != 0) System.exit(code);
    }

    /**
     * Copies each updated baseline to its baseline in {@code healingDir}.
     *
     * @param args       the updated copies; none for every one in {@code reportDir}
     * @param reportDir  where a run writes the updated copies
     * @param healingDir the baselines' folder
     * @return 0 when done or nothing to do, 1 for a file that is not an updated baseline
     * @throws IOException if a file cannot be read or written
     */
    static int accept(String[] args, Path reportDir, Path healingDir) throws IOException {
        List<Path> files = new ArrayList<>();
        for (String arg : args) files.add(Paths.get(arg).toAbsolutePath());
        if (files.isEmpty() && Files.isDirectory(reportDir)) {
            try (Stream<Path> list = Files.list(reportDir)) {
                list.filter(f -> UPDATED.matcher(f.getFileName().toString()).matches()).sorted().forEach(files::add);
            }
        }
        if (files.isEmpty()) {
            System.out.println("No fingerprints.<env>.updated.json in " + reportDir + ": the last run changed no"
                    + " fingerprint, or wrote them to the baseline itself. A pipeline keeps it in its reports"
                    + " artifact: pass that file as an argument.");
            return args.length > 0 ? 1 : 0;
        }
        ObjectMapper mapper = new ObjectMapper();
        for (Path file : files) {
            Matcher match = UPDATED.matcher(file.getFileName().toString());
            if (!match.matches() || !Files.exists(file)) {
                System.err.println("Not an updated baseline (fingerprints.<env>.updated.json): " + file);
                return 1;
            }
            mapper.readTree(file.toFile());   // refuses a broken file before it replaces the baseline
            Path target = healingDir.resolve("fingerprints." + match.group(1) + ".json");
            Files.createDirectories(healingDir);
            Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
            System.out.println(file + " -> " + target);
        }
        System.out.println("Review the git diff of " + healingDir + ", then commit it.");
        return 0;
    }
}
