package com.agenticqa;

import java.util.TreeSet;

/**
 * Prints the active environment and every setting (common.properties and the environment file merged,
 * placeholders and -D overrides applied):
 * {@code mvn -q test-compile exec:java -Dexec.classpathScope=test -Dexec.mainClass=com.agenticqa.ConfigCheck -Denv=uat}
 * (the properties files are in src/test/resources, so the test classpath is needed)
 */
public class ConfigCheck {

    public static void main(String[] args) {
        System.out.println("env = " + Config.getEnvironment());
        for (String key : new TreeSet<>(Config.properties().stringPropertyNames())) {
            System.out.println(key + " = " + Config.get(key));
        }
    }
}
