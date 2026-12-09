package com.agenticqa;

import java.util.TreeSet;

/**
 * Prints the environment and every merged setting:
 * {@code mvn -q test-compile exec:java -Dexec.classpathScope=test -Dexec.mainClass=com.agenticqa.ConfigCheck -Denv=uat}
 */
public class ConfigCheck {

    public static void main(String[] args) {
        System.out.println("env = " + Config.getEnvironment());
        for (String key : new TreeSet<>(Config.properties().stringPropertyNames())) {
            System.out.println(key + " = " + Config.get(key));
        }
    }
}
